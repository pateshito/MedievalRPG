package rpg.medievalrpg.bench;

import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;

/**
 * The bench of a race, the same for all: a row for each piece the player wears and, beside it, slots for what goes in that
 * piece. Each race adds its own slots; what is put in them is kept in the piece itself.
 */
public abstract class BenchMenu extends AbstractContainerMenu {
    public static final int WIDTH = 256;
    /** Where the pieces are, and the first of the slots beside them. */
    public static final int PIECE_X = 74, WORK_X = 100, TOP = 34, STEP = 19;
    /** The pieces from the head down; a race may have more rows after them. */
    public static final EquipmentSlot[] PIECES = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final ResourceLocation[] EMPTY = {InventoryMenu.EMPTY_ARMOR_SLOT_HELMET, InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE,
            InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS, InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS};
    protected final Player player;
    protected final ContainerLevelAccess access;
    private final int rows;
    private int inventoryStart;

    protected BenchMenu(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access, int rows) {
        super(type, id);
        this.access = access;
        this.rows = rows;
        player = inventory.player;
        for (int i = 0; i < PIECES.length; i++) addSlot(new Worn(inventory, i));
    }

    /** To call after adding the slots of the race. */
    protected final void addInventory(Inventory inventory) {
        inventoryStart = slots.size();
        int left = (WIDTH - 160) / 2, top = bottom() + 15;
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, left + i % 9 * 18, top + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, left + i * 18, top + 57));
    }

    public final int rows() {
        return rows;
    }

    /** The height at which the rows end. */
    public final int bottom() {
        return TOP + rows * STEP;
    }

    public final int height() {
        return bottom() + 15 + 57 + 28;
    }

    /** The piece of a row: in the order of {@link #PIECES} and then those of the race. */
    public final ItemStack piece(int row) {
        return slots.get(row).getItem();
    }

    /** Whether something can be put in {@code piece} here. */
    public abstract boolean takes(ItemStack piece);

    protected abstract Block block();

    /** How many slots, from the first, are filled with a quick move from the inventory. */
    protected int quick() {
        return inventoryStart;
    }

    public final boolean isWork(Slot slot) {
        return slot instanceof Work;
    }

    /** An armour slot of the player, as in the inventory. */
    private static final class Worn extends Slot {
        private final int row;
        private final Player owner;

        Worn(Inventory inventory, int row) {
            super(inventory, 39 - row, PIECE_X, TOP + row * STEP);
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

    /** A slot beside a piece. It keeps nothing: it shows and changes what the piece has, so nothing can be left behind. */
    public abstract class Work extends Slot {
        protected final int row;
        private final ResourceLocation icon;

        protected Work(int row, int x, ResourceLocation icon) {
            super(new SimpleContainer(1), 0, x, TOP + row * STEP);
            this.row = row;
            this.icon = icon;
        }

        public final int row() {
            return row;
        }

        protected final ItemStack piece() {
            return BenchMenu.this.piece(row);
        }

        @Override
        public abstract ItemStack getItem();

        /** There is nothing to fill beside a piece of another kind. */
        @Override
        public boolean isActive() {
            return takes(piece());
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
            return Pair.of(InventoryMenu.BLOCK_ATLAS, icon);
        }
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !isWork(slot);
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return !isWork(slot);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        boolean moved;
        if (index < inventoryStart) {
            moved = moveItemStackTo(stack, inventoryStart, slots.size(), true);
        } else {
            moved = moveItemStackTo(stack, 0, quick(), false);
            int hotbar = inventoryStart + 27;
            if (!moved) moved = index < hotbar ? moveItemStackTo(stack, hotbar, slots.size(), false) : moveItemStackTo(stack, inventoryStart, hotbar, false);
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY, before);
        else slot.setChanged();
        if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, block());
    }
}
