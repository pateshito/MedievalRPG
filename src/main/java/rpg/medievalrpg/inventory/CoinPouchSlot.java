package rpg.medievalrpg.inventory;

import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.item.CoinPouchItem;
import rpg.medievalrpg.registry.ModAttachments;

public final class CoinPouchSlot extends Slot {
    public static final int X = 131;
    public static final int Y = 62;
    private static final ResourceLocation EMPTY_ICON = ResourceLocation.parse("medievalrpg:item/empty_coin_pouch_slot");
    private final Player owner;

    public CoinPouchSlot(Player owner) {
        super(new SimpleContainer(1), 0, X, Y);
        this.owner = owner;
    }

    @Override
    public ItemStack getItem() {
        return owner.getData(ModAttachments.EQUIPPED_POUCH);
    }

    @Override
    public void set(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() == 1 && stack.getItem() instanceof CoinPouchItem) {
            owner.setData(ModAttachments.EQUIPPED_POUCH, stack);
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
        return isActive() && stack.getItem() instanceof CoinPouchItem;
    }

    @Override
    public boolean mayPickup(Player player) {
        return isActive() && player == owner;
    }

    @Override
    public boolean isActive() {
        return !owner.isCreative();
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
