package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.hunter.Hunter;
import rpg.medievalrpg.hunter.HunterItems;
import rpg.medievalrpg.hunter.HunterState;
import rpg.medievalrpg.hunter.Mix;
import rpg.medievalrpg.hunter.Prey;

import java.util.List;

/** The bestiary: how far the hunter has come, the mixes, and a page for each prey that fills in with the kills. */
final class BestiaryScreen extends MedievalScreen {
    private static final String KEY = "hunter.medievalrpg.bestiary.";
    private static final int WIDTH = 384, HEIGHT = 226, INDEX = 102, CELL = 25, COLUMNS = 4, GREEN = 0xFF2F6B2A, PURPLE = 0xFF7A3FA0;
    private static final int PICTURE_WIDTH = 74, PICTURE_HEIGHT = 84;

    /** The page left open: that of a prey, the mixes or, with neither, the one about the hunter. */
    private static Prey open;
    private static boolean mixing;
    private int line;
    @Nullable private LivingEntity model;
    /** What the mouse is over, drawn last. */
    private List<Component> hovered = List.of();

    BestiaryScreen() {
        super(Component.translatable("item.medievalrpg.bestiary"));
    }

    /** Opens it at {@code prey}, or at the mixes, for the development screenshots. */
    static BestiaryScreen at(@Nullable Prey prey, boolean mixes) {
        open = prey;
        mixing = mixes;
        return new BestiaryScreen();
    }

    @Override
    protected void init() {
        layout(WIDTH, HEIGHT);
        int y = top + 18;
        button(Component.translatable(KEY + "hunter"), pressed -> turn(null, false), left + 12, y, INDEX, 19).selected(open == null && !mixing);
        button(Component.translatable(KEY + "mixes_page"), pressed -> turn(null, true), left + 12, y + 21, INDEX, 19).selected(mixing);
        y += 45;
        for (var prey : Prey.values()) {
            addRenderableWidget(new Cell(prey, left + 12 + prey.ordinal() % COLUMNS * (CELL + 1), y + prey.ordinal() / COLUMNS * (CELL + 5)));
        }
        button(Component.translatable("trade.medievalrpg.close"), pressed -> onClose(), left + 12, top + panelHeight - 33, INDEX, 19);
        model = model(open);
    }

    private void turn(@Nullable Prey prey, boolean mixes) {
        open = prey;
        mixing = mixes;
        rebuildWidgets();
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private LivingEntity model(@Nullable Prey prey) {
        if (prey == null || minecraft.level == null) return null;
        var entity = ((EntityType<? extends LivingEntity>) prey.type()).create(minecraft.level);
        if (entity instanceof Slime slime) slime.setSize(2, true);
        return entity;
    }

    @Override
    public void tick() {
        super.tick();
        if (model != null) model.tickCount++;
    }

    /** One of the monsters of the index: a shadow until the first is hunted, with how much is known of it below. */
    private final class Cell extends AbstractButton {
        private final Prey prey;
        private final int kills;

        Cell(Prey prey, int x, int y) {
            super(x, y, CELL, CELL, prey.title());
            this.prey = prey;
            kills = Hunter.state(minecraft.player).kills(prey);
            setTooltip(Tooltip.create(prey.title().append("\n").append(Component.translatable(KEY + "kills", kills, next(kills)).withStyle(ChatFormatting.GRAY))));
        }

        @Override
        public void onPress() {
            turn(prey, false);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            boolean chosen = open == prey;
            graphics.fill(getX(), getY(), getX() + CELL, getY() + CELL, chosen ? 0xFF8A5F2C : isHoveredOrFocused() ? 0xFF7A5530 : 0xFF4A3322);
            graphics.renderOutline(getX(), getY(), CELL, CELL, chosen || isHoveredOrFocused() ? MedievalGui.GOLD : 0xFF2A1B12);
            if (kills == 0) graphics.setColor(0, 0, 0, 0.7F);
            graphics.renderItem(new ItemStack(HunterItems.material(prey)), getX() + 4, getY() + 4);
            graphics.setColor(1, 1, 1, 1);
            int full = CELL - 2, done = Math.min(full, full * kills / HunterState.MASTERED);
            graphics.fill(getX() + 1, getY() + CELL + 1, getX() + 1 + full, getY() + CELL + 3, 0xFFB39A70);
            graphics.fill(getX() + 1, getY() + CELL + 1, getX() + 1 + (kills > 0 ? Math.max(1, done) : 0), getY() + CELL + 3,
                    kills >= HunterState.MASTERED ? GREEN : kills >= HunterState.STUDIED ? 0xFFC98A1E : MedievalGui.CRIMSON);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narration) {
            defaultButtonNarrationText(narration);
        }
    }

    /** The kills that open the next part of a page. */
    private static int next(int kills) {
        return kills < HunterState.KNOWN ? HunterState.KNOWN : kills < HunterState.STUDIED ? HunterState.STUDIED
                : kills < HunterState.UNDERSTOOD ? HunterState.UNDERSTOOD : HunterState.MASTERED;
    }

    private int x() {
        return left + INDEX + 27;
    }

    private int right() {
        return left + panelWidth - 16;
    }

    /** Narrower beside the picture of the monster. */
    private int textWidth() {
        return right() - x() - (open != null && line < top + 20 + PICTURE_HEIGHT ? PICTURE_WIDTH + 6 : 0);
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
        graphics.fill(left + INDEX + 19, top + 18, left + INDEX + 20, top + panelHeight - 14, 0x605A3A1E);
        line = top + 20;
        hovered = List.of();
        var player = minecraft.player;
        if (player == null) return;
        var state = Hunter.state(player);
        if (!Hunter.is(player)) write(graphics, Component.translatable("hunter.medievalrpg.only_humans"), MedievalGui.INK);
        else if (mixing) mixes(graphics, state, mouseX, mouseY);
        else if (open == null) hunter(graphics, state, mouseX, mouseY);
        else page(graphics, state, open, mouseX, mouseY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        if (!hovered.isEmpty()) graphics.renderComponentTooltip(font, hovered, mouseX, mouseY);
    }

    private static boolean over(int mouseX, int mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private void hunter(GuiGraphics graphics, HunterState state, int mouseX, int mouseY) {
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
        line += 6;
        // What works right now with what the hunter wears and holds.
        var loadout = Hunter.loadout(minecraft.player, minecraft.player.getMainHandItem());
        write(graphics, Component.translatable(KEY + "working", loadout.used(), state.points()).withStyle(ChatFormatting.BOLD), MedievalGui.INK);
        line += 1;
        int icon = x();
        for (boolean weapon : new boolean[]{false, true}) {
            for (var prey : weapon ? loadout.weapon() : loadout.armor()) {
                graphics.renderItem(new ItemStack(HunterItems.essence(prey)), icon, line);
                if (over(mouseX, mouseY, icon, line, 16, 16)) {
                    hovered = List.of(prey.title(), Component.translatable("hunter.medievalrpg.essence." + (weapon ? "weapon" : "armor"), prey.effect(weapon)).withStyle(ChatFormatting.GRAY));
                }
                icon += 17;
            }
        }
        if (icon == x()) write(graphics, Component.translatable(KEY + "none"), MedievalGui.INK_SOFT);
        else line += 18;
        if (loadout.asleep() > 0) write(graphics, Component.translatable(KEY + "asleep", loadout.asleep()), MedievalGui.CRIMSON);
        line += 5;
        write(graphics, Component.translatable(KEY + "hint"), MedievalGui.INK_SOFT);
    }

    private void mixes(GuiGraphics graphics, HunterState state, int mouseX, int mouseY) {
        write(graphics, Component.translatable(KEY + "mixes", state.mixes().size(), Mix.values().length).withStyle(ChatFormatting.BOLD), PURPLE);
        line += 2;
        for (var mix : Mix.values()) {
            boolean found = state.mixes().contains(mix), pair = found || state.kills(mix.first()) >= HunterState.UNDERSTOOD
                    || state.kills(mix.second()) >= HunterState.UNDERSTOOD;
            if (pair) {
                graphics.renderItem(new ItemStack(HunterItems.essence(mix.first())), x(), line);
                graphics.renderItem(new ItemStack(HunterItems.essence(mix.second())), x() + 16, line);
            } else {
                graphics.renderOutline(x() + 1, line + 1, 14, 14, MedievalGui.INK_SOFT);
                graphics.renderOutline(x() + 17, line + 1, 14, 14, MedievalGui.INK_SOFT);
            }
            graphics.drawString(font, found ? mix.title() : Component.literal("???"), x() + 38, line + 4, found ? MedievalGui.INK : MedievalGui.INK_SOFT, false);
            if (over(mouseX, mouseY, x(), line, right() - x(), 16)) hovered = tooltip(mix, found, pair);
            line += 16;
        }
        line += 3;
        write(graphics, Component.translatable(KEY + "mixes_hint"), MedievalGui.INK_SOFT);
    }

    private static List<Component> tooltip(Mix mix, boolean found, boolean pair) {
        var essences = Component.translatable(KEY + "pair", mix.first().title(), mix.second().title()).withStyle(ChatFormatting.GRAY);
        if (!found) return pair ? List.of(essences, Component.translatable(KEY + "try").withStyle(ChatFormatting.GOLD))
                : List.of(Component.translatable(KEY + "to_find", HunterState.UNDERSTOOD).withStyle(ChatFormatting.GRAY));
        return List.of(mix.title().withStyle(ChatFormatting.LIGHT_PURPLE), essences,
                Component.translatable("hunter.medievalrpg.essence.weapon", mix.effect(true)).withStyle(ChatFormatting.GRAY),
                Component.translatable("hunter.medievalrpg.essence.armor", mix.effect(false)).withStyle(ChatFormatting.GRAY));
    }

    /** The monster itself, a shadow until it is known. */
    private void picture(GuiGraphics graphics, boolean known, int mouseX, int mouseY) {
        int x = right() - PICTURE_WIDTH, y = top + 20;
        MedievalGui.inset(graphics, x, y, PICTURE_WIDTH, PICTURE_HEIGHT);
        if (model == null) return;
        float scale = model.getScale();
        // The model of a troll is taller than a person even before its scale.
        double tall = open == Prey.TROLL ? 0.68 : 1;
        int size = (int) (tall * Math.min((PICTURE_HEIGHT - 26) / (model.getBbHeight() / scale), (PICTURE_WIDTH - 22) / (model.getBbWidth() / scale)));
        if (!known) graphics.setColor(0, 0, 0, 1);
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x + 4, y + 4, x + PICTURE_WIDTH - 4, y + PICTURE_HEIGHT - 4, Math.min(44, size), open == Prey.TROLL ? 0.45F : 0.0625F, mouseX, mouseY, model);
        graphics.setColor(1, 1, 1, 1);
    }

    @SuppressWarnings("unchecked")
    private void page(GuiGraphics graphics, HunterState state, Prey prey, int mouseX, int mouseY) {
        int kills = state.kills(prey);
        picture(graphics, kills >= HunterState.KNOWN, mouseX, mouseY);
        write(graphics, prey.title().withStyle(ChatFormatting.BOLD), MedievalGui.CRIMSON);
        write(graphics, kills >= HunterState.MASTERED ? Component.translatable(KEY + "mastered", kills) : Component.translatable(KEY + "kills", kills, next(kills)),
                kills >= HunterState.MASTERED ? GREEN : MedievalGui.INK_SOFT);
        line += 4;
        if (kills < HunterState.KNOWN) {
            write(graphics, Component.translatable(KEY + "unknown"), MedievalGui.INK_SOFT);
            return;
        }
        var attributes = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) prey.type());
        // Slimes get theirs with their size.
        int health = prey == Prey.SLIME ? 16 : (int) attributes.getBaseValue(Attributes.MAX_HEALTH);
        write(graphics, Component.translatable(KEY + "health", health), MedievalGui.INK);
        graphics.renderItem(new ItemStack(HunterItems.material(prey)), x(), line);
        graphics.drawString(font, HunterItems.material(prey).getDescription(), x() + 20, line + 4, MedievalGui.INK, false);
        line += 17;
        if (kills < HunterState.STUDIED) {
            line += 4;
            write(graphics, Component.translatable(KEY + "to_study", HunterState.STUDIED), MedievalGui.INK_SOFT);
            return;
        }
        graphics.renderItem(new ItemStack(HunterItems.essence(prey)), x(), line);
        graphics.drawString(font, Component.translatable(KEY + "essence", prey.cost()), x() + 20, line + 4, MedievalGui.INK, false);
        line = Math.max(line + 21, top + 20 + PICTURE_HEIGHT + 4);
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
            boolean found = state.mixes().contains(mix);
            int from = line;
            write(graphics, found ? Component.translatable(KEY + "mixed", other.title(), mix.title())
                    : Component.translatable(KEY + "mix_hint", other.title()), PURPLE);
            if (found && over(mouseX, mouseY, x(), from, right() - x(), line - from)) hovered = tooltip(mix, true, true);
        }
        if (kills < HunterState.MASTERED) {
            line += 4;
            write(graphics, Component.translatable(KEY + "to_master", HunterState.MASTERED), MedievalGui.INK_SOFT);
        }
    }
}
