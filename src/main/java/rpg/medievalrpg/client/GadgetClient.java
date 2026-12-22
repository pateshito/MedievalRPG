package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.gadget.Gadget;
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
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Gadgets.BOMB.get(), ThrownItemRenderer::new);
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(GadgetLayer.LAYER, GadgetLayer::create);
    }

    @SubscribeEvent
    static void hud(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.FOOD_LEVEL, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "jetpack"),
                (graphics, delta) -> gauge(graphics));
    }

    /** Whether the goggles of the local player outline {@code entity}. */
    public static boolean spots(Entity entity) {
        return goggles && entity instanceof Enemy && last != null && entity.isAlive() && entity.distanceToSqr(last) < Gadgets.SIGHT * Gadgets.SIGHT;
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
                && player.getData(ModAttachments.CHARACTER_STATUS).identity().filter(identity -> identity.race().equals(Gnomes.RACE)).isPresent();
        boolean jump = player.input.jumping, air = Jetpack.airborne(player), before = flying;
        boolean able = air && jump && Gadgets.wears(player, Gadget.JETPACK) && player.getData(ModAttachments.CLIENT_JETPACK).ready();
        flying = able && (flying || !jumped && airborne);
        jumped = jump;
        airborne = air;
        if (flying != before) PacketDistributor.sendToServer(new JetpackPackets.Hold(flying));
        if (!flying) return;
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
