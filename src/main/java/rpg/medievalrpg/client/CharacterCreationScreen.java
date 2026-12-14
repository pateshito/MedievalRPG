package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import rpg.medievalrpg.networking.CharacterPackets;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.RpgAttribute;

import java.util.List;
import java.util.Locale;

public final class CharacterCreationScreen extends Screen {
    private static final String KEY = "creation.medievalrpg.";
    private static final int HEIGHT = 190;
    private static final int GOLD = 0xFFD5A85E;
    private static final int CREAM = 0xFFF4E1BB;
    private static final int INK = 0xFF37251B;
    static final CharacterCatalog CATALOG = CharacterCatalog.loadBuiltIn();
    private final List<ResourceLocation> races = CATALOG.races().keySet().stream().sorted().toList();
    private final List<ResourceLocation> classes = CATALOG.classes().keySet().stream().sorted().toList();

    private final IPayloadContext connection;
    private EditBox name;
    private Button raceSelector;
    private Button classSelector;
    private Button confirm;
    private int raceIndex;
    private int classIndex;
    private boolean submitted;
    private int left;
    private int top;
    private int panelWidth;

    CharacterCreationScreen(IPayloadContext connection) {
        super(Component.translatable(KEY + "title"));
        this.connection = connection;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(width - 8, 360);
        left = (width - panelWidth) / 2;
        top = Math.max(0, (height - HEIGHT) / 2);
        int sidebar = panelWidth / 2 - 20;
        String draft = name == null ? "" : name.getValue();
        name = addRenderableWidget(new EditBox(font, left + 14, top + 50, sidebar, 18,
                Component.translatable(KEY + "name")));
        name.setMaxLength(32);
        name.setValue(draft);
        name.setHint(Component.translatable(KEY + "name_hint"));
        raceSelector = addRenderableWidget(Button.builder(raceName(), button -> {
            raceIndex = (raceIndex + 1) % races.size();
            button.setMessage(raceName());
        }).bounds(left + 14, top + 82, sidebar, 20).build());
        classSelector = addRenderableWidget(Button.builder(className(), button -> {
            classIndex = (classIndex + 1) % classes.size();
            button.setMessage(className());
        }).bounds(left + 14, top + 114, sidebar, 20).build());
        confirm = addRenderableWidget(Button.builder(Component.translatable(KEY + "confirm"), button -> submit())
                .bounds(left + 14, top + 155, sidebar, 22).build());
        setInitialFocus(name);
        refreshControls();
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
        confirm.active = ready && CharacterIdentity.validName(name.getValue().strip());
        confirm.setMessage(Component.translatable(KEY + (ready ? "confirm" : "saving")));
    }

    @Override
    public void onClose() {
        connection.disconnect(Component.translatable(KEY + "cancelled"));
        minecraft.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xB515100C);
        graphics.fill(left, top, left + panelWidth, top + HEIGHT, GOLD);
        graphics.fill(left + 2, top + 2, left + panelWidth - 2, top + HEIGHT - 2, INK);
        graphics.fill(left + 5, top + 5, left + panelWidth - 5, top + 29, 0xFF66352C);
        int split = left + panelWidth / 2;
        graphics.fill(split, top + 33, left + panelWidth - 8, top + HEIGHT - 8, 0xFFE5CAA0);
        graphics.fill(split + 4, top + 35, left + panelWidth - 12, top + 36, 0xFFA2723E);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, title, width / 2, top + 12, CREAM);
        label(graphics, "name", left + 14, top + 39, CREAM);
        label(graphics, "race", left + 14, top + 71, CREAM);
        label(graphics, "class", left + 14, top + 103, CREAM);
        label(graphics, "cycle", left + 14, top + 139, GOLD);
        drawPreview(graphics);
    }

    private void drawPreview(GuiGraphics graphics) {
        int x = left + panelWidth / 2 + 9;
        int end = left + panelWidth - 16;
        var race = CATALOG.races().get(races.get(raceIndex));
        var archetype = CATALOG.classes().get(classes.get(classIndex));
        label(graphics, "preview", x, top + 42, INK);
        int y = top + 56;
        var size = Component.translatable(KEY + "height", String.format(Locale.ROOT, "%.2f", race.standingHeight()));
        graphics.drawString(font, size, x, y, INK, false);
        y += 14;
        for (var attribute : RpgAttribute.values()) {
            graphics.drawString(font, Component.translatable(attribute.translationKey()), x, y, INK, false);
            String value = String.format(Locale.ROOT, "%.1f",
                    RpgAttribute.BASE * race.multiplier(attribute) * archetype.multiplier(attribute));
            graphics.drawString(font, value, end - font.width(value), y, INK, false);
            y += 10;
        }
        if (!archetype.skills().isEmpty()) {
            var skillId = archetype.skills().getFirst();
            var skill = CATALOG.skills().get(skillId);
            var skillText = Component.translatable(KEY + "skill_preview",
                    Component.translatable("skill." + skillId.getNamespace() + "." + skillId.getPath()),
                    skill.unlockLevel());
            String line = font.plainSubstrByWidth(skillText.getString(), end - x);
            graphics.drawString(font, line, x, top + 172, INK, false);
        }
    }

    private void label(GuiGraphics graphics, String key, int x, int y, int color) {
        graphics.drawString(font, Component.translatable(KEY + key), x, y, color, false);
    }
}
