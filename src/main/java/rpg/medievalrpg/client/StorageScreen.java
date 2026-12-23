package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.gadget.StorageMenu;

/** The backpack and the pockets of a gnome, over the inventory. */
final class StorageScreen extends AbstractContainerScreen<StorageMenu> {
    StorageScreen(StorageMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = StorageMenu.WIDTH;
        imageHeight = menu.height();
    }

    @Override
    protected void init() {
        super.init();
        topPos = Math.max(9, topPos + 3);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        MedievalGui.window(graphics, font, title, leftPos, topPos, imageWidth, imageHeight);
        for (var section : menu.sections()) {
            graphics.drawString(font, Gadgets.item(section.gadget()).getDescription(), leftPos + StorageMenu.LEFT, topPos + section.y(), MedievalGui.INK, false);
        }
        for (var slot : menu.slots) graphics.blitSprite(MedievalGui.SLOT, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
