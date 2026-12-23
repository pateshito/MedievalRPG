package rpg.medievalrpg.gadget;

import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;

import java.util.List;
import java.util.function.Predicate;

/**
 * What is kept in the backpack and the pockets. It is a component of the piece of armour, and goes with the gadget when
 * it is taken out at the bench, so nothing falls out or is lost.
 */
public final class GadgetStorage {
    /** The gadgets that hold things, in the order they are shown and searched. */
    public static final List<Gadget> KINDS = List.of(Gadget.BACKPACK, Gadget.LEG_POCKETS);

    private GadgetStorage() {}

    private static ItemContainerContents contents(ItemStack holder) {
        return holder.getOrDefault(Gadgets.STORED.get(), ItemContainerContents.EMPTY);
    }

    public static boolean holdsAnything(ItemStack holder) {
        return contents(holder).nonEmptyStream().findAny().isPresent();
    }

    /** How many slots of {@code holder} are taken. */
    static int used(ItemStack holder) {
        return (int) contents(holder).nonEmptyStream().count();
    }

    static void copy(ItemStack from, ItemStack to) {
        if (holdsAnything(from)) to.set(Gadgets.STORED.get(), contents(from));
        else to.remove(Gadgets.STORED.get());
    }

    /** Whether {@code stack} may be put away: nothing that holds other things, which could be nested without end. */
    static boolean accepts(ItemStack stack) {
        return stack.canFitInsideContainerItems() && !holdsAnything(stack)
                && !(stack.getItem() instanceof GadgetItem item && item.gadget().slots() > 0)
                && !stack.has(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS)
                && stack.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().findAny().isEmpty();
    }

    /** The inside of {@code piece}: every change is written in it at once. */
    static final class Inside extends SimpleContainer {
        final ItemStack piece;

        Inside(ItemStack piece, int slots) {
            super(slots);
            var items = NonNullList.withSize(slots, ItemStack.EMPTY);
            contents(piece).copyInto(items);
            for (int i = 0; i < slots; i++) setItem(i, items.get(i));
            this.piece = piece;
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return accepts(stack);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            if (piece == null) return; // Still being filled.
            if (isEmpty()) piece.remove(Gadgets.STORED.get());
            else piece.set(Gadgets.STORED.get(), ItemContainerContents.fromItems(getItems()));
        }
    }

    /** Opens what {@code player} wears that holds things. */
    public static void open(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.containerMenu != player.inventoryMenu) return;
        boolean backpack = Gadgets.works(player, Gadget.BACKPACK), pockets = Gadgets.works(player, Gadget.LEG_POCKETS);
        if (!backpack && !pockets) {
            player.displayClientMessage(Component.translatable("gadget.medievalrpg.no_storage"), true);
            return;
        }
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new StorageMenu(id, inventory, backpack, pockets),
                Component.translatable("gadget.medievalrpg.storage")), buffer -> buffer.writeBoolean(backpack).writeBoolean(pockets));
    }

    static boolean has(ServerPlayer player, Predicate<ItemStack> wanted) {
        return KINDS.stream().anyMatch(kind -> Gadgets.works(player, kind) && contents(player.getItemBySlot(kind.slot())).nonEmptyStream().anyMatch(wanted));
    }

    /** Takes one of the {@code wanted} out of what {@code player} carries put away. Not while it is open: the menu has it then. */
    public static boolean take(LivingEntity holder, Predicate<ItemStack> wanted) {
        if (!(holder instanceof ServerPlayer player) || player.containerMenu instanceof StorageMenu) return false;
        for (var kind : KINDS) {
            if (!Gadgets.works(player, kind)) continue;
            var piece = player.getItemBySlot(kind.slot());
            if (contents(piece).nonEmptyStream().noneMatch(wanted)) continue;
            var inside = new Inside(piece, kind.slots());
            for (int i = 0; i < inside.getContainerSize(); i++) {
                if (inside.getItem(i).isEmpty() || !wanted.test(inside.getItem(i))) continue;
                inside.removeItem(i, 1);
                return true;
            }
        }
        return false;
    }

    /** Joining two pieces to mend one uses up the other, with all it holds: it has to be emptied first. */
    static void register(IEventBus bus) {
        bus.addListener((AnvilUpdateEvent event) -> {
            if (holdsAnything(event.getRight())) event.setCanceled(true);
        });
        bus.addListener((GrindstoneEvent.OnPlaceItem event) -> {
            if (!event.getTopItem().isEmpty() && holdsAnything(event.getBottomItem())) event.setCanceled(true);
        });
    }
}
