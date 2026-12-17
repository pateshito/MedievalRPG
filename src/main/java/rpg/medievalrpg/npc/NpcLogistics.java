package rpg.medievalrpg.npc;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import rpg.medievalrpg.economy.TradeCatalog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * The village storehouse as a hub (master spec, section 21): once a minute, in every village whose storekeeper is
 * loaded, the storekeeper's carriers collect what each loaded workshop holds above the inputs it needs (the farm's
 * wheat, for example) and bring each workshop the recipe inputs it lacks from the store. Every unit is paid for: the
 * store pays its purchase price for what it collects and the workshop pays the same for what it receives, so goods
 * and money only move, never appear. The transfer is abstract, without walking carriers.
 */
public final class NpcLogistics {
    static final int INTERVAL = 1_200;
    static final String STOREHOUSE = "storehouse";

    private NpcLogistics() {}

    public static void onServerTick(ServerTickEvent.Post event) {
        var level = event.getServer().overworld();
        if (level.getGameTime() % INTERVAL == 0) run(level);
    }

    /** One round for every village. Returns how many units moved, for the tests. */
    static int run(ServerLevel level) {
        var population = NpcPopulation.get(level);
        var catalog = NpcTrade.catalog();
        var storeShop = catalog.shops().get(STOREHOUSE);
        if (storeShop == null) return 0;
        var byVillage = new HashMap<Long, List<NpcPopulation.Resident>>();
        for (var resident : population.living) {
            if (resident.adult()) byVillage.computeIfAbsent(resident.village.asLong(), key -> new ArrayList<>()).add(resident);
        }
        int moved = 0;
        for (var residents : byVillage.values()) {
            var keeper = residents.stream().filter(resident -> resident.role.equals(STOREHOUSE)).findFirst().orElse(null);
            if (keeper == null || !(level.getEntity(keeper.id) instanceof Villager store) || !store.isAlive()) continue;
            NpcTrade.start(keeper, store, storeShop);
            for (var worker : residents) {
                if (worker == keeper) continue;
                var shop = catalog.shops().get(worker.role);
                if (shop == null || shop.production().isEmpty()) continue;
                if (!(level.getEntity(worker.id) instanceof Villager workshop) || !workshop.isAlive()) continue;
                NpcTrade.start(worker, workshop, shop);
                moved += collect(keeper, store, storeShop, worker, workshop, shop);
                moved += deliver(keeper, store, storeShop, worker, workshop, shop);
            }
        }
        if (moved > 0) population.setDirty();
        return moved;
    }

    /** Price the store pays, or charges a workshop, for one unit; 0 when the store does not deal in it. */
    private static long price(TradeCatalog.Shop store, Item item) {
        return store.buys().stream().filter(offer -> offer.resolve() == item).mapToLong(TradeCatalog.Offer::price)
                .findFirst().orElse(0);
    }

    private static int limit(TradeCatalog.Shop store, Item item) {
        return store.buys().stream().filter(offer -> offer.resolve() == item).mapToInt(TradeCatalog.Offer::limit)
                .findFirst().orElse(0);
    }

    /** Surplus of the workshop goes to the store, which pays for it. */
    private static int collect(NpcPopulation.Resident keeper, Villager store, TradeCatalog.Shop storeShop,
                               NpcPopulation.Resident worker, Villager workshop, TradeCatalog.Shop shop) {
        int moved = 0;
        var items = new LinkedHashSet<Item>();
        for (var stack : workshop.getInventory().getItems()) if (!stack.isEmpty()) items.add(stack.getItem());
        for (var item : items) {
            // What the workshop sells, or buys from players on purpose, stays with it.
            if (shop.sells(item) || shop.buys().stream().anyMatch(offer -> offer.resolve() == item)) continue;
            long unit = price(storeShop, item);
            if (unit <= 0) continue;
            int have = workshop.getInventory().countItem(item);
            int surplus = have - shop.inputNeed(item);
            int room = limit(storeShop, item) - store.getInventory().countItem(item);
            int count = (int) Math.min(Math.min(surplus, room), Math.max(0, keeper.capital) / unit);
            count = move(workshop, store, item, count);
            if (count <= 0) continue;
            keeper.capital -= unit * count;
            worker.capital += unit * count;
            moved += count;
        }
        return moved;
    }

    /** Inputs the workshop lacks come from the store, and the workshop pays for them. */
    private static int deliver(NpcPopulation.Resident keeper, Villager store, TradeCatalog.Shop storeShop,
                               NpcPopulation.Resident worker, Villager workshop, TradeCatalog.Shop shop) {
        int moved = 0;
        var inputs = new LinkedHashSet<Item>();
        for (var recipe : shop.production()) for (var input : recipe.inputs()) inputs.add(input.resolve());
        for (var item : inputs) {
            int need = shop.inputNeed(item);
            int have = workshop.getInventory().countItem(item);
            if (have * 2 >= need) continue;
            long unit = Math.max(1, price(storeShop, item));
            int count = (int) Math.min(need - have, Math.max(0, worker.capital) / unit);
            count = move(store, workshop, item, count);
            if (count <= 0) continue;
            worker.capital -= unit * count;
            keeper.capital += unit * count;
            moved += count;
        }
        return moved;
    }

    /** Moves up to {@code count} units, as many as the source has and the target can hold. Returns how many moved. */
    private static int move(Villager from, Villager to, Item item, int count) {
        count = Math.min(count, from.getInventory().countItem(item));
        if (count <= 0) return 0;
        var removed = from.getInventory().removeItemType(item, count);
        var rest = to.getInventory().addItem(removed);
        if (!rest.isEmpty()) from.getInventory().addItem(rest);
        return removed.getCount() - rest.getCount();
    }
}
