package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.gadget.CableHook;
import rpg.medievalrpg.gadget.CableHookItem;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.GadgetPackets;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.gadget.Jetpack;
import rpg.medievalrpg.gadget.JetpackPackets;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.robot.Gnomes;

/** The gadgets on the client: the push of the jetpack and its gauge, what the goggles show, and the bench. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class GadgetClient {
    /** Speed the jetpack gives each tick, against a gravity of 0.08, and the most it climbs. */
    private static final double PUSH = 0.15;
    private static final double CLIMB = 0.18;
    /** Speed up a wall with the claws, and towards a hook with its cable. */
    private static final double CLAWS = 0.11;
    private static final double PULL = 0.8;
    private static final KeyMapping RUSH = new KeyMapping("key.medievalrpg.steam_rush", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_N, "key.categories.medievalrpg");
    /** The hook the player has just let go of, until it is gone. */
    private static int dropped = -1;
    private static LocalPlayer last;
    private static boolean jumped;
    private static boolean airborne;
    private static boolean flying;
    private static boolean goggles;

    private GadgetClient() {}

    @SubscribeEvent
    static void screens(RegisterMenuScreensEvent event) {
        event.register(Gadgets.MENU.get(), GadgetScreen::new);
    }

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(RUSH);
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Gadgets.BOMB.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(Gadgets.HOOK.get(), MachineRenderers.Hook::new);
        event.registerEntityRenderer(Gadgets.MINE.get(), MachineRenderers.Mine::new);
        event.registerEntityRenderer(Gadgets.TURRET.get(), MachineRenderers.Turret::new);
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(GadgetLayer.LAYER, GadgetLayer::create);
        event.registerLayerDefinition(ArmorDetailLayer.LAYER, ArmorDetailLayer::create);
        event.registerLayerDefinition(MachineRenderers.HOOK, MachineRenderers::hook);
        event.registerLayerDefinition(MachineRenderers.MINE, MachineRenderers::mine);
        event.registerLayerDefinition(MachineRenderers.WALKING_MINE, MachineRenderers::walkingMine);
        event.registerLayerDefinition(MachineRenderers.TURRET, MachineRenderers::turret);
    }

    @SubscribeEvent
    static void hud(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.FOOD_LEVEL, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "jetpack"),
                (graphics, delta) -> gauge(graphics));
    }

    /** Whether the goggles of the local player, or an accessory, outline {@code entity}. */
    public static boolean spots(Entity entity) {
        if (TrinketClient.hears(entity)) return true;
        return goggles && entity instanceof Enemy && last != null && entity.isAlive() && entity.distanceToSqr(last) < Gadgets.SIGHT * Gadgets.SIGHT;
    }

    private static boolean gnome(LocalPlayer player) {
        return player.getData(ModAttachments.CHARACTER_STATUS).identity().filter(identity -> identity.race().equals(Gnomes.RACE)).isPresent();
    }

    /** Whether {@code player} breathes and sees under water with a diving helmet. */
    public static boolean dives(LocalPlayer player) {
        return Gadgets.breathes(player) && gnome(player);
    }

    @SubscribeEvent
    static void breathe(LivingBreatheEvent event) {
        if (event.getEntity() instanceof LocalPlayer player && dives(player)) event.setCanBreathe(true);
    }

    @SubscribeEvent
    static void rush(ClientTickEvent.Post event) {
        while (RUSH.consumeClick()) {
            var player = Minecraft.getInstance().player;
            if (player == null || player.connection == null) continue;
            // Where the player is walking, or else straight ahead.
            float aside = player.input.leftImpulse, ahead = player.input.forwardImpulse;
            float turn = aside == 0 && ahead == 0 ? 0 : (float) (Mth.atan2(-aside, ahead) * Mth.RAD_TO_DEG);
            PacketDistributor.sendToServer(new GadgetPackets.Rush(player.getYRot() + turn));
        }
    }

    /** Goes to the hook that has bitten, and hangs from it until the jump key is pressed. Whether there is one. */
    private static boolean pulled(LocalPlayer player, boolean jump) {
        if (!(player.getMainHandItem().getItem() instanceof CableHookItem) && !(player.getOffhandItem().getItem() instanceof CableHookItem)) return false;
        var hook = CableHook.of(player);
        if (hook == null || !hook.anchored() || hook.getId() == dropped || player.isPassenger() || player.isSpectator()) return false;
        var motion = player.getDeltaMovement();
        if (jump && !jumped) {
            dropped = hook.getId();
            PacketDistributor.sendToServer(new GadgetPackets.Ask(GadgetPackets.Action.LET_GO));
            player.setDeltaMovement(motion.x, 0.46, motion.z);
            return true;
        }
        var way = hook.pull(player);
        double far = way.length();
        player.setDeltaMovement(far < 0.6 ? Vec3.ZERO : motion.lerp(way.scale(Math.min(PULL, far * 0.4) / far), 0.4));
        return true;
    }

    /** Up a wall while walking against it; held to it with the sneak key. */
    private static void climb(LocalPlayer player) {
        boolean up = player.horizontalCollision && player.input.forwardImpulse > 0;
        if (!up && !player.isShiftKeyDown() || !Gadgets.atWall(player)
                || !(Gadgets.wears(player, Gadget.CLIMBING_CLAWS) && gnome(player)) && !rpg.medievalrpg.hunter.HunterPowers.climbs(player)) return;
        var motion = player.getDeltaMovement();
        // Not all at once: a long fall takes a while to stop.
        player.setDeltaMovement(motion.x, Math.max(motion.y, Math.min(motion.y + PUSH, up ? CLAWS : 0)), motion.z);
    }

    /** A second press of the jump key in the air lights the jetpack, for as long as it is held. */
    @SubscribeEvent
    static void push(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || player != Minecraft.getInstance().player) return;
        if (player != last) {
            last = player;
            flying = jumped = airborne = false;
        }
        goggles = Gadgets.wears(player, Gadget.SPY_GOGGLES)
                && gnome(player);
        boolean jump = player.input.jumping, air = Jetpack.airborne(player), before = flying, hangs = pulled(player, jump);
        boolean able = air && jump && !hangs && Gadgets.wears(player, Gadget.JETPACK) && player.getData(ModAttachments.CLIENT_JETPACK).ready();
        flying = able && (flying || !jumped && airborne);
        jumped = jump;
        airborne = air;
        if (flying != before) PacketDistributor.sendToServer(new JetpackPackets.Hold(flying));
        if (!flying) {
            if (!hangs) climb(player);
            return;
        }
        var motion = player.getDeltaMovement();
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double forward = player.input.forwardImpulse * 0.02, side = player.input.leftImpulse * 0.02;
        player.setDeltaMovement(motion.x - Mth.sin(yaw) * forward + Mth.cos(yaw) * side, Math.max(motion.y, Math.min(motion.y + PUSH, CLIMB)),
                motion.z + Mth.cos(yaw) * forward + Mth.sin(yaw) * side);
    }

    /** How hot the jetpack is, while it is not cold: red when it has to cool down before it works again. */
    private static void gauge(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.options.hideGui || game.player.isSpectator()) return;
        var state = game.player.getData(ModAttachments.CLIENT_JETPACK);
        if (state.heat() <= 0) return;
        int x = graphics.guiWidth() / 2 + 10, y = graphics.guiHeight() - game.gui.rightHeight;
        game.gui.rightHeight += 11;
        RobotClient.bar(graphics, state.hot() ? MedievalGui.STATUS_SPRITES.get(1) : MedievalGui.BAR_STEAM, MedievalGui.ICON_STEAM,
                Math.round(state.heat() * 100F / Jetpack.MAX_HEAT), 100, x, y);
    }
}
