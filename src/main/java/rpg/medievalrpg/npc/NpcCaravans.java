package rpg.medievalrpg.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.TradeCatalog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Trade with the nearest vanilla village (master specification, section 21). Every {@value #DAYS_BETWEEN} days, by
 * day, the storehouse of each village sends a caravan with what it holds above {@value #KEEP} units of each good. The
 * journey takes one minute per {@value #BLOCKS_PER_MINUTE} blocks each way, between 2 and 20 minutes; it is only walked
 * where players see it ({@link CaravanRoads}). There the goods are sold at the store's own purchase price and the money buys the recipe inputs the
 * village's workshops are shortest of, at a quarter more; what is left comes home as money. Goods and money only
 * leave or enter the village through the caravan, never out of nothing inside it.
 *
 * <p>The road is not safe: an unescorted caravan is robbed with a chance of {@value #ROBBERY_PERCENT} % on each leg,
 * halfway and only where nobody sees it, and loses what it carries. When it sets off, the storekeeper offers an escort errand for the first stretch of the
 * road; completing it while the caravan is away keeps the road safe for the whole trip.
 *
 * <p>The destination is looked up once (villages within {@value #SEARCH_CHUNKS} chunks) and again every few days
 * while none is found. Villages without another one in reach send no caravans.
 */
public final class NpcCaravans {
    static final long DAY = 24_000;
    static final int DAYS_BETWEEN = 3;
    static final int KEEP = 16;
    static final int MAX_STACKS = 6;
    static final int BLOCKS_PER_MINUTE = 120;
    static final int ROBBERY_PERCENT = 20;
    static final int SEARCH_CHUNKS = 64;
    static final int MIN_DISTANCE = 160;
    static final int ESCORT_DISTANCE = 64;
    public static final String ESCORT_ERRAND = "caravan_escort";

    enum State { HOME, OUTBOUND, RETURNING }

    static final class Caravan {
        BlockPos destination;
        long searchedAt = Long.MIN_VALUE / 2;
        State state = State.HOME;
        long until;
        long nextDeparture;
        boolean escorted;
        /** Whether what may happen halfway has been decided for this leg, and whether it was robbed then. */
        boolean decided, robbed;
        /** Ticks its cart still takes to be loaded, if there is anybody to see it. */
        int loading;
        long money;
        final List<ItemStack> cargo = new ArrayList<>();

        CompoundTag save(HolderLookup.Provider registries) {
            var tag = new CompoundTag();
            if (destination != null) tag.putLong("destination", destination.asLong());
            tag.putLong("searched_at", searchedAt);
            tag.putString("state", state.name());
            tag.putLong("until", until);
            tag.putLong("next_departure", nextDeparture);
            tag.putBoolean("escorted", escorted);
            tag.putBoolean("decided", decided);
            tag.putBoolean("robbed", robbed);
            tag.putInt("loading", loading);
            tag.putLong("money", money);
            var goods = new ListTag();
            for (var stack : cargo) if (!stack.isEmpty()) goods.add(stack.save(registries));
            tag.put("cargo", goods);
            return tag;
        }

        static Caravan load(CompoundTag tag, HolderLookup.Provider registries) {
            var caravan = new Caravan();
            caravan.destination = tag.contains("destination", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("destination")) : null;
            caravan.searchedAt = tag.getLong("searched_at");
            try {
                caravan.state = State.valueOf(tag.getString("state"));
            } catch (IllegalArgumentException unknown) {
                caravan.state = State.HOME;
            }
            caravan.until = tag.getLong("until");
            caravan.nextDeparture = tag.getLong("next_departure");
            caravan.escorted = tag.getBoolean("escorted");
            caravan.decided = tag.getBoolean("decided");
            caravan.robbed = tag.getBoolean("robbed");
            caravan.loading = tag.getInt("loading");
            caravan.money = Math.clamp(tag.getLong("money"), 0, Currency.MAX_BALANCE);
            for (var element : tag.getList("cargo", Tag.TAG_COMPOUND)) {
                ItemStack.parse(registries, element).ifPresent(caravan.cargo::add);
            }
            return caravan;
        }
    }

    static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        final Map<Long, Caravan> caravans = new LinkedHashMap<>();

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_caravans");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            var rows = tag.getCompound("caravans");
            for (String key : rows.getAllKeys()) {
                try {
                    data.caravans.put(Long.parseLong(key), Caravan.load(rows.getCompound(key), registries));
                } catch (NumberFormatException ignored) {
                    // A key from another version; the village simply starts over.
                }
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var rows = new CompoundTag();
            caravans.forEach((village, caravan) -> rows.put(Long.toString(village), caravan.save(registries)));
            tag.put("caravans", rows);
            return tag;
        }
    }

    private NpcCaravans() {}

    public static void onServerTick(ServerTickEvent.Post event) {
        var level = event.getServer().overworld();
        if (level.getGameTime() % 100 == 37) tick(level);
        if (level.getGameTime() % CaravanRoads.EVERY == 3) CaravanRoads.tick(level);
    }

    static void tick(ServerLevel level) {
        var data = Data.get(level);
        var population = NpcPopulation.get(level);
        for (var keeper : population.living) {
            if (!keeper.alive || !keeper.adult() || !keeper.role.equals(NpcLogistics.STOREHOUSE)) continue;
            var caravan = data.caravans.computeIfAbsent(keeper.village.asLong(), key -> {
                var fresh = new Caravan();
                fresh.nextDeparture = level.getGameTime() + DAY;
                return fresh;
            });
            step(level, data, population, keeper, caravan, level.getGameTime());
        }
    }

    /** Moves one village's caravan on, as far as the time {@code now} allows. */
    static void step(ServerLevel level, Data data, NpcPopulation population, NpcPopulation.Resident keeper,
                     Caravan caravan, long now) {
        switch (caravan.state) {
            case HOME -> {
                if (now < caravan.nextDeparture || !daytime(level)) return;
                if (caravan.destination == null) {
                    if (now - caravan.searchedAt < DAY * DAYS_BETWEEN) return;
                    caravan.searchedAt = now;
                    caravan.destination = search(level, keeper.village);
                    data.setDirty();
                    if (caravan.destination == null) return;
                }
                if (level.getEntity(keeper.id) instanceof Villager store && store.isAlive()) {
                    depart(level, keeper, store, caravan, now);
                    data.setDirty();
                }
            }
            case OUTBOUND -> {
                if (halfway(level, keeper.village, caravan, now)) data.setDirty();
                if (now < caravan.until) return;
                long value = caravan.robbed ? 0 : saleValue(caravan.cargo);
                caravan.cargo.clear();
                if (caravan.robbed) announce(level, keeper.village, "caravan.medievalrpg.robbed_outbound", ChatFormatting.RED);
                buyReturnCargo(level, population, keeper, caravan, value);
                caravan.state = State.RETURNING;
                sets(keeper.village, caravan, now);
                data.setDirty();
            }
            case RETURNING -> {
                if (halfway(level, keeper.village, caravan, now)) data.setDirty();
                if (now < caravan.until) return;
                if (caravan.robbed) {
                    announce(level, keeper.village, "caravan.medievalrpg.robbed_return", ChatFormatting.RED);
                } else if (level.getEntity(keeper.id) instanceof Villager store && store.isAlive()) {
                    unload(level, keeper, store, caravan);
                } else {
                    return;
                }
                caravan.state = State.HOME;
                caravan.escorted = caravan.robbed = false;
                caravan.nextDeparture = now + DAY * DAYS_BETWEEN;
                data.setDirty();
            }
        }
    }

    /** A leg of the journey begins. */
    private static void sets(BlockPos village, Caravan caravan, long now) {
        caravan.until = now + travelTicks(village, caravan.destination);
        caravan.loading = CaravanRoads.LOADING;
        caravan.decided = caravan.robbed = false;
    }

    /** What may happen to it in the middle of a leg, once; whoever sees it go by keeps the robbers away. */
    private static boolean halfway(ServerLevel level, BlockPos village, Caravan caravan, long now) {
        if (caravan.decided || caravan.until - now > travelTicks(village, caravan.destination) / 2) return false;
        caravan.decided = true;
        caravan.robbed = !caravan.escorted && !CaravanRoads.seen(village) && level.getRandom().nextInt(100) < ROBBERY_PERCENT;
        if (caravan.robbed) {
            caravan.cargo.clear();
            caravan.money = 0;
        }
        return true;
    }

    private static boolean daytime(ServerLevel level) {
        long time = Math.floorMod(level.getDayTime(), DAY);
        return time >= 1_000 && time < 9_000;
    }

    /**
     * The nearest other village of the mod at least {@value #MIN_DISTANCE} blocks away and within
     * {@value #SEARCH_CHUNKS} chunks, or null if there is none.
     */
    private static BlockPos search(ServerLevel level, BlockPos village) {
        var own = rpg.medievalrpg.village.Settlements.get(level).all().stream()
                .filter(other -> !other.dark() && !Conquest.fallen(level, other.center) && !other.center.equals(village) && horizontal(other.center, village) >= MIN_DISTANCE
                        && horizontal(other.center, village) <= SEARCH_CHUNKS * 16)
                .min(java.util.Comparator.comparingDouble(other -> horizontal(other.center, village)));
        return own.map(other -> other.center).orElse(null);
    }

    static double horizontal(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    static long travelTicks(BlockPos from, BlockPos to) {
        long minutes = Math.round(horizontal(from, to) / BLOCKS_PER_MINUTE);
        return Math.clamp(minutes, 2, 20) * 1_200L;
    }

    /** Loads what the store holds above {@value #KEEP} of each good and sets off; offers the escort errand. */
    static boolean depart(ServerLevel level, NpcPopulation.Resident keeper, Villager store, Caravan caravan, long now) {
        var stock = store.getInventory();
        var counts = new LinkedHashMap<Item, Integer>();
        for (var stack : stock.getItems()) if (!stack.isEmpty()) counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
        caravan.cargo.clear();
        for (var entry : counts.entrySet()) {
            if (caravan.cargo.size() >= MAX_STACKS) break;
            int surplus = Math.min(entry.getValue() - KEEP, entry.getKey().getDefaultMaxStackSize());
            if (surplus <= 0 || price(entry.getKey()) <= 0) continue;
            caravan.cargo.add(stock.removeItemType(entry.getKey(), surplus));
        }
        stock.setChanged();
        if (caravan.cargo.isEmpty()) {
            caravan.nextDeparture = now + DAY;
            return false;
        }
        caravan.state = State.OUTBOUND;
        caravan.escorted = false;
        sets(keeper.village, caravan, now);
        announce(level, keeper.village, "caravan.medievalrpg.departed", ChatFormatting.GOLD, name(level, caravan.destination),
                caravan.destination.getX(), caravan.destination.getZ());
        double distance = Math.max(1, horizontal(keeper.village, caravan.destination));
        double reach = Math.min(ESCORT_DISTANCE, distance);
        var stretch = new BlockPos((int) Math.round(keeper.village.getX() + (caravan.destination.getX() - keeper.village.getX()) * reach / distance),
                keeper.village.getY(),
                (int) Math.round(keeper.village.getZ() + (caravan.destination.getZ() - keeper.village.getZ()) * reach / distance));
        NpcErrands.offerCaravanEscort(level, keeper, stretch);
        return true;
    }

    /** The storehouse's purchase price for one unit, 0 if it does not deal in it. */
    static long price(Item item) {
        var store = NpcTrade.catalog().shops().get(NpcLogistics.STOREHOUSE);
        if (store == null) return 0;
        return store.buys().stream().filter(offer -> offer.resolve() == item).mapToLong(TradeCatalog.Offer::price)
                .findFirst().orElse(0);
    }

    static long saleValue(List<ItemStack> cargo) {
        long value = 0;
        for (var stack : cargo) value += price(stack.getItem()) * stack.getCount();
        return Math.min(Currency.MAX_BALANCE, value);
    }

    /**
     * Spends {@code value} on the inputs the village's workshops lack most, at a quarter above the store's price
     * (at least 1 copper); keeps the rest as money for the store.
     */
    static void buyReturnCargo(ServerLevel level, NpcPopulation population, NpcPopulation.Resident keeper,
                               Caravan caravan, long value) {
        var catalog = NpcTrade.catalog();
        var wanted = new LinkedHashMap<Item, Integer>();
        for (var worker : population.living) {
            if (!worker.alive || !worker.village.equals(keeper.village)) continue;
            var shop = catalog.shop(worker.role, worker.identity.race());
            if (shop == null) continue;
            var have = level.getEntity(worker.id) instanceof Villager entity ? entity.getInventory() : null;
            for (var recipe : shop.production()) {
                for (var input : recipe.inputs()) {
                    var item = input.resolve();
                    int need = shop.inputNeed(item) - (have == null ? 0 : have.countItem(item));
                    if (need > 0) wanted.merge(item, need, Math::max);
                }
            }
        }
        long left = value;
        caravan.cargo.clear();
        for (var entry : wanted.entrySet()) {
            if (caravan.cargo.size() >= MAX_STACKS) break;
            long unit = Math.max(1, (price(entry.getKey()) * 5 + 3) / 4);
            int count = (int) Math.min(Math.min(entry.getValue(), entry.getKey().getDefaultMaxStackSize()), left / unit);
            if (count <= 0) continue;
            caravan.cargo.add(new ItemStack(entry.getKey(), count));
            left -= unit * count;
        }
        caravan.money = left;
    }

    /** Puts the goods in the store, as far as they fit (the rest waits in the cart), and the money in its capital. */
    static void unload(ServerLevel level, NpcPopulation.Resident keeper, Villager store, Caravan caravan) {
        var stock = store.getInventory();
        var kept = new ArrayList<ItemStack>();
        var names = Component.empty();
        boolean first = true;
        for (var stack : caravan.cargo) {
            if (!first) names.append(", ");
            names.append(stack.getCount() + " × ").append(stack.getHoverName());
            first = false;
            var rest = stock.addItem(stack.copy());
            if (!rest.isEmpty()) kept.add(rest);
        }
        stock.setChanged();
        caravan.cargo.clear();
        caravan.cargo.addAll(kept);
        keeper.capital = Math.min(Currency.MAX_BALANCE, Math.max(0, keeper.capital) + caravan.money);
        caravan.money = 0;
        NpcPopulation.get(level).setDirty();
        announce(level, keeper.village, "caravan.medievalrpg.returned", ChatFormatting.GREEN, names);
    }

    /** The escort errand of this village's caravan was completed: the road is safe for this trip. */
    static void escorted(ServerLevel level, BlockPos village) {
        var data = Data.get(level);
        var caravan = data.caravans.get(village.asLong());
        if (caravan != null && caravan.state != State.HOME) {
            caravan.escorted = true;
            data.setDirty();
        }
    }

    private static void announce(ServerLevel level, BlockPos village, String key, ChatFormatting color, Object... args) {
        for (var player : level.players()) {
            if (horizontal(player.blockPosition(), village) <= 160) {
                player.displayClientMessage(Component.translatable(key, args).withStyle(color), false);
            }
        }
    }

    /** What those of the caravan of {@code village} say to {@code player}: where they go and with what. */
    public static void tell(ServerPlayer player, BlockPos village) {
        var level = player.serverLevel();
        var caravan = Data.get(level).caravans.get(village.asLong());
        if (caravan == null || caravan.destination == null) return;
        var goods = Component.empty();
        for (var stack : caravan.cargo) {
            if (!goods.getSiblings().isEmpty()) goods.append(", ");
            goods.append(Component.literal(stack.getCount() + " × ").append(stack.getHoverName()));
        }
        var place = name(level, caravan.state == State.RETURNING ? village : caravan.destination);
        long days = Math.max(0, caravan.nextDeparture - level.getGameTime()) / DAY;
        var text = switch (caravan.state) {
            case HOME -> days == 0 ? Component.translatable("caravan.medievalrpg.says.soon", place) : Component.translatable("caravan.medievalrpg.says.home", place, days);
            case OUTBOUND -> Component.translatable("caravan.medievalrpg.says." + (caravan.cargo.isEmpty() ? "robbed" : caravan.loading > 0 ? "loading" : "outbound"), place, goods);
            case RETURNING -> Component.translatable("caravan.medievalrpg.says." + (caravan.robbed ? "robbed" : caravan.cargo.isEmpty() ? "empty" : "returning"), place, goods);
        };
        player.displayClientMessage(text.withStyle(ChatFormatting.YELLOW), false);
    }

    private static Component name(ServerLevel level, BlockPos village) {
        var found = rpg.medievalrpg.village.Settlements.get(level).at(village);
        return Component.literal(found.map(one -> rpg.medievalrpg.village.VillageWelcome.name(level, one.nameKey())).orElse(village.getX() + ", " + village.getZ())).withStyle(ChatFormatting.WHITE);
    }

    /**
     * For trying it out: the caravan nearest to {@code pos} sets off now, with some wheat if its store has nothing to
     * spare; {@code now}, without waiting to be loaded. The key of why not, or empty.
     */
    public static String send(ServerLevel level, BlockPos pos, boolean now) {
        var data = Data.get(level);
        var keeper = NpcPopulation.get(level).living.stream().filter(one -> one.present() && one.adult() && one.role.equals(NpcLogistics.STOREHOUSE))
                .min(java.util.Comparator.comparingDouble(one -> horizontal(one.village, pos))).orElse(null);
        if (keeper == null || !(level.getEntity(keeper.id) instanceof Villager store)) return "nobody";
        var caravan = data.caravans.computeIfAbsent(keeper.village.asLong(), key -> new Caravan());
        if (caravan.state != State.HOME) return "away";
        if (caravan.destination == null) caravan.destination = search(level, keeper.village);
        if (caravan.destination == null) return "nowhere";
        if (!depart(level, keeper, store, caravan, level.getGameTime())) {
            store.getInventory().addItem(new ItemStack(net.minecraft.world.item.Items.WHEAT, KEEP + 32));
            if (!depart(level, keeper, store, caravan, level.getGameTime())) return "nothing";
        }
        if (now) caravan.loading = 0;
        data.setDirty();
        return "";
    }

    /** One line per caravan, for the debug command. */
    public static List<String> describe(ServerLevel level) {
        var lines = new ArrayList<String>();
        var data = Data.get(level);
        var copy = new HashMap<>(data.caravans);
        copy.forEach((village, caravan) -> lines.add(BlockPos.of(village).toShortString() + " — " + caravan.state
                + " — " + (caravan.destination == null ? "no destination" : caravan.destination.toShortString())
                + " — " + Math.max(0, ((caravan.state == State.HOME ? caravan.nextDeparture : caravan.until)
                - level.getGameTime()) / 20) + " s"
                + (caravan.escorted ? " — escorted" : "")));
        return lines;
    }
}
