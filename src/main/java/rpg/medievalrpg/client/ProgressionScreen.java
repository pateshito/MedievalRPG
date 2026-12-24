package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.networking.ProgressionPackets;
import rpg.medievalrpg.player.progression.DerivedAttributes;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.EnumMap;
import java.util.Locale;

final class ProgressionScreen extends MedievalScreen {
    private static final String KEY = "progression.medievalrpg.";
    private static final int INK = MedievalGui.INK;
    private static final int MAROON = MedievalGui.CRIMSON;
    /** Offset of the table header from the top of the window; rows start 11 pixels below. */
    private static final int TABLE = 64;
    private static final int ROW = 13;
    private static final RpgAttribute[] ATTRIBUTES = RpgAttribute.values();
    private final EnumMap<RpgAttribute, Integer> draft = new EnumMap<>(RpgAttribute.class);
    private final EnumMap<RpgAttribute, Button> increase = new EnumMap<>(RpgAttribute.class);
    private final EnumMap<RpgAttribute, Button> decrease = new EnumMap<>(RpgAttribute.class);

    private ProgressionPackets.Snapshot snapshot;
    private int waitTicks;
    private long submittedRevision;
    /** Pages of the character menu. The last one opened stays chosen while the game runs. */
    enum Tab { SUMMARY, ATTRIBUTES, STATS, SKILLS }

    private static Tab tab = Tab.SUMMARY;
    private boolean showDerived;
    private Button confirm;
    private Button clear;
    private final SkillsPage skills = new SkillsPage(this);

    /** The page that opens next. */
    static void show(Tab page) {
        tab = page;
    }

    ProgressionScreen() {
        super(Component.translatable(KEY + "title"));
    }

    @Override
    protected void init() {
        layout(300, 234);
        if (snapshot == null) {
            snapshot = ProgressionClient.snapshot(minecraft);
        }
        increase.clear();
        decrease.clear();
        confirm = null;
        clear = null;
        showDerived = tab == Tab.STATS;
        int tabX = left + 12;
        for (var page : Tab.values()) {
            var label = Component.translatable(KEY + "tab." + page.name().toLowerCase(Locale.ROOT));
            int width = font.width(label) + 14;
            button(label, button -> {
                tab = page;
                rebuildWidgets();
            }, tabX, top + 14, width, 15).tab(tab == page);
            tabX += width + 3;
        }
        if (tab == Tab.ATTRIBUTES) {
            for (int index = 0; index < ATTRIBUTES.length; index++) {
                var attribute = ATTRIBUTES[index];
                int y = top + TABLE + 11 + index * ROW;
                var name = Component.translatable(attribute.translationKey());
                decrease.put(attribute, addRenderableWidget(Button.builder(Component.literal("−"),
                                button -> change(attribute, -1)).createNarration(
                                ignored -> Component.translatable(KEY + "subtract_point", name))
                        .bounds(left + panelWidth - 42, y, 13, 12).build(MedievalButton::new)));
                increase.put(attribute, addRenderableWidget(Button.builder(Component.literal("+"),
                                button -> change(attribute, 1)).createNarration(
                                ignored -> Component.translatable(KEY + "add_point", name))
                        .bounds(left + panelWidth - 27, y, 13, 12).build(MedievalButton::new)));
            }
            confirm = addRenderableWidget(Button.builder(Component.translatable(KEY + "confirm"), button -> submit())
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(KEY + "confirm_hint")))
                    .bounds(left + 12, top + panelHeight - 30, 70, 16).build(MedievalButton::new));
            clear = addRenderableWidget(Button.builder(Component.translatable(KEY + "cancel"), button -> {
                draft.clear();
                refreshButtons();
            }).bounds(left + 86, top + panelHeight - 30, 84, 16).build(MedievalButton::new));
        } else if (tab == Tab.SKILLS) {
            skills.init();
        }
        addRenderableWidget(Button.builder(Component.translatable("trade.medievalrpg.close"), button -> onClose())
                .bounds(left + panelWidth - 62, top + panelHeight - 30, 50, 16).build(MedievalButton::new));
        refreshButtons();
    }

    @Override
    public void tick() {
        var incoming = ProgressionClient.snapshot(minecraft);
        if (incoming != snapshot) {
            if (incoming != null && waitTicks > 0 && incoming.state().revision() > submittedRevision) {
                draft.clear();
                waitTicks = 0;
            }
            snapshot = incoming;
        }
        if (waitTicks > 0) {
            waitTicks--;
        }
        refreshButtons();
        if (tab == Tab.SKILLS) {
            skills.tick();
        }
    }

    private int remaining() {
        return snapshot == null ? 0 : snapshot.state().availablePoints()
                - draft.values().stream().mapToInt(Integer::intValue).sum();
    }

    private void change(RpgAttribute attribute, int delta) {
        int amount = draft.getOrDefault(attribute, 0) + delta;
        if (amount == 0) {
            draft.remove(attribute);
        } else {
            draft.put(attribute, amount);
        }
        refreshButtons();
    }

    private void submit() {
        if (snapshot != null && waitTicks == 0 && !draft.isEmpty() && remaining() >= 0) {
            submittedRevision = snapshot.state().revision();
            waitTicks = 40;
            PacketDistributor.sendToServer(new ProgressionPackets.Assign(submittedRevision, draft));
            refreshButtons();
        }
    }

    private void refreshButtons() {
        if (tab != Tab.ATTRIBUTES || confirm == null) {
            return;
        }
        boolean ready = snapshot != null && waitTicks == 0;
        int remaining = remaining();
        for (var attribute : ATTRIBUTES) {
            increase.get(attribute).active = ready && remaining > 0;
            decrease.get(attribute).active = ready && draft.containsKey(attribute);
        }
        confirm.active = ready && !draft.isEmpty() && remaining >= 0;
        clear.active = ready && !draft.isEmpty();
    }

    @Override
    protected Component heading() {
        if (minecraft == null || minecraft.player == null) {
            return title;
        }
        return minecraft.player.getData(ModAttachments.CHARACTER_STATUS).identity()
                .<Component>map(identity -> Component.translatable("command.medievalrpg.character.info", identity.name(),
                        CharacterCreationScreen.optionName("races", identity.race()),
                        CharacterCreationScreen.optionName("classes", identity.archetype())))
                .orElse(title);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        if (snapshot == null) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + "unavailable"), left + 12, top + 56);
            return;
        }
        switch (tab) {
            case SUMMARY -> SummaryPage.render(this, graphics, mouseX, mouseY);
            case SKILLS -> skills.render(graphics, mouseX, mouseY);
            default -> {
                renderLevel(graphics, top + 34);
                int x = left + 12;
                int width = panelWidth - 24;
                // points to spend and how to learn what each line does
                int remaining = remaining();
                var points = Component.translatable(KEY + "points", "");
                MedievalGui.ink(graphics, font, points, x + 4, top + 50);
                graphics.drawString(font, Integer.toString(remaining), x + 4 + font.width(points), top + 50,
                        remaining > 0 ? MAROON : INK, false);
                int hintX = x + 4 + font.width(points) + font.width(Integer.toString(remaining)) + 10;
                MedievalGui.hint(graphics, font, Component.translatable(KEY + (showDerived ? "derived_hint" : "attribute_hint")),
                        hintX, top + 50, x + width - hintX - 2);
                renderDescriptions(graphics, mouseX, mouseY);
            }
        }
    }

    /** Level shield, XP bar and XP numbers on one line, across the inner width starting at {@code x}. */
    void renderLevel(GuiGraphics graphics, int y) {
        renderLevel(graphics, left + 12, y, panelWidth - 24);
    }

    void renderLevel(GuiGraphics graphics, int x, int y, int width) {
        MedievalGui.icon(graphics, MedievalGui.ICON_LEVEL, x, y);
        var level = Component.translatable("hud.medievalrpg.level", snapshot.state().level());
        MedievalGui.ink(graphics, font, level, x + 11, y + 1);
        boolean capped = snapshot.nextLevelXp() == 0;
        double progress = capped ? 1.0 : (double) snapshot.state().xp() / snapshot.nextLevelXp();
        String xp = capped ? Component.translatable("hud.medievalrpg.max").getString()
                : snapshot.state().xp() + "/" + snapshot.nextLevelXp() + " XP";
        int barX = x + 11 + font.width(level) + 6;
        int xpX = x + width - font.width(xp);
        MedievalGui.meter(graphics, MedievalGui.BAR_PROGRESS, barX, y + 2, xpX - 6 - barX, 5, progress);
        graphics.drawString(font, xp, xpX, y + 1, MedievalGui.INK_SOFT, false);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.rule(graphics, left + 12, top + 29, panelWidth - 24);
        if (snapshot == null || tab == Tab.SUMMARY || tab == Tab.SKILLS) {
            return;
        }
        MedievalGui.inset(graphics, left + 12, top + 47, panelWidth - 24, 14);
        if (showDerived) {
            drawDerived(graphics);
        } else {
            drawAttributes(graphics);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (tab == Tab.SKILLS && skills.mouseClicked(mouseX, mouseY, button)) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (tab == Tab.SKILLS && skills.mouseScrolled(scrollY)) return true;
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (tab == Tab.SKILLS && skills.mouseReleased(mouseX, mouseY, button)) return true;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    // ---- access for the pages

    ProgressionPackets.Snapshot snapshot() {
        return snapshot;
    }

    int remainingPoints() {
        return remaining();
    }

    net.minecraft.client.gui.Font font() {
        return font;
    }

    int left() {
        return left;
    }

    int top() {
        return top;
    }

    int panelWidth() {
        return panelWidth;
    }

    int panelHeight() {
        return panelHeight;
    }

    <T extends net.minecraft.client.gui.components.events.GuiEventListener & net.minecraft.client.gui.components.Renderable
            & net.minecraft.client.gui.narration.NarratableEntry> T add(T widget) {
        return addRenderableWidget(widget);
    }

    void refresh() {
        rebuildWidgets();
    }

    private void drawAttributes(GuiGraphics graphics) {
        int baseX = left + panelWidth - 150;
        int investedX = left + panelWidth - 112;
        int totalX = left + panelWidth - 72;
        graphics.drawString(font, Component.translatable(KEY + "attribute"), left + 16, top + TABLE, MAROON, false);
        drawColumn(graphics, "base", baseX, top + TABLE);
        drawColumn(graphics, "invested", investedX, top + TABLE);
        drawColumn(graphics, "effective", totalX, top + TABLE);
        for (int index = 0; index < ATTRIBUTES.length; index++) {
            var attribute = ATTRIBUTES[index];
            int y = top + TABLE + 11 + index * ROW;
            MedievalGui.stripe(graphics, left + 12, y - 1, panelWidth - 24, ROW, index);
            int spent = snapshot.state().pointsIn(attribute);
            int pending = draft.getOrDefault(attribute, 0);
            graphics.drawString(font, Component.translatable(attribute.translationKey()), left + 16, y + 2, INK, false);
            drawValue(graphics, Integer.toString(RpgAttribute.BASE), baseX, y + 2, MedievalGui.INK_SOFT);
            drawValue(graphics, pending == 0 ? Integer.toString(spent) : spent + "+" + pending, investedX, y + 2, INK);
            drawValue(graphics, String.format(Locale.ROOT, "%.1f", effective(attribute)), totalX, y + 2,
                    pending == 0 ? INK : MAROON);
        }
    }

    private void drawColumn(GuiGraphics graphics, String key, int x, int y) {
        String label = Component.translatable(KEY + key).getString();
        drawValue(graphics, label, x, y, MAROON);
    }

    private void drawValue(GuiGraphics graphics, String value, int x, int y, int color) {
        graphics.drawString(font, value, x - font.width(value) / 2, y, color, false);
    }

    private double effective(RpgAttribute attribute) {
        var identity = minecraft.player.getData(ModAttachments.CHARACTER_STATUS).identity();
        double factor = identity.map(character -> CharacterCreationScreen.CATALOG.multiplier(character, attribute)).orElse(1.0);
        return (RpgAttribute.BASE + snapshot.state().pointsIn(attribute) + draft.getOrDefault(attribute, 0)) * factor;
    }

    /** How a derived statistic is printed. */
    private enum Format { FLAT, PLAIN, PERCENT, SPEED }

    private record Stat(String id, Format format, boolean unused, java.util.function.ToDoubleFunction<DerivedAttributes> value) {}

    private static final java.util.List<Stat> STATS = java.util.List.of(
            new Stat("health", Format.FLAT, false, DerivedAttributes::healthBonus),
            new Stat("health_regen", Format.PERCENT, false, DerivedAttributes::healthRegen),
            new Stat("damage", Format.FLAT, false, DerivedAttributes::meleeDamage),
            new Stat("knockback", Format.FLAT, false, DerivedAttributes::knockback),
            new Stat("armor", Format.FLAT, false, DerivedAttributes::armor),
            new Stat("knockback_resistance", Format.PERCENT, false, DerivedAttributes::knockbackResistance),
            new Stat("arrow_damage", Format.FLAT, false, DerivedAttributes::arrowDamage),
            new Stat("crit_chance", Format.PERCENT, false, DerivedAttributes::criticalChance),
            new Stat("crit_damage", Format.FLAT, false, DerivedAttributes::criticalDamage),
            new Stat("speed", Format.SPEED, false, DerivedAttributes::speedBonus),
            new Stat("attack_speed", Format.FLAT, false, DerivedAttributes::attackSpeed),
            new Stat("safe_fall", Format.FLAT, false, DerivedAttributes::safeFall),
            new Stat("magic_ward", Format.FLAT, false, DerivedAttributes::magicWard),
            new Stat("trade", Format.PERCENT, false, DerivedAttributes::tradeBonus),
            new Stat("luck", Format.FLAT, false, DerivedAttributes::luck),
            new Stat("stamina", Format.PLAIN, false, DerivedAttributes::stamina),
            new Stat("stamina_regen", Format.PLAIN, false, DerivedAttributes::staminaRegen),
            new Stat("mana", Format.PLAIN, false, DerivedAttributes::mana),
            new Stat("mana_regen", Format.PLAIN, false, DerivedAttributes::manaRegen),
            new Stat("magical_damage", Format.FLAT, false, DerivedAttributes::magicalDamage));
    private static final int STAT_GAP = 11;
    private static final int STAT_ROWS = 10;

    private int statColumnWidth() {
        return (panelWidth - 28) / 2;
    }

    private int statX(int index) {
        return left + 14 + (index / STAT_ROWS) * (statColumnWidth() + 4);
    }

    private int statY(int index) {
        return top + TABLE + 2 + (index % STAT_ROWS) * STAT_GAP;
    }

    private void drawDerived(GuiGraphics graphics) {
        var stats = DerivedAttributes.calculate(attribute -> effective(attribute) - RpgAttribute.BASE);
        int width = statColumnWidth();
        for (int index = 0; index < STATS.size(); index++) {
            var stat = STATS.get(index);
            int x = statX(index);
            int y = statY(index);
            MedievalGui.stripe(graphics, x, y - 1, width, STAT_GAP, index % STAT_ROWS);
            int color = stat.unused() ? MedievalGui.INK_SOFT : INK;
            graphics.drawString(font, Component.translatable(KEY + "stat." + stat.id()), x + 3, y + 1, color, false);
            String value = format(stat.format(), stat.value().applyAsDouble(stats)) + (stat.unused() ? "*" : "");
            graphics.drawString(font, value, x + width - 3 - font.width(value), y + 1, color, false);
        }
    }

    private static String format(Format format, double value) {
        return switch (format) {
            case FLAT -> String.format(Locale.ROOT, "%+.1f", value);
            case PLAIN -> String.format(Locale.ROOT, "%.1f", value);
            case PERCENT -> String.format(Locale.ROOT, "%+.1f%%", value * 100);
            // Movement speed bonus relative to the player's base speed of 0.1.
            case SPEED -> String.format(Locale.ROOT, "%+.1f%%", value * 1000);
        };
    }

    private void renderDescriptions(GuiGraphics graphics, int mouseX, int mouseY) {
        Component description = null;
        if (showDerived) {
            int width = statColumnWidth();
            for (int index = 0; index < STATS.size(); index++) {
                int x = statX(index);
                int y = statY(index);
                if (mouseX >= x && mouseX < x + width && mouseY >= y - 1 && mouseY < y - 1 + STAT_GAP) {
                    var stat = STATS.get(index);
                    description = Component.translatable(KEY + "stat." + stat.id() + ".desc");
                    if (stat.unused()) {
                        description = Component.empty().append(description).append("\n")
                                .append(Component.translatable(KEY + "unused"));
                    }
                }
            }
        } else {
            int nameEnd = left + panelWidth - 170;
            for (int index = 0; index < ATTRIBUTES.length; index++) {
                int y = top + TABLE + 11 + index * ROW;
                if (mouseX >= left + 12 && mouseX < nameEnd && mouseY >= y - 1 && mouseY < y - 1 + ROW) {
                    description = Component.translatable(ATTRIBUTES[index].translationKey() + ".desc");
                }
            }
        }
        if (description != null) {
            var lines = new java.util.ArrayList<net.minecraft.util.FormattedCharSequence>();
            for (String paragraph : description.getString().split("\n")) {
                lines.addAll(font.split(Component.literal(paragraph), 200));
            }
            graphics.renderTooltip(font, lines, mouseX, mouseY);
        }
    }
}
