package rpg.medievalrpg.gadget;

import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** The bench: the four pieces the player wears, and beside each one the gadget in it. */
public final class GadgetMenu extends AbstractContainerMenu {
    public static final int WIDTH = 236;
    public static final int HEIGHT = 208;
    /** The pieces from the head down, and where the first of them is. */
    public static final EquipmentSlot[] PIECES = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    public static final int ARMOR_X = 74;
    public static final int GADGET_X = 100;
    public static final int TOP = 26;
    public static final int STEP = 22;
    private static final ResourceLocation[] EMPTY = {InventoryMenu.EMPTY_ARMOR_SLOT_HELMET, InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE,
            InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS, InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS};
    private static final int GADGET_START = PIECES.length;
    private static final int INVENTORY_START = PIECES.length * 2;
    private final ContainerLevelAccess access;
    private final Player player;

    public GadgetMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public GadgetMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(Gadgets.MENU.get(), id);
        this.access = access;
        player = inventory.player;
        for (int i = 0; i < PIECES.length; i++) addSlot(new Worn(inventory, i));
        for (int i = 0; i < PIECES.length; i++) addSlot(new Fitted(i));
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, 37 + i % 9 * 18, 122 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 37 + i * 18, 180));
    }

    public ItemStack worn(int row) {
        return slots.get(row).getItem();
    }

    /** An armour slot of the player, as in the inventory. */
    private static final class Worn extends Slot {
        private final int row;
        private final Player owner;

        Worn(Inventory inventory, int row) {
            super(inventory, 39 - row, ARMOR_X, TOP + row * STEP);
            this.row = row;
            owner = inventory.player;
        }

        @Override
        public void setByPlayer(ItemStack stack, ItemStack before) {
            owner.onEquipItem(PIECES[row], before, stack);
            super.setByPlayer(stack, before);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.canEquip(PIECES[row], owner);
        }

        @Override
        public boolean mayPickup(Player player) {
            return player.isCreative() || !EnchantmentHelper.has(getItem(), EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
        }

        @Override
        public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
            return Pair.of(InventoryMenu.BLOCK_ATLAS, EMPTY[row]);
        }
    }

    /** The gadget of a piece: it is kept in the piece itself, never here, so nothing can be left behind. */
    private final class Fitted extends Slot {
        private final int row;

        Fitted(int row) {
            super(new SimpleContainer(1), 0, GADGET_X, TOP + row * STEP);
            this.row = row;
        }

        @Override
        public ItemStack getItem() {
            var gadget = Gadgets.in(worn(row));
            if (gadget == null) return ItemStack.EMPTY;
            var stack = new ItemStack(Gadgets.item(gadget));
            GadgetStorage.copy(worn(row), stack);
            return stack;
        }

        @Override
        public void set(ItemStack stack) {
            var piece = worn(row);
            if (!(piece.getItem() instanceof ScrapArmorItem)) return;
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
            return worn(row).getItem() instanceof ScrapArmorItem && stack.getItem() instanceof GadgetItem item && item.gadget().slot() == PIECES[row];
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        boolean moved;
        if (index < INVENTORY_START) {
            moved = moveItemStackTo(stack, INVENTORY_START, slots.size(), true);
        } else {
            moved = moveItemStackTo(stack, 0, INVENTORY_START, false);
            int hotbar = INVENTORY_START + 27;
            if (!moved) moved = index < hotbar ? moveItemStackTo(stack, hotbar, slots.size(), false) : moveItemStackTo(stack, INVENTORY_START, hotbar, false);
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY, before);
        else slot.setChanged();
        if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return before;
    }

    public static boolean isGadget(int index) {
        return index >= GADGET_START && index < INVENTORY_START;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, Gadgets.BENCH.get());
    }
}
