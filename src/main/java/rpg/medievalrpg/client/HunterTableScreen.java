package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.hunter.Hunter;
import rpg.medievalrpg.hunter.HunterGear;
import rpg.medievalrpg.hunter.HunterItems;
import rpg.medievalrpg.hunter.HunterTableMenu;
import rpg.medievalrpg.hunter.Mix;
import rpg.medievalrpg.hunter.Prey;

import java.util.ArrayList;
import java.util.List;

/** The hunter's table: the piece and what goes in it on the left, what the piece holds already on the right. */
final class HunterTableScreen extends AbstractContainerScreen<HunterTableMenu> {
    private static final String KEY = "hunter.medievalrpg.table.";
    private static final int RIGHT = 80, ROWS = 43, ROW = 17, MIXES = 95;
    private MedievalButton apply;
    private final List<MedievalButton> extract = new ArrayList<>();

    HunterTableScreen(HunterTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = HunterTableMenu.WIDTH;
        imageHeight = HunterTableMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(9, topPos + 3);
        extract.clear();
        apply = addRenderableWidget(MedievalButton.create(Component.translatable(KEY + "apply"), pressed -> press(HunterTableMenu.APPLY),
                leftPos + 14, topPos + 66, 58, 18));
        for (int i = 0; i < 3; i++) {
            int button = i + 1;
            extract.add(addRenderableWidget(MedievalButton.create(Component.translatable(KEY + "extract"), pressed -> press(button),
                    leftPos + imageWidth - 62, topPos + ROWS + i * ROW, 48, 14)));
        }
        refresh();
    }

    private void press(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private void refresh() {
        apply.active = menu.plan().possible();
        var essences = HunterGear.of(menu.gear()).essences();
        for (int i = 0; i < extract.size(); i++) {
            extract.get(i).visible = i < essences.size();
            extract.get(i).active = i < essences.size() && menu.canExtract(essences.get(i));
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refresh();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        MedievalGui.window(graphics, font, title, x, y, imageWidth, imageHeight);
        var state = Hunter.state(minecraft.player);
        var loadout = Hunter.loadout(minecraft.player, minecraft.player.getMainHandItem());
        MedievalGui.ink(graphics, font, Component.translatable("hunter.medievalrpg.level", state.level(), Hunter.title(state.level())), x + 14, y + 18, MedievalGui.CRIMSON);
        var points = Component.translatable(KEY + "points", loadout.used(), state.points());
        MedievalGui.ink(graphics, font, points, x + imageWidth - 14 - font.width(points), y + 18, MedievalGui.INK_SOFT);
        MedievalGui.rule(graphics, x + 14, y + 29, imageWidth - 28);
        for (var slot : menu.slots) graphics.blitSprite(MedievalGui.SLOT, x + slot.x - 1, y + slot.y - 1, 18, 18);

        var gear = HunterGear.of(menu.gear());
        if (menu.gear().getItem() instanceof HunterGear) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + "improved", gear.improvements().size(), state.improvements()), x + RIGHT, y + 33);
            int icon = x + imageWidth - 14 - gear.improvements().size() * 13;
            for (var prey : gear.improvements()) {
                small(graphics, new ItemStack(HunterItems.material(prey)), icon, y + 31);
                icon += 13;
            }
            for (int i = 0; i < Math.max(state.slots(), gear.essences().size()); i++) {
                int row = y + ROWS + i * ROW;
                if (i < gear.essences().size()) {
                    graphics.renderItem(new ItemStack(HunterItems.essence(gear.essences().get(i))), x + RIGHT, row);
                    graphics.drawString(font, font.plainSubstrByWidth(gear.essences().get(i).title().getString(), 88), x + RIGHT + 20, row + 4, MedievalGui.INK, false);
                } else {
                    graphics.renderOutline(x + RIGHT, row, 16, 16, MedievalGui.INK_SOFT);
                    MedievalGui.ink(graphics, font, Component.translatable(KEY + "free"), x + RIGHT + 20, row + 4, MedievalGui.INK_SOFT);
                }
            }
            var mixes = Mix.in(gear.essences());
            if (!mixes.isEmpty()) {
                var names = Component.literal("✦ ");
                int listed = 0;
                for (var mix : mixes) names.append(listed++ == 0 ? "" : ", ").append(mix.title());
                String line = names.getString();
                int width = imageWidth - 30;
                graphics.drawString(font, font.width(line) > width ? font.plainSubstrByWidth(line, width - 8) + "…" : line, x + 15, y + MIXES, 0xFF7A3FA0, false);
            }
        }
        var plan = menu.plan();
        int line = y + 107;
        for (var part : font.split(plan.text(), imageWidth - 30)) {
            if (line > y + 135) break;
            graphics.drawString(font, part, x + 15, line, plan.possible() ? MedievalGui.INK : MedievalGui.INK_SOFT, false);
            line += 10;
        }
    }

    private static void small(GuiGraphics graphics, ItemStack stack, int x, int y) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(0.75F, 0.75F, 1);
        graphics.renderItem(stack, 0, 0);
        pose.popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        renderTooltip(graphics, mouseX, mouseY);
        if (!(menu.gear().getItem() instanceof HunterGear item)) return;
        var essences = HunterGear.of(menu.gear()).essences();
        var mixes = Mix.in(essences);
        if (!mixes.isEmpty() && mouseY >= topPos + MIXES && mouseY < topPos + MIXES + 10 && mouseX >= leftPos + 14 && mouseX < leftPos + imageWidth - 14) {
            var lines = new ArrayList<Component>();
            for (var mix : mixes) {
                lines.add(mix.title().withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
                lines.add(mix.effect(item.weapon()).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
        for (int i = 0; i < essences.size(); i++) {
            int row = topPos + ROWS + i * ROW;
            if (mouseY < row || mouseY >= row + 16) continue;
            Prey prey = essences.get(i);
            if (extract.get(i).isHovered()) {
                graphics.renderTooltip(font, Component.translatable(KEY + "extract.cost", HunterTableMenu.EXTRACTION,
                        HunterItems.material(prey).getDescription()), mouseX, mouseY);
            } else if (mouseX >= leftPos + RIGHT && mouseX < leftPos + imageWidth - 64) {
                graphics.renderComponentTooltip(font, List.of(prey.title(), prey.effect(item.weapon()).withStyle(net.minecraft.ChatFormatting.GRAY)), mouseX, mouseY);
            }
        }
    }
}
