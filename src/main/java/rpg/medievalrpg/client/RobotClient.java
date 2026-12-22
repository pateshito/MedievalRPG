package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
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
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.robot.RobotPackets;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.robot.SteamRobot;

/**
 * While riding a robot the buttons of the mouse move its arms: left the right one, right the left one, as they look from
 * the cockpit. Eating, placing blocks, doors, chests and talking still work with the right button.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class RobotClient {
    /** The arms the server was told are at work: right, left. */
    private static final boolean[] held = new boolean[2];
    /** Whether the right button was pressed for the arm and not for something in front. */
    private static boolean leftArm;

    private RobotClient() {}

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
            event.setCanceled(true);
            event.setSwingHand(false);
        } else if (event.isUseItem()) {
            if (!leftArm && forTheHands(Minecraft.getInstance())) return;
            leftArm = true;
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    /** Whether the right button should do what it does on foot. */
    private static boolean forTheHands(Minecraft game) {
        for (var stack : new ItemStack[] {game.player.getMainHandItem(), game.player.getOffhandItem()}) {
            if (stack.getItem() instanceof BlockItem || stack.getUseAnimation() == UseAnim.EAT || stack.getUseAnimation() == UseAnim.DRINK) return true;
        }
        if (game.hitResult instanceof EntityHitResult hit) return hit.getEntity() instanceof net.minecraft.world.entity.npc.AbstractVillager;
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
        if (!game.options.keyUse.isDown()) leftArm = false;
        if (game.getConnection() == null || ridden() == null) {
            held[0] = held[1] = false;
            return;
        }
        boolean playing = game.screen == null;
        hold(0, playing && game.options.keyAttack.isDown());
        hold(1, playing && leftArm && game.options.keyUse.isDown());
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

    private static void bar(GuiGraphics graphics, ResourceLocation fill, ResourceLocation icon, int value, int max, int x, int y) {
        var font = Minecraft.getInstance().font;
        graphics.blitSprite(MedievalGui.STATUS_SPRITES.get(0), x + 10, y, 71, 9);
        int width = Math.round(69F * Math.min(value, max) / Math.max(1, max));
        if (width > 0) graphics.blitSprite(fill, x + 10, y, width + 2, 9);
        MedievalGui.icon(graphics, icon, x, y);
        String text = value + "/" + max;
        graphics.drawString(font, text, x + 10 + (71 - font.width(text)) / 2, y + 1, value * 5 <= max ? 0xFFFFB0A0 : 0xFFFFFFFF, true);
    }
}
