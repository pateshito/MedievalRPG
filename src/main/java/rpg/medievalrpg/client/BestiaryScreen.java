package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.hunter.Hunter;
import rpg.medievalrpg.hunter.HunterItems;
import rpg.medievalrpg.hunter.HunterState;
import rpg.medievalrpg.hunter.Mix;
import rpg.medievalrpg.hunter.Prey;

/** The bestiary: how far the hunter has come, and a page for each prey that fills in with the kills. */
final class BestiaryScreen extends MedievalScreen {
    private static final String KEY = "hunter.medievalrpg.bestiary.";
    private static final int WIDTH = 372, HEIGHT = 226, INDEX = 92, GREEN = 0xFF2F6B2A, PURPLE = 0xFF7A3FA0;
    /** The page left open; null is the one about the hunter. */
    private static Prey open;
    private int line;

    BestiaryScreen() {
        super(Component.translatable("item.medievalrpg.bestiary"));
    }

    /** Opens it at {@code prey}, for the development screenshots. */
    static BestiaryScreen at(Prey prey) {
        open = prey;
        return new BestiaryScreen();
    }

    @Override
    protected void init() {
        layout(WIDTH, HEIGHT);
        int step = Math.min(20, (panelHeight - 34) / (Prey.values().length + 2)), y = top + 18;
        index(Component.translatable(KEY + "hunter"), null, y, step);
        for (var prey : Prey.values()) {
            y += step;
            index(prey.title(), prey, y, step);
        }
        button(Component.translatable("trade.medievalrpg.close"), pressed -> onClose(), left + 12, top + panelHeight - 14 - step + 1, INDEX, step - 1);
    }

    private void index(Component name, Prey prey, int y, int step) {
        MedievalButton button = button(name, pressed -> {
            open = prey;
            rebuildWidgets();
        }, left + 12, y, INDEX, step - 1);
        button.selected(prey == open);
    }

    private int x() {
        return left + INDEX + 26;
    }

    private int textWidth() {
        return left + panelWidth - 16 - x();
    }

    private void write(GuiGraphics graphics, Component text, int color) {
        for (var part : font.split(text, textWidth())) {
            graphics.drawString(font, part, x(), line, color, false);
            line += 10;
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        graphics.fill(left + INDEX + 18, top + 18, left + INDEX + 19, top + panelHeight - 14, 0x605A3A1E);
        line = top + 20;
        var player = minecraft.player;
        if (player == null) return;
        var state = Hunter.state(player);
        if (!Hunter.is(player)) write(graphics, Component.translatable("hunter.medievalrpg.only_humans"), MedievalGui.INK);
        else if (open == null) hunter(graphics, state);
        else page(graphics, state, open);
    }

    private void hunter(GuiGraphics graphics, HunterState state) {
        int level = state.level();
        write(graphics, Component.translatable("hunter.medievalrpg.level", level, Hunter.title(level)).withStyle(ChatFormatting.BOLD), MedievalGui.CRIMSON);
        line += 3;
        boolean last = level == HunterState.MAX_LEVEL;
        int from = HunterState.start(level), to = last ? from : HunterState.start(level + 1);
        MedievalGui.bar(graphics, x(), line, textWidth(), 7, last ? 1 : (state.xp() - from) / (double) (to - from));
        line += 11;
        write(graphics, last ? Component.translatable(KEY + "xp_last", state.xp()) : Component.translatable(KEY + "xp", state.xp(), to), MedievalGui.INK_SOFT);
        line += 5;
        write(graphics, Component.translatable(KEY + "points", state.points()), MedievalGui.INK);
        write(graphics, Component.translatable(KEY + "slots", state.slots()), MedievalGui.INK);
        write(graphics, Component.translatable(KEY + "improvements", state.improvements()), MedievalGui.INK);
        write(graphics, Component.translatable(KEY + "species", state.kills().size()), MedievalGui.INK);
        line += 5;
        write(graphics, Component.translatable(KEY + "mixes", state.mixes().size(), Mix.values().length).withStyle(ChatFormatting.BOLD), PURPLE);
        for (var mix : Mix.values()) {
            write(graphics, state.mixes().contains(mix) ? Component.translatable(KEY + "mix", mix.title(), mix.first().title(), mix.second().title())
                    : Component.literal("· ???"), state.mixes().contains(mix) ? MedievalGui.INK : MedievalGui.INK_SOFT);
        }
        line += 5;
        write(graphics, Component.translatable(KEY + "hint"), MedievalGui.INK_SOFT);
    }

    @SuppressWarnings("unchecked")
    private void page(GuiGraphics graphics, HunterState state, Prey prey) {
        int kills = state.kills(prey), titled = line;
        write(graphics, prey.title().withStyle(ChatFormatting.BOLD), MedievalGui.CRIMSON);
        int next = kills < HunterState.KNOWN ? HunterState.KNOWN : kills < HunterState.STUDIED ? HunterState.STUDIED
                : kills < HunterState.UNDERSTOOD ? HunterState.UNDERSTOOD : HunterState.MASTERED;
        write(graphics, kills >= HunterState.MASTERED ? Component.translatable(KEY + "mastered", kills) : Component.translatable(KEY + "kills", kills, next),
                kills >= HunterState.MASTERED ? GREEN : MedievalGui.INK_SOFT);
        line += 4;
        if (kills < HunterState.KNOWN) {
            write(graphics, Component.translatable(KEY + "unknown"), MedievalGui.INK_SOFT);
            return;
        }
        int icons = left + panelWidth - 16 - 40;
        MedievalGui.itemFrame(graphics, icons, titled);
        graphics.renderItem(new ItemStack(HunterItems.material(prey)), icons + 1, titled + 1);
        MedievalGui.itemFrame(graphics, icons + 21, titled);
        graphics.renderItem(new ItemStack(HunterItems.essence(prey)), icons + 22, titled + 1);
        var attributes = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) prey.type());
        write(graphics, Component.translatable(KEY + "health", (int) attributes.getBaseValue(Attributes.MAX_HEALTH)), MedievalGui.INK);
        write(graphics, Component.translatable(KEY + "material", HunterItems.material(prey).getDescription()), MedievalGui.INK);
        line += 4;
        if (kills < HunterState.STUDIED) {
            write(graphics, Component.translatable(KEY + "to_study", HunterState.STUDIED), MedievalGui.INK_SOFT);
            return;
        }
        write(graphics, Component.translatable(KEY + "essence", prey.cost()).withStyle(ChatFormatting.BOLD), MedievalGui.INK);
        write(graphics, Component.translatable("hunter.medievalrpg.essence.weapon", prey.effect(true)), MedievalGui.INK);
        write(graphics, Component.translatable("hunter.medievalrpg.essence.armor", prey.effect(false)), MedievalGui.INK);
        line += 4;
        if (kills < HunterState.UNDERSTOOD) {
            write(graphics, Component.translatable(KEY + "to_understand", HunterState.UNDERSTOOD), MedievalGui.INK_SOFT);
            return;
        }
        for (var mix : Mix.values()) {
            if (!mix.has(prey)) continue;
            var other = mix.first() == prey ? mix.second() : mix.first();
            write(graphics, state.mixes().contains(mix) ? Component.translatable(KEY + "mixed", other.title(), mix.title())
                    : Component.translatable(KEY + "mix_hint", other.title()), PURPLE);
        }
        if (kills < HunterState.MASTERED) {
            line += 4;
            write(graphics, Component.translatable(KEY + "to_master", HunterState.MASTERED), MedievalGui.INK_SOFT);
        }
    }
}
