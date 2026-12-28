package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.arsenal.Arsenal;
import rpg.medievalrpg.arsenal.Forging;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.arsenal.Make;
import rpg.medievalrpg.arsenal.WeaponTableMenu;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The table of the weapons: the sorts and the metals on the left and, for the chosen one, a row for each part and another for the weapon. */
public final class WeaponTableScreen extends AbstractContainerScreen<WeaponTableMenu> {
    private static final int LEFT = 14, KINDS_Y = 21, MAKES_Y = 97, CELL = 18, COLUMNS = 5;
    private static final int ROWS_X = 112, ROWS_Y = 34, ROW = 20, BUTTON = 40;
    private static final int CHOSEN = 0x90D5A85E, HAVE = 0xFFFFFFFF, LACK = 0xFFFF6B5E, SHADE = 0xB0C9B48A;
    private static final List<Make> MAKES = Arrays.stream(Make.values()).filter(Forging::here).toList();
    private static final Component AT_LEAST = Component.translatable("arsenal.medievalrpg.table.at_least").withStyle(ChatFormatting.RED);
    /** What was last looked at, for the next time the table is opened. */
    private static Kind kind = Kind.DAGGER;
    private static Make make = Make.IRON;

    private final List<MedievalButton> buttons = new ArrayList<>();
    private List<Forging.Work> works = List.of();

    WeaponTableScreen(WeaponTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WeaponTableMenu.WIDTH;
        imageHeight = WeaponTableMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(9, topPos + 3);
        choose(kind, make);
    }

    /** The sort as it is of the chosen metal or, if it does not come in it, of the first it does. */
    private static ItemStack sample(Kind sort) {
        return new ItemStack(Arsenal.item(sort, sort.comesIn(make) ? make : Kind.LEAST));
    }

    void choose(Kind sort, Make metal) {
        kind = sort;
        make = metal;
        works = Forging.works(kind, make);
        buttons.forEach(this::removeWidget);
        buttons.clear();
        for (int i = 0; i < works.size(); i++) {
            int step = i;
            buttons.add(addRenderableWidget(MedievalButton.create(Component.translatable("arsenal.medievalrpg.table.make"),
                    button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, WeaponTableMenu.button(kind, make, step)),
                    leftPos + imageWidth - 13 - BUTTON, topPos + ROWS_Y + i * ROW + 1, BUTTON, 16)));
        }
        containerTick();
    }

    @Override
    protected void containerTick() {
        for (int i = 0; i < buttons.size(); i++) buttons.get(i).active = works.get(i).possible(minecraft.player);
    }

    private static ItemStack icon(Make metal) {
        return metal.tier.getRepairIngredient().getItems()[0];
    }

    private void cell(GuiGraphics graphics, ItemStack stack, int x, int y, boolean chosen) {
        graphics.blitSprite(MedievalGui.SLOT, x, y, CELL, CELL);
        if (chosen) graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, CHOSEN);
        graphics.renderItem(stack, x + 1, y + 1);
    }

    /** Over what does not go with the choice. */
    private static void shade(GuiGraphics graphics, int x, int y) {
        graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 200, SHADE);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        MedievalGui.window(graphics, font, title, x, y, imageWidth, imageHeight);
        for (var sort : Kind.values()) {
            int left = x + LEFT + sort.ordinal() % COLUMNS * CELL, top = y + KINDS_Y + sort.ordinal() / COLUMNS * CELL;
            cell(graphics, sample(sort), left, top, sort == kind);
            if (!sort.comesIn(make)) shade(graphics, left, top);
        }
        for (int i = 0; i < MAKES.size(); i++) {
            int left = x + LEFT + i % COLUMNS * CELL, top = y + MAKES_Y + i / COLUMNS * CELL;
            cell(graphics, icon(MAKES.get(i)), left, top, MAKES.get(i) == make);
            if (!kind.comesIn(MAKES.get(i))) shade(graphics, left, top);
        }

        MedievalGui.centered(graphics, font, Arsenal.item(kind, make).getDescription(), x + (ROWS_X + imageWidth - 12) / 2, y + KINDS_Y + 2, MedievalGui.CRIMSON);
        for (int i = 0; i < works.size(); i++) {
            int top = y + ROWS_Y + i * ROW;
            MedievalGui.stripe(graphics, x + ROWS_X - 2, top - 1, imageWidth - ROWS_X - 9, ROW, i);
            var work = works.get(i);
            cell(graphics, work.result(), x + ROWS_X, top, i == works.size() - 1);
            graphics.renderItemDecorations(font, work.result(), x + ROWS_X + 1, top + 1);
            for (int n = 0; n < work.needs().size(); n++) {
                var need = work.needs().get(n);
                int at = needX(n);
                graphics.renderItem(shown(need), x + at, top + 1);
                boolean enough = minecraft.player.hasInfiniteMaterials() || need.carried(minecraft.player) >= need.count();
                var count = String.valueOf(need.count());
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.drawString(font, count, x + at + 17 - font.width(count), top + 10, enough ? HAVE : LACK);
                graphics.pose().popPose();
            }
        }
        for (var slot : menu.slots) graphics.blitSprite(MedievalGui.SLOT, x + slot.x - 1, y + slot.y - 1, 18, 18);
    }

    private static int needX(int n) {
        return ROWS_X + 22 + n * 17;
    }

    /** Of what may be several things, one after another. */
    private static ItemStack shown(Forging.Need need) {
        var all = need.what().getItems();
        return all.length == 0 ? ItemStack.EMPTY : all[(int) (net.minecraft.Util.getMillis() / 1_000 % all.length)];
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    /** Which cell of a grid is under the mouse, or -1. */
    private int cell(double mouseX, double mouseY, int top, int cells) {
        double x = mouseX - leftPos - LEFT, y = mouseY - topPos - top;
        if (x < 0 || y < 0 || x >= COLUMNS * CELL) return -1;
        int at = (int) (y / CELL) * COLUMNS + (int) (x / CELL);
        return at < cells ? at : -1;
    }

    /** A thing the table shows, apart from what the player carries, and where on the screen. */
    public record Seen(ItemStack stack, Rect2i area) {}

    /** What is under the mouse, or null. */
    @Nullable
    public Seen seen(double mouseX, double mouseY) {
        int sort = cell(mouseX, mouseY, KINDS_Y, Kind.values().length), metal = cell(mouseX, mouseY, MAKES_Y, MAKES.size());
        if (sort >= 0) return seen(sample(Kind.values()[sort]), LEFT + 1 + sort % COLUMNS * CELL, KINDS_Y + 1 + sort / COLUMNS * CELL);
        if (metal >= 0) return seen(icon(MAKES.get(metal)), LEFT + 1 + metal % COLUMNS * CELL, MAKES_Y + 1 + metal / COLUMNS * CELL);
        for (int i = 0; i < works.size(); i++) {
            int top = ROWS_Y + i * ROW + 1;
            if (isHovering(ROWS_X + 1, top, 16, 16, mouseX, mouseY)) return seen(works.get(i).result(), ROWS_X + 1, top);
            for (int n = 0; n < works.get(i).needs().size(); n++) {
                if (isHovering(needX(n), top, 16, 16, mouseX, mouseY)) return seen(shown(works.get(i).needs().get(n)), needX(n), top);
            }
        }
        return null;
    }

    private Seen seen(ItemStack stack, int x, int y) {
        return new Seen(stack, new Rect2i(leftPos + x, topPos + y, 16, 16));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int sort = cell(mouseX, mouseY, KINDS_Y, Kind.values().length), metal = cell(mouseX, mouseY, MAKES_Y, MAKES.size());
        if (sort < 0 && metal < 0) return super.mouseClicked(mouseX, mouseY, button);
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1));
        // What was just chosen stays, and the other gives way.
        if (sort >= 0) choose(Kind.values()[sort], Kind.values()[sort].comesIn(make) ? make : Kind.LEAST);
        else choose(kind.comesIn(MAKES.get(metal)) ? kind : Kind.DAGGER, MAKES.get(metal));
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        int sort = cell(mouseX, mouseY, KINDS_Y, Kind.values().length), metal = cell(mouseX, mouseY, MAKES_Y, MAKES.size());
        if (sort >= 0) {
            var stack = sample(Kind.values()[sort]);
            if (Kind.values()[sort].comesIn(make)) graphics.renderTooltip(font, stack, mouseX, mouseY);
            else graphics.renderComponentTooltip(font, List.of(stack.getHoverName(), AT_LEAST), mouseX, mouseY);
        } else if (metal >= 0) {
            var name = icon(MAKES.get(metal)).getHoverName();
            graphics.renderComponentTooltip(font, kind.comesIn(MAKES.get(metal)) ? List.of(name) : List.of(name, AT_LEAST), mouseX, mouseY);
        } else if (!needs(graphics, mouseX, mouseY)) {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    private boolean needs(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int i = 0; i < works.size(); i++) {
            int top = ROWS_Y + i * ROW;
            if (isHovering(ROWS_X + 1, top + 1, 16, 16, mouseX, mouseY)) {
                graphics.renderTooltip(font, works.get(i).result(), mouseX, mouseY);
                return true;
            }
            for (int n = 0; n < works.get(i).needs().size(); n++) {
                if (!isHovering(needX(n), top + 1, 16, 16, mouseX, mouseY)) continue;
                var need = works.get(i).needs().get(n);
                int carried = need.carried(minecraft.player);
                graphics.renderComponentTooltip(font, List.of(shown(need).getHoverName(),
                        Component.translatable("arsenal.medievalrpg.table.carried", carried, need.count()).withStyle(carried >= need.count() ? ChatFormatting.GREEN : ChatFormatting.RED)), mouseX, mouseY);
                return true;
            }
        }
        return false;
    }
}
