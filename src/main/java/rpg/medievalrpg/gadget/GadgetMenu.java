package rpg.medievalrpg.gadget;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.bench.BenchMenu;

/** The bench of the gnomes: beside each piece of scrap armour, the gadget in it. */
public final class GadgetMenu extends BenchMenu {
    private static final ResourceLocation EMPTY = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "item/empty_slot_gadget");

    public GadgetMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public GadgetMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(Gadgets.MENU.get(), id, inventory, access, PIECES.length);
        for (int i = 0; i < PIECES.length; i++) addSlot(new Fitted(i));
        addInventory(inventory);
    }

    @Override
    public boolean takes(ItemStack piece) {
        return piece.getItem() instanceof ScrapArmorItem;
    }

    @Override
    protected Block block() {
        return Gadgets.BENCH.get();
    }

    private final class Fitted extends Work {
        Fitted(int row) {
            super(row, WORK_X, EMPTY);
        }

        @Override
        public ItemStack getItem() {
            var gadget = Gadgets.in(piece());
            if (gadget == null) return ItemStack.EMPTY;
            var stack = new ItemStack(Gadgets.item(gadget));
            GadgetStorage.copy(piece(), stack);
            return stack;
        }

        @Override
        public void set(ItemStack stack) {
            var piece = piece();
            if (!takes(piece)) return;
            GadgetStorage.copy(stack, piece);
            if (stack.getItem() instanceof GadgetItem item && item.gadget().slot() == PIECES[row]) piece.set(Gadgets.FITTED.get(), item.gadget());
            else piece.remove(Gadgets.FITTED.get());
        }

        @Override
        public void setByPlayer(ItemStack stack, ItemStack before) {
            super.setByPlayer(stack, before);
            if (!player.level().isClientSide()) {
                player.level().playSound(null, player.blockPosition(), stack.isEmpty() ? SoundEvents.CHAIN_BREAK : SoundEvents.SMITHING_TABLE_USE,
                        SoundSource.BLOCKS, 0.7F, 1.2F);
                if (!stack.isEmpty() && player instanceof net.minecraft.server.level.ServerPlayer gnome) rpg.medievalrpg.player.Milestones.grant(gnome, "gnome_gadget");
            }
        }

        @Override
        public ItemStack remove(int amount) {
            var gadget = getItem();
            if (amount <= 0) return ItemStack.EMPTY;
            set(ItemStack.EMPTY);
            return gadget;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return takes(piece()) && stack.getItem() instanceof GadgetItem item && item.gadget().slot() == PIECES[row];
        }
    }
}
