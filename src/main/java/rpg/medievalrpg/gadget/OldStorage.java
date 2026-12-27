package rpg.medievalrpg.gadget;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.robot.Robots;

import java.util.ArrayList;
import java.util.List;

/**
 * The backpack and the pockets that gnomes used to fit in their armour. There are none any more: whoever still carries one,
 * loose or in a piece, gets back what was in it and what it was made of, as they have room for it.
 */
final class OldStorage {
    private static final int INTERVAL = 20;

    private OldStorage() {}

    private static List<ItemStack> contents(ItemStack holder) {
        return holder.getOrDefault(Gadgets.STORED.get(), ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).toList();
    }

    static boolean holdsAnything(ItemStack holder) {
        return !contents(holder).isEmpty();
    }

    private static List<ItemStack> materials(Gadget gadget) {
        Item gear = Robots.GEAR.get(), scrap = Robots.SCRAP.get();
        return gadget == Gadget.BACKPACK
                ? List.of(new ItemStack(Items.LEATHER, 4), new ItemStack(gear), new ItemStack(Items.CHEST), new ItemStack(scrap, 2), new ItemStack(Items.WHITE_WOOL))
                : List.of(new ItemStack(Items.LEATHER, 4), new ItemStack(Items.STRING), new ItemStack(gear, 2), new ItemStack(scrap));
    }

    /** The gadget that is no longer made in {@code stack}, or null. */
    @Nullable
    private static Gadget old(ItemStack stack) {
        var gadget = stack.getItem() instanceof GadgetItem item ? item.gadget() : stack.get(Gadgets.FITTED.get());
        return gadget != null && gadget.old() ? gadget : null;
    }

    static void tick(ServerPlayer player) {
        if (player.tickCount % INTERVAL != 0 || !player.isAlive() || player.isSpectator()) return;
        var bag = player.getInventory();
        boolean some = false, waits = false;
        for (int slot = 0; slot < bag.getContainerSize(); slot++) {
            var stack = bag.getItem(slot);
            if (stack.isEmpty() || old(stack) == null && !stack.has(Gadgets.STORED.get())) continue;
            some = true;
            waits |= !giveBack(player, slot, stack);
        }
        if (!some) return;
        bag.setChanged();
        if (!waits) {
            player.sendSystemMessage(Component.translatable("gadget.medievalrpg.old_storage.done").withStyle(ChatFormatting.GOLD));
            player.playNotifySound(SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.7F, 1.2F);
        } else if (player.tickCount % (INTERVAL * 5) == 0) {
            player.displayClientMessage(Component.translatable("gadget.medievalrpg.old_storage.room"), true);
        }
    }

    /** Whether nothing is left in {@code stack}, nor anything of the gadget. */
    private static boolean giveBack(ServerPlayer player, int slot, ItemStack stack) {
        var bag = player.getInventory();
        var left = new ArrayList<ItemStack>();
        for (var each : contents(stack)) {
            if (!add(player, each)) left.add(each);
        }
        if (!left.isEmpty()) {
            stack.set(Gadgets.STORED.get(), ItemContainerContents.fromItems(left));
            return false;
        }
        stack.remove(Gadgets.STORED.get());
        var gadget = old(stack);
        if (gadget == null) return true;
        var materials = materials(gadget);
        boolean loose = stack.getItem() instanceof GadgetItem;
        long free = bag.items.stream().filter(ItemStack::isEmpty).count();
        if (free + (loose && slot < bag.items.size() ? 1 : 0) < materials.size()) return false;
        if (loose) bag.setItem(slot, ItemStack.EMPTY);
        else stack.remove(Gadgets.FITTED.get());
        for (var each : materials) add(player, each);
        return true;
    }

    /** Puts what fits of {@code stack} in the inventory; whether it was all of it. Never by {@code Inventory.add}, that in creative makes the rest vanish. */
    private static boolean add(ServerPlayer player, ItemStack stack) {
        var bag = player.getInventory();
        while (!stack.isEmpty()) {
            int slot = bag.getSlotWithRemainingSpace(stack);
            if (slot < 0) slot = bag.getFreeSlot();
            if (slot < 0) return false;
            var there = bag.getItem(slot);
            if (there.isEmpty()) {
                bag.setItem(slot, stack.split(stack.getMaxStackSize()));
            } else {
                int moved = Math.min(stack.getCount(), there.getMaxStackSize() - there.getCount());
                there.grow(moved);
                stack.shrink(moved);
            }
        }
        return true;
    }
}
