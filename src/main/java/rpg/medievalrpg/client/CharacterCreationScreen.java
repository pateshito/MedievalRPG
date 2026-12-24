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
import rpg.medievalrpg.client.model.PreviewSkins;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModelLayers;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.networking.CharacterPackets;
import rpg.medievalrpg.player.character.Allegiance;
import rpg.medievalrpg.player.character.BodyShape;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.village.StartPlace;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import static rpg.medievalrpg.player.character.CharacterAppearance.*;

/**
 * The character sheet: the group of peoples, race, class, body, side and starting place on the left (the character takes the player's account name), the
 * character preview in the middle (drag to turn, scroll to zoom), and the look on the right, in tabs: every choice is a
 * grid of small heads to click, and every colour a row of swatches with a free colour picker behind the last one.
 * The clothes and initial dyes follow the race and class until the player chooses custom dyes.
 */
public final class CharacterCreationScreen extends MedievalScreen {
    private static final String KEY = "creation.medievalrpg.";
    static final CharacterCatalog CATALOG = CharacterCatalog.loadBuiltIn();
    private static final String[] TABS = {"body", "face", "hair", "clothes", "marks"};
    private static final int LEFT_COLUMN = 128;
    private static final int HALF_COLUMN = LEFT_COLUMN / 2 - 1;
    private static final int GROUP_WIDTH = LEFT_COLUMN / Allegiance.values().length;
    private static final int RIGHT_COLUMN = 186;
    private static final int CELL = 26;
    private static final int SWATCH = 12;
    private static final int GAP = 2;
    private static final int HEADER = 12;
    private static final int PICKER = 62;
    /** Highest and lowest model pixel any race reaches (ears and topknots above the head, feet at 24). */
    private static final float MODEL_TOP = -13;
    private static final float MODEL_BOTTOM = 24;
    private static final float MODEL_HEIGHT = MODEL_BOTTOM - MODEL_TOP;
    private static final float MAX_ZOOM = 5;

    /** The group of peoples whose races are offered, and the side chosen for those that may choose. */
    private Allegiance group = Allegiance.GOOD;
    private Side side = Side.GOOD;
    private List<ResourceLocation> races = CATALOG.racesOf(group);
    /** Those the chosen race can have. */
    private List<ResourceLocation> classes = CATALOG.classesFor(races.getFirst());
    private final double tallest = CATALOG.races().values().stream().mapToDouble(race -> race.standingHeight()).max().orElse(1);
    private final Map<String, RaceModel<LivingEntity>> models = new HashMap<>();
    private final PreviewSkins skins = new PreviewSkins();

    private final IPayloadContext connection;
    private final List<MedievalButton> controls = new ArrayList<>();
    private final List<Runnable> labels = new ArrayList<>();
    /** What can be clicked in the look column, as drawn in the last frame. */
    private final List<Hit> hits = new ArrayList<>();
    /** Changes the side, asleep for the peoples that have only one. */
    private MedievalButton sideControl;
    private MedievalButton confirm;
    private int raceIndex;
    private int classIndex;
    private StartPlace start = StartPlace.RACE_VILLAGE;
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
    private enum Drag { NONE, SATURATION_VALUE, HUE, FIGURE }
    private Drag dragging = Drag.NONE;
    private boolean submitted;
    private float yaw;
    private float zoom = 1;
    /** Vertical shift in unzoomed model heights so resizing the screen keeps the same detail in view. */
    private float panY;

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
        dragging = Drag.NONE;
        controls.clear();
        int x = left + 14;
        selector(x, top + 45, LEFT_COLUMN, () -> pickRace(1), () -> pickRace(-1), this::raceName);
        selector(x, top + 76, LEFT_COLUMN, () -> pickClass(1), () -> pickClass(-1), this::className);
        toggle(x, top + 107, HALF_COLUMN, () -> look = look.withFemale(!look.female()),
                () -> Component.translatable(KEY + (look.female() ? "female" : "male")));
        sideControl = toggle(x + LEFT_COLUMN - HALF_COLUMN, top + 107, HALF_COLUMN, () -> pickSide(side.other()),
                () -> Component.translatable("side.medievalrpg." + side.getSerializedName()));
        selector(x, top + 138, LEFT_COLUMN, () -> pickStart(1), () -> pickStart(-1),
                () -> Component.translatable(KEY + "start." + placeKey()));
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

    /** A single button for what has only two values. */
    private MedievalButton toggle(int x, int y, int width, Runnable change, Supplier<Component> label) {
        var control = button(label.get(), button -> {
            change.run();
            refreshLabels();
        }, x, y, width, 20);
        controls.add(control);
        labels.add(() -> control.setMessage(label.get()));
        return control;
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

    private void pickRace(int step) {
        raceIndex = Math.floorMod(raceIndex + step, races.size());
        if (!beast()) look = look.withBreed(Breed.FOX);
        raceClasses();
        if (!clothPicked) {
            classColours();
        }
    }

    /** Opens another group of peoples at its first race. */
    private void pickGroup(Allegiance chosen) {
        if (chosen == group) return;
        group = chosen;
        races = CATALOG.racesOf(group);
        raceIndex = 0;
        if (!group.allows(side)) side = group.usual();
        pickSide(side);
        pickRace(0);
    }

    private void pickSide(Side chosen) {
        if (group.allows(chosen)) side = chosen;
        if (!start.open(side)) start = StartPlace.CAPITAL;
    }

    /** The Legion has a capital of its own. */
    private String placeKey() {
        return start.key() + (start == StartPlace.CAPITAL && side == Side.EVIL ? ".evil" : "");
    }

    /** Keeps the chosen class if the race can have it. */
    private void raceClasses() {
        var chosen = classes.get(classIndex);
        classes = CATALOG.classesFor(races.get(raceIndex));
        classIndex = Math.max(0, classes.indexOf(chosen));
    }

    private void pickClass(int step) {
        classIndex = Math.floorMod(classIndex + step, classes.size());
        if (!clothPicked) {
            classColours();
        }
    }

    private void pickStart(int step) {
        do {
            start = StartPlace.values()[Math.floorMod(start.ordinal() + step, StartPlace.values().length)];
        } while (!start.open(side));
    }

    /** Preview the race and class dyes until the player chooses their own. */
    private void classColours() {
        int[] colours = RaceTextures.classColours(races.get(raceIndex), classes.get(classIndex));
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
        if (beast()) look = look.withBreed(Breed.of(random.nextInt(Breed.values().length)));
        for (int choice = 0; choice < CHOICES; choice++) {
            look = look.withChoice(choice, random.nextInt(Looks.count(key, look, choice)));
        }
        if (random.nextInt(5) < 3) {
            look = look.withChoice(MARKS, 0);
        }
        if (random.nextInt(5) < 3) {
            look = look.withChoice(ACCESSORY, 0);
        }
        for (int colour : new int[] {SKIN, HAIR, EYES, MARK_COLOUR}) {
            int[] swatches = RaceTextures.swatches(key, look.breed(), colour);
            look = look.withColour(colour, swatches[random.nextInt(swatches.length)]);
        }
        look = look.withBuild(random.nextInt(STEPS + 1)).withHeight(random.nextInt(STEPS + 1));
        look = look.withShape(new BodyShape(random.nextInt(STEPS + 1), random.nextInt(STEPS + 1),
                random.nextInt(STEPS + 1), look.female() ? random.nextInt(STEPS + 1) : look.shape().bust()));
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

    void submit() {
        if (!submitted) {
            submitted = true;
            connection.reply(new CharacterPackets.Create(races.get(raceIndex), classes.get(classIndex), look, side, start));
            refreshControls();
        }
    }

    @Override
    public void tick() {
        if (DevShots.race() != null && DevShots.first()) {
            var wantedRace = ResourceLocation.fromNamespaceAndPath("medievalrpg", DevShots.race());
            if (CATALOG.races().containsKey(wantedRace)) pickGroup(CATALOG.races().get(wantedRace).allegiance());
            for (int i = 0; i < races.size(); i++) {
                if (races.get(i).getPath().equals(DevShots.race())) raceIndex = i;
            }
            raceClasses();
            if (beast()) look = look.withBreed(Breed.of(DevShots.breed()));
            int[] wanted = DevShots.look();
            for (int i = 0; i < Math.min(wanted.length, CHOICES); i++) {
                look = look.withChoice(i, wanted[i]);
            }
            tab = DevShots.tab();
            classIndex = Math.max(0, Math.min(classes.size() - 1, DevShots.archetype()));
            if (DevShots.start() != null) start = StartPlace.valueOf(DevShots.start());
            classColours();
            if (DevShots.picker() >= 0) {
                togglePicker(modelKey(), DevShots.picker());
            }
            refreshLabels();
        }
        DevShots.tick(this, minecraft, value -> yaw = value);
        if (DevShots.confirmAfter()) {
            submit();
        }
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
        for (var control : controls) {
            control.active = ready;
        }
        sideControl.active = ready && group == Allegiance.NEUTRAL;
        confirm.active = ready;
        confirm.setMessage(Component.translatable(KEY + (ready ? "confirm" : "saving." + placeKey())));
    }

    @Override
    public void onClose() {
        connection.disconnect(Component.translatable(KEY + "cancelled"));
        minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        super.removed();
        skins.close();
    }

    private int figureLeft() {
        return left + 14 + LEFT_COLUMN + 8;
    }

    private int figureRight() {
        return rightColumn() - 8;
    }

    private boolean overFigure(double x, double y) {
        return x >= figureLeft() && x < figureRight() && y >= top + 16 && y < contentBottom();
    }

    private int figureTop() {
        return top + 36; // Leave room for the two lines of controls.
    }

    private float figureCentreY() {
        return (figureTop() + contentBottom()) / 2F;
    }

    /** Size in GUI units before zoom. Use the same frame for rendering and mouse input. */
    private float figureHeight() {
        var race = CATALOG.races().get(races.get(raceIndex));
        float room = Math.min(contentBottom() - figureTop(), (figureRight() - figureLeft() - 8) * MODEL_HEIGHT / 24F);
        float height = Looks.height(modelKey(), look) / Looks.height(CharacterAppearance.DEFAULT.withHeight(STEPS));
        return Math.max(1, room * (float) (0.6 + 0.4 * race.standingHeight(look.height()) / tallest) * height);
    }

    private void panFigure(float shift) {
        float limit = (zoom - 1) / 2;
        panY = Mth.clamp(shift, -limit, limit);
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
        if (overFigure(mouseX, mouseY) && (button == 0 || button == 1)) {
            if (button == 0) {
                dragging = Drag.FIGURE;
            } else {
                yaw = panY = 0;
                zoom = 1;
                dragging = Drag.NONE;
            }
            return true;
        }
        if (!submitted && button == 0) {
            int over = groupAt(mouseX, mouseY);
            if (over >= 0) {
                pickGroup(Allegiance.values()[over]);
                refreshLabels();
                return true;
            }
            int tabWidth = RIGHT_COLUMN / TABS.length;
            if (mouseY >= tabsTop() && mouseY < tabsTop() + 15 && mouseX >= rightColumn() && mouseX < rightColumn() + tabWidth * TABS.length) {
                tab = (int) (mouseX - rightColumn()) / tabWidth;
                scroll = 0;
                picker = -1;
                return true;
            }
            if (mouseX >= rightColumn() && mouseX < rightColumn() + RIGHT_COLUMN && mouseY >= contentTop() && mouseY < contentBottom()) {
                if (svBox != null && inside(svBox, mouseX, mouseY)) {
                    dragging = Drag.SATURATION_VALUE;
                    pick(mouseX, mouseY);
                    return true;
                }
                if (hueBox != null && inside(hueBox, mouseX, mouseY)) {
                    dragging = Drag.HUE;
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
        if (dragging == Drag.SATURATION_VALUE && svBox != null) {
            hsv[1] = Mth.clamp((float) (mouseX - svBox[0]) / (svBox[2] - svBox[0] - 1), 0, 1);
            hsv[2] = 1 - Mth.clamp((float) (mouseY - svBox[1]) / (svBox[3] - svBox[1] - 1), 0, 1);
        } else if (dragging == Drag.HUE && hueBox != null) {
            hsv[0] = Mth.clamp((float) (mouseX - hueBox[0]) / (hueBox[2] - hueBox[0] - 1), 0, 1);
        }
        look = look.withColour(picker, Mth.hsvToRgb(Math.min(hsv[0], 0.999F), hsv[1], hsv[2]) & 0xFFFFFF);
        if (picker == CLOTH || picker == CLOTH2) {
            clothPicked = true;
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && dragging != Drag.NONE) {
            dragging = Drag.NONE;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && dragging != Drag.NONE) {
            if (dragging == Drag.FIGURE) {
                yaw = Mth.wrapDegrees(yaw + (float) dragX * 2.5F);
                if (zoom > 1) panFigure(panY + (float) dragY / figureHeight());
            } else {
                pick(mouseX, mouseY);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (overFigure(mouseX, mouseY) && scrollY != 0) {
            // Keep the detail under the pointer at the same height. Rotation stays centred horizontally.
            float oldZoom = zoom;
            zoom = Mth.clamp((float) (zoom * Math.pow(1.2, scrollY)), 1, MAX_ZOOM);
            float anchor = (float) (mouseY - figureCentreY()) / figureHeight();
            panFigure(anchor + (panY - anchor) * (zoom / oldZoom));
            return true;
        }
        if (mouseX >= rightColumn() && mouseX < rightColumn() + RIGHT_COLUMN && mouseY >= contentTop() && mouseY < contentBottom()) {
            scroll = Mth.clamp(scroll - (float) scrollY * 18, 0, Math.max(0, contentHeight - (contentBottom() - contentTop())));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        skins.frame();
        super.render(graphics, mouseX, mouseY, delta);
        int x = left + 14;
        int over = groupAt(mouseX, mouseY);
        for (var group : Allegiance.values()) {
            boolean hover = over == group.ordinal();
            tab(graphics, x + group.ordinal() * GROUP_WIDTH, tabsTop(), GROUP_WIDTH, "allegiance.medievalrpg." + group.getSerializedName() + ".short",
                    group == this.group, hover);
        }
        graphics.fill(x, tabsTop() + 15, x + LEFT_COLUMN - 1, tabsTop() + 16, MedievalGui.INK);
        label(graphics, "race", x, top + 36, MedievalGui.INK);
        boolean special = CATALOG.special(classes.get(classIndex));
        label(graphics, special ? "special" : "class", x, top + 67, special ? MedievalGui.CRIMSON : MedievalGui.INK);
        label(graphics, "body", x, top + 98, MedievalGui.INK);
        label(graphics, "side", x + LEFT_COLUMN - HALF_COLUMN, top + 98, MedievalGui.INK);
        label(graphics, "start", x, top + 129, MedievalGui.INK);
        drawTabs(graphics, mouseX, mouseY);
        drawContent(graphics, mouseX, mouseY);
        if (dragging == Drag.NONE && overFigure(mouseX, mouseY) && mouseY < figureTop()) {
            graphics.renderTooltip(font, Component.translatable(KEY + "view_help"), mouseX, mouseY);
        }
        explain(graphics, "race", races.get(raceIndex), top + 45, mouseX, mouseY);
        explain(graphics, "class", classes.get(classIndex), top + 76, mouseX, mouseY);
        if (over >= 0) {
            explain(graphics, "allegiance.medievalrpg." + Allegiance.values()[over].getSerializedName(), mouseX, mouseY);
        } else if (dragging == Drag.NONE && mouseX >= x + LEFT_COLUMN - HALF_COLUMN && mouseX < x + LEFT_COLUMN
                && mouseY >= top + 107 && mouseY < top + 127) {
            explain(graphics, "side.medievalrpg." + side.getSerializedName(), mouseX, mouseY);
        }
    }

    /** A name and, below it, what it means. */
    private void explain(GuiGraphics graphics, String key, int mouseX, int mouseY) {
        var lines = new ArrayList<>(font.split(Component.translatable(key).withStyle(net.minecraft.ChatFormatting.GOLD), 210));
        lines.addAll(font.split(Component.translatable(key + ".about"), 210));
        graphics.renderTooltip(font, lines, mouseX, mouseY);
    }

    /** The group of peoples whose tab is under the pointer, or -1. */
    private int groupAt(double mouseX, double mouseY) {
        int x = left + 14;
        if (mouseY < tabsTop() || mouseY >= tabsTop() + 15 || mouseX < x || mouseX >= x + GROUP_WIDTH * Allegiance.values().length) return -1;
        return (int) (mouseX - x) / GROUP_WIDTH;
    }

    /** What the manual says of the race or class shown by the selector at {@code y}, while the pointer is on it. */
    private void explain(GuiGraphics graphics, String kind, ResourceLocation chosen, int y, int mouseX, int mouseY) {
        int x = left + 14;
        if (dragging != Drag.NONE || mouseX < x || mouseX >= x + LEFT_COLUMN || mouseY < y || mouseY >= y + 20) return;
        graphics.renderTooltip(font, font.split(Component.translatable("manual.medievalrpg." + kind + "." + chosen.getPath()), 210), mouseX, mouseY);
    }

    private void drawTabs(GuiGraphics graphics, int mouseX, int mouseY) {
        int tabWidth = RIGHT_COLUMN / TABS.length;
        int y = tabsTop();
        for (int i = 0; i < TABS.length; i++) {
            int tx = rightColumn() + i * tabWidth;
            boolean selected = i == tab;
            boolean hover = mouseX >= tx && mouseX < tx + tabWidth - 1 && mouseY >= y && mouseY < y + 15;
            tab(graphics, tx, y, tabWidth, KEY + "tab." + (i == 2 && frog(modelKey()) ? "skin" : TABS[i]), selected, hover);
        }
        graphics.fill(rightColumn(), y + 15, rightColumn() + tabWidth * TABS.length - 1, y + 16, MedievalGui.INK);
    }

    private void tab(GuiGraphics graphics, int x, int y, int width, String key, boolean selected, boolean hover) {
        graphics.fill(x, y, x + width - 1, y + 15, MedievalGui.INK);
        graphics.fill(x + 1, y + 1, x + width - 2, y + 15, selected ? MedievalGui.CREAM : hover ? 0xFFE2CBA2 : MedievalGui.MUTED);
        String text = Component.translatable(key).getString();
        float size = Math.min(1, (width - 5) / (float) font.width(text));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + width / 2F - font.width(text) * size / 2, y + 4 + (1 - size) * 4, 0);
        pose.scale(size, size, 1);
        graphics.drawString(font, text, 0, 0, selected ? MedievalGui.CRIMSON : MedievalGui.INK, false);
        pose.popPose();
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
                y = species(graphics, key, cx, y, mouseX, mouseY);
                y = colours(graphics, key, "skin", SKIN, cx, y, mouseX, mouseY);
                y = proportions(graphics, cx, y, mouseX, mouseY);
            }
            case 1 -> {
                y = facePresets(graphics, key, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "eye_shape", EYE_SHAPE, cx, y, mouseX, mouseY);
                y = colours(graphics, key, "eyes", EYES, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "brows", BROWS, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "nose", NOSE, cx, y, mouseX, mouseY);
                y = choices(graphics, key, "mouth", MOUTH, cx, y, mouseX, mouseY);
                y = choices(graphics, key, frog(key) ? "eye_shape" : "ears", EARS, cx, y, mouseX, mouseY);
            }
            case 2 -> {
                if (frog(key)) {
                    y = choices(graphics, key, "pattern", BEARD, cx, y, mouseX, mouseY);
                    y = colours(graphics, key, "pattern_colour", HAIR, cx, y, mouseX, mouseY);
                    y = choices(graphics, key, "frog_head", STYLE, cx, y, mouseX, mouseY);
                    break;
                }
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
                    graphics.renderTooltip(font, font.split(hit.tooltip(), 210), mouseX, mouseY);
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
        if (presets == null || Looks.breed(key, look).bare()) return y;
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

    /** Whether the character has skin to paint where the others have hair. */
    private boolean frog(String key) {
        return Looks.breed(key, look).bare();
    }

    private boolean beast() {
        return races.get(raceIndex).equals(Breed.RACE);
    }

    /** What the race does with its key. */
    private int power(GuiGraphics graphics, int x, int y) {
        var power = rpg.medievalrpg.player.character.RacePower.of(races.get(raceIndex));
        if (power == null) return y;
        y = header(graphics, "power", x, y);
        if (y >= contentTop() && y + 16 <= contentBottom()) graphics.blit(PowerHud.texture(power.id()), x, y, 0, 0, 16, 16, 16, 16);
        int foot = y + 18;
        for (var line : font.split(power.title().copy().append(": ").append(power.about()), usable() - 21)) {
            graphics.drawString(font, line, x + 21, y, MedievalGui.INK_SOFT, false);
            y += 10;
        }
        return Math.max(foot, y) + 4;
    }

    /** The species of the beastfolk, each with the coat it usually has. */
    private int species(GuiGraphics graphics, String key, int x, int y, int mouseX, int mouseY) {
        if (!beast()) return power(graphics, x, y);
        y = header(graphics, "species", x, y);
        var breeds = Breed.values();
        int perRow = (usable() + GAP) / (CELL + GAP);
        for (int i = 0; i < breeds.length; i++) {
            int cx = x + (i % perRow) * (CELL + GAP);
            int cy = y + (i / perRow) * (CELL + GAP);
            if (cy + CELL <= contentTop() || cy >= contentBottom()) continue;
            var breed = breeds[i];
            headFrame(graphics, cx, cy, look.breed() == breed, mouseX, mouseY);
            head(graphics, key, Looks.bareHead(key, look.withBreed(breed)).withChoice(BEARD, 0), NOSE, cx, cy);
            hits.add(new Hit(cx, cy, cx + CELL, cy + CELL, () -> {
                look = look.withBreed(breed);
                picker = -1;
            }, breed.title().copy().withStyle(net.minecraft.ChatFormatting.GOLD).append("\n")
                    .append(breed.gift().copy().withStyle(net.minecraft.ChatFormatting.WHITE))));
        }
        y += (breeds.length + perRow - 1) / perRow * (CELL + GAP) + 2;
        for (var line : font.split(look.breed().title().copy().append(": ").append(look.breed().gift()), usable())) {
            graphics.drawString(font, line, x, y, MedievalGui.INK_SOFT, false);
            y += 10;
        }
        return y + 4;
    }

    /** A grid of small heads, one per value of a choice; hidden when the race has only one. */
    private int choices(GuiGraphics graphics, String key, String name, int choice, int x, int y, int mouseX, int mouseY) {
        int count = Looks.count(key, look, choice);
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
            if ((choice == STYLE || choice == MOUTH || choice == MARKS || choice == NOSE) && !frog(key)) shown = shown.withChoice(BEARD, 0);
            if (choice == MARKS || choice == EARS) {
                shown = Looks.bareHead(key, shown);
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
            case EARS -> frog(key) ? "eyes" : "ears";
            case ACCESSORY -> "accessory";
            case EYE_SHAPE -> "eyes";
            case BROWS -> "brows";
            case MOUTH -> "mouth";
            default -> "marks";
        };
        String name = Looks.name(key, look, choice, value);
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
        var texture = skins.texture(key, shown);
        float headTop = RaceModelLayers.PIVOTS.get(key)[0][1];
        // FACES describes texels. Centre the preview using the physical height of the head.
        float headHeight = RaceModelLayers.BONE_SIZES.get(key)[1];
        boolean face = choice == EYE_SHAPE || choice == BROWS || choice == MOUTH || choice == MARKS;
        float yaw = face ? 0 : choice == EARS && !shown.breed().bare() ? 50 : 28;
        var breed = Looks.breed(key, shown);
        // Room for the eyes on the heads of the frogs and for the ears of the rabbits.
        float above = breed.bare() ? 3.5F : choice == EARS && breed == Breed.RABBIT ? 8 : face ? 0.75F : 2;
        float below = face ? 0.75F : 5;
        if (choice == STYLE) {
            String cut = Looks.name(key, shown, STYLE, Looks.choice(key, shown, STYLE));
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
            below = switch (Looks.name(key, shown, BEARD, Looks.choice(key, shown, BEARD))) {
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
        int[] swatches = RaceTextures.swatches(key, look.breed(), index);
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

    /** Keep all body controls together, with the race's default proportions in the middle column. */
    private int proportions(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        var shape = look.shape();
        y = steps(g, "build", look.build(), i -> look = look.withBuild(i), x, y, mouseX, mouseY);
        y = steps(g, "stature", look.height(), i -> look = look.withHeight(i), x, y, mouseX, mouseY);
        y = steps(g, "shoulders", shape.shoulders(), i -> look = look.withShape(look.shape().withShoulders(i)), x, y, mouseX, mouseY);
        if (look.female()) {
            y = steps(g, "bust", shape.bust(), i -> look = look.withShape(look.shape().withBust(i)), x, y, mouseX, mouseY);
        }
        y = steps(g, "waist", shape.waist(), i -> look = look.withShape(look.shape().withWaist(i)), x, y, mouseX, mouseY);
        y = steps(g, "hips", shape.hips(), i -> look = look.withShape(look.shape().withHips(i)), x, y, mouseX, mouseY);
        var reset = Component.translatable(KEY + "reset_shape");
        boolean hover = mouseX >= x && mouseX < x + usable() && mouseY >= y && mouseY < y + 15;
        g.fill(x, y, x + usable(), y + 15, hover ? MedievalGui.CRIMSON : MedievalGui.INK_SOFT);
        g.drawString(font, reset, x + (usable() - font.width(reset)) / 2, y + 4, MedievalGui.CREAM, false);
        hits.add(new Hit(x, y, x + usable(), y + 15, () -> look = look.withBuild(BodyShape.CENTRE)
                .withHeight(BodyShape.CENTRE).withShape(BodyShape.DEFAULT), null));
        return y + 18;
    }

    private int steps(GuiGraphics g, String name, int chosen, IntConsumer select, int x, int y, int mouseX, int mouseY) {
        int cell = (usable() - 66 - GAP * STEPS) / (STEPS + 1);
        int start = x + usable() - cell * (STEPS + 1) - GAP * STEPS;
        g.drawString(font, Component.translatable(KEY + name), x, y + 5, MedievalGui.INK, false);
        for (int i = 0; i <= STEPS; i++) {
            int sx = start + i * (cell + GAP);
            boolean hover = mouseX >= sx && mouseX < sx + cell && mouseY >= y && mouseY < y + 18;
            int ink = i == chosen ? MedievalGui.CREAM : MedievalGui.INK;
            g.fill(sx, y, sx + cell, y + 18, i == chosen ? MedievalGui.CRIMSON : hover ? MedievalGui.GOLD : MedievalGui.INK_SOFT);
            if (i != chosen) g.fill(sx + 1, y + 1, sx + cell - 1, y + 17, hover ? 0xFFEFD9AE : 0xFFDCC49A);
            int mid = sx + cell / 2;
            int head = y + ("stature".equals(name) ? 6 - i : 3);
            int width = "build".equals(name) ? 2 + i : 4;
            int shoulders = "shoulders".equals(name) ? 3 + i : width + 1;
            int waist = "waist".equals(name) ? 1 + i : width - 1;
            int hips = "hips".equals(name) ? 2 + i : width;
            if ("bust".equals(name)) {
                // Side view of the jacket, from a flat front to a deeper cut.
                mid -= 1;
                shoulders = waist = hips = 2;
                g.fill(mid + 2, head + 5, mid + 2 + i, head + 8, ink);
            }
            g.fill(mid - 2, head, mid + 2, head + 3, ink);
            g.fill(mid - shoulders, head + 4, mid + shoulders, head + 7, ink);
            g.fill(mid - waist, head + 7, mid + waist, y + 13, ink);
            g.fill(mid - hips, y + 13, mid + hips, y + 16, ink);
            int value = i;
            hits.add(new Hit(sx, y, sx + cell, y + 18, () -> select.accept(value),
                    Component.translatable(KEY + name + "." + value)));
        }
        return y + 20;
    }

    // ---- Background: stats and figure ----

    /** The stats and preview go under the widgets. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        drawStats(graphics);
        drawFigure(graphics);
    }

    /** Height, attributes in two columns, the first skill and what the race is like, in small print to fit under the selectors. */
    private void drawStats(GuiGraphics graphics) {
        int boxLeft = left + 12;
        int boxTop = top + 162;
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
        int line = 10;
        int y = 0;
        var size = Component.translatable(KEY + "height", String.format(Locale.ROOT, "%.2f", race.standingHeight(look.height())));
        graphics.drawString(font, size, 0, y, MedievalGui.INK, false);
        y += line;
        var attributes = RpgAttribute.values();
        int column = (width - 4) / 2;
        for (int i = 0; i < attributes.length; i++) {
            var attribute = attributes[i];
            double amount = RpgAttribute.BASE * race.multiplier(attribute) * archetype.multiplier(attribute);
            String value = String.format(Locale.ROOT, "%.1f", amount);
            int cx = (i % 2) * (column + 4);
            int cy = y + (i / 2) * line;
            int colour = amount > RpgAttribute.BASE + 0.05 ? 0xFF2E6B2A : amount < RpgAttribute.BASE - 0.05 ? MedievalGui.CRIMSON
                    : MedievalGui.INK;
            String label = font.plainSubstrByWidth(Component.translatable(attribute.translationKey()).getString(),
                    column - font.width(value) - 1);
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
            y += line;
        }
        y += 4;
        var trait = Component.translatable(KEY + "trait." + races.get(raceIndex).getPath());
        var power = rpg.medievalrpg.player.character.RacePower.of(races.get(raceIndex));
        if (power != null) trait.append(" ").append(Component.keybind("key.medievalrpg.species")).append(": ").append(power.title()).append(".");
        for (var text : font.split(trait, width)) {
            if (y + line > (boxBottom - boxTop - 5) / small) break;
            graphics.drawString(font, text, 0, y, MedievalGui.INK, false);
            y += line;
        }
        pose.popPose();
    }

    /** The preview camera only affects this panel, never the model or the appearance sent to the server. */
    private void drawFigure(GuiGraphics graphics) {
        int boxLeft = figureLeft();
        int boxRight = figureRight();
        int boxTop = top + 16;
        int boxBottom = top + panelHeight - 12;
        MedievalGui.inset(graphics, boxLeft, boxTop, boxRight - boxLeft, boxBottom - boxTop);
        if (boxRight - boxLeft <= 8 || contentBottom() <= figureTop()) return;
        String key = modelKey();
        var model = model(key);
        model.setLook(look, Looks.outfit(classes.get(classIndex)));
        model.standStill();
        var texture = skins.texture(key, look);

        float height = figureHeight();
        float pixel = height * zoom / MODEL_HEIGHT;
        float centre = figureCentreY() + panY * height;
        graphics.enableScissor(boxLeft + 3, figureTop(), boxRight - 3, contentBottom());
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate((boxLeft + boxRight) / 2F, centre - (MODEL_TOP + MODEL_BOTTOM) / 2 * pixel, 150);
        pose.scale(pixel * 16, pixel * 16, -pixel * 16);
        pose.mulPose(Axis.XP.rotationDegrees(5));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        Lighting.setupForEntityInInventory();
        var buffers = graphics.bufferSource();
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY);
        graphics.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
        graphics.disableScissor();

        var drag = Component.translatable(KEY + "drag");
        var wheel = Component.translatable(KEY + "zoom");
        float scale = Math.min(0.8F, (boxRight - boxLeft - 8F) / Math.max(font.width(drag), font.width(wheel)));
        pose.pushPose();
        pose.translate((boxLeft + boxRight) / 2F, boxTop + 4, 0);
        pose.scale(scale, scale, 1);
        graphics.drawString(font, drag, -font.width(drag) / 2, 0, MedievalGui.INK_SOFT, false);
        graphics.drawString(font, wheel, -font.width(wheel) / 2, 10, MedievalGui.INK_SOFT, false);
        pose.popPose();
    }

    private void label(GuiGraphics graphics, String key, int x, int y, int color) {
        graphics.drawString(font, Component.translatable(KEY + key), x, y, color, false);
    }
}
