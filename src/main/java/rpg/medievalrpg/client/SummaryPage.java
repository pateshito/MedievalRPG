package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.player.skill.ClassQuests;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.registry.ModAttachments;

/**
 * «Resumen» tab of the character menu: the character in a frame, name, race and class, level and XP, what the class
 * is good at, current health, mana, stamina and armour, skills learned, points to spend and the quests in progress.
 */
final class SummaryPage {
    private static final String KEY = "progression.medievalrpg.summary.";

    private SummaryPage() {}

    static void render(ProgressionScreen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        var game = Minecraft.getInstance();
        var player = game.player;
        var font = screen.font();
        if (player == null) return;
        int x = screen.left() + 12;
        int width = screen.panelWidth() - 24;
        int top = screen.top();
        int y = top + 34;

        MedievalGui.inset(graphics, x, y, 70, 90);
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x + 2, y + 2, x + 68, y + 88, 36, 0.0625F,
                mouseX, mouseY, player);

        int rx = x + 78;
        int rw = width - 78;
        var identity = player.getData(ModAttachments.CHARACTER_STATUS).identity().orElse(null);
        if (identity != null) {
            MedievalGui.ink(graphics, font, Component.literal(identity.name()), rx, y + 2);
            var origin = Component.translatable(KEY + "origin", CharacterCreationScreen.optionName("races", identity.race()),
                    CharacterCreationScreen.optionName("classes", identity.archetype()));
            MedievalGui.ink(graphics, font, origin, rx, y + 12, MedievalGui.INK_SOFT);
        }
        screen.renderLevel(graphics, rx, y + 26, rw);
        if (identity != null) {
            var description = Component.translatable("character." + identity.archetype().getNamespace() + ".classes."
                    + identity.archetype().getPath() + ".description");
            int line = y + 42;
            for (var part : font.split(description, rw)) {
                if (line > y + 82) break;
                graphics.drawString(font, part, rx, line, MedievalGui.INK, false);
                line += 10;
            }
        }

        int sy = y + 96;
        MedievalGui.rule(graphics, x, sy - 3, width);
        var vitals = player.getData(ModAttachments.CLIENT_VITALS).orElse(null);
        int half = width / 2;
        stat(graphics, screen, KEY + "health", fraction(player.getHealth(), player.getMaxHealth()), x, sy, half);
        stat(graphics, screen, KEY + "mana", vitals == null ? "-" : fraction(vitals.mana(), vitals.maxMana()), x + half, sy, half);
        stat(graphics, screen, KEY + "stamina", vitals == null ? "-" : fraction(vitals.stamina(), vitals.maxStamina()), x, sy + 11, half);
        stat(graphics, screen, KEY + "armor", Integer.toString(player.getArmorValue()), x + half, sy + 11, half);

        var skills = SkillClient.snapshot();
        var archetype = skills == null ? null : ResourceLocation.tryParse(skills.archetype());
        var own = archetype == null ? java.util.List.<SkillCatalog.Skill>of() : SkillCatalog.get().of(archetype);
        long learned = own.stream().filter(skill -> skills.unlocked().contains(skill.id())).count();
        stat(graphics, screen, KEY + "skills", learned + " / " + own.size(), x, sy + 22, half);
        stat(graphics, screen, KEY + "points", Integer.toString(screen.remainingPoints()), x + half, sy + 22, half);

        int qy = sy + 37;
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "quests"), x + 2, qy, MedievalGui.CRIMSON);
        if (skills == null || skills.quests().isEmpty()) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + "no_quests"), x + 2, qy + 11, MedievalGui.INK_SOFT);
            return;
        }
        int line = qy + 11;
        int textWidth = width - 64;
        for (var quest : skills.quests()) {
            var skill = SkillCatalog.get().skill(quest.skill()).orElse(null);
            if (skill == null) continue;
            var progress = SkillText.progress(skill, quest, player);
            int progressWidth = font.width(progress);
            String title = font.plainSubstrByWidth(Component.translatable(ClassQuests.questKey(skill.id(), KingScreen.side())).getString(),
                    textWidth - progressWidth - 8);
            graphics.drawString(font, title, x + 2, line, MedievalGui.INK, false);
            graphics.drawString(font, progress, x + textWidth - progressWidth, line, MedievalGui.INK_SOFT, false);
            line += 10;
        }
    }

    private static String fraction(double current, double max) {
        return (int) Math.ceil(current) + " / " + (int) Math.round(max);
    }

    private static void stat(GuiGraphics graphics, ProgressionScreen screen, String key, String value, int x, int y, int width) {
        var font = screen.font();
        graphics.drawString(font, Component.translatable(key), x + 2, y, MedievalGui.INK_SOFT, false);
        graphics.drawString(font, value, x + width - 8 - font.width(value), y, MedievalGui.INK, false);
    }
}
