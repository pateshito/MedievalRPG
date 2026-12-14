package rpg.medievalrpg.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.inventory.CoinPouchSlot;

@Mixin(InventoryScreen.class)
abstract class InventoryScreenPouchMixin extends AbstractContainerScreen<InventoryMenu> {
    protected InventoryScreenPouchMixin(InventoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "renderBg", at = @At("TAIL"))
    private void medievalrpg$drawPouchSlot(GuiGraphics graphics, float delta, int mouseX, int mouseY, CallbackInfo callback) {
        medievalrpg$slotFrame(graphics, leftPos + CoinPouchSlot.X, topPos + CoinPouchSlot.Y);
        if (!rpg.medievalrpg.accessory.Accessories.external() && !minecraft.player.isCreative()) {
            medievalrpg$slotFrame(graphics, leftPos + rpg.medievalrpg.inventory.BackAccessorySlot.X,
                    topPos + rpg.medievalrpg.inventory.BackAccessorySlot.Y);
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private static void medievalrpg$slotFrame(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
        graphics.fill(x, y, x + 17, y + 17, 0xFFFFFFFF);
        graphics.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
    }
}
