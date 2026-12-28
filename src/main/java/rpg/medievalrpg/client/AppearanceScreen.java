package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import rpg.medievalrpg.arsenal.Arsenal;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.arsenal.Make;
import rpg.medievalrpg.client.gui.ColourField;
import rpg.medievalrpg.client.gui.MedievalEditBox;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.client.model.ArmorLooks;
import rpg.medievalrpg.king.RegaliaItems;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.player.wardrobe.Outfit;
import rpg.medievalrpg.player.wardrobe.Part;
import rpg.medievalrpg.player.wardrobe.Wardrobe;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * How the player looks: with the model of the race or their own skin, how it moves, the armour looks chosen for it, and what
 * the mod draws on the screen. The first two pages change what everybody sees of this player, and never the other players.
 */
public final class AppearanceScreen extends MedievalScreen {
    public enum Tab { CHARACTER, WARDROBE, DISPLAY }

    private static final String KEY = "wardrobe.medievalrpg.";
    /** What the page of the wardrobe is for: to choose looks, to dye them or to keep them together. */
    public enum Mode { LOOKS, DYES, OUTFITS }

    private static final int FIGURE = 86, CELL = 20, PART = 21, PARTS = 6, SWATCH = 14, ROW = 16;
    /** Colours at hand, from the cloth and the metals of the time. */
    private static final int[] SWATCHES = {0xE8E4DA, 0xA9ADB5, 0x5C6068, 0x26242A, 0x7A2A24, 0xB83A2C, 0xC87428, 0xE0B040, 0x6A7A34, 0x2E5A38,
            0x2E7A78, 0x2C4E86, 0x5A8AC0, 0x5A3478, 0xA04A78, 0x6A4630};
    private static Tab tab = Tab.CHARACTER;
    private static Mode mode = Mode.LOOKS;
    private static Part slot = Part.HEAD;
    /** Whether the trims are dyed, and not the plates. */
    private static boolean trims;
    private ColourField colours;
    /** The dye under the pointer while it is being dragged, before the server is told. */
    private Outfit.Dye mixing;
    private MedievalEditBox name;
    private final Screen before;
    private Wardrobe shown = Wardrobe.EMPTY;
    private List<String> looks = List.of();
    private final List<Line> lines = new ArrayList<>();
    private int scroll;
    private float turn = 20;
    private boolean turning;

    /** What is written beside the buttons of the last page. */
    private record Line(Component text, Component value, int y) {}

    public AppearanceScreen(Screen before) {
        super(Component.translatable(KEY + "title"));
        this.before = before;
    }

    static AppearanceScreen at(Tab tab) {
        AppearanceScreen.tab = tab;
        return new AppearanceScreen(null);
    }

    static void select(Part part, Mode mode) {
        slot = part;
        AppearanceScreen.mode = mode;
    }

    // The places of the page, inside the window.

    private int pageTop() {
        return top + 35;
    }

    private int pageBottom() {
        return top + panelHeight - 34;
    }

    private int pageX() {
        return left + 12 + FIGURE + 8;
    }

    private int pageWidth() {
        return left + panelWidth - 12 - pageX();
    }

    private int gridX() {
        return pageX() + 68;
    }

    /** The parts of the body and the sorts of weapon, in three columns. */
    private int partX(Part part) {
        return pageX() + part.ordinal() / PARTS * (CELL + 1);
    }

    private int partY(Part part) {
        return pageTop() + part.ordinal() % PARTS * PART;
    }

    private int gridTop() {
        return pageTop() + 18;
    }

    private int columns() {
        return Math.max(1, (pageWidth() - 68 - 6) / CELL);
    }

    private int rows() {
        return Math.max(1, (pageBottom() - 12 - gridTop() - 4) / CELL);
    }

    private int lastScroll() {
        return Math.max(0, Mth.positiveCeilDiv(looks.size() + 1, columns()) - rows());
    }

    @Override
    protected void init() {
        layout(350, 222);
        lines.clear();
        int width = (panelWidth - 24) / Tab.values().length;
        for (var each : Tab.values()) {
            button(Component.translatable(KEY + "tab." + each.name().toLowerCase(java.util.Locale.ROOT)), pressed -> {
                tab = each;
                scroll = 0;
                rebuildWidgets();
            }, left + 12 + each.ordinal() * width, top + 13, width - 2, 16).tab(each == tab);
        }
        switch (tab) {
            case CHARACTER -> character();
            case WARDROBE -> wardrobe();
            case DISPLAY -> display();
        }
        button(Component.translatable("trade.medievalrpg.close"), pressed -> onClose(), left + panelWidth - 92, top + panelHeight - 28, 80, 18);
    }

    private void character() {
        int half = (pageWidth() - 4) / 2;
        choice(pageTop() + 12, half, HudSettings.RACE_MODEL, HudSettings.raceModel(), "model", true);
        choice(pageTop() + 84, half, HudSettings.MOD_MOTION, HudSettings.modMotion(), "motion", HudSettings.raceModel());
    }

    /** Two buttons, for what the mod does and for what the game does. */
    private void choice(int y, int width, ModConfigSpec.BooleanValue option, boolean mod, String name, boolean available) {
        for (boolean value : new boolean[]{true, false}) {
            var button = button(Component.translatable(KEY + name + (value ? ".mod" : ".game")), pressed -> {
                option.set(value);
                HudSettings.SPEC.save();
                HudSettings.tellServer();
                rebuildWidgets();
            }, pageX() + (value ? 0 : width + 4), y, width, 18).selected(available && value == mod);
            button.active = available && value != mod;
        }
    }

    private void wardrobe() {
        shown = minecraft.player.getData(ModAttachments.WARDROBE);
        looks = shown.catalogue(slot);
        scroll = Math.min(scroll, lastScroll());
        colours = null;
        mixing = null;
        int wide = pageX() + pageWidth() - gridX() + 3, x = gridX() - 3;
        for (var each : Mode.values()) {
            // The longest word has the widest button.
            int width = wide * (each == Mode.DYES ? 26 : 37) / 100;
            button(Component.translatable(KEY + "mode." + each.name().toLowerCase(java.util.Locale.ROOT)), pressed -> {
                mode = each;
                scroll = 0;
                rebuildWidgets();
            }, x, pageTop(), width - 2, 16).selected(each == mode);
            x += width;
        }
        if (mode == Mode.DYES && !slot.weapon()) dyes();
        if (mode == Mode.OUTFITS) outfits();
        var none = button(Component.translatable(KEY + "class_clothes"), pressed -> {
            RaceLooks.wearClassClothes();
        }, left + 12, top + panelHeight - 28, 150, 18);
        none.setTooltip(Tooltip.create(Component.translatable(KEY + "class_clothes.tooltip")));
        none.active = !shown.worn().equals(Outfit.CLASS_CLOTHES);
    }

    private void dyes() {
        int x = gridX() + 2, half = (pageX() + pageWidth() - x - 4) / 2;
        for (boolean value : new boolean[]{false, true}) {
            button(Component.translatable(KEY + (value ? "dye.trims" : "dye.plates")), pressed -> {
                trims = value;
                rebuildWidgets();
            }, x + (value ? half + 2 : 0), gridTop() + 3, half, 16).selected(value == trims);
        }
        int now = trims ? shown.worn().dye(slot).trims() : shown.worn().dye(slot).plates();
        int y = swatchesTop() + 2 * (SWATCH + 1) + 4;
        colours = new ColourField(x, y, 2 * half, Math.max(30, pageBottom() - 17 - y), now == Outfit.Dye.NATURAL ? 0xB83A2C : now);
    }

    private int swatchesTop() {
        return gridTop() + 22;
    }

    /** With {@code rgb} on what is being dyed now. */
    private Outfit.Dye dyed(int rgb) {
        var now = shown.worn().dye(slot);
        return trims ? new Outfit.Dye(now.plates(), rgb) : new Outfit.Dye(rgb, now.trims());
    }

    private void outfits() {
        int right = pageX() + pageWidth(), y = pageBottom() - 32;
        String typed = name == null ? "" : name.getValue();
        name = new MedievalEditBox(font, gridX(), y, right - gridX() - 62, 18, Component.translatable(KEY + "outfit.name"));
        name.setMaxLength(Wardrobe.LONGEST_NAME);
        name.setValue(typed);
        addRenderableWidget(name);
        var save = button(Component.translatable(KEY + "outfit.save"), pressed -> {
            RaceLooks.saveOutfit(name.getValue());
            name.setValue("");
        }, right - 60, y, 58, 18);
        java.util.function.Consumer<String> check = text -> save.active = !text.isBlank() && (shown.saved().size() < Wardrobe.MOST_SAVED
                || shown.saved().stream().anyMatch(each -> each.name().equals(text.strip())));
        name.setResponder(check);
        check.accept(typed);
        for (int i = 0; i < shown.saved().size(); i++) {
            int index = i;
            button(Component.literal("x"), pressed -> RaceLooks.forgetOutfit(index), right - 16, gridTop() + 2 + i * ROW, 14, 14)
                    .setTooltip(Tooltip.create(Component.translatable(KEY + "outfit.forget")));
        }
    }

    /** The saved outfit under the pointer, or -1. */
    private int pointedOutfit(double mouseX, double mouseY) {
        int index = Mth.floor((mouseY - gridTop() - 2) / ROW);
        return mode == Mode.OUTFITS && mouseX >= gridX() && mouseX < pageX() + pageWidth() - 18 && index >= 0 && index < shown.saved().size() ? index : -1;
    }

    /** The swatch under the pointer: 0 for the colour of the armour itself, or one more than its place; -1 for none. */
    private int pointedSwatch(double mouseX, double mouseY) {
        if (colours == null) return -1;
        int column = Mth.floor((mouseX - gridX() - 2) / (SWATCH + 1)), row = Mth.floor((mouseY - swatchesTop()) / (SWATCH + 1));
        return column < 0 || column > 8 || row < 0 || row > 1 || row * 9 + column > SWATCHES.length ? -1 : row * 9 + column;
    }

    private void display() {
        int y = pageTop() + 4;
        y = number(y, HudSettings.SCALE, "hudScale", 5, 50, 150, value -> Component.literal(value + " %"));
        var corners = HudSettings.Corner.values();
        var corner = HudSettings.CORNER.get();
        row(y, "hudCorner", Component.translatable(KEY + "corner." + corner.name().toLowerCase(java.util.Locale.ROOT)),
                step -> set(HudSettings.CORNER, corners[Math.floorMod(corner.ordinal() + step, corners.length)]), true, true);
        y = number(y + 26, HudSettings.MARK_SCALE, "errandMarkScale", 10, 50, 300, value -> Component.literal(value + " %"));
        y = number(y, HudSettings.MARK_DISTANCE, "errandMarkDistance", 8, 8, 64, value -> Component.translatable(KEY + "blocks", value));
        boolean welcome = HudSettings.VILLAGE_WELCOME.get();
        row(y, "villageWelcome", Component.translatable(welcome ? "options.on" : "options.off"), step -> set(HudSettings.VILLAGE_WELCOME, !welcome), true, true);
        boolean music = HudSettings.OWN_MUSIC.get();
        row(y + 26, "ownMusic", Component.translatable(music ? "options.on" : "options.off"), step -> set(HudSettings.OWN_MUSIC, !music), true, true);
    }

    private int number(int y, ModConfigSpec.IntValue option, String name, int step, int least, int most, IntFunction<Component> written) {
        int value = option.get();
        row(y, name, written.apply(value), times -> set(option, Mth.clamp(value + times * step, least, most)), value > least, value < most);
        return y + 26;
    }

    private <T> void set(ModConfigSpec.ConfigValue<T> option, T value) {
        option.set(value);
        HudSettings.SPEC.save();
        rebuildWidgets();
    }

    /** A line with its value between two buttons, for less and for more. */
    private void row(int y, String name, Component value, java.util.function.IntConsumer change, boolean less, boolean more) {
        String key = "medievalrpg.configuration." + name;
        lines.add(new Line(Component.translatable(key), value, y));
        for (int step : new int[]{-1, 1}) {
            var button = button(Component.literal(step < 0 ? "<" : ">"), pressed -> change.accept(step), left + panelWidth - (step < 0 ? 130 : 32), y, 18, 18);
            button.active = step < 0 ? less : more;
            button.setTooltip(Tooltip.create(Component.translatable(key + ".tooltip")));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (tab == Tab.WARDROBE && !minecraft.player.getData(ModAttachments.WARDROBE).equals(shown)) rebuildWidgets();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(before);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.rule(graphics, left + 12, top + 29, panelWidth - 24);
        if (tab == Tab.DISPLAY) {
            for (int i = 0; i < lines.size(); i++) MedievalGui.stripe(graphics, left + 12, lines.get(i).y() - 4, panelWidth - 24, 26, i);
            return;
        }
        MedievalGui.inset(graphics, left + 12, pageTop(), FIGURE, pageBottom() - pageTop());
        if (tab == Tab.WARDROBE) MedievalGui.inset(graphics, gridX() - 3, gridTop(), pageX() + pageWidth() - gridX() + 3, pageBottom() - gridTop() - 12);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        switch (tab) {
            case CHARACTER -> {
                figure(graphics, null);
                explain(graphics, pageTop(), "model", HudSettings.raceModel() ? "mod" : "game");
                explain(graphics, pageTop() + 72, "motion", !HudSettings.raceModel() ? "skin" : HudSettings.modMotion() ? "mod" : "game");
            }
            case WARDROBE -> wardrobe(graphics, mouseX, mouseY);
            case DISPLAY -> {
                for (var line : lines) {
                    MedievalGui.ink(graphics, font, line.text(), left + 18, line.y() + 5);
                    MedievalGui.centered(graphics, font, line.value(), left + panelWidth - 72, line.y() + 5, MedievalGui.INK);
                }
            }
        }
    }

    private void explain(GuiGraphics graphics, int y, String name, String chosen) {
        MedievalGui.ink(graphics, font, Component.translatable(KEY + name), pageX(), y, MedievalGui.CRIMSON);
        write(graphics, Component.translatable(KEY + name + "." + chosen + ".about"), pageX(), y + 34, pageWidth(), 4);
    }

    private void write(GuiGraphics graphics, Component text, int x, int y, int width, int most) {
        for (var line : font.split(text, width)) {
            if (most-- == 0) return;
            graphics.drawString(font, line, x, y, MedievalGui.INK_SOFT, false);
            y += 9;
        }
    }

    /** The place in the grid under the pointer: 0 for the clothes of the class, or one more than a look's; -1 for none. */
    private int pointed(double mouseX, double mouseY) {
        int column = Mth.floor((mouseX - gridX()) / CELL), row = Mth.floor((mouseY - gridTop() - 2) / CELL);
        if (mode != Mode.LOOKS || column < 0 || column >= columns() || row < 0 || row >= rows()) return -1;
        int index = (row + scroll) * columns() + column;
        return index <= looks.size() ? index : -1;
    }

    /** What the figure tries on: whatever is under the pointer. */
    private Outfit onTrial(int mouseX, int mouseY) {
        var worn = shown.worn();
        if (mixing != null) return worn.with(slot, mixing);
        int pointed = pointed(mouseX, mouseY), swatch = pointedSwatch(mouseX, mouseY), saved = pointedOutfit(mouseX, mouseY);
        if (pointed >= 0) return worn.with(slot, pointed == 0 ? "" : looks.get(pointed - 1));
        if (swatch >= 0) return worn.with(slot, dyed(swatch == 0 ? Outfit.Dye.NATURAL : SWATCHES[swatch - 1]));
        return saved >= 0 ? shown.saved().get(saved).outfit() : null;
    }

    private void wardrobe(GuiGraphics graphics, int mouseX, int mouseY) {
        figure(graphics, onTrial(mouseX, mouseY));
        Component part = null;
        for (var each : Part.values()) {
            int x = partX(each), y = partY(each);
            MedievalGui.itemFrame(graphics, x, y);
            if (each == slot) graphics.renderOutline(x - 1, y - 1, 20, 20, MedievalGui.CRIMSON);
            var stack = Wardrobe.stack(shown.shown(each));
            graphics.renderItem(stack.isEmpty() ? plain(each) : stack, x + 1, y + 1);
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) part = Component.translatable(KEY + "slot." + each.getSerializedName());
        }
        Component note = null;
        switch (mode) {
            case LOOKS -> {
                grid(graphics, mouseX, mouseY);
                long mine = looks.stream().filter(shown.unlocked()::contains).count();
                note = Component.translatable(KEY + "count", mine, looks.size());
            }
            case DYES -> {
                if (colours == null) write(graphics, Component.translatable(KEY + "dye.weapon"), gridX() + 4, gridTop() + 6, pageX() + pageWidth() - gridX() - 8, 4);
                else {
                    colours.render(graphics);
                    int now = trims ? shown.worn().dye(slot).trims() : shown.worn().dye(slot).plates();
                    for (int i = 0; i <= SWATCHES.length; i++) {
                        int x = gridX() + 2 + i % 9 * (SWATCH + 1), y = swatchesTop() + i / 9 * (SWATCH + 1), rgb = i == 0 ? Outfit.Dye.NATURAL : SWATCHES[i - 1];
                        graphics.fill(x, y, x + SWATCH, y + SWATCH, i == 0 ? 0xFFF1E2BE : 0xFF000000 | rgb);
                        if (i == 0) for (int k = 2; k < SWATCH - 2; k++) graphics.fill(x + k, y + SWATCH - 1 - k, x + k + 1, y + SWATCH - k, MedievalGui.CRIMSON);
                        graphics.renderOutline(x, y, SWATCH, SWATCH, rgb == now ? MedievalGui.CRIMSON : 0xFF6B4A2C);
                    }
                    if (pointedSwatch(mouseX, mouseY) == 0) part = Component.translatable(KEY + "dye.natural");
                }
                note = Component.translatable(KEY + (!slot.weapon() && shown.shown(slot).isEmpty() ? "dye.none" : "dye.note"));
            }
            case OUTFITS -> {
                if (name.getValue().isEmpty() && !name.isFocused()) MedievalGui.ink(graphics, font, name.getMessage(), gridX() + 6, pageBottom() - 27, 0xFFA58A66);
                int pointed = pointedOutfit(mouseX, mouseY);
                if (shown.saved().isEmpty()) write(graphics, Component.translatable(KEY + "outfit.empty"), gridX() + 4, gridTop() + 6, pageX() + pageWidth() - gridX() - 8, 5);
                for (int i = 0; i < shown.saved().size(); i++) {
                    var each = shown.saved().get(i);
                    int y = gridTop() + 2 + i * ROW;
                    if (i == pointed) graphics.fill(gridX() - 1, y, pageX() + pageWidth() - 18, y + ROW - 1, 0x30805020);
                    MedievalGui.ink(graphics, font, Component.literal(each.name()), gridX() + 4, y + 4, each.outfit().equals(shown.worn()) ? MedievalGui.CRIMSON : MedievalGui.INK);
                }
                note = Component.translatable(KEY + "outfit.count", shown.saved().size(), Wardrobe.MOST_SAVED);
            }
        }
        if (!HudSettings.raceModel() && !slot.weapon()) note = Component.translatable(KEY + "own_skin");
        graphics.drawString(font, font.plainSubstrByWidth(note.getString(), pageX() + pageWidth() - gridX()), gridX(), pageBottom() - 8,
                HudSettings.raceModel() || slot.weapon() ? MedievalGui.INK_SOFT : MedievalGui.CRIMSON, false);
        if (part != null) graphics.renderTooltip(font, part, mouseX, mouseY);
        int pointed = pointed(mouseX, mouseY);
        if (pointed == 0) graphics.renderTooltip(font, Component.translatable(KEY + (slot.weapon() ? "real_weapon" : "clothes")), mouseX, mouseY);
        else if (pointed > 0) {
            String key = looks.get(pointed - 1);
            boolean unlocked = shown.unlocked().contains(key);
            String told = unlocked ? "use" : RegaliaItems.items().contains(Wardrobe.stack(key).getItem()) ? "locked.royal" : rpg.medievalrpg.stronghold.LordArmor.items().contains(Wardrobe.stack(key).getItem()) ? "locked.lord" : slot.weapon() ? "locked.weapon" : "locked";
            graphics.renderComponentTooltip(font, List.of(Wardrobe.stack(key).getHoverName(), Component.translatable(KEY + told)
                    .withStyle(unlocked ? net.minecraft.ChatFormatting.GRAY : net.minecraft.ChatFormatting.RED)), mouseX, mouseY);
        }
    }

    /** The sort of weapon of the mod that a part is for, or null. */
    private static Kind sort(Part part) {
        for (var kind : Kind.values()) if (kind.name().equals(part.name())) return kind;
        return null;
    }

    /** What stands for a part without a look. */
    private static ItemStack plain(Part part) {
        var sort = sort(part);
        if (sort != null) return new ItemStack(Arsenal.item(sort, Make.IRON));
        return new ItemStack(switch (part) {
            case SWORD -> Items.WOODEN_SWORD;
            case AXE -> Items.WOODEN_AXE;
            case MACE -> Items.HEAVY_CORE;
            default -> Items.ARMOR_STAND;
        });
    }

    private void grid(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int i = scroll * columns(); i <= looks.size() && i < (scroll + rows()) * columns(); i++) {
            int x = gridX() + i % columns() * CELL, y = gridTop() + 2 + (i / columns() - scroll) * CELL;
            String key = i == 0 ? "" : looks.get(i - 1);
            boolean mine = i == 0 || shown.unlocked().contains(key);
            if (mine) MedievalGui.itemFrame(graphics, x, y);
            graphics.renderItem(i == 0 ? plain(slot) : Wardrobe.stack(key), x + 1, y + 1);
            if (!mine) graphics.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), x, y, x + 18, y + 18, 0xB0D8BE92);
            if (key.equals(shown.shown(slot))) graphics.renderOutline(x - 1, y - 1, 20, 20, MedievalGui.CRIMSON);
        }
        int most = lastScroll();
        if (most > 0) {
            int x = pageX() + pageWidth() - 5, high = pageBottom() - 12 - gridTop() - 8, bar = Math.max(8, high * rows() / (rows() + most));
            graphics.fill(x, gridTop() + 4, x + 2, gridTop() + 4 + high, 0x40302010);
            int y = gridTop() + 4 + (high - bar) * scroll / most;
            graphics.fill(x, y, x + 2, y + bar, 0xFF94682E);
        }
    }

    /** The player, turned by dragging, wearing {@code tried} if there is something under the pointer, with a weapon of the open sort. */
    private void figure(GuiGraphics graphics, Outfit tried) {
        var player = minecraft.player;
        var inventory = player.getInventory();
        var held = inventory.getSelected();
        boolean lend = tab == Tab.WARDROBE && slot.weapon() && Part.of(held) != slot;
        if (lend) inventory.items.set(inventory.selected, new ItemStack(sort(slot) != null ? Arsenal.item(sort(slot), Make.IRON) : slot == Part.SWORD ? Items.IRON_SWORD : slot == Part.AXE ? Items.IRON_AXE : Items.MACE));
        int x = left + 12, high = pageBottom() - pageTop();
        float body = player.yBodyRot, yaw = player.getYRot(), pitch = player.getXRot(), head = player.yHeadRot, headBefore = player.yHeadRotO;
        player.yBodyRot = 180 + turn;
        player.setYRot(180 + turn);
        player.setXRot(0);
        player.yHeadRot = player.yHeadRotO = 180 + turn;
        ArmorLooks.tryOn(player.getId(), tried);
        graphics.enableScissor(x + 2, pageTop() + 2, x + FIGURE - 2, pageBottom() - 2);
        float scale = player.getScale();
        InventoryScreen.renderEntityInInventory(graphics, x + FIGURE / 2F, pageTop() + high / 2F + 5, Math.min(56, high * .4F) / scale * 1.8F / (player.getBbHeight() / scale),
                new Vector3f(0, player.getBbHeight() / 2, 0), new Quaternionf().rotateZ(Mth.PI).rotateX(-.12F), null, player);
        graphics.disableScissor();
        ArmorLooks.tryOn(player.getId(), null);
        if (lend) inventory.items.set(inventory.selected, held);
        player.yBodyRot = body;
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yHeadRot = head;
        player.yHeadRotO = headBefore;
    }

    private boolean overFigure(double mouseX, double mouseY) {
        return tab != Tab.DISPLAY && mouseX >= left + 12 && mouseX < left + 12 + FIGURE && mouseY >= pageTop() && mouseY < pageBottom();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        turning = overFigure(mouseX, mouseY);
        if (turning) return true;
        if (tab != Tab.WARDROBE) return false;
        for (var each : Part.values()) {
            int x = partX(each), y = partY(each);
            if (mouseX < x || mouseX >= x + 18 || mouseY < y || mouseY >= y + 18) continue;
            slot = each;
            scroll = 0;
            click();
            rebuildWidgets();
            return true;
        }
        int swatch = pointedSwatch(mouseX, mouseY), saved = pointedOutfit(mouseX, mouseY);
        if (swatch >= 0) {
            click();
            RaceLooks.dye(slot, dyed(swatch == 0 ? Outfit.Dye.NATURAL : SWATCHES[swatch - 1]));
            return true;
        }
        if (saved >= 0) {
            click();
            RaceLooks.wearOutfit(saved);
            return true;
        }
        if (colours != null && colours.press(mouseX, mouseY)) {
            mixing = dyed(colours.rgb());
            return true;
        }
        int pointed = pointed(mouseX, mouseY);
        if (pointed < 0) return false;
        String key = pointed == 0 ? "" : looks.get(pointed - 1);
        if (pointed > 0 && !shown.unlocked().contains(key)) return true;
        click();
        RaceLooks.choose(slot, key);
        return true;
    }

    private void click() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        turning = false;
        if (colours != null && colours.release()) {
            RaceLooks.dye(slot, mixing);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (colours != null && colours.drag(mouseX, mouseY)) {
            mixing = dyed(colours.rgb());
            return true;
        }
        if (!turning) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        turn += (float) dragX * 2;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (tab != Tab.WARDROBE) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, lastScroll());
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (AppearanceClient.OPEN.matches(key, scan) && !(getFocused() instanceof MedievalEditBox)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
