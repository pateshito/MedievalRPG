package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.networking.ProgressionPackets;
import rpg.medievalrpg.player.progression.DerivedAttributes;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.EnumMap;
import java.util.Locale;

final class ProgressionScreen extends Screen {
    private static final String KEY = "progression.medievalrpg.";
    private static final int PANEL_HEIGHT = 218;
    private static final int PAPER = 0xFFEDD6AA;
    private static final int INK = 0xFF37251D;
    private static final int MAROON = 0xFF65392D;
    private static final RpgAttribute[] ATTRIBUTES = RpgAttribute.values();
    private final EnumMap<RpgAttribute, Integer> draft = new EnumMap<>(RpgAttribute.class);
    private final EnumMap<RpgAttribute, Button> increase = new EnumMap<>(RpgAttribute.class);
    private final EnumMap<RpgAttribute, Button> decrease = new EnumMap<>(RpgAttribute.class);

    private ProgressionPackets.Snapshot snapshot;
    private int waitTicks;
    private long submittedRevision;
    private boolean showDerived;
    private int left;
    private int top;
    private int panelWidth;
    private Button confirm;
    private Button clear;

    ProgressionScreen() {
        super(Component.translatable(KEY + "title"));
    }

    @Override
    protected void init() {
        panelWidth = Math.min(width - 6, 312);
        left = (width - panelWidth) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        if (snapshot == null) {
            snapshot = ProgressionClient.snapshot(minecraft);
        }
        increase.clear();
        decrease.clear();
        addRenderableWidget(Button.builder(Component.translatable(KEY + (showDerived ? "attributes" : "derived")),
                button -> {
                    showDerived = !showDerived;
                    rebuildWidgets();
                }).bounds(left + panelWidth - 110, top + 34, 100, 16).build(LedgerButton::new));
        if (!showDerived) {
            for (int index = 0; index < ATTRIBUTES.length; index++) {
                var attribute = ATTRIBUTES[index];
                int y = top + 68 + index * 13;
                var name = Component.translatable(attribute.translationKey());
                decrease.put(attribute, addRenderableWidget(Button.builder(Component.literal("−"),
                                button -> change(attribute, -1)).createNarration(
                                ignored -> Component.translatable(KEY + "subtract_point", name))
                        .bounds(left + panelWidth - 45, y, 15, 12).build(LedgerButton::new)));
                increase.put(attribute, addRenderableWidget(Button.builder(Component.literal("+"),
                                button -> change(attribute, 1)).createNarration(
                                ignored -> Component.translatable(KEY + "add_point", name))
                        .bounds(left + panelWidth - 27, y, 15, 12).build(LedgerButton::new)));
            }
            confirm = addRenderableWidget(Button.builder(Component.translatable(KEY + "confirm"), button -> submit())
                    .bounds(left + 10, top + 190, 92, 18).build(LedgerButton::new));
            clear = addRenderableWidget(Button.builder(Component.translatable(KEY + "cancel"), button -> {
                draft.clear();
                refreshButtons();
            }).bounds(left + 106, top + 190, 92, 18).build(LedgerButton::new));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(left + panelWidth - 84, top + 190, 74, 18).build(LedgerButton::new));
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
        if (showDerived || confirm == null) {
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
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xA019120E);
        graphics.fill(left, top, left + panelWidth, top + PANEL_HEIGHT, INK);
        graphics.fill(left + 2, top + 2, left + panelWidth - 2, top + PANEL_HEIGHT - 2, 0xFFBA8D54);
        graphics.fill(left + 4, top + 4, left + panelWidth - 4, top + PANEL_HEIGHT - 4, PAPER);
        graphics.fill(left + 4, top + 4, left + panelWidth - 4, top + 29, MAROON);
        graphics.fill(left + 4, top + 28, left + panelWidth - 4, top + 29, 0xFFBA8D54);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        var heading = minecraft.player == null ? title : minecraft.player.getData(ModAttachments.CHARACTER_STATUS)
                .identity().map(identity -> Component.translatable("command.medievalrpg.character.info", identity.name(),
                        CharacterCreationScreen.optionName("races", identity.race()),
                        CharacterCreationScreen.optionName("classes", identity.archetype())))
                .orElseGet(() -> title.copy());
        String fittedHeading = font.plainSubstrByWidth(heading.getString(), panelWidth - 20);
        graphics.drawCenteredString(font, fittedHeading, width / 2, top + 12, PAPER);
        if (snapshot == null) {
            graphics.drawString(font, Component.translatable(KEY + "unavailable"), left + 10, top + 56, INK, false);
            return;
        }
        graphics.drawString(font, ProgressionClient.progressText(snapshot), left + 10, top + 37, INK, false);
        graphics.drawString(font, Component.translatable(KEY + "points", remaining()), left + 10, top + 51, INK, false);
        if (showDerived) {
            drawDerived(graphics);
        } else {
            drawAttributes(graphics);
        }
    }

    private void drawAttributes(GuiGraphics graphics) {
        int baseX = left + panelWidth - 142;
        int investedX = left + panelWidth - 109;
        int totalX = left + panelWidth - 73;
        drawColumn(graphics, "base", baseX, top + 60);
        drawColumn(graphics, "invested", investedX, top + 60);
        drawColumn(graphics, "effective", totalX, top + 60);
        for (int index = 0; index < ATTRIBUTES.length; index++) {
            var attribute = ATTRIBUTES[index];
            int y = top + 69 + index * 13;
            int spent = snapshot.state().pointsIn(attribute);
            int pending = draft.getOrDefault(attribute, 0);
            graphics.drawString(font, Component.translatable(attribute.translationKey()), left + 10, y + 2, INK, false);
            drawValue(graphics, Integer.toString(RpgAttribute.BASE), baseX, y + 2, INK);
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

    private void drawDerived(GuiGraphics graphics) {
        var stats = DerivedAttributes.calculate(attribute ->
                effective(attribute) - RpgAttribute.BASE);
        int x = left + 10;
        int y = top + 65;
        int gap = 10;
        drawStat(graphics, "health", stats.healthBonus(), x, y);
        drawStat(graphics, "damage", stats.physicalDamageBonus(), x, y + gap);
        drawStat(graphics, "armor", stats.armorBonus(), x, y + gap * 2);
        drawStat(graphics, "speed", stats.speedBonus() * 1000, x, y + gap * 3);
        drawStat(graphics, "mana", stats.mana(), x, y + gap * 4);
        drawStat(graphics, "stamina", stats.stamina(), x, y + gap * 5);
        drawStat(graphics, "magical_damage", stats.magicalDamage(), x, y + gap * 6);
        drawStat(graphics, "crit_chance", stats.criticalChance(), x, y + gap * 7);
        drawStat(graphics, "crit_damage", stats.criticalDamage(), x, y + gap * 8);
        drawStat(graphics, "magic_resist", stats.magicalResistance(), x, y + gap * 9);
        drawStat(graphics, "mana_regen", stats.manaRegen(), x, y + gap * 10);
    }

    private void drawStat(GuiGraphics graphics, String key, double value, int x, int y) {
        String number = String.format(Locale.ROOT, "%.1f", value);
        graphics.drawString(font, Component.translatable(KEY + key, number), x, y, INK, false);
    }

    private static final class LedgerButton extends Button {
        private LedgerButton(Builder builder) {
            super(builder);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int x = getX();
            int y = getY();
            int border = isHoveredOrFocused() && active ? 0xFFEAC47E : 0xFF94683D;
            int background = active ? MAROON : 0xFF745D49;
            graphics.fill(x, y, x + getWidth(), y + getHeight(), border);
            graphics.fill(x + 1, y + 1, x + getWidth() - 1, y + getHeight() - 1, background);
            graphics.drawCenteredString(Minecraft.getInstance().font, getMessage(), x + getWidth() / 2,
                    y + (getHeight() - 8) / 2, active ? PAPER : 0xFFD2B994);
        }
    }
}
