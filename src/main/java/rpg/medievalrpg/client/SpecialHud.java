package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.networking.SkillPackets;
import rpg.medievalrpg.special.Gauge;

/** The line above the skill slots with what a special class has to keep an eye on. */
final class SpecialHud {
    private static final String KEY = "gauge.medievalrpg.";
    private static final int PIP = 6, HEIGHT = 9;

    private SpecialHud() {}

    /** Draws it with its foot at {@code bottom}. */
    static void draw(GuiGraphics graphics, SkillPackets.Snapshot snapshot, int x, int bottom) {
        var gauge = Gauge.shown();
        var values = gauge.values();
        if (values.isEmpty() || !snapshot.archetype().endsWith(":" + gauge.archetype())) return;
        int y = bottom - HEIGHT;
        switch (gauge.archetype()) {
            case "necromancer" -> {
                int next = pips(graphics, x, y, values.get(0), values.get(1), 0xFF7FD8B8);
                if (values.get(2) > 0) text(graphics, next, y, Component.translatable(KEY + "fallen", values.get(2)), MedievalGui.CREAM);
            }
            case "plague_alchemist" -> {
                if (values.get(0) > 0) text(graphics, x, y, Component.translatable(KEY + "sick", values.get(0)), 0xFFB4E04A);
            }
            case "rune_guardian" -> pips(graphics, x, y, values.get(0), values.get(1), 0xFF6FD0F0);
            case "totem_shaman" -> pips(graphics, x, y, values.get(0), values.get(1), 0xFFE0863A);
            case "moon_dancer" -> {
                int next = pips(graphics, x, y, values.get(0), values.get(1), 0xFFC9D8FF);
                if (values.get(2) > 0) text(graphics, next, y, Component.translatable(KEY + "night"), 0xFFC9D8FF);
            }
            case "monster_hunter" -> {
                int next = pips(graphics, x, y, values.get(0), values.get(1), 0xFFC8B48A);
                if (values.get(2) > 0) text(graphics, next, y, Component.translatable(KEY + "oil", values.get(2)), 0xFFF0D060);
                // Above the rest: beside it there would be no room.
                if (values.get(3) >= 0) text(graphics, x, y - HEIGHT - 1, Component.translatable(KEY + "prey", values.get(3)), 0xFFE86A5A);
            }
            case "beast_master" -> {
                if (values.get(0) == 0) return;
                int next = text(graphics, x, y, Component.translatable(KEY + "beast", values.get(0)), MedievalGui.CREAM);
                if (values.get(1) >= 0) {
                    graphics.fill(next, y + 1, next + 34, y + 7, 0xFF1E140E);
                    graphics.fill(next + 1, y + 2, next + 1 + Math.round(32 * values.get(1) / 100F), y + 6, values.get(1) > 30 ? 0xFF6BBE4A : 0xFFD0463A);
                } else {
                    text(graphics, next, y, values.get(2) > 0 ? Component.translatable(KEY + "beast_hurt", values.get(2)) : Component.translatable(KEY + "beast_rests"), MedievalGui.MUTED);
                }
            }
            default -> {}
        }
    }

    /** {@code full} of {@code all} diamonds lit; where the next thing can go. */
    private static int pips(GuiGraphics graphics, int x, int y, int full, int all, int colour) {
        for (int i = 0; i < Math.max(full, all); i++) {
            int left = x + i * (PIP + 2);
            for (int row = 0; row < PIP + 1; row++) {
                int half = row <= PIP / 2 ? row : PIP - row;
                graphics.fill(left + PIP / 2 - half, y + row, left + PIP / 2 + half + 1, y + row + 1, 0xFF1E140E);
                if (half > 0 && row > 0 && row < PIP) graphics.fill(left + PIP / 2 - half + 1, y + row, left + PIP / 2 + half, y + row + 1, i < full ? colour : 0xFF5A4636);
            }
        }
        return x + Math.max(full, all) * (PIP + 2) + 4;
    }

    private static int text(GuiGraphics graphics, int x, int y, Component text, int colour) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, text, x, y, colour, true);
        return x + font.width(text) + 5;
    }
}
