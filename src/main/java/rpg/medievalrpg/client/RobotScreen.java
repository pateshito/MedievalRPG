package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.robot.RobotMenu;
import rpg.medievalrpg.robot.RobotModule;
import rpg.medievalrpg.robot.Robots;

import java.util.ArrayList;
import java.util.List;

/** The panel of a robot: the machine with its modules around it, the fuel, the gauges and, if it carries one, its chest. */
final class RobotScreen extends AbstractContainerScreen<RobotMenu> {
    private static final String KEY = "robot.medievalrpg.";
    private MedievalButton repair;
    private MedievalButton upgrade;

    RobotScreen(RobotMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = RobotMenu.WIDTH + menu.offset();
        imageHeight = RobotMenu.HEIGHT;
    }

    /** Left edge of the main panel. */
    private int main() {
        return leftPos + menu.offset();
    }

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(9, topPos + 3);
        repair = addRenderableWidget(MedievalButton.create(Component.translatable(KEY + "repair"), button -> press(RobotMenu.REPAIR),
                main() + 13, topPos + 108, 50, 16));
        upgrade = addRenderableWidget(MedievalButton.create(Component.translatable(KEY + "upgrade"), button -> press(RobotMenu.UPGRADE),
                main() + 65, topPos + 108, 50, 16));
        containerTick();
    }

    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    protected void containerTick() {
        var robot = menu.robot;
        repair.active = robot.getHealth() < robot.getMaxHealth() && carried(Robots.SCRAP.get()) > 0;
        var next = robot.chassis().next();
        upgrade.active = next != null && !robot.wrecked() && (minecraft.player.hasInfiniteMaterials()
                || next.costs.stream().allMatch(cost -> carried(cost.item().get()) >= cost.count()));
    }

    private int carried(net.minecraft.world.item.Item item) {
        return minecraft.player.hasInfiniteMaterials() ? 64 : minecraft.player.getInventory().countItem(item);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        var robot = menu.robot;
        int x = main(), y = topPos;
        if (menu.cargo) {
            MedievalGui.panel(graphics, leftPos, y + 8, RobotMenu.CARGO_WIDTH + 6, imageHeight - 24);
        }
        MedievalGui.window(graphics, font, title, x, y, RobotMenu.WIDTH, imageHeight);
        MedievalGui.inset(graphics, x + 41, y + 20, 54, 86);
        // Turned a little and following the pointer, like the figure of the inventory.
        float turn = (float) Math.atan((x + 68 - mouseX) / 60F);
        var pose = new Quaternionf().rotateZ((float) Math.PI);
        var lean = new Quaternionf().rotateX(-0.12F);
        pose.mul(lean);
        float body = robot.yBodyRot, yaw = robot.getYRot(), head = robot.yHeadRot, oldBody = robot.yBodyRotO, oldHead = robot.yHeadRotO;
        robot.yBodyRot = robot.yBodyRotO = 180 + turn * 35 - 20;
        robot.setYRot(robot.yBodyRot);
        robot.yHeadRot = robot.yHeadRotO = robot.yBodyRot;
        graphics.enableScissor(x + 43, y + 22, x + 93, y + 104);
        RobotClient.pictured = true;
        InventoryScreen.renderEntityInInventory(graphics, x + 68, y + 97, 24, new Vector3f(), pose, lean, robot);
        RobotClient.pictured = false;
        graphics.disableScissor();
        robot.yBodyRot = body;
        robot.yBodyRotO = oldBody;
        robot.setYRot(yaw);
        robot.yHeadRot = head;
        robot.yHeadRotO = oldHead;
        for (var slot : menu.slots) graphics.blitSprite(MedievalGui.SLOT, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18);
        bar(graphics, MedievalGui.BAR_STEAM, MedievalGui.ICON_STEAM, robot.pressure(), robot.capacity(), y + 83);
        bar(graphics, MedievalGui.STATUS_SPRITES.get(1), MedievalGui.ICON_ROBOT, Math.round(robot.getHealth()), Math.round(robot.getMaxHealth()), y + 97);
        var state = robot.wrecked() ? Component.translatable(KEY + "state.wreck") : robot.fire() > 0
                ? Component.translatable(KEY + "state.fire", Math.max(1, Math.round(robot.fire() * 100))) : Component.translatable(KEY + "state.cold");
        MedievalGui.centered(graphics, font, state, x + 157, y + 112, robot.wrecked() ? MedievalGui.CRIMSON : MedievalGui.INK_SOFT);
    }

    private void bar(GuiGraphics graphics, net.minecraft.resources.ResourceLocation fill, net.minecraft.resources.ResourceLocation icon, int value, int max, int y) {
        int x = main() + 130;
        MedievalGui.icon(graphics, icon, x - 11, y);
        MedievalGui.meter(graphics, fill, x, y, 56, 9, value / (double) Math.max(1, max));
        String text = value + "/" + max;
        graphics.pose().pushPose();
        graphics.pose().translate(x + 28, y + 2, 0);
        graphics.pose().scale(0.75F, 0.75F, 1);
        graphics.drawString(font, text, -font.width(text) / 2, 0, 0xFFFFFFFF, true);
        graphics.pose().popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        renderTooltip(graphics, mouseX, mouseY);
        if (!menu.getCarried().isEmpty()) return;
        if (hoveredSlot != null && !hoveredSlot.hasItem()) {
            var place = RobotMenu.place(hoveredSlot.index);
            if (place != null) {
                graphics.renderComponentTooltip(font, modules(place), mouseX, mouseY);
            } else if (RobotMenu.isFuelSlot(hoveredSlot.index)) {
                graphics.renderTooltip(font, Component.translatable(KEY + "fuel"), mouseX, mouseY);
            }
        }
        if (upgrade.isHovered()) graphics.renderComponentTooltip(font, costs(), mouseX, mouseY);
        if (repair.isHovered()) graphics.renderTooltip(font, Component.translatable(KEY + "repair.tooltip"), mouseX, mouseY);
    }

    /** The name of an empty place and what can go in it. */
    private static List<Component> modules(rpg.medievalrpg.robot.RobotSlot place) {
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable(place.translationKey()).withStyle(net.minecraft.ChatFormatting.GOLD));
        for (var module : RobotModule.values()) {
            if (place.accepts(module)) lines.add(Component.literal("· ").append(Robots.item(module).getDescription()).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        if (place == rpg.medievalrpg.robot.RobotSlot.LEFT_ARM) {
            lines.add(Component.translatable(KEY + "hands", net.minecraft.client.Minecraft.getInstance().options.keySprint.getTranslatedKeyMessage())
                    .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    private List<Component> costs() {
        var next = menu.robot.chassis().next();
        if (next == null) return List.of(Component.translatable(KEY + "upgrade.best"));
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable(KEY + "upgrade.to", Component.translatable(next.translationKey())).withStyle(net.minecraft.ChatFormatting.GOLD));
        lines.add(Component.translatable(KEY + "upgrade.gives", (int) next.health, (int) next.armor, (int) next.damage).withStyle(net.minecraft.ChatFormatting.GRAY));
        for (var cost : next.costs) {
            int has = Math.min(cost.count(), carried(cost.item().get()));
            lines.add(Component.literal(has + "/" + cost.count() + " ").append(cost.item().get().getDescription())
                    .withStyle(has >= cost.count() ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.RED));
        }
        return lines;
    }
}
