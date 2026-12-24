package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.bench.BenchMenu;
import rpg.medievalrpg.client.gui.MedievalGui;

import java.util.List;

/**
 * How the bench of every race looks: the player, a row for each piece and what goes in it, and the inventory. A race only
 * changes its adornments ({@code textures/gui/sprites/bench/<race>_*}, from tools/bench_art.py) and what its rows say.
 */
abstract class BenchScreen<M extends BenchMenu> extends AbstractContainerScreen<M> {
    protected static final String KEY = "bench.medievalrpg.";
    private static final int FIGURE_X = 14, FIGURE_Y = 21, FIGURE = 53;
    private static final int FITS = 0x5046C050;
    private final String race;

    BenchScreen(M menu, Inventory inventory, Component title, String race) {
        super(menu, inventory, title);
        this.race = race;
        imageWidth = BenchMenu.WIDTH;
        imageHeight = menu.height();
    }

    /** Beside a piece in which something can be put: what it has. The slots end at {@code x}. */
    protected abstract void details(GuiGraphics graphics, int row, ItemStack piece, int x, int y);

    /** The names over the slots of the race. */
    protected abstract void headings(GuiGraphics graphics, int x, int y);

    /** What fills the bar under the player, and how much fits. */
    protected abstract int used();

    protected abstract int limit();

    /** What the bar means. */
    protected abstract List<Component> meaning();

    /** What the slot under the mouse says of itself, or of the thing carried over it. */
    protected abstract List<Component> about(Slot slot, ItemStack carried);

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(9, topPos + 3);
    }

    protected final net.minecraft.network.chat.MutableComponent text(String key, Object... with) {
        return Component.translatable(KEY + race + "." + key, with);
    }

    protected final void heading(GuiGraphics graphics, Component text, int centerX, int y) {
        MedievalGui.centered(graphics, font, text, centerX, y, MedievalGui.CRIMSON);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos, bottom = y + menu.bottom();
        MedievalGui.window(graphics, font, title, x, y, imageWidth, imageHeight);
        for (int i = 0; i < 4; i++) {
            int size = MedievalGui.BENCH_CORNER;
            graphics.blitSprite(MedievalGui.bench(race, MedievalGui.BENCH_CORNERS.get(i)), i % 2 == 0 ? x - 5 : x + imageWidth + 5 - size,
                    i < 2 ? y - 5 : y + imageHeight + 5 - size, size, size);
        }

        int height = bottom - y - FIGURE_Y - 19;
        MedievalGui.inset(graphics, x + FIGURE_X, y + FIGURE_Y, FIGURE, height);
        graphics.blitSprite(MedievalGui.bench(race, "back"), x + FIGURE_X + 2, y + FIGURE_Y + 2, FIGURE - 4, height - 4);
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x + FIGURE_X + 2, y + FIGURE_Y + 2, x + FIGURE_X + FIGURE - 2, y + FIGURE_Y + height - 2,
                Math.min(36, height * 2 / 5), 0.0625F, mouseX, mouseY, minecraft.player);
        MedievalGui.centered(graphics, font, Component.literal(used() + " / " + limit()), x + FIGURE_X + FIGURE / 2, bottom - 17, MedievalGui.INK);
        MedievalGui.bar(graphics, x + FIGURE_X, bottom - 8, FIGURE, 7, limit() == 0 ? 0 : (double) used() / limit());

        heading(graphics, Component.translatable(KEY + "piece"), x + BenchMenu.PIECE_X + 8, y + FIGURE_Y + 1);
        headings(graphics, x, y + FIGURE_Y + 1);
        for (int row = 0; row < menu.rows(); row++) {
            int top = y + BenchMenu.TOP + row * BenchMenu.STEP;
            MedievalGui.stripe(graphics, x + BenchMenu.PIECE_X - 3, top - 1, imageWidth - BenchMenu.PIECE_X - 10, BenchMenu.STEP, row);
            var piece = menu.piece(row);
            if (menu.takes(piece)) details(graphics, row, piece, x, top);
            else MedievalGui.ink(graphics, font, text(row < BenchMenu.PIECES.length ? "missing" : "missing_weapon"), x + BenchMenu.WORK_X, top + 4, MedievalGui.INK_SOFT);
        }
        var carried = menu.getCarried();
        for (var slot : menu.slots) {
            if (!slot.isActive()) continue;
            graphics.blitSprite(MedievalGui.SLOT, x + slot.x - 1, y + slot.y - 1, 18, 18);
            // What is carried fits here.
            if (!carried.isEmpty() && menu.isWork(slot) && slot.mayPlace(carried)) graphics.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, FITS);
        }
        MedievalGui.hint(graphics, font, text("hint"), x + FIGURE_X + 1, bottom + 4, imageWidth - 2 * FIGURE_X);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        if (isHovering(FIGURE_X, menu.bottom() - 18, FIGURE, 18, mouseX, mouseY)) {
            graphics.renderComponentTooltip(font, meaning(), mouseX, mouseY);
        } else if (hoveredSlot != null && menu.isWork(hoveredSlot)) {
            var lines = about(hoveredSlot, menu.getCarried());
            if (!lines.isEmpty()) graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }
}
