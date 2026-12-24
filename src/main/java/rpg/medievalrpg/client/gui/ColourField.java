package rpg.medievalrpg.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** A square to pick how lively and how light a colour is, over a bar with every hue. */
public final class ColourField {
    private static final int BAR = 9, GAP = 4;
    private final int x, y, width, height;
    private float hue, saturation, value;
    private boolean square, bar;

    public ColourField(int x, int y, int width, int height, int rgb) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        set(rgb);
    }

    private int squareHeight() {
        return height - BAR - GAP;
    }

    public int rgb() {
        return Mth.hsvToRgb(Math.min(hue, .999F), saturation, value) & 0xFFFFFF;
    }

    public void set(int rgb) {
        float r = (rgb >> 16 & 0xFF) / 255F, g = (rgb >> 8 & 0xFF) / 255F, b = (rgb & 0xFF) / 255F;
        float most = Math.max(r, Math.max(g, b)), range = most - Math.min(r, Math.min(g, b));
        if (range > 0) {
            float turn = most == r ? (g - b) / range : most == g ? (b - r) / range + 2 : (r - g) / range + 4;
            hue = Mth.positiveModulo(turn / 6, 1);
        }
        saturation = most == 0 ? 0 : range / most;
        value = most;
    }

    public void render(GuiGraphics graphics) {
        int high = squareHeight();
        for (int i = 0; i < width; i++) {
            graphics.fillGradient(x + i, y, x + i + 1, y + high, 0xFF000000 | Mth.hsvToRgb(Math.min(hue, .999F), i / (width - 1F), 1), 0xFF000000);
            graphics.fill(x + i, y + high + GAP, x + i + 1, y + height, 0xFF000000 | Mth.hsvToRgb(i / (float) width, .85F, .95F));
        }
        int px = x + Math.round(saturation * (width - 1)), py = y + Math.round((1 - value) * (high - 1));
        graphics.renderOutline(px - 2, py - 2, 5, 5, value > .5F ? 0xFF000000 : 0xFFFFFFFF);
        graphics.renderOutline(x + Math.round(hue * (width - 1)) - 1, y + high + GAP - 1, 3, BAR + 2, 0xFF000000);
    }

    /** Whether the press was on it; it follows the pointer until {@link #release}. */
    public boolean press(double mouseX, double mouseY) {
        boolean across = mouseX >= x && mouseX < x + width;
        square = across && mouseY >= y && mouseY < y + squareHeight();
        bar = across && mouseY >= y + squareHeight() + GAP && mouseY < y + height;
        return drag(mouseX, mouseY);
    }

    public boolean drag(double mouseX, double mouseY) {
        float along = Mth.clamp((float) (mouseX - x) / (width - 1), 0, 1);
        if (square) {
            saturation = along;
            value = 1 - Mth.clamp((float) (mouseY - y) / (squareHeight() - 1), 0, 1);
        } else if (bar) {
            hue = along;
        }
        return square || bar;
    }

    /** Whether it was being used. */
    public boolean release() {
        boolean used = square || bar;
        square = bar = false;
        return used;
    }
}
