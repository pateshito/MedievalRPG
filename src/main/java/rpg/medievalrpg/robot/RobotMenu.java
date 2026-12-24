package rpg.medievalrpg.robot;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The panel of a robot: its modules, the fuel store, the chest if it carries one, and the rider's own things. */
public final class RobotMenu extends AbstractContainerMenu {
    public static final int REPAIR = 0;
    public static final int UPGRADE = 1;
    /** Width of the side panel of the chest, and where the main panel starts when it is there. */
    public static final int CARGO_WIDTH = 74;
    public static final int WIDTH = 200;
    public static final int HEIGHT = 216;
    private static final int[][] PLACES = {{20, 40}, {20, 62}, {98, 24}, {98, 46}, {98, 68}, {98, 90}};
    private static final int FUEL_START = RobotSlot.values().length;
    private static final int CARGO_START = FUEL_START + SteamRobot.FUEL_SLOTS;

    public final SteamRobot robot;
    public final boolean cargo;
    private final int inventoryStart;

    static void open(ServerPlayer player, SteamRobot robot) {
        boolean cargo = robot.has(RobotModule.CARGO_CHEST);
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new RobotMenu(id, inventory, robot, cargo), robot.getDisplayName()),
                buffer -> {
                    buffer.writeVarInt(robot.getId());
                    buffer.writeBoolean(cargo);
                });
    }

    static RobotMenu fromNetwork(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        var robot = inventory.player.level().getEntity(buffer.readVarInt()) instanceof SteamRobot found ? found
                : new SteamRobot(Robots.ROBOT.get(), inventory.player.level());
        return new RobotMenu(id, inventory, robot, buffer.readBoolean());
    }

    /** Where the main panel starts. */
    public int offset() {
        return cargo ? CARGO_WIDTH : 0;
    }

    RobotMenu(int id, Inventory inventory, SteamRobot robot, boolean cargo) {
        super(Robots.MENU.get(), id);
        this.robot = robot;
        this.cargo = cargo;
        int left = offset();
        for (var slot : RobotSlot.values()) {
            addSlot(new ModuleSlot(robot.modules(), slot, left + PLACES[slot.ordinal()][0], PLACES[slot.ordinal()][1]));
        }
        for (int i = 0; i < SteamRobot.FUEL_SLOTS; i++) {
            addSlot(new FuelSlot(robot.fuel(), i, left + 130 + i % 3 * 18, 24 + i / 3 * 18));
        }
        if (cargo) {
            for (int i = 0; i < SteamRobot.CARGO_SLOTS; i++) addSlot(new Slot(robot.cargo(), i, 12 + i % 3 * 18, 24 + i / 3 * 18));
        }
        inventoryStart = slots.size();
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, left + 20 + i % 9 * 18, 128 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, left + 20 + i * 18, 186));
    }

    private final class ModuleSlot extends Slot {
        private final RobotSlot place;

        ModuleSlot(Container container, RobotSlot place, int x, int y) {
            super(container, place.ordinal(), x, y);
            this.place = place;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return place.accepts(ModuleItem.of(stack)) && robot.opens(ModuleItem.of(stack)) && free();
        }

        @Override
        public boolean mayPickup(Player player) {
            return free();
        }

        /** The chest stays on the back until it is empty. */
        private boolean free() {
            return ModuleItem.of(getItem()) != RobotModule.CARGO_CHEST || robot.cargo().isEmpty();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    private static final class FuelSlot extends Slot {
        FuelSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return SteamRobot.isFuel(stack);
        }
    }

    public static RobotSlot place(int index) {
        return index < FUEL_START ? RobotSlot.values()[index] : null;
    }

    public static boolean isFuelSlot(int index) {
        return index >= FUEL_START && index < CARGO_START;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer user) || !stillValid(user)) return false;
        return switch (button) {
            case REPAIR -> !user.getCooldowns().isOnCooldown(Robots.WRENCH.get()) && robot.mend(user);
            case UPGRADE -> robot.upgrade(user);
            default -> false;
        };
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        super.clicked(slot, button, type, player);
        // The chest was fitted or taken off: the panel needs its other shape.
        if (player instanceof ServerPlayer user && user.containerMenu == this && robot.has(RobotModule.CARGO_CHEST) != cargo
                && getCarried().isEmpty()) {
            open(user, robot);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        boolean moved = false;
        if (index >= inventoryStart) {
            if (ModuleItem.of(stack) != null) moved = moveItemStackTo(stack, 0, FUEL_START, false);
            else if (SteamRobot.isFuel(stack)) moved = moveItemStackTo(stack, FUEL_START, CARGO_START, false);
            if (!moved && cargo) moved = moveItemStackTo(stack, CARGO_START, inventoryStart, false);
            int hotbar = inventoryStart + 27;
            if (!moved) moved = index < hotbar ? moveItemStackTo(stack, hotbar, slots.size(), false) : moveItemStackTo(stack, inventoryStart, hotbar, false);
        } else {
            moved = moveItemStackTo(stack, inventoryStart, slots.size(), true);
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.level().isClientSide() || robot.reachableBy(player);
    }
}
