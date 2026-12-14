package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.inventory.CoinPouchSlot;
import rpg.medievalrpg.inventory.BackAccessorySlot;
import rpg.medievalrpg.item.CoinPouchItem;

@Mixin(InventoryMenu.class)
abstract class InventoryMenuPouchMixin extends AbstractContainerMenu {
    @Unique
    private CoinPouchSlot medievalrpg$pouchSlot;
    @Unique
    private BackAccessorySlot medievalrpg$backSlot;

    protected InventoryMenuPouchMixin() {
        super(null, 0);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void medievalrpg$addPouchSlot(Inventory inventory, boolean active, Player owner, CallbackInfo callback) {
        medievalrpg$pouchSlot = new CoinPouchSlot(owner);
        addSlot(medievalrpg$pouchSlot);
        medievalrpg$backSlot = new BackAccessorySlot(owner);
        addSlot(medievalrpg$backSlot);
    }

    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$shiftClickPouch(Player player, int index, CallbackInfoReturnable<ItemStack> callback) {
        var source = slots.get(index);
        var held = source.getItem();
        if (source == medievalrpg$pouchSlot || source == medievalrpg$backSlot) {
            if (!source.mayPickup(player) || held.isEmpty()) {
                callback.setReturnValue(ItemStack.EMPTY);
                return;
            }
            // Work on a copy because the equipped attachment is the authoritative item.
            var remaining = held.copy();
            if (moveItemStackTo(remaining, InventoryMenu.INV_SLOT_START, InventoryMenu.USE_ROW_SLOT_END, false)) {
                source.setByPlayer(remaining, held);
                callback.setReturnValue(held);
            } else {
                callback.setReturnValue(ItemStack.EMPTY);
            }
        } else if (index >= InventoryMenu.INV_SLOT_START && index < InventoryMenu.USE_ROW_SLOT_END
                && held.getItem() instanceof CoinPouchItem && medievalrpg$pouchSlot.mayPlace(held)
                && !medievalrpg$pouchSlot.hasItem()) {
            var original = held.copy();
            medievalrpg$pouchSlot.setByPlayer(held.split(1));
            if (held.isEmpty()) {
                source.setByPlayer(ItemStack.EMPTY, original);
            } else {
                source.setChanged();
            }
            callback.setReturnValue(original);
        } else if (index >= InventoryMenu.INV_SLOT_START && index < InventoryMenu.USE_ROW_SLOT_END
                && medievalrpg$backSlot.mayPlace(held) && !medievalrpg$backSlot.hasItem()) {
            var original = held.copy();
            medievalrpg$backSlot.setByPlayer(held.split(1));
            if (held.isEmpty()) {
                source.setByPlayer(ItemStack.EMPTY, original);
            } else {
                source.setChanged();
            }
            callback.setReturnValue(original);
        }
    }
}
