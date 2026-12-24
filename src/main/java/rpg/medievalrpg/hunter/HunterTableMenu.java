package rpg.medievalrpg.hunter;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.registry.ModAttachments;

/**
 * The hunter's table: a piece of gear and, beside it, what to put in it. A material improves the piece; an essence is
 * grafted. The buttons go through {@link #clickMenuButton}, and everything is worked out again on the server.
 */
public final class HunterTableMenu extends AbstractContainerMenu {
    public static final int WIDTH = 256, HEIGHT = 232;
    public static final int GEAR = 0, INPUT = 1;
    /** Button that does what {@link #plan} says; those after it take out the essence with that place in the piece. */
    public static final int APPLY = 0;
    /** Materials of its species that taking an essence out costs. */
    public static final int EXTRACTION = 4;
    private static final int INVENTORY_START = 2;
    private final SimpleContainer table = new SimpleContainer(2);
    private final ContainerLevelAccess access;
    private final Player player;

    public HunterTableMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public HunterTableMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(HunterItems.MENU.get(), id);
        this.access = access;
        player = inventory.player;
        addSlot(new Slot(table, GEAR, 20, 44) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof HunterGear;
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        addSlot(new Slot(table, INPUT, 48, 44) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof HunterItems.PreyItem;
            }
        });
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, 47 + i % 9 * 18, 146 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 47 + i * 18, 204));
    }

    public ItemStack gear() {
        return slots.get(GEAR).getItem();
    }

    public ItemStack input() {
        return slots.get(INPUT).getItem();
    }

    /** What the table would do now: {@code text} says what, or why not. */
    public record Plan(boolean possible, Component text) {
        private static Plan no(String reason, Object... with) {
            return new Plan(false, Component.translatable("hunter.medievalrpg.table." + reason, with));
        }
    }

    /** Materials that the next improvement of a piece with {@code improvements} asks for. */
    public static int price(int improvements) {
        return 4 * (improvements + 1);
    }

    public Plan plan() {
        return plan(Hunter.state(player), gear(), input());
    }

    static Plan plan(HunterState state, ItemStack stack, ItemStack input) {
        if (!(stack.getItem() instanceof HunterGear item)) return Plan.no("no_gear");
        if (!(input.getItem() instanceof HunterItems.PreyItem material)) return Plan.no("no_input");
        var gear = HunterGear.of(stack);
        var prey = material.prey;
        if (!material.essence) {
            int made = gear.improvements().size();
            if (gear.improvements().contains(prey)) return Plan.no("same_species", prey.title());
            if (made >= HunterState.MAX_LEVEL) return Plan.no("finished");
            if (made >= state.improvements()) return Plan.no("needs_level", made + 1);
            if (input.getCount() < price(made)) return Plan.no("needs_more", price(made), input.getItem().getDescription());
            return new Plan(true, Component.translatable("hunter.medievalrpg.table.improve", made + 1, price(made), input.getItem().getDescription()));
        }
        if (state.kills(prey) < HunterState.STUDIED) return Plan.no("needs_study", HunterState.STUDIED - state.kills(prey), prey.title());
        if (gear.essences().contains(prey)) return Plan.no("same_essence");
        if (gear.essences().size() >= state.slots()) return Plan.no("full", state.slots());
        if (prey.cost() > state.points()) return Plan.no("too_strong", prey.cost(), state.points());
        return new Plan(true, Component.translatable("hunter.medievalrpg.table.graft", prey.title(), prey.effect(item.weapon())));
    }

    /** Whether the player carries enough to take out {@code essence}. */
    public boolean canExtract(Prey essence) {
        return player.hasInfiniteMaterials() || count(HunterItems.material(essence)) >= EXTRACTION;
    }

    private int count(Item item) {
        return player.getInventory().countItem(item) + (input().is(item) ? input().getCount() : 0);
    }

    @Override
    public boolean clickMenuButton(Player user, int button) {
        if (!Hunter.is(user)) return false;
        var gear = HunterGear.of(gear());
        if (button == APPLY) {
            if (!plan().possible()) return false;
            var material = (HunterItems.PreyItem) input().getItem();
            var next = material.essence ? gear.grafted(material.prey) : gear.improved(material.prey);
            if (!user.hasInfiniteMaterials()) input().shrink(material.essence ? 1 : price(gear.improvements().size()));
            change(next);
            if (material.essence && user instanceof ServerPlayer hunter) discover(hunter, next);
            return true;
        }
        int place = button - 1;
        if (place < 0 || place >= gear.essences().size()) return false;
        var essence = gear.essences().get(place);
        if (!canExtract(essence)) return false;
        if (!user.hasInfiniteMaterials()) {
            int left = EXTRACTION;
            var material = HunterItems.material(essence);
            if (input().is(material)) {
                int taken = Math.min(left, input().getCount());
                input().shrink(taken);
                left -= taken;
            }
            if (left > 0) user.getInventory().clearOrCountMatchingItems(stack -> stack.is(material), left, user.inventoryMenu.getCraftSlots());
        }
        change(gear.without(essence));
        // The client is told of what it gets.
        if (!user.level().isClientSide()) user.getInventory().placeItemBackInInventory(new ItemStack(HunterItems.essence(essence)));
        return true;
    }

    private void change(GearState next) {
        gear().set(HunterItems.GEAR.get(), next);
        table.setChanged();
        broadcastChanges();
        if (!player.level().isClientSide()) player.level().playSound(null, player.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.7F, 0.9F);
    }

    private static void discover(ServerPlayer hunter, GearState gear) {
        var state = Hunter.state(hunter);
        for (var mix : Mix.in(gear.essences())) {
            if (state.mixes().contains(mix)) continue;
            hunter.sendSystemMessage(Component.translatable("hunter.medievalrpg.discovered", mix.title()).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
        }
        hunter.setData(ModAttachments.HUNTER, state.withMixes(Mix.in(gear.essences())));
    }

    @Override
    public ItemStack quickMoveStack(Player user, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        int hotbar = INVENTORY_START + 27;
        boolean moved;
        if (index < INVENTORY_START) moved = moveItemStackTo(stack, INVENTORY_START, slots.size(), true);
        else {
            moved = moveItemStackTo(stack, 0, INVENTORY_START, false);
            if (!moved) moved = index < hotbar ? moveItemStackTo(stack, hotbar, slots.size(), false) : moveItemStackTo(stack, INVENTORY_START, hotbar, false);
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY, before);
        else slot.setChanged();
        if (stack.getCount() == before.getCount()) return ItemStack.EMPTY;
        slot.onTake(user, stack);
        return before;
    }

    /** What is left on the table goes back to its owner. */
    @Override
    public void removed(Player user) {
        super.removed(user);
        access.execute((level, pos) -> clearContainer(user, table));
    }

    @Override
    public boolean stillValid(Player user) {
        return stillValid(access, user, HunterItems.TABLE.get());
    }
}
