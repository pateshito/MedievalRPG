package rpg.medievalrpg.inventory;

import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.accessory.Accessories;
import rpg.medievalrpg.registry.ModAttachments;

/** Built-in back accessory slot, used when no accessories mod is installed. */
public final class BackAccessorySlot extends Slot {
    public static final int X = 77;
    public static final int Y = 44;
    private static final ResourceLocation EMPTY_ICON = ResourceLocation.parse("medievalrpg:item/empty_back_slot");
    private final Player owner;

    public BackAccessorySlot(Player owner) {
        super(new SimpleContainer(1), 0, X, Y);
        this.owner = owner;
    }

    @Override
    public ItemStack getItem() {
        return owner.getData(ModAttachments.EQUIPPED_BACK);
    }

    @Override
    public void set(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() == 1 && Accessories.fitsBack(stack)) {
            owner.setData(ModAttachments.EQUIPPED_BACK, stack);
        }
    }

    @Override
    public ItemStack remove(int count) {
        if (count <= 0) {
            return ItemStack.EMPTY;
        }
        var stack = getItem();
        set(ItemStack.EMPTY);
        return stack;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return isActive() && Accessories.fitsBack(stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        return isActive() && player == owner;
    }

    @Override
    public boolean isActive() {
        return !owner.isCreative() && !Accessories.external();
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
        return Pair.of(InventoryMenu.BLOCK_ATLAS, EMPTY_ICON);
    }
}
