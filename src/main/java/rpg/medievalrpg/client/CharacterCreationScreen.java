package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalEditBox;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import rpg.medievalrpg.networking.CharacterPackets;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.RpgAttribute;

import java.util.List;
import java.util.Locale;

public final class CharacterCreationScreen extends MedievalScreen {
    private static final String KEY = "creation.medievalrpg.";
    static final CharacterCatalog CATALOG = CharacterCatalog.loadBuiltIn();
    private final List<ResourceLocation> races = CATALOG.races().keySet().stream().sorted().toList();
    private final List<ResourceLocation> classes = CATALOG.classes().keySet().stream().sorted().toList();

    private final IPayloadContext connection;
    private MedievalEditBox name;
    private MedievalButton raceSelector;
    private MedievalButton classSelector;
    private MedievalButton[] arrows = new MedievalButton[0];
    private MedievalButton confirm;
    private int raceIndex;
    private int classIndex;
    private boolean submitted;

    CharacterCreationScreen(IPayloadContext connection) {
        super(Component.translatable(KEY + "title"));
        this.connection = connection;
    }

    @Override
    protected void init() {
        layout(360, 204);
        int column = sidebar();
        int x = left + 14;
        String draft = name == null ? "" : name.getValue();
        name = addRenderableWidget(new MedievalEditBox(font, x, top + 31, column, 20, Component.translatable(KEY + "name")));
        name.setMaxLength(32);
        name.setValue(draft);
        name.setHint(Component.translatable(KEY + "name_hint"));
        raceSelector = selector(x, top + 71, () -> raceIndex = (raceIndex + 1) % races.size(),
                () -> raceIndex = (raceIndex + races.size() - 1) % races.size(), this::raceName);
        var raceArrows = arrows;
        classSelector = selector(x, top + 111, () -> classIndex = (classIndex + 1) % classes.size(),
                () -> classIndex = (classIndex + classes.size() - 1) % classes.size(), this::className);
        arrows = new MedievalButton[] {raceArrows[0], raceArrows[1], arrows[0], arrows[1]};
        confirm = button(Component.translatable(KEY + "confirm"), button -> submit(), x, top + panelHeight - 34, column, 20);
        setInitialFocus(name);
        refreshControls();
    }

    private int sidebar() {
        return panelWidth / 2 - 24;
    }

    /** Selector con flechas a los lados; el botón central también avanza. */
    private MedievalButton selector(int x, int y, Runnable next, Runnable previous,
                                    java.util.function.Supplier<Component> label) {
        int width = sidebar();
        MedievalButton[] center = new MedievalButton[1];
        var back = button(Component.literal("‹"), button -> {
            previous.run();
            center[0].setMessage(label.get());
        }, x, y, 16, 20);
        center[0] = button(label.get(), button -> {
            next.run();
            button.setMessage(label.get());
        }, x + 18, y, width - 36, 20);
        var forward = button(Component.literal("›"), button -> {
            next.run();
            center[0].setMessage(label.get());
        }, x + width - 16, y, 16, 20);
        arrows = new MedievalButton[] {back, forward};
        return center[0];
    }

    private Component raceName() {
        return optionName("races", races.get(raceIndex));
    }

    private Component className() {
        return optionName("classes", classes.get(classIndex));
    }

    static Component optionName(String category, ResourceLocation id) {
        return Component.translatable("character." + id.getNamespace() + "." + category + "." + id.getPath());
    }

    private void submit() {
        String characterName = name.getValue().strip();
        if (!submitted && CharacterIdentity.validName(characterName)) {
            submitted = true;
            connection.reply(new CharacterPackets.Create(
                    characterName, races.get(raceIndex), classes.get(classIndex)));
            refreshControls();
        }
    }

    @Override
    public void tick() {
        if (minecraft.player != null || !connection.connection().isConnected()) {
            minecraft.setScreen(null);
            return;
        }
        refreshControls();
    }

    void allowResubmit() {
        submitted = false;
        refreshControls();
    }

    private void refreshControls() {
        boolean ready = !submitted;
        name.setEditable(ready);
        raceSelector.active = ready;
        classSelector.active = ready;
        for (var arrow : arrows) {
            arrow.active = ready;
        }
        confirm.active = ready && CharacterIdentity.validName(name.getValue().strip());
        confirm.setMessage(Component.translatable(KEY + (ready ? "confirm" : "saving")));
    }

    @Override
    public void onClose() {
        connection.disconnect(Component.translatable(KEY + "cancelled"));
        minecraft.setScreen(null);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = left + 14;
        label(graphics, "name", x, top + 20, MedievalGui.INK);
        label(graphics, "race", x, top + 60, MedievalGui.INK);
        label(graphics, "class", x, top + 100, MedievalGui.INK);
        String hint = font.plainSubstrByWidth(Component.translatable(KEY + "cycle").getString(), sidebar());
        graphics.drawString(font, hint, x, top + 137, MedievalGui.INK_SOFT, false);
        drawPreview(graphics);
    }

    private void drawPreview(GuiGraphics graphics) {
        int boxLeft = left + panelWidth / 2 - 2;
        int boxRight = left + panelWidth - 12;
        int boxTop = top + 16;
        MedievalGui.inset(graphics, boxLeft, boxTop, boxRight - boxLeft, panelHeight - 28);
        int x = boxLeft + 8;
        int end = boxRight - 8;
        var race = CATALOG.races().get(races.get(raceIndex));
        var archetype = CATALOG.classes().get(classes.get(classIndex));
        MedievalGui.centered(graphics, font, Component.translatable(KEY + "preview"), (boxLeft + boxRight) / 2,
                boxTop + 6, MedievalGui.CRIMSON);
        MedievalGui.divider(graphics, x, boxTop + 16, end - x);
        int y = boxTop + 25;
        var size = Component.translatable(KEY + "height", String.format(Locale.ROOT, "%.2f", race.standingHeight()));
        graphics.drawString(font, size, x, y, MedievalGui.INK, false);
        y += 13;
        int barWidth = Math.max(16, (end - x) / 4);
        for (var attribute : RpgAttribute.values()) {
            double amount = RpgAttribute.BASE * race.multiplier(attribute) * archetype.multiplier(attribute);
            String value = String.format(Locale.ROOT, "%.1f", amount);
            int valueX = end - font.width("00.0");
            int barX = valueX - barWidth - 5;
            String label = font.plainSubstrByWidth(Component.translatable(attribute.translationKey()).getString(), barX - x - 3);
            graphics.drawString(font, label, x, y, MedievalGui.INK, false);
            MedievalGui.bar(graphics, barX, y + 1, barWidth, 6, amount / (RpgAttribute.BASE * 2.0));
            graphics.drawString(font, value, end - font.width(value), y, MedievalGui.INK, false);
            y += 11;
        }
        if (!archetype.skills().isEmpty()) {
            var skillId = archetype.skills().getFirst();
            var skill = CATALOG.skills().get(skillId);
            var skillText = Component.translatable(KEY + "skill_preview",
                    Component.translatable("skill." + skillId.getNamespace() + "." + skillId.getPath()),
                    skill.unlockLevel());
            MedievalGui.divider(graphics, x, y + 1, end - x);
            String line = font.plainSubstrByWidth(skillText.getString(), end - x);
            graphics.drawString(font, line, x, y + 10, MedievalGui.CRIMSON, false);
        }
    }

    private void label(GuiGraphics graphics, String key, int x, int y, int color) {
        graphics.drawString(font, Component.translatable(KEY + key), x, y, color, false);
    }
}
