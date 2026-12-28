package rpg.medievalrpg.arsenal;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The table of the weapons: it holds nothing. What is made there takes from what the player carries and goes back to it. */
public final class WeaponTableMenu extends AbstractContainerMenu {
    public static final int WIDTH = 296, HEIGHT = 226, INVENTORY_Y = 138;
    private final ContainerLevelAccess access;

    public WeaponTableMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    WeaponTableMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(Arsenal.TABLE_MENU.get(), id);
        this.access = access;
        int left = (WIDTH - 160) / 2;
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, left + i % 9 * 18, INVENTORY_Y + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, left + i * 18, INVENTORY_Y + 57));
    }

    /** The number of the button that does one of the {@link Forging#works}. */
    public static int button(Kind kind, Make make, int step) {
        return (kind.ordinal() * Make.values().length + make.ordinal()) * Forging.STEPS + step;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        int makes = Make.values().length, weapon = button / Forging.STEPS;
        if (button < 0 || weapon / makes >= Kind.values().length) return false;
        var works = Forging.works(Kind.values()[weapon / makes], Make.values()[weapon % makes]);
        int step = button % Forging.STEPS;
        return step < works.size() && Forging.make(player, works.get(step));
    }

    /** Between the bag and the belt. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        if (!moveItemStackTo(stack, index < 27 ? 27 : 0, index < 27 ? 36 : 27, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, Arsenal.TABLE.get());
    }
}
