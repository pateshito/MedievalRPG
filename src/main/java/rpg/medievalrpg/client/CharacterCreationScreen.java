package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.client.model.Looks;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModelLayers;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.networking.CharacterPackets;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.progression.RpgAttribute;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;

import static rpg.medievalrpg.player.character.CharacterAppearance.*;

/**
 * The character sheet: race, class and body on the left (the character takes the player's account name), the
 * character turning in the middle (drag it to turn it yourself), and the look on the right, in tabs: every choice is a
 * grid of small heads to click, and every colour a row of swatches with a free colour picker behind the last one.
 * The clothes follow the class; their colours start as the class's own until the player picks others.
 */
public final class CharacterCreationScreen extends MedievalScreen {
    private static final String KEY = "creation.medievalrpg.";
    static final CharacterCatalog CATALOG = CharacterCatalog.loadBuiltIn();
    private static final String[] TABS = {"body", "face", "hair", "clothes", "marks"};
    private static final int LEFT_COLUMN = 128;
    private static final int RIGHT_COLUMN = 186;
    private static final int CELL = 26;
    private static final int SWATCH = 12;
    private static final int GAP = 2;
    private static final int HEADER = 12;
    private static final int PICKER = 62;
    /** Highest and lowest model pixel any race reaches (ears and topknots above the head, feet at 24). */
    private static final float MODEL_TOP = -13;
    private static final float MODEL_BOTTOM = 24;

    private final List<ResourceLocation> races = CATALOG.races().keySet().stream().sorted().toList();
    private final List<ResourceLocation> classes = CATALOG.classes().keySet().stream().sorted().toList();
    private final double tallest = CATALOG.races().values().stream().mapToDouble(race -> race.standingHeight()).max().orElse(1);
    private final Map<String, RaceModel<LivingEntity>> models = new HashMap<>();

    private final IPayloadContext connection;
    private final List<MedievalButton> controls = new ArrayList<>();
    private final List<Runnable> labels = new ArrayList<>();
    /** What can be clicked in the look column, as drawn in the last frame. */
    private final List<Hit> hits = new ArrayList<>();
    private MedievalButton confirm;
    private int raceIndex;
    private int classIndex;
    private CharacterAppearance look = CharacterAppearance.DEFAULT;
    private boolean clothPicked;
    private int tab;
    private float scroll;
    private int contentHeight;
    /** The colour whose free picker is open, or -1; its hue, saturation and value while open. */
    private int picker = -1;
    private final float[] hsv = new float[3];
    private int[] svBox;
    private int[] hueBox;
    private int dragging; // 0 nothing, 1 saturation and value, 2 hue
    private boolean submitted;
    private float yaw = 25;
    private long lastDrag;

    private record Hit(int x0, int y0, int x1, int y1, Runnable action, Component tooltip) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    CharacterCreationScreen(IPayloadContext connection) {
        super(Component.translatable(KEY + "title"));
        this.connection = connection;
    }

    @Override
    protected void init() {
        layout(480, 262);
        controls.clear();
        int x = left + 14;
        selector(x, top + 28, LEFT_COLUMN, () -> raceIndex = (raceIndex + 1) % races.size(),
                () -> raceIndex = (raceIndex + races.size() - 1) % races.size(), this::raceName);
        selector(x, top + 62, LEFT_COLUMN, () -> pickClass(1), () -> pickClass(-1), this::className);
        selector(x, top + 96, LEFT_COLUMN, () -> look = look.withFemale(!look.female()),
                () -> look = look.withFemale(!look.female()),
                () -> Component.translatable(KEY + (look.female() ? "female" : "male")));
        int figureWidth = figureRight() - figureLeft();
        var random = button(Component.translatable(KEY + "random"), button -> randomize(), figureLeft() + 4,
                top + panelHeight - 36, figureWidth - 8, 20);
        controls.add(random);
        confirm = button(Component.translatable(KEY + "confirm"), button -> submit(), rightColumn(),
                top + panelHeight - 34, RIGHT_COLUMN, 20);
        if (!clothPicked) {
            classColours();
        }
        refreshControls();
    }

    private int rightColumn() {
        return left + panelWidth - 12 - RIGHT_COLUMN;
    }

    /** A selector with arrows at the sides; the middle button moves forward too. */
    private void selector(int x, int y, int width, Runnable next, Runnable previous, Supplier<Component> label) {
        var back = button(Component.literal("‹"), button -> {
            previous.run();
            refreshLabels();
        }, x, y, 16, 20);
        var center = button(label.get(), button -> {
            next.run();
            refreshLabels();
        }, x + 18, y, width - 36, 20);
        var forward = button(Component.literal("›"), button -> {
            next.run();
            refreshLabels();
        }, x + width - 16, y, 16, 20);
        controls.add(back);
        controls.add(center);
        controls.add(forward);
        labels.add(() -> center.setMessage(label.get()));
    }

    private void refreshLabels() {
        labels.forEach(Runnable::run);
        refreshControls();
    }

    @Override
    protected void clearWidgets() {
        super.clearWidgets();
        labels.clear();
    }

    private void pickClass(int step) {
        classIndex = Math.floorMod(classIndex + step, classes.size());
        if (!clothPicked) {
            classColours();
        }
    }

    /** Dresses the character in its class's colours. */
    private void classColours() {
        int[] colours = RaceTextures.classColours(classes.get(classIndex));
        if (colours != null && colours.length >= 2) {
            look = look.withColour(CLOTH, colours[0]).withColour(CLOTH2, colours[1]);
        }
    }

    private String modelKey() {
        return RaceModels.key(races.get(raceIndex), look.female());
    }

    private RaceModel<LivingEntity> model(String key) {
        return models.computeIfAbsent(key, k -> new RaceModel<>(minecraft.getEntityModels().bakeLayer(RaceModels.layer(k)), k));
    }

    private void randomize() {
        var random = new Random();
        String key = modelKey();
        for (int choice = 0; choice < CHOICES; choice++) {
            look = look.withChoice(choice, random.nextInt(Looks.count(key, choice)));
        }
        if (random.nextInt(5) < 3) {
            look = look.withChoice(MARKS, 0);
        }
        if (random.nextInt(5) < 3) {
            look = look.withChoice(ACCESSORY, 0);
        }
        for (int colour : new int[] {SKIN, HAIR, EYES, MARK_COLOUR}) {
            int[] swatches = RaceTextures.swatches(key, colour);
            look = look.withColour(colour, swatches[random.nextInt(swatches.length)]);
        }
        look = look.withBuild(random.nextInt(STEPS + 1)).withHeight(random.nextInt(STEPS + 1));
        picker = -1;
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

    private void submit() {
        if (!submitted) {
            submitted = true;
            connection.reply(new CharacterPackets.Create(races.get(raceIndex), classes.get(classIndex), look));
            refreshControls();
        }
    }

    @Override
    public void tick() {
        if (DevShots.race() != null && DevShots.first()) {
            for (int i = 0; i < races.size(); i++) {
                if (races.get(i).getPath().equals(DevShots.race())) raceIndex = i;
            }
            int[] wanted = DevShots.look();
            for (int i = 0; i < Math.min(wanted.length, CHOICES); i++) {
                look = look.withChoice(i, wanted[i]);
            }
            tab = DevShots.tab();
            classIndex = Math.max(0, Math.min(classes.size() - 1, DevShots.archetype()));
            classColours();
            if (DevShots.picker() >= 0) {
                togglePicker(modelKey(), DevShots.picker());
            }
            refreshLabels();
        }
        DevShots.tick(this, minecraft, value -> {
            yaw = value;
            lastDrag = System.currentTimeMillis();
        });
        if (DevShots.confirmAfter()) {
            submit();
        }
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
        for (var control : controls) {
            control.active = ready;
        }
        confirm.active = ready;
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

    // ---- The look column ----

    private int tabsTop() {
        return top + 16;
    }

    private int contentTop() {
        return tabsTop() + 18;
    }

    private int contentBottom() {
        return top + panelHeight - 40;
    }

    /** Width of the look column left for cells, beside the scroll bar. */
    private int usable() {
        return RIGHT_COLUMN - 6;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!submitted && button == 0) {
            int tabWidth = RIGHT_COLUMN / TABS.length;
            if (mouseY >= tabsTop() && mouseY < tabsTop() + 15 && mouseX >= rightColumn() && mouseX < rightColumn() + tabWidth * TABS.length) {
                tab = (int) (mouseX - rightColumn()) / tabWidth;
                scroll = 0;
                picker = -1;
                return true;
            }
            if (mouseX >= rightColumn() && mouseX < rightColumn() + RIGHT_COLUMN && mouseY >= contentTop() && mouseY < contentBottom()) {
                if (svBox != null && inside(svBox, mouseX, mouseY)) {
                    dragging = 1;
                    pick(mouseX, mouseY);
                    return true;
                }
                if (hueBox != null && inside(hueBox, mouseX, mouseY)) {
                    dragging = 2;
                    pick(mouseX, mouseY);
                    return true;
                }
                for (var hit : List.copyOf(hits)) {
                    if (hit.contains(mouseX, mouseY)) {
                        hit.action().run();
                        refreshLabels();
                        return true;
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static boolean inside(int[] box, double x, double y) {
        return x >= box[0] && x < box[2] && y >= box[1] && y < box[3];
    }

    /** Sets the open picker's colour from where the mouse is on the square or the hue bar. */
    private void pick(double mouseX, double mouseY) {
        if (picker < 0) {
            return;
        }
        if (dragging == 1 && svBox != null) {
            hsv[1] = Mth.clamp((float) (mouseX - svBox[0]) / (svBox[2] - svBox[0] - 1), 0, 1);
            hsv[2] = 1 - Mth.clamp((float) (mouseY - svBox[1]) / (svBox[3] - svBox[1] - 1), 0, 1);
        } else if (dragging == 2 && hueBox != null) {
            hsv[0] = Mth.clamp((float) (mouseX - hueBox[0]) / (hueBox[2] - hueBox[0] - 1), 0, 1);
        }
        look = look.withColour(picker, Mth.hsvToRgb(Math.min(hsv[0], 0.999F), hsv[1], hsv[2]) & 0xFFFFFF);
        if (picker == CLOTH || picker == CLOTH2) {
            clothPicked = true;
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = 0;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging != 0) {
            pick(mouseX, mouseY);
            return true;
        }
        if (mouseX >= figureLeft() && mouseX <= figureRight() && mouseY >= top + 16 && mouseY <= top + panelHeight - 40) {
            yaw += (float) dragX * 2.5F;
            lastDrag = System.currentTimeMillis();
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= rightColumn() && mouseX < rightColumn() + RIGHT_COLUMN && mouseY >= contentTop() && mouseY < contentBottom()) {
            scroll = Mth.clamp(scroll - (float) scrollY * 18, 0, Math.max(0, contentHeight - (contentBottom() - contentTop())));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = left + 14;
        label(graphics, "race", x, top + 18, MedievalGui.INK);
        label(graphics, "class", x, top + 52, MedievalGui.INK);
        label(graphics, "body", x, top + 86, MedievalGui.INK);
        drawTabs(graphics, mouseX, mouseY);
        drawContent(graphics, mouseX, mouseY);
    }

    private void drawTabs(GuiGraphics graphics, int mouseX, int mouseY) {
        int tabWidth = RIGHT_COLUMN / TABS.length;
        int y = tabsTop();
        for (int i = 0; i < TABS.length; i++) {
            int tx = rightColumn() + i * tabWidth;
            boolean selected = i == tab;
            boolean hover = mouseX >= tx && mouseX < tx + tabWidth - 1 && mouseY >= y && mouseY < y + 15;
            graphics.fill(tx, y, tx + tabWidth - 1, y + 15, MedievalGui.INK);
            graphics.fill(tx + 1, y + 1, tx + tabWidth - 2, y + 15, selected ? MedievalGui.CREAM : hover ? 0xFFE2CBA2 : MedievalGui.MUTED);
            String text = Component.translatable(KEY + "tab." + TABS[i]).getString();
            float size = Math.min(1, (tabWidth - 5) / (float) font.width(text));
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(tx + tabWidth / 2F - font.width(text) * size / 2, y + 4 + (1 - size) * 4, 0);
            pose.scale(size, size, 1);
            graphics.drawString(font, text, 0, 0, selected ? MedievalGui.CRIMSON : MedievalGui.INK, false);
            pose.popPose();
        }
        graphics.fill(rightColumn(), y + 15, rightColumn() + tabWidth * TABS.length - 1, y + 16, MedievalGui.INK);
    }

    /** The sections of the open tab, one under another, scrolled. */
    private void drawContent(GuiGraphics graphics, int mouseX, int mouseY) {
        hits.clear();
        svBox = null;
        hueBox = null;
        String key = modelKey();
        int cx = rightColumn();
        int top = contentTop();
        int bottom = contentBottom();
        scroll = Mth.clamp(scroll, 0, Math.max(0, contentHeight - (bottom - top)));
        graphics.enableScissor(cx, top, cx + RIGHT_COLUMN, bottom);
        int y = top + 2 - Math.round(scroll);
        int start = y;
        switch (tab) {
            case 0 -> {
                y = colours(graphics, key, "skin", SKIN, cx, y, mouseX, mouseY);
                y = steps(graphics, "build", false, cx, y, mouseX, mouseY);
                y = steps(graphics, "stature", true, cx, y, mouseX, mouseY);
            }
            case 1 -> {
                y = facePresets(graphics, key, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "eye_shape", EYE_SHAPE, cx, y, mouseX, mouseY);
                y = colours(graphics, key, "eyes", EYES, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "brows", BROWS, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "nose", NOSE, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "mouth", MOUTH, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "ears", EARS, cx, y, mouseX, mouseY);
            }
            case 2 -> {
                y = choices(graphics, key, "style", STYLE, cx, y, mouseX, mouseY);
                y = colours(graphics, key, "hair", HAIR, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "beard", BEARD, cx, y, mouseX, mouseY);
            }
            case 3 -> {
                y = note(graphics, "clothes_note", cx, y);
                y = colours(graphics, key, "cloth", CLOTH, cx, y, mouseX, mouseY);
                y = colours(graphics, key, "cloth2", CLOTH2, cx, y, mouseX, mouseY);
            }
            default -> {
                y = choices(graphics, key, "marks", MARKS, cx, y, mouseX, mouseY);
                y = colours(graphics, key, "mark_colour", MARK_COLOUR, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "accessory", ACCESSORY, cx, y, mouseX, mouseY);
            }
        }
        graphics.disableScissor();
        contentHeight = y - start;
        int room = bottom - top;
        if (contentHeight > room) {
            int barX = cx + RIGHT_COLUMN - 3;
            graphics.fill(barX, top, barX + 3, bottom, 0x40000000);
            int knob = Math.max(12, room * room / contentHeight);
            int knobY = top + Math.round((room - knob) * scroll / (contentHeight - room));
            graphics.fill(barX, knobY, barX + 3, knobY + knob, MedievalGui.INK_SOFT);
        }
        hits.removeIf(hit -> hit.y1() <= top || hit.y0() >= bottom);
        if (svBox != null && (svBox[3] <= top || svBox[1] >= bottom)) svBox = null;
        if (hueBox != null && (hueBox[3] <= top || hueBox[1] >= bottom)) hueBox = null;
        if (mouseY >= top && mouseY < bottom) {
            for (var hit : hits) {
                if (hit.tooltip() != null && hit.contains(mouseX, mouseY)) {
                    graphics.renderTooltip(font, hit.tooltip(), mouseX, mouseY);
                    break;
                }
            }
        }
    }

    private int header(GuiGraphics graphics, String name, int x, int y) {
        graphics.drawString(font, Component.translatable(KEY + name), x, y + 2, MedievalGui.INK, false);
        return y + HEADER;
    }

    private int note(GuiGraphics graphics, String name, int x, int y) {
        for (var line : font.split(Component.translatable(KEY + name), usable())) {
            graphics.drawString(font, line, x, y + 1, MedievalGui.INK_SOFT, false);
            y += 10;
        }
        return y + 4;
    }

    private void headFrame(GuiGraphics graphics, int x, int y, boolean selected, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL
                && mouseY >= contentTop() && mouseY < contentBottom();
        graphics.fill(x, y, x + CELL, y + CELL, selected ? MedievalGui.CRIMSON : hover ? MedievalGui.GOLD : MedievalGui.INK_SOFT);
        graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, selected ? 0xFFEFD9AE : 0xFFDCC49A);
        if (selected) graphics.fill(x + 1, y + 1, x + CELL - 1, y + 2, MedievalGui.CRIMSON);
    }

    private int facePresets(GuiGraphics graphics, String key, int x, int y, int mouseX, int mouseY) {
        var presets = RaceModelLayers.FACE_PRESETS.get(key);
        if (presets == null) return y;
        y = header(graphics, "face_presets", x, y);
        int perRow = (usable() + GAP) / (CELL + GAP);
        for (int i = 0; i < presets.size(); i++) {
            int cx = x + (i % perRow) * (CELL + GAP);
            int cy = y + (i / perRow) * (CELL + GAP);
            if (cy + CELL <= contentTop() || cy >= contentBottom()) continue;
            var preset = presets.get(i);
            headFrame(graphics, cx, cy, Looks.matchesFace(key, look, preset), mouseX, mouseY);
            var shown = Looks.withFace(look, preset).withChoice(BEARD, 0);
            head(graphics, key, shown, EYE_SHAPE, cx, cy);
            hits.add(new Hit(cx, cy, cx + CELL, cy + CELL, () -> look = Looks.withFace(look, preset),
                    Component.translatable(KEY + "face_preset." + preset.name())));
        }
        return y + (presets.size() + perRow - 1) / perRow * (CELL + GAP) + 4;
    }

    /** A grid of small heads, one per value of a choice; hidden when the race has only one. */
    private int choices(GuiGraphics graphics, String key, String name, int choice, int x, int y, int mouseX, int mouseY) {
        int count = Looks.count(key, choice);
        if (count <= 1) {
            return y;
        }
        y = header(graphics, name, x, y);
        int perRow = (usable() + GAP) / (CELL + GAP);
        int chosen = Looks.choice(key, look, choice);
        for (int i = 0; i < count; i++) {
            int cx = x + (i % perRow) * (CELL + GAP);
            int cy = y + (i / perRow) * (CELL + GAP);
            if (cy + CELL <= contentTop() || cy >= contentBottom()) continue;
            headFrame(graphics, cx, cy, i == chosen, mouseX, mouseY);
            // Clear obstructions only in the thumbnail. Choosing a feature keeps the player's other choices.
            var shown = look.withChoice(choice, i);
            if (choice == STYLE || choice == MOUTH || choice == MARKS || choice == NOSE) shown = shown.withChoice(BEARD, 0);
            if (choice == MARKS || choice == EARS) {
                shown = shown.withChoice(STYLE, RaceModelLayers.BALD_STYLE).withChoice(ACCESSORY, 0);
            }
            if (choice == STYLE || choice == BEARD) shown = shown.withChoice(ACCESSORY, 0);
            head(graphics, key, shown, choice, cx, cy);
            int value = i;
            hits.add(new Hit(cx, cy, cx + CELL, cy + CELL, () -> look = look.withChoice(choice, value),
                    optionLabel(key, choice, i)));
        }
        return y + (count + perRow - 1) / perRow * (CELL + GAP) + 4;
    }

    private Component optionLabel(String key, int choice, int value) {
        String category = switch (choice) {
            case STYLE -> "style";
            case BEARD -> "beard";
            case NOSE -> "nose";
            case EARS -> "ears";
            case ACCESSORY -> "accessory";
            case EYE_SHAPE -> "eyes";
            case BROWS -> "brows";
            case MOUTH -> "mouth";
            default -> "marks";
        };
        String name = Looks.name(key, choice, value);
        if (choice == NOSE || choice == EARS) {
            return Component.translatable(KEY + "variant", Component.translatable(KEY + category), value + 1);
        }
        return Component.translatable("appearance.medievalrpg." + category + "." + name);
    }

    /** The head (and shoulders) of the character with {@code shown}, inside a cell. */
    private void head(GuiGraphics graphics, String key, CharacterAppearance shown, int choice, int x, int y) {
        var model = model(key);
        model.setLook(shown, 0);
        model.standStill();
        var texture = RaceTextures.texture(key, shown);
        float headTop = RaceModelLayers.PIVOTS.get(key)[0][1];
        // FACES describes texels. Centre the preview using the physical height of the head.
        float headHeight = RaceModelLayers.BONE_SIZES.get(key)[1];
        boolean face = choice == EYE_SHAPE || choice == BROWS || choice == MOUTH || choice == MARKS;
        float yaw = face ? 0 : choice == EARS ? 50 : 28;
        float above = face ? 0.75F : 2;
        float below = face ? 0.75F : 5;
        if (choice == STYLE) {
            String cut = Looks.name(key, STYLE, Looks.choice(key, shown, STYLE));
            // Use a rear three-quarter view when the tie or braid is behind the head.
            yaw = switch (cut) {
                case "long", "back_braid", "ponytail", "high_ponytail", "bun", "dreads" -> 140;
                case "mohawk", "warrior_knot", "high_bun" -> 58;
                default -> 30;
            };
            switch (cut) {
                case "long", "back_braid", "braids", "dreads" -> below = 11;
                case "ponytail", "high_ponytail", "pigtails" -> below = 7;
                case "mohawk", "warrior_knot", "high_bun" -> { above = 5; below = 2; }
            }
        } else if (choice == BEARD) {
            yaw = 12;
            below = switch (Looks.name(key, BEARD, Looks.choice(key, shown, BEARD))) {
                case "huge", "braided" -> 14;
                case "long", "forked" -> 10;
                default -> 5;
            };
        }
        float centre = headTop - (headHeight + above - below) / 2;
        float pixel = (CELL - 2) / (headHeight + above + below);
        graphics.enableScissor(x + 1, y + 1, x + CELL - 1, y + CELL - 1);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + CELL / 2F, y + CELL / 2F - centre * pixel, 120);
        pose.scale(pixel * 16, pixel * 16, -pixel * 16);
        pose.mulPose(Axis.XP.rotationDegrees(-6));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        Lighting.setupForEntityInInventory();
        model.renderToBuffer(pose, graphics.bufferSource().getBuffer(RenderType.entityCutoutNoCull(texture)),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        graphics.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
        graphics.disableScissor();
    }

    /** Swatches of a colour, the last one opening a free picker under them. */
    private int colours(GuiGraphics graphics, String key, String name, int index, int x, int y, int mouseX, int mouseY) {
        y = header(graphics, name, x, y);
        int[] swatches = RaceTextures.swatches(key, index);
        int current = Looks.colour(key, look, index);
        int perRow = (usable() + GAP) / (SWATCH + GAP);
        boolean known = false;
        for (int i = 0; i <= swatches.length; i++) {
            int sx = x + (i % perRow) * (SWATCH + GAP);
            int sy = y + (i / perRow) * (SWATCH + GAP);
            boolean last = i == swatches.length;
            boolean selected = last ? picker == index || !known : swatches[i] == current;
            known |= !last && selected;
            boolean hover = mouseX >= sx && mouseX < sx + SWATCH && mouseY >= sy && mouseY < sy + SWATCH;
            graphics.fill(sx - 1, sy - 1, sx + SWATCH + 1, sy + SWATCH + 1, selected ? MedievalGui.CRIMSON : hover ? MedievalGui.GOLD : MedievalGui.INK);
            if (last) {
                for (int j = 0; j < SWATCH; j++) {
                    graphics.fill(sx + j, sy, sx + j + 1, sy + SWATCH, 0xFF000000 | Mth.hsvToRgb(j / (float) SWATCH, 0.8F, 0.95F));
                }
                graphics.drawString(font, "+", sx + 3, sy + 2, 0xFFFFFFFF, true);
                hits.add(new Hit(sx, sy, sx + SWATCH, sy + SWATCH, () -> togglePicker(key, index),
                        Component.translatable(KEY + "custom")));
            } else {
                graphics.fill(sx, sy, sx + SWATCH, sy + SWATCH, 0xFF000000 | swatches[i]);
                int colour = swatches[i];
                hits.add(new Hit(sx, sy, sx + SWATCH, sy + SWATCH, () -> {
                    look = look.withColour(index, colour);
                    if (index == CLOTH || index == CLOTH2) clothPicked = true;
                    if (picker == index) hsv(colour);
                }, null));
            }
        }
        y += (swatches.length + perRow) / perRow * (SWATCH + GAP) + 2;
        if (picker == index) {
            y = drawPicker(graphics, current, x, y);
        }
        return y + 4;
    }

    private void togglePicker(String key, int index) {
        if (picker == index) {
            picker = -1;
            return;
        }
        picker = index;
        hsv(Looks.colour(key, look, index));
    }

    private void hsv(int rgb) {
        float r = (rgb >> 16 & 0xFF) / 255F, g = (rgb >> 8 & 0xFF) / 255F, b = (rgb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), range = max - min;
        float hue = 0;
        if (range > 0) {
            if (max == r) hue = ((g - b) / range) / 6F;
            else if (max == g) hue = ((b - r) / range + 2) / 6F;
            else hue = ((r - g) / range + 4) / 6F;
        }
        hsv[0] = hue < 0 ? hue + 1 : hue;
        hsv[1] = max == 0 ? 0 : range / max;
        hsv[2] = max;
    }

    /** The saturation and value square for the open colour's hue, the hue bar under it and the colour beside. */
    private int drawPicker(GuiGraphics graphics, int current, int x, int y) {
        int squareWidth = usable() - 30;
        int squareHeight = PICKER - 14;
        graphics.fill(x - 1, y - 1, x + squareWidth + 1, y + squareHeight + 1, MedievalGui.INK);
        for (int i = 0; i < squareWidth; i++) {
            int topColour = 0xFF000000 | Mth.hsvToRgb(Math.min(hsv[0], 0.999F), i / (float) (squareWidth - 1), 1);
            graphics.fillGradient(x + i, y, x + i + 1, y + squareHeight, topColour, 0xFF000000);
        }
        int px = x + Math.round(hsv[1] * (squareWidth - 1));
        int py = y + Math.round((1 - hsv[2]) * (squareHeight - 1));
        graphics.renderOutline(px - 2, py - 2, 5, 5, hsv[2] > 0.5F ? 0xFF000000 : 0xFFFFFFFF);
        svBox = new int[] {x, y, x + squareWidth, y + squareHeight};
        int hueY = y + squareHeight + 4;
        graphics.fill(x - 1, hueY - 1, x + squareWidth + 1, hueY + 9, MedievalGui.INK);
        for (int i = 0; i < squareWidth; i++) {
            graphics.fill(x + i, hueY, x + i + 1, hueY + 8, 0xFF000000 | Mth.hsvToRgb(Math.min(i / (float) (squareWidth - 1), 0.999F), 1, 1));
        }
        int hx = x + Math.round(hsv[0] * (squareWidth - 1));
        graphics.fill(hx - 1, hueY - 2, hx + 2, hueY + 10, 0xFFFFFFFF);
        graphics.renderOutline(hx - 2, hueY - 3, 5, 14, 0xFF000000);
        hueBox = new int[] {x, hueY - 2, x + squareWidth, hueY + 10};
        int boxX = x + squareWidth + 6;
        graphics.fill(boxX - 1, y - 1, boxX + 21, y + squareHeight + 1, MedievalGui.INK);
        graphics.fill(boxX, y, boxX + 20, y + squareHeight, 0xFF000000 | current);
        String hex = String.format(Locale.ROOT, "%06X", current);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(boxX - 1, hueY + 1, 0);
        pose.scale(0.5F, 0.5F, 1);
        graphics.drawString(font, "#" + hex, 0, 0, MedievalGui.INK, false);
        pose.popPose();
        return y + PICKER;
    }

    /** Five steps of build or height, drawn as figures growing wider or taller. */
    private int steps(GuiGraphics graphics, String name, boolean height, int x, int y, int mouseX, int mouseY) {
        y = header(graphics, name, x, y);
        int chosen = height ? look.height() : look.build();
        int cell = (usable() - GAP * STEPS) / (STEPS + 1);
        int cellHeight = 22;
        for (int i = 0; i <= STEPS; i++) {
            int sx = x + i * (cell + GAP);
            boolean hover = mouseX >= sx && mouseX < sx + cell && mouseY >= y && mouseY < y + cellHeight;
            graphics.fill(sx, y, sx + cell, y + cellHeight, i == chosen ? MedievalGui.CRIMSON : hover ? MedievalGui.GOLD : MedievalGui.INK_SOFT);
            graphics.fill(sx + 1, y + 1, sx + cell - 1, y + cellHeight - 1, i == chosen ? 0xFFEFD9AE : 0xFFDCC49A);
            int w = height ? 6 : 4 + i * 2;
            int h = height ? 10 + i * 2 : 14;
            int fx = sx + cell / 2 - w / 2;
            int fy = y + cellHeight - 2 - h;
            graphics.fill(fx + w / 2 - 2, fy, fx + w / 2 + 2, fy + 4, i == chosen ? MedievalGui.CRIMSON : MedievalGui.INK);
            graphics.fill(fx, fy + 4, fx + w, fy + h, i == chosen ? MedievalGui.CRIMSON : MedievalGui.INK);
            int value = i;
            hits.add(new Hit(sx, y, sx + cell, y + cellHeight,
                    () -> look = height ? look.withHeight(value) : look.withBuild(value),
                    Component.translatable(KEY + name + "." + i)));
        }
        return y + cellHeight + 6;
    }

    // ---- Background: stats and figure ----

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
        int boxTop = top + 124;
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

    /** The character with the chosen look and its class's clothes, turning, sized to the race's height. */
    private void drawFigure(GuiGraphics graphics, float delta) {
        int boxLeft = figureLeft();
        int boxRight = figureRight();
        int boxTop = top + 16;
        int boxBottom = top + panelHeight - 12;
        MedievalGui.inset(graphics, boxLeft, boxTop, boxRight - boxLeft, boxBottom - boxTop);
        String key = modelKey();
        var model = model(key);
        model.setLook(look, Looks.outfit(classes.get(classIndex)));
        model.standStill();
        var texture = RaceTextures.texture(key, look);

        var race = CATALOG.races().get(races.get(raceIndex));
        float room = boxBottom - boxTop - 44;
        float pixel = Math.min(room / (MODEL_BOTTOM - MODEL_TOP), (boxRight - boxLeft - 16) / 24F);
        pixel *= (float) (0.6 + 0.4 * race.standingHeight() / tallest) / Looks.height(CharacterAppearance.DEFAULT.withHeight(STEPS));
        pixel *= Looks.height(look);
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
