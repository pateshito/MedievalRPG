package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.bench.BenchMenu;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.GadgetMenu;
import rpg.medievalrpg.gadget.Gadgets;

import java.util.ArrayList;
import java.util.List;

/** The bench of the gnomes: the gadget of each piece. */
final class GadgetScreen extends BenchScreen<GadgetMenu> {
    private static final String GADGET = "gadget.medievalrpg.";
    private static final int TEXT_X = BenchMenu.WORK_X + 22;

    GadgetScreen(GadgetMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "gnome");
    }

    @Override
    protected void headings(GuiGraphics graphics, int x, int y) {
        MedievalGui.ink(graphics, font, text("fitted"), x + BenchMenu.WORK_X, y, MedievalGui.CRIMSON);
    }

    @Override
    protected void details(GuiGraphics graphics, int row, ItemStack piece, int x, int y) {
        var gadget = Gadgets.in(piece);
        var name = gadget != null ? Gadgets.item(gadget).getDescription() : Component.translatable(GADGET + "free");
        var lines = font.split(name, imageWidth - TEXT_X - 12);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), x + TEXT_X, y + (lines.size() > 1 ? i * 9 - 1 : 4), gadget != null ? MedievalGui.INK : MedievalGui.INK_SOFT, false);
        }
    }

    @Override
    protected int used() {
        int used = 0;
        for (int row = 0; row < menu.rows(); row++) if (Gadgets.in(menu.piece(row)) != null) used++;
        return used;
    }

    @Override
    protected int limit() {
        return menu.rows();
    }

    @Override
    protected List<Component> meaning() {
        return List.of(text("used", used(), limit()));
    }

    @Override
    protected List<Component> about(Slot slot, ItemStack carried) {
        if (slot.hasItem()) return carried.isEmpty() ? getTooltipFromContainerItem(slot.getItem()) : List.of();
        var piece = GadgetMenu.PIECES[((BenchMenu.Work) slot).row()];
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable(GADGET + "slot." + piece.getName()).withStyle(ChatFormatting.GOLD));
        for (var gadget : Gadget.values()) {
            if (gadget.slot() == piece && !gadget.old()) lines.add(Component.literal("· ").append(Gadgets.item(gadget).getDescription()).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }
}
