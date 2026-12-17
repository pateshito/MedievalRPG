package rpg.medievalrpg.economy;

import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.item.CoinPouchItem;
import rpg.medievalrpg.registry.ModComponents;
import rpg.medievalrpg.registry.ModItems;

import java.util.List;

/**
 * Server-side payments for a player. Every operation is planned on a copy of the main inventory and committed only
 * if all of it fits, so a failed payment changes nothing. The equipped pouch pays first, then physical coins; change
 * and income go to the equipped pouch, or to the inventory as coins when there is none or it is full.
 */
public final class Wallet {
    private static final Currency[] ASCENDING = {Currency.COPPER, Currency.SILVER, Currency.GOLD};

    private Wallet() {}

    public static long funds(ServerPlayer player) {
        long pouch = pouchBalance(player);
        return Math.max(0, pouch) + coinValue(player.getInventory().items);
    }

    /** Takes {@code cost} copper and hands over {@code goods}. */
    public static boolean pay(ServerPlayer player, long cost, List<ItemStack> goods) {
        if (cost < 0 || cost > Currency.MAX_BALANCE || funds(player) < cost) {
            return false;
        }
        var items = copy(player.getInventory().items);
        long pouch = pouchBalance(player);
        long fromPouch = Math.min(Math.max(0, pouch), cost);
        long remaining = cost - fromPouch;
        for (var currency : ASCENDING) {
            if (remaining <= 0) break;
            var coin = ModItems.coin(currency);
            int wanted = (int) Math.min(count(items, coin), ceilDiv(remaining, currency.copperValue()));
            remove(items, coin, wanted);
            remaining -= (long) wanted * currency.copperValue();
        }
        if (remaining > 0) {
            return false;
        }
        for (var stack : goods) {
            if (!insert(items, stack.copy())) return false;
        }
        long change = -remaining;
        long newPouch = pouch < 0 ? -1 : pouch - fromPouch;
        if (change > 0) {
            if (newPouch >= 0 && newPouch + change <= Currency.MAX_BALANCE) {
                newPouch += change;
            } else if (!insertCoins(items, change)) {
                return false;
            }
        }
        commit(player, items, newPouch);
        return true;
    }

    /** Takes {@code count} plain units of {@code sold} from the player and pays {@code amount} copper. */
    public static boolean receive(ServerPlayer player, long amount, Item sold, int count) {
        return count >= 1 && exchange(player, stack -> stack.is(sold), count, amount);
    }

    /**
     * Takes {@code count} plain items that match {@code wanted} (nothing when {@code count} is 0) and pays
     * {@code amount} copper, into the pouch if it fits or else as coins. Nothing changes if any part fails.
     */
    public static boolean exchange(ServerPlayer player, java.util.function.Predicate<ItemStack> wanted, int count,
                                   long amount) {
        if (amount < 0 || amount > Currency.MAX_BALANCE || count < 0) {
            return false;
        }
        var items = copy(player.getInventory().items);
        if (plainCount(items, wanted) < count) {
            return false;
        }
        int left = count;
        for (var stack : items) {
            if (left == 0) break;
            if (wanted.test(stack) && stack.getComponentsPatch().isEmpty()) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        long pouch = pouchBalance(player);
        long newPouch = pouch;
        if (amount == 0) {
            // nothing to pay
        } else if (pouch >= 0 && pouch + amount <= Currency.MAX_BALANCE) {
            newPouch = pouch + amount;
        } else if (!insertCoins(items, amount)) {
            return false;
        }
        commit(player, items, newPouch);
        return true;
    }

    /** Plain items (no extra components) that match {@code wanted}. */
    public static int plainCount(List<ItemStack> items, java.util.function.Predicate<ItemStack> wanted) {
        int total = 0;
        for (var stack : items) {
            if (!stack.isEmpty() && wanted.test(stack) && stack.getComponentsPatch().isEmpty()) total += stack.getCount();
        }
        return total;
    }

    /** Units of {@code item} without extra components, the only ones NPCs buy. */
    public static int plainCount(List<ItemStack> items, Item item) {
        int total = 0;
        for (var stack : items) {
            if (stack.is(item) && stack.getComponentsPatch().isEmpty()) total += stack.getCount();
        }
        return total;
    }

    /** Inserts into a list of slots, merging with matching stacks first. */
    public static boolean insert(List<ItemStack> items, ItemStack stack) {
        for (var slot : items) {
            if (stack.isEmpty()) return true;
            if (ItemStack.isSameItemSameComponents(slot, stack) && slot.getCount() < slot.getMaxStackSize()) {
                int moved = Math.min(stack.getCount(), slot.getMaxStackSize() - slot.getCount());
                slot.grow(moved);
                stack.shrink(moved);
            }
        }
        for (int index = 0; index < items.size() && !stack.isEmpty(); index++) {
            if (items.get(index).isEmpty()) {
                items.set(index, stack.split(stack.getMaxStackSize()));
            }
        }
        return stack.isEmpty();
    }

    /**
     * Puts {@code amount} copper straight into the equipped pouch. Returns false, changing nothing, when there is no
     * pouch or it would overflow.
     */
    /** Whether {@link #deposit} would accept {@code amount} now. */
    public static boolean canDeposit(ServerPlayer player, long amount) {
        long pouch = pouchBalance(player);
        return amount >= 0 && pouch >= 0 && pouch + amount <= Currency.MAX_BALANCE;
    }

    public static boolean deposit(ServerPlayer player, long amount) {
        long pouch = pouchBalance(player);
        if (amount < 0 || pouch < 0 || pouch + amount > Currency.MAX_BALANCE) return false;
        rpg.medievalrpg.accessory.Accessories.pouch(player).set(ModComponents.POUCH_BALANCE, pouch + amount);
        player.inventoryMenu.broadcastChanges();
        return true;
    }

    /** Coins picked up from the ground go into the equipped pouch when it has room. */
    public static void onPickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        var entity = event.getItemEntity();
        var stack = entity.getItem();
        if (!(stack.getItem() instanceof rpg.medievalrpg.item.MedievalCoinItem coin) || entity.hasPickUpDelay()) return;
        long value = (long) stack.getCount() * coin.currency().copperValue();
        if (!deposit(player, value)) return;
        player.take(entity, stack.getCount());
        entity.discard();
        event.setCanPickup(net.neoforged.neoforge.common.util.TriState.FALSE);
    }

    private static long pouchBalance(ServerPlayer player) {
        var pouch = rpg.medievalrpg.accessory.Accessories.pouch(player);
        return pouch.getItem() instanceof CoinPouchItem ? pouch.getOrDefault(ModComponents.POUCH_BALANCE, 0L) : -1;
    }

    private static boolean insertCoins(List<ItemStack> items, long amount) {
        for (var currency : Currency.values()) {
            long units = currency.units(amount);
            amount -= units * currency.copperValue();
            while (units > 0) {
                int stack = (int) Math.min(units, 64);
                if (!insert(items, new ItemStack(ModItems.coin(currency), stack))) return false;
                units -= stack;
            }
        }
        return true;
    }

    private static long coinValue(List<ItemStack> items) {
        long total = 0;
        for (var currency : Currency.values()) {
            total += (long) count(items, ModItems.coin(currency)) * currency.copperValue();
        }
        return total;
    }

    private static int count(List<ItemStack> items, Item item) {
        int total = 0;
        for (var stack : items) {
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    private static void remove(List<ItemStack> items, Item item, int amount) {
        for (var stack : items) {
            if (amount == 0) return;
            if (stack.is(item)) {
                int taken = Math.min(amount, stack.getCount());
                stack.shrink(taken);
                amount -= taken;
            }
        }
    }

    private static long ceilDiv(long value, long divisor) {
        return (value + divisor - 1) / divisor;
    }

    private static NonNullList<ItemStack> copy(NonNullList<ItemStack> items) {
        var copy = NonNullList.withSize(items.size(), ItemStack.EMPTY);
        for (int index = 0; index < items.size(); index++) {
            copy.set(index, items.get(index).copy());
        }
        return copy;
    }

    private static void commit(ServerPlayer player, NonNullList<ItemStack> items, long pouchBalance) {
        var inventory = player.getInventory();
        for (int index = 0; index < items.size(); index++) {
            var stack = items.get(index);
            inventory.items.set(index, stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
        if (pouchBalance >= 0) {
            rpg.medievalrpg.accessory.Accessories.pouch(player).set(ModComponents.POUCH_BALANCE, pouchBalance);
        }
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
    }
}
