package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.GadgetMenu;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.gadget.ScrapArmorItem;

import java.util.ArrayList;
import java.util.List;

/** The bench of the gnomes: the gnome, the pieces they wear and the gadget of each one. */
final class GadgetScreen extends AbstractContainerScreen<GadgetMenu> {
    private static final String KEY = "gadget.medievalrpg.";
    private static final int TEXT_X = 124;

    GadgetScreen(GadgetMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = GadgetMenu.WIDTH;
        imageHeight = GadgetMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(9, topPos + 3);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        MedievalGui.window(graphics, font, title, x, y, imageWidth, imageHeight);
        MedievalGui.inset(graphics, x + 14, y + 22, 52, 92);
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x + 16, y + 24, x + 64, y + 112, 42, 0.0625F, mouseX, mouseY, minecraft.player);
        for (var slot : menu.slots) graphics.blitSprite(MedievalGui.SLOT, x + slot.x - 1, y + slot.y - 1, 18, 18);
        for (int row = 0; row < GadgetMenu.PIECES.length; row++) {
            var piece = menu.worn(row);
            var gadget = Gadgets.in(piece);
            var text = gadget != null ? Gadgets.item(gadget).getDescription()
                    : Component.translatable(KEY + (piece.getItem() instanceof ScrapArmorItem ? "free" : "needs_scrap"));
            var lines = font.split(text, imageWidth - TEXT_X - 14);
            int top = y + GadgetMenu.TOP + row * GadgetMenu.STEP + (lines.size() > 1 ? -1 : 4);
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                graphics.drawString(font, lines.get(i), x + TEXT_X, top + i * 9, gadget != null ? MedievalGui.INK : MedievalGui.INK_SOFT, false);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        renderTooltip(graphics, mouseX, mouseY);
        if (!menu.getCarried().isEmpty() || hoveredSlot == null || hoveredSlot.hasItem() || !GadgetMenu.isGadget(hoveredSlot.index)) return;
        var slot = GadgetMenu.PIECES[hoveredSlot.index - GadgetMenu.PIECES.length];
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(KEY + "slot." + slot.getName()).withStyle(ChatFormatting.GOLD));
        for (var gadget : Gadget.values()) {
            if (gadget.slot() == slot) lines.add(Component.literal("· ").append(Gadgets.item(gadget).getDescription()).withStyle(ChatFormatting.GRAY));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }
}
