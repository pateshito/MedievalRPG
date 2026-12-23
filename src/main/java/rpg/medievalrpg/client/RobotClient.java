package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.robot.RobotPackets;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.robot.SteamRobot;
import rpg.medievalrpg.robot.WrenchItem;

/**
 * While riding a robot the buttons of the mouse move its arms: left the right one, right the left one, as they look from
 * the cockpit, whatever the rider carries. Doors, chests and talking still work with the right button, and what is in the
 * hands is used with a key of its own held down.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class RobotClient {
    /** The arms the server was told are at work: right, left. */
    private static final boolean[] held = new boolean[2];
    /** Changes between the eyes of the gnome and those of the robot. */
    private static final KeyMapping VIEW = new KeyMapping("key.medievalrpg.robot_view", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R, "key.categories.medievalrpg");
    /** With it held down, the right button uses what the rider carries. Not the sprint key: many hold it all the time. */
    static final KeyMapping HANDS = new KeyMapping("key.medievalrpg.robot_hands", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT, "key.categories.medievalrpg");
    /** What the player chose last: kept from one ride to the next. */
    private static boolean eyes;
    /** Whether the server already knows, for this ride. */
    private static boolean told;
    /** Whether the right button was pressed for the arm and not for something in front. */
    private static boolean leftArm;
    /** Whether the right button was already down in the last tick. */
    private static boolean pressed;
    /** The arms whose button was pressed since the last tick, even if it is up again: right, left. */
    private static final boolean[] tapped = new boolean[2];

    /** While the panel draws its picture of the robot, which is always whole. */
    static boolean pictured;

    private RobotClient() {}

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(VIEW);
        event.register(HANDS);
    }

    @SubscribeEvent
    static void screens(RegisterMenuScreensEvent event) {
        event.register(Robots.MENU.get(), RobotScreen::new);
    }

    /** From outside, the camera of a gnome is as near as the gnome is small: it would see nothing but the robot's back. */
    @SubscribeEvent
    static void camera(net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent event) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getVehicle() instanceof SteamRobot) event.setDistance(5.5F / event.getEntityScalingFactor());
    }

    @SubscribeEvent
    static void hud(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.FOOD_LEVEL, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "steam_robot"),
                (graphics, delta) -> gauges(graphics));
    }

    private static SteamRobot ridden() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof SteamRobot robot ? robot : null;
    }

    @SubscribeEvent
    static void click(InputEvent.InteractionKeyMappingTriggered event) {
        if (ridden() == null) return;
        if (event.isAttack()) {
            tapped[0] = true;
            event.setCanceled(true);
            event.setSwingHand(false);
        } else if (event.isUseItem()) {
            if (!leftArm && forTheHands(Minecraft.getInstance())) {
                serve(event);
                return;
            }
            leftArm = tapped[1] = true;
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    /** With nothing in front, fuel and the wrench are for the robot itself. */
    private static void serve(InputEvent.InteractionKeyMappingTriggered event) {
        var game = Minecraft.getInstance();
        var stack = game.player.getItemInHand(event.getHand());
        if (game.hitResult != null && game.hitResult.getType() != net.minecraft.world.phys.HitResult.Type.MISS
                || !(stack.getItem() instanceof WrenchItem) && !SteamRobot.isFuel(stack)) return;
        game.gameMode.interact(game.player, ridden(), event.getHand());
        event.setCanceled(true);
    }

    /** Whether the right button should do what it does on foot. */
    private static boolean forTheHands(Minecraft game) {
        if (HANDS.isDown() && !(game.player.getMainHandItem().isEmpty() && game.player.getOffhandItem().isEmpty())) return true;
        if (game.hitResult instanceof EntityHitResult hit) return hit.getEntity() instanceof net.minecraft.world.entity.npc.AbstractVillager
                || hit.getEntity() instanceof SteamRobot robot && robot.guard() != null;
        if (game.hitResult instanceof BlockHitResult hit && hit.getType() == BlockHitResult.Type.BLOCK) {
            var state = game.level.getBlockState(hit.getBlockPos());
            var block = state.getBlock();
            return state.getMenuProvider(game.level, hit.getBlockPos()) != null || block instanceof DoorBlock || block instanceof FenceGateBlock
                    || block instanceof ButtonBlock || block instanceof LeverBlock;
        }
        return false;
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.getConnection() == null || ridden() == null) {
            held[0] = held[1] = told = leftArm = pressed = tapped[0] = tapped[1] = false;
            while (VIEW.consumeClick()) {}
            return;
        }
        look(game);
        boolean playing = game.screen == null;
        boolean down = playing && game.options.keyUse.isDown();
        // The game tells of no click while it believes that something is being used or dug: the button itself decides.
        // What was begun with the hands goes on until it is let go.
        if (!down) leftArm = false;
        else if (!leftArm && !(pressed && game.player.isUsingItem())) leftArm = !forTheHands(game);
        pressed = down;
        hold(0, playing && (tapped[0] || game.options.keyAttack.isDown()));
        hold(1, playing && (tapped[1] || leftArm));
        tapped[0] = tapped[1] = false;
    }

    /** From outside, the key goes straight to the eyes of the robot. */
    private static void look(Minecraft game) {
        boolean wanted = eyes;
        while (VIEW.consumeClick()) {
            wanted = !game.options.getCameraType().isFirstPerson() || !wanted;
            game.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (wanted == eyes && (told || !eyes)) return;
        eyes = wanted;
        told = true;
        PacketDistributor.sendToServer(new RobotPackets.Eyes(eyes));
    }

    /** Whether the barrel of {@code robot} is left out, because the camera is in it. Its arms and legs are still seen. */
    static boolean within(SteamRobot robot) {
        return !pictured && ridden() == robot && throughItsEyes();
    }

    /** Whether the local player is looking through the eyes of the robot they ride. */
    private static boolean throughItsEyes() {
        var game = Minecraft.getInstance();
        var robot = ridden();
        return robot != null && game.options.getCameraType().isFirstPerson() && game.getCameraEntity() == game.player && robot.seenThroughBy(game.player);
    }

    /** The hands of the rider, and what is in them, are up in the cockpit: they are not seen from the eyes of the robot. */
    @SubscribeEvent
    static void hands(RenderHandEvent event) {
        if (throughItsEyes()) event.setCanceled(true);
    }

    private static void hold(int arm, boolean down) {
        if (held[arm] == down) return;
        held[arm] = down;
        PacketDistributor.sendToServer(new RobotPackets.Arm(arm == 1, down));
    }

    /** Health and pressure over the hunger, and the fuel left beside them. */
    private static void gauges(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        var robot = ridden();
        if (robot == null || game.options.hideGui || game.player.isSpectator()) return;
        int x = graphics.guiWidth() / 2 + 10;
        int y = graphics.guiHeight() - game.gui.rightHeight - 10;
        game.gui.rightHeight += 22;
        bar(graphics, MedievalGui.STATUS_SPRITES.get(1), MedievalGui.ICON_ROBOT, Math.round(robot.getHealth()), Math.round(robot.getMaxHealth()), x, y - 1);
        bar(graphics, MedievalGui.BAR_STEAM, MedievalGui.ICON_STEAM, robot.pressure(), robot.capacity(), x, y + 9);
        // The fuel store: red when only the fire is left.
        int fuel = robot.fuelLeft();
        graphics.renderItem(new ItemStack(net.minecraft.world.item.Items.COAL), x + 82, y);
        String count = String.valueOf(fuel);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        graphics.drawString(game.font, count, x + 99 - game.font.width(count), y + 9, fuel == 0 ? 0xFFFF7060 : 0xFFFFFFFF, true);
        graphics.pose().popPose();
    }

    static void bar(GuiGraphics graphics, ResourceLocation fill, ResourceLocation icon, int value, int max, int x, int y) {
        var font = Minecraft.getInstance().font;
        graphics.blitSprite(MedievalGui.STATUS_SPRITES.get(0), x + 10, y, 71, 9);
        int width = Math.round(69F * Math.min(value, max) / Math.max(1, max));
        if (width > 0) graphics.blitSprite(fill, x + 10, y, width + 2, 9);
        MedievalGui.icon(graphics, icon, x, y);
        String text = value + "/" + max;
        graphics.drawString(font, text, x + 10 + (71 - font.width(text)) / 2, y + 1, value * 5 <= max ? 0xFFFFB0A0 : 0xFFFFFFFF, true);
    }
}
