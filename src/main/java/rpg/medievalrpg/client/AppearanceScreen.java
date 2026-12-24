package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.client.model.ArmorLooks;
import rpg.medievalrpg.king.RegaliaItems;
import rpg.medievalrpg.networking.RaceLooks;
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
    private static final int FIGURE = 86, CELL = 20;
    private static Tab tab = Tab.CHARACTER;
    private static EquipmentSlot slot = EquipmentSlot.HEAD;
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

    static void select(EquipmentSlot slot) {
        AppearanceScreen.slot = slot;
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
        return pageX() + 28;
    }

    private int columns() {
        return Math.max(1, (pageWidth() - 28 - 6) / CELL);
    }

    private int rows() {
        return Math.max(1, (pageBottom() - 14 - pageTop() - 4) / CELL);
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
        looks = shown.catalogue(slot, RegaliaItems.items());
        scroll = Math.min(scroll, lastScroll());
        var none = button(Component.translatable(KEY + "class_clothes"), pressed -> {
            for (var each : Wardrobe.SLOTS) RaceLooks.choose(each, "");
        }, left + 12, top + panelHeight - 28, 150, 18);
        none.setTooltip(Tooltip.create(Component.translatable(KEY + "class_clothes.tooltip")));
        none.active = !shown.chosen().isEmpty();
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
        if (tab == Tab.WARDROBE) MedievalGui.inset(graphics, gridX() - 3, pageTop(), pageX() + pageWidth() - gridX() + 3, pageBottom() - pageTop() - 14);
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
        int column = Mth.floor((mouseX - gridX()) / CELL), row = Mth.floor((mouseY - pageTop() - 2) / CELL);
        if (column < 0 || column >= columns() || row < 0 || row >= rows()) return -1;
        int index = (row + scroll) * columns() + column;
        return index <= looks.size() ? index : -1;
    }

    private void wardrobe(GuiGraphics graphics, int mouseX, int mouseY) {
        int pointed = pointed(mouseX, mouseY);
        figure(graphics, pointed < 0 ? null : pointed == 0 ? "" : looks.get(pointed - 1));
        ItemStack hovered = ItemStack.EMPTY;
        Component part = null;
        for (int i = 0; i < Wardrobe.SLOTS.size(); i++) {
            var each = Wardrobe.SLOTS.get(i);
            int x = pageX(), y = pageTop() + 2 + i * 26;
            MedievalGui.itemFrame(graphics, x, y);
            if (each == slot) graphics.renderOutline(x - 1, y - 1, 20, 20, MedievalGui.CRIMSON);
            var stack = Wardrobe.stack(shown.shown(each));
            graphics.renderItem(stack.isEmpty() ? new ItemStack(Items.ARMOR_STAND) : stack, x + 1, y + 1);
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) part = Component.translatable(KEY + "slot." + each.getName());
        }
        for (int i = scroll * columns(); i <= looks.size() && i < (scroll + rows()) * columns(); i++) {
            int x = gridX() + i % columns() * CELL, y = pageTop() + 2 + (i / columns() - scroll) * CELL;
            String key = i == 0 ? "" : looks.get(i - 1);
            boolean mine = i == 0 || shown.unlocked().contains(key);
            if (mine) MedievalGui.itemFrame(graphics, x, y);
            var stack = i == 0 ? new ItemStack(Items.ARMOR_STAND) : Wardrobe.stack(key);
            graphics.renderItem(stack, x + 1, y + 1);
            if (!mine) graphics.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), x, y, x + 18, y + 18, 0xB0D8BE92);
            if (key.equals(shown.shown(slot))) graphics.renderOutline(x - 1, y - 1, 20, 20, MedievalGui.CRIMSON);
            if (i == pointed) hovered = stack;
        }
        int most = lastScroll();
        if (most > 0) {
            int x = pageX() + pageWidth() - 5, high = pageBottom() - 14 - pageTop() - 8, bar = Math.max(8, high * rows() / (rows() + most));
            graphics.fill(x, pageTop() + 4, x + 2, pageTop() + 4 + high, 0x40302010);
            int y = pageTop() + 4 + (high - bar) * scroll / most;
            graphics.fill(x, y, x + 2, y + bar, 0xFF94682E);
        }
        long mine = looks.stream().filter(shown.unlocked()::contains).count();
        var note = HudSettings.raceModel() ? Component.translatable(KEY + "count", mine, looks.size()) : Component.translatable(KEY + "own_skin");
        graphics.drawString(font, font.plainSubstrByWidth(note.getString(), pageWidth()), pageX(), pageBottom() - 9,
                HudSettings.raceModel() ? MedievalGui.INK_SOFT : MedievalGui.CRIMSON, false);
        if (part != null) graphics.renderTooltip(font, part, mouseX, mouseY);
        if (pointed == 0) graphics.renderTooltip(font, Component.translatable(KEY + "clothes"), mouseX, mouseY);
        else if (pointed > 0) {
            boolean unlocked = shown.unlocked().contains(looks.get(pointed - 1));
            graphics.renderComponentTooltip(font, List.of(hovered.getHoverName(), Component.translatable(KEY + (unlocked ? "use" : "locked"))
                    .withStyle(unlocked ? net.minecraft.ChatFormatting.GRAY : net.minecraft.ChatFormatting.RED)), mouseX, mouseY);
        }
    }

    /** The player, turned by dragging, wearing {@code tried} on the open slot if there is something under the pointer. */
    private void figure(GuiGraphics graphics, String tried) {
        var player = minecraft.player;
        int x = left + 12, high = pageBottom() - pageTop();
        float body = player.yBodyRot, yaw = player.getYRot(), pitch = player.getXRot(), head = player.yHeadRot, headBefore = player.yHeadRotO;
        player.yBodyRot = 180 + turn;
        player.setYRot(180 + turn);
        player.setXRot(0);
        player.yHeadRot = player.yHeadRotO = 180 + turn;
        ArmorLooks.tryOn(player.getId(), slot, tried);
        graphics.enableScissor(x + 2, pageTop() + 2, x + FIGURE - 2, pageBottom() - 2);
        float scale = player.getScale();
        InventoryScreen.renderEntityInInventory(graphics, x + FIGURE / 2F, pageTop() + high / 2F + 5, Math.min(56, high * .4F) / scale * 1.8F / (player.getBbHeight() / scale),
                new Vector3f(0, player.getBbHeight() / 2, 0), new Quaternionf().rotateZ(Mth.PI).rotateX(-.12F), null, player);
        graphics.disableScissor();
        ArmorLooks.tryOn(player.getId(), slot, null);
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
        for (int i = 0; i < Wardrobe.SLOTS.size(); i++) {
            int y = pageTop() + 2 + i * 26;
            if (mouseX < pageX() || mouseX >= pageX() + 18 || mouseY < y || mouseY >= y + 18) continue;
            slot = Wardrobe.SLOTS.get(i);
            scroll = 0;
            click();
            rebuildWidgets();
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
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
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
        if (AppearanceClient.OPEN.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
