package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalEditBox;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.networking.CharacterPackets;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.RpgAttribute;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

/**
 * The character sheet: name, race, class and body on the left, the character turning in the middle (drag it to turn
 * it yourself), and the look on the right: skin, hair and eye colours, two cloth colours, hair style and beard.
 */
public final class CharacterCreationScreen extends MedievalScreen {
    private static final String KEY = "creation.medievalrpg.";
    static final CharacterCatalog CATALOG = CharacterCatalog.loadBuiltIn();
    private static final String[] CHOICE_KEYS = {"skin", "hair", "eyes", "cloth", "cloth2", "style", "beard"};
    private static final int LEFT_COLUMN = 150;
    private static final int RIGHT_COLUMN = 140;
    /** Highest and lowest model pixel any race reaches (ears and topknots above the head, feet at 24). */
    private static final float MODEL_TOP = -13;
    private static final float MODEL_BOTTOM = 24;

    private final List<ResourceLocation> races = CATALOG.races().keySet().stream().sorted().toList();
    private final List<ResourceLocation> classes = CATALOG.classes().keySet().stream().sorted().toList();
    private final double tallest = CATALOG.races().values().stream().mapToDouble(race -> race.standingHeight()).max().orElse(1);
    private final Map<String, RaceModel<LivingEntity>> models = new HashMap<>();

    private final IPayloadContext connection;
    private MedievalEditBox name;
    private final List<MedievalButton> controls = new ArrayList<>();
    private final MedievalButton[] choiceButtons = new MedievalButton[RaceTextures.CHOICES];
    private final MedievalButton[][] choiceArrows = new MedievalButton[RaceTextures.CHOICES][];
    private MedievalButton confirm;
    private int raceIndex;
    private int classIndex;
    private boolean female;
    private final int[] look = new int[RaceTextures.CHOICES];
    private boolean submitted;
    private float yaw = 25;
    private long lastDrag;

    CharacterCreationScreen(IPayloadContext connection) {
        super(Component.translatable(KEY + "title"));
        this.connection = connection;
    }

    @Override
    protected void init() {
        layout(456, 252);
        controls.clear();
        int x = left + 14;
        String draft = name == null ? "" : name.getValue();
        name = addRenderableWidget(new MedievalEditBox(font, x, top + 28, LEFT_COLUMN, 20, Component.translatable(KEY + "name")));
        name.setMaxLength(32);
        name.setValue(draft);
        name.setHint(Component.translatable(KEY + "name_hint"));
        selector(x, top + 62, LEFT_COLUMN, () -> raceIndex = (raceIndex + 1) % races.size(),
                () -> raceIndex = (raceIndex + races.size() - 1) % races.size(), this::raceName);
        selector(x, top + 96, LEFT_COLUMN, () -> classIndex = (classIndex + 1) % classes.size(),
                () -> classIndex = (classIndex + classes.size() - 1) % classes.size(), this::className);
        selector(x, top + 130, LEFT_COLUMN, () -> female = !female, () -> female = !female,
                () -> Component.translatable(KEY + (female ? "female" : "male")));

        int rx = rightColumn();
        int labelWidth = 44;
        for (int choice = 0; choice < RaceTextures.CHOICES; choice++) {
            int index = choice;
            var row = selector(rx + labelWidth, choiceY(choice), RIGHT_COLUMN - labelWidth,
                    () -> look[index] = Math.floorMod(look[index] + 1, count(index)),
                    () -> look[index] = Math.floorMod(look[index] - 1, count(index)), () -> choiceLabel(index));
            choiceButtons[choice] = row;
            choiceArrows[choice] = new MedievalButton[] {controls.get(controls.size() - 3), controls.get(controls.size() - 1)};
        }
        int figureWidth = figureRight() - figureLeft();
        var random = button(Component.translatable(KEY + "random"), button -> randomize(), figureLeft() + 4,
                top + panelHeight - 36, figureWidth - 8, 20);
        controls.add(random);
        confirm = button(Component.translatable(KEY + "confirm"), button -> submit(), rx, top + panelHeight - 34, RIGHT_COLUMN, 20);
        setInitialFocus(name);
        refreshControls();
    }

    /** Rows of the look selectors, closer together on short screens so the confirm button still fits below. */
    private int choiceY(int choice) {
        int step = Math.min(23, (panelHeight - 34 - 4 - 28) / RaceTextures.CHOICES);
        return top + 28 + choice * step;
    }

    private int rightColumn() {
        return left + panelWidth - 14 - RIGHT_COLUMN;
    }

    /** A selector with arrows at the sides; the middle button moves forward too. */
    private MedievalButton selector(int x, int y, int width, Runnable next, Runnable previous, Supplier<Component> label) {
        MedievalButton[] center = new MedievalButton[1];
        var back = button(Component.literal("‹"), button -> {
            previous.run();
            refreshLabels();
        }, x, y, 16, 20);
        center[0] = button(label.get(), button -> {
            next.run();
            refreshLabels();
        }, x + 18, y, width - 36, 20);
        var forward = button(Component.literal("›"), button -> {
            next.run();
            refreshLabels();
        }, x + width - 16, y, 16, 20);
        controls.add(back);
        controls.add(center[0]);
        controls.add(forward);
        center[0].setMessage(label.get());
        labels.add(() -> center[0].setMessage(label.get()));
        return center[0];
    }

    private final List<Runnable> labels = new ArrayList<>();

    private void refreshLabels() {
        labels.forEach(Runnable::run);
        refreshControls();
    }

    @Override
    protected void clearWidgets() {
        super.clearWidgets();
        labels.clear();
    }

    private String modelKey() {
        return RaceModels.key(races.get(raceIndex), female);
    }

    private int count(int choice) {
        return RaceTextures.count(modelKey(), choice);
    }

    /** Colour rows show a swatch over the button, so their label is empty; style and beard show "2 / 3". */
    private Component choiceLabel(int choice) {
        if (choice < RaceTextures.STYLE) {
            return Component.empty();
        }
        int total = count(choice);
        return Component.literal((Math.floorMod(look[choice], total) + 1) + " / " + total);
    }

    private void randomize() {
        var random = new Random();
        for (int choice = 0; choice < look.length; choice++) {
            look[choice] = random.nextInt(count(choice));
        }
        refreshLabels();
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

    private CharacterAppearance appearance() {
        int[] wrapped = new int[look.length];
        for (int choice = 0; choice < look.length; choice++) {
            wrapped[choice] = Math.floorMod(look[choice], count(choice));
        }
        return CharacterAppearance.of(female, wrapped);
    }

    private void submit() {
        String characterName = name.getValue().strip();
        if (!submitted && CharacterIdentity.validName(characterName)) {
            submitted = true;
            connection.reply(new CharacterPackets.Create(characterName, races.get(raceIndex), classes.get(classIndex), appearance()));
            refreshControls();
        }
    }

    @Override
    public void tick() {
        if (minecraft.player != null || !connection.connection().isConnected()) {
            minecraft.setScreen(null);
            return;
        }
        if (System.currentTimeMillis() - lastDrag > 2500) {
            yaw += 1.5F; // Turns slowly on its own until it is dragged.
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
        for (var control : controls) {
            control.active = ready;
        }
        for (int choice = 0; choice < RaceTextures.CHOICES; choice++) {
            boolean several = count(choice) > 1;
            choiceButtons[choice].active = ready && several;
            choiceArrows[choice][0].active = ready && several;
            choiceArrows[choice][1].active = ready && several;
        }
        confirm.active = ready && CharacterIdentity.validName(name.getValue().strip());
        confirm.setMessage(Component.translatable(KEY + (ready ? "confirm" : "saving")));
    }

    @Override
    public void onClose() {
        connection.disconnect(Component.translatable(KEY + "cancelled"));
        minecraft.setScreen(null);
    }

    private int figureLeft() {
        return left + 14 + LEFT_COLUMN + 8;
    }

    private int figureRight() {
        return rightColumn() - 8;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (mouseX >= figureLeft() && mouseX <= figureRight() && mouseY >= top + 16 && mouseY <= top + panelHeight - 12) {
            yaw += (float) dragX * 2.5F;
            lastDrag = System.currentTimeMillis();
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = left + 14;
        label(graphics, "name", x, top + 18, MedievalGui.INK);
        label(graphics, "race", x, top + 52, MedievalGui.INK);
        label(graphics, "class", x, top + 86, MedievalGui.INK);
        label(graphics, "body", x, top + 120, MedievalGui.INK);
        int rx = rightColumn();
        label(graphics, "appearance", rx, top + 18, MedievalGui.CRIMSON);
        String key = modelKey();
        for (int choice = 0; choice < RaceTextures.CHOICES; choice++) {
            int y = choiceY(choice);
            var text = Component.translatable(KEY + CHOICE_KEYS[choice]);
            String line = font.plainSubstrByWidth(text.getString(), 42);
            graphics.drawString(font, line, rx, y + 6, count(choice) > 1 ? MedievalGui.INK : MedievalGui.INK_SOFT, false);
            int colour = RaceTextures.colour(key, choice, look[choice]);
            if (colour >= 0) {
                var button = choiceButtons[choice];
                int sx = button.getX() + 5;
                int sy = button.getY() + 5;
                int sw = button.getWidth() - 10;
                graphics.fill(sx - 1, sy - 1, sx + sw + 1, sy + 11, MedievalGui.INK);
                graphics.fill(sx, sy, sx + sw, sy + 10, 0xFF000000 | colour);
            }
        }
    }

    /** The stats and the turning figure go under the widgets, so the buttons over them stay visible. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        drawStats(graphics);
        drawFigure(graphics, delta);
    }

    /** Height, attributes in two columns and the first skill, in small print so they fit under the selectors. */
    private void drawStats(GuiGraphics graphics) {
        int boxLeft = left + 12;
        int boxTop = top + 156;
        int boxRight = boxLeft + LEFT_COLUMN + 4;
        int boxBottom = top + panelHeight - 12;
        MedievalGui.inset(graphics, boxLeft, boxTop, boxRight - boxLeft, boxBottom - boxTop);
        var race = CATALOG.races().get(races.get(raceIndex));
        var archetype = CATALOG.classes().get(classes.get(classIndex));
        float small = 0.75F;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(boxLeft + 5, boxTop + 5, 0);
        pose.scale(small, small, 1);
        int width = Math.round((boxRight - boxLeft - 10) / small);
        int line = 11;
        int y = 0;
        var size = Component.translatable(KEY + "height", String.format(Locale.ROOT, "%.2f", race.standingHeight()));
        graphics.drawString(font, size, 0, y, MedievalGui.INK, false);
        y += line;
        var attributes = RpgAttribute.values();
        int column = (width - 8) / 2;
        for (int i = 0; i < attributes.length; i++) {
            var attribute = attributes[i];
            double amount = RpgAttribute.BASE * race.multiplier(attribute) * archetype.multiplier(attribute);
            String value = String.format(Locale.ROOT, "%.1f", amount);
            int cx = (i % 2) * (column + 8);
            int cy = y + (i / 2) * line;
            int colour = amount > RpgAttribute.BASE + 0.05 ? 0xFF2E6B2A : amount < RpgAttribute.BASE - 0.05 ? MedievalGui.CRIMSON
                    : MedievalGui.INK;
            String label = font.plainSubstrByWidth(Component.translatable(attribute.translationKey()).getString(),
                    column - font.width(value) - 4);
            graphics.drawString(font, label, cx, cy, MedievalGui.INK, false);
            graphics.drawString(font, value, cx + column - font.width(value), cy, colour, false);
        }
        y += ((attributes.length + 1) / 2) * line;
        if (!archetype.skills().isEmpty() && y + line <= (boxBottom - boxTop - 5) / small) {
            var skillId = archetype.skills().getFirst();
            var skill = CATALOG.skills().get(skillId);
            var skillText = Component.translatable(KEY + "skill_preview",
                    Component.translatable("skill." + skillId.getNamespace() + "." + skillId.getPath()), skill.unlockLevel());
            graphics.drawString(font, font.plainSubstrByWidth(skillText.getString(), width), 0, y + 1, MedievalGui.CRIMSON, false);
        }
        pose.popPose();
    }

    /** The character with the chosen look, turning, sized to the race's height. */
    private void drawFigure(GuiGraphics graphics, float delta) {
        int boxLeft = figureLeft();
        int boxRight = figureRight();
        int boxTop = top + 16;
        int boxBottom = top + panelHeight - 12;
        MedievalGui.inset(graphics, boxLeft, boxTop, boxRight - boxLeft, boxBottom - boxTop);
        String key = modelKey();
        var model = models.computeIfAbsent(key,
                k -> new RaceModel<>(minecraft.getEntityModels().bakeLayer(RaceModels.layer(k)), k));
        var look = appearance();
        model.standStill();
        model.setLook(look);
        var texture = RaceTextures.texture(key, look);

        var race = CATALOG.races().get(races.get(raceIndex));
        float room = boxBottom - boxTop - 44;
        float pixel = Math.min(room / (MODEL_BOTTOM - MODEL_TOP), (boxRight - boxLeft - 16) / 24F);
        pixel *= (float) (0.6 + 0.4 * race.standingHeight() / tallest);
        float feet = boxBottom - 30;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate((boxLeft + boxRight) / 2F, feet - MODEL_BOTTOM * pixel, 150);
        pose.scale(pixel * 16, pixel * 16, -pixel * 16);
        pose.mulPose(Axis.XP.rotationDegrees(-8));
        pose.mulPose(Axis.YP.rotationDegrees(yaw + (System.currentTimeMillis() - lastDrag > 2500 ? delta * 1.5F : 0)));
        Lighting.setupForEntityInInventory();
        var buffers = graphics.bufferSource();
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY);
        graphics.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
        var hint = Component.translatable(KEY + "drag").getString();
        if (font.width(hint) <= boxRight - boxLeft - 8) {
            graphics.drawString(font, hint, (boxLeft + boxRight - font.width(hint)) / 2, boxTop + 5, MedievalGui.INK_SOFT, false);
        }
    }

    private void label(GuiGraphics graphics, String key, int x, int y, int color) {
        graphics.drawString(font, Component.translatable(KEY + key), x, y, color, false);
    }
}
