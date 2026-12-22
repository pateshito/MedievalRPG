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
import java.util.Map;
import java.util.UUID;

/**
 * The village storehouse as a hub (master spec, section 21): once a minute, in every village whose storekeeper is
 * loaded, the storekeeper's carriers collect what each loaded workshop holds above the inputs it needs (the farm's
 * wheat, for example) and bring each workshop the recipe inputs it lacks from the store. Every unit is paid for: the
 * store pays its purchase price for what it collects and the workshop pays the same for what it receives, so goods
 * and money only move, never appear.
 *
 * <p>By day the storekeeper carries the goods itself: the round only plans a trip to the workshops that have something
 * to collect or to receive, and the storekeeper walks to each one and makes the exchange when it gets there. A stop it
 * cannot reach within {@value #LEG_TICKS} ticks, or whose worker is not loaded, is settled without walking, so the
 * economy never waits on a path. At night, or when the storekeeper cannot walk, the round is settled at once.
 */
public final class NpcLogistics {
    static final int INTERVAL = 1_200;
    static final int LEG_TICKS = 1_200;
    static final String STOREHOUSE = "storehouse";
    /** Trips in progress by storekeeper. Kept in memory: goods only move on arrival, so a restart loses nothing. */
    static final Map<UUID, Trip> TRIPS = new HashMap<>();

    static final class Trip {
        final List<UUID> stops;
        int index;
        long legUntil;

        Trip(List<UUID> stops, long legUntil) {
            this.stops = stops;
            this.legUntil = legUntil;
        }

        UUID stop() {
            return index < stops.size() ? stops.get(index) : null;
        }
    }

    private NpcLogistics() {}

    public static void onServerTick(ServerTickEvent.Post event) {
        var level = event.getServer().overworld();
        if (level.getGameTime() % INTERVAL == 0) run(level, true);
    }

    /** One round for every village, settled at once. Returns how many units moved, for the tests. */
    static int run(ServerLevel level) {
        return run(level, false);
    }

    private static boolean workingHours(ServerLevel level) {
        long time = Math.floorMod(level.getDayTime(), 24_000L);
        return time >= 1_000 && time < 11_000 && !level.isThundering();
    }

    /**
     * One round for every village. With {@code walk}, by day, a storekeeper that is not already on a trip sets off
     * to the workshops that need it instead of settling at once. Returns how many units moved at once.
     */
    static int run(ServerLevel level, boolean walk) {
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
            if (TRIPS.containsKey(keeper.id)) continue;
            NpcTrade.start(keeper, store, storeShop);
            boolean walking = walk && workingHours(level) && !store.isPassenger() && !store.isLeashed()
                    && !store.isSleeping();
            var stops = new ArrayList<UUID>();
            for (var worker : residents) {
                if (worker == keeper) continue;
                var shop = catalog.shop(worker.role, worker.identity.race());
                if (shop == null || shop.production().isEmpty()) continue;
                if (!(level.getEntity(worker.id) instanceof Villager workshop) || !workshop.isAlive()) continue;
                NpcTrade.start(worker, workshop, shop);
                if (walking) {
                    if (collect(keeper, store, storeShop, worker, workshop, shop, true)
                            + deliver(keeper, store, storeShop, worker, workshop, shop, true) > 0) {
                        stops.add(worker.id);
                    }
                } else {
                    moved += exchange(level, keeper, store, worker, workshop);
                }
            }
            if (!stops.isEmpty()) TRIPS.put(keeper.id, new Trip(List.copyOf(stops), level.getGameTime() + LEG_TICKS));
        }
        if (moved > 0) population.setDirty();
        return moved;
    }

    /** Collects the workshop's surplus and delivers what it lacks. Returns how many units moved. */
    private static int exchange(ServerLevel level, NpcPopulation.Resident keeper, Villager store,
                                NpcPopulation.Resident worker, Villager workshop) {
        var catalog = NpcTrade.catalog();
        var storeShop = catalog.shops().get(STOREHOUSE);
        var shop = catalog.shop(worker.role, worker.identity.race());
        if (storeShop == null || shop == null) return 0;
        NpcTrade.start(keeper, store, storeShop);
        NpcTrade.start(worker, workshop, shop);
        int moved = collect(keeper, store, storeShop, worker, workshop, shop, false)
                + deliver(keeper, store, storeShop, worker, workshop, shop, false);
        if (moved > 0) NpcPopulation.get(level).setDirty();
        return moved;
    }

    /** Whether this storekeeper is on a trip. */
    static boolean onTrip(UUID keeper) {
        return TRIPS.containsKey(keeper);
    }

    /**
     * Walks a storekeeper on its trip, every few ticks: towards the current workshop, the exchange on arrival, the
     * next stop. Returns false once there is no trip, so the usual routine brings it back to the store.
     */
    static boolean carry(ServerLevel level, NpcPopulation.Resident keeper, Villager store) {
        var trip = TRIPS.get(keeper.id);
        if (trip == null) return false;
        var population = NpcPopulation.get(level);
        while (trip.stop() != null) {
            var worker = population.residents.get(trip.stop());
            var workshop = worker == null || !worker.alive ? null
                    : level.getEntity(worker.id) instanceof Villager found && found.isAlive() ? found : null;
            if (workshop == null) {
                trip.index++;
                trip.legUntil = level.getGameTime() + LEG_TICKS;
                continue;
            }
            if (store.distanceToSqr(workshop) <= 3.5 * 3.5 || level.getGameTime() >= trip.legUntil) {
                exchange(level, keeper, store, worker, workshop);
                store.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                trip.index++;
                trip.legUntil = level.getGameTime() + LEG_TICKS;
                continue;
            }
            store.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET,
                    new net.minecraft.world.entity.ai.memory.WalkTarget(workshop, 0.55F, 2));
            return true;
        }
        TRIPS.remove(keeper.id);
        store.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET);
        return false;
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
                               NpcPopulation.Resident worker, Villager workshop, TradeCatalog.Shop shop, boolean dry) {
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
            count = dry ? Math.min(count, have) : move(workshop, store, item, count);
            if (count <= 0) continue;
            if (dry) return count;
            keeper.capital -= unit * count;
            worker.capital += unit * count;
            moved += count;
        }
        return moved;
    }

    /** Inputs the workshop lacks come from the store, and the workshop pays for them. */
    private static int deliver(NpcPopulation.Resident keeper, Villager store, TradeCatalog.Shop storeShop,
                               NpcPopulation.Resident worker, Villager workshop, TradeCatalog.Shop shop, boolean dry) {
        int moved = 0;
        var inputs = new LinkedHashSet<Item>();
        for (var recipe : shop.production()) for (var input : recipe.inputs()) inputs.add(input.resolve());
        for (var item : inputs) {
            int need = shop.inputNeed(item);
            int have = workshop.getInventory().countItem(item);
            if (have * 2 >= need) continue;
            long unit = Math.max(1, price(storeShop, item));
            int count = (int) Math.min(need - have, Math.max(0, worker.capital) / unit);
            count = dry ? Math.min(count, store.getInventory().countItem(item)) : move(store, workshop, item, count);
            if (count <= 0) continue;
            if (dry) return count;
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
