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
    private static final int TABLE = 58;
    private static final int ROW = 13;
    private static final RpgAttribute[] ATTRIBUTES = RpgAttribute.values();
    private final EnumMap<RpgAttribute, Integer> draft = new EnumMap<>(RpgAttribute.class);
    private final EnumMap<RpgAttribute, Button> increase = new EnumMap<>(RpgAttribute.class);
    private final EnumMap<RpgAttribute, Button> decrease = new EnumMap<>(RpgAttribute.class);

    private ProgressionPackets.Snapshot snapshot;
    private int waitTicks;
    private long submittedRevision;
    private boolean showDerived;
    private Button confirm;
    private Button clear;

    ProgressionScreen() {
        super(Component.translatable(KEY + "title"));
    }

    @Override
    protected void init() {
        layout(312, 228);
        if (snapshot == null) {
            snapshot = ProgressionClient.snapshot(minecraft);
        }
        increase.clear();
        decrease.clear();
        addRenderableWidget(Button.builder(Component.translatable(KEY + (showDerived ? "attributes" : "derived")),
                button -> {
                    showDerived = !showDerived;
                    rebuildWidgets();
                }).bounds(left + panelWidth - 110, top + 37, 98, 16).build(MedievalButton::new));
        if (!showDerived) {
            for (int index = 0; index < ATTRIBUTES.length; index++) {
                var attribute = ATTRIBUTES[index];
                int y = top + TABLE + 16 + index * ROW;
                var name = Component.translatable(attribute.translationKey());
                decrease.put(attribute, addRenderableWidget(Button.builder(Component.literal("−"),
                                button -> change(attribute, -1)).createNarration(
                                ignored -> Component.translatable(KEY + "subtract_point", name))
                        .bounds(left + panelWidth - 46, y, 15, 12).build(MedievalButton::new)));
                increase.put(attribute, addRenderableWidget(Button.builder(Component.literal("+"),
                                button -> change(attribute, 1)).createNarration(
                                ignored -> Component.translatable(KEY + "add_point", name))
                        .bounds(left + panelWidth - 29, y, 15, 12).build(MedievalButton::new)));
            }
            confirm = addRenderableWidget(Button.builder(Component.translatable(KEY + "confirm"), button -> submit())
                    .bounds(left + 12, top + panelHeight - 28, 90, 18).build(MedievalButton::new));
            clear = addRenderableWidget(Button.builder(Component.translatable(KEY + "cancel"), button -> {
                draft.clear();
                refreshButtons();
            }).bounds(left + 106, top + panelHeight - 28, 90, 18).build(MedievalButton::new));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(left + panelWidth - 86, top + panelHeight - 28, 74, 18).build(MedievalButton::new));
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
        MedievalGui.ink(graphics, font, ProgressionClient.progressText(snapshot), left + 12, top + 17);
        double progress = snapshot.nextLevelXp() == 0 ? 1.0 : (double) snapshot.state().xp() / snapshot.nextLevelXp();
        MedievalGui.bar(graphics, left + 12, top + 28, panelWidth - 24, 6, progress);
        int remaining = remaining();
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "points", remaining), left + 12, top + 41,
                remaining > 0 ? MAROON : INK);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.inset(graphics, left + 10, top + TABLE, panelWidth - 20, panelHeight - TABLE - 34);
        if (snapshot == null) {
            return;
        }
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
        drawColumn(graphics, "base", baseX, top + TABLE + 5);
        drawColumn(graphics, "invested", investedX, top + TABLE + 5);
        drawColumn(graphics, "effective", totalX, top + TABLE + 5);
        for (int index = 0; index < ATTRIBUTES.length; index++) {
            var attribute = ATTRIBUTES[index];
            int y = top + TABLE + 16 + index * ROW;
            MedievalGui.stripe(graphics, left + 12, y - 1, panelWidth - 24, ROW, index);
            int spent = snapshot.state().pointsIn(attribute);
            int pending = draft.getOrDefault(attribute, 0);
            graphics.drawString(font, Component.translatable(attribute.translationKey()), left + 16, y + 2, INK, false);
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
        int x = left + 16;
        int y = top + TABLE + 7;
        int gap = 11;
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
}
