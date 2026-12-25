package rpg.medievalrpg.hold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import rpg.medievalrpg.npc.Townsfolk;
import rpg.medievalrpg.npc.Townsfolk.Neighbour;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sees to it that everybody in the village of a player has a bed and something to do, works out how content they are, and
 * does the accounts of each day. A bed, a roof and food are enough for them to stay; everything else only adds to it:
 * content people work better and better ones come. Nobody leaves and nothing is lost for want of anything.
 */
final class Steward {
    static final long DAY = 24_000;
    /** The meals that are put by at most, for each neighbour, and the copper each grown one pays a day. */
    private static final int PUT_BY = 6, TAX = 14;
    /** In which order the trades find somebody. */
    private static final Kind[] ORDER = {Kind.FARM, Kind.STORE, Kind.LUMBER, Kind.BARRACKS, Kind.MINE, Kind.SMITHY, Kind.BUILDER, Kind.MARKET, Kind.INN, Kind.HEALER, Kind.SCHOOL, Kind.STABLE, Kind.HARBOUR};

    private Steward() {}

    static List<Neighbour> workers(ServerLevel level, Hold hold, Kind kind) {
        return Townsfolk.of(level, hold.center).stream().filter(one -> one.role().equals(kind.role)).toList();
    }

    /** Whether there is somebody at work in a building of {@code kind}. */
    static boolean staffed(ServerLevel level, Hold hold, Kind kind) {
        return hold.has(kind) && !workers(level, hold, kind).isEmpty();
    }

    /** The beds somebody may live in, and the house each is of; those of the players who live there are not among them. */
    static Map<BlockPos, BlockPos> beds(Hold hold, Kind kind) {
        var beds = new java.util.LinkedHashMap<BlockPos, BlockPos>();
        for (var house : hold.whole(kind)) for (var bed : house.beds()) {
            if (hold.beds.values().stream().noneMatch(own -> own.closerThan(bed, 1.5))) beds.put(bed, house.station());
        }
        return beds;
    }

    static int free(ServerLevel level, Hold hold) {
        var beds = beds(hold, Kind.HOUSE);
        for (var one : Townsfolk.of(level, hold.center)) beds.remove(one.home());
        return beds.size();
    }

    // ---- a bed and a trade for everybody

    static void arrange(ServerLevel level, Hold hold) {
        var people = Townsfolk.of(level, hold.center);
        hold.people = people.size();
        hold.kin = rpg.medievalrpg.npc.Families.living(level, hold.owner, Holds.village(level, hold));
        Townsfolk.own(hold.center, hold.rank.most - people.size());
        var ids = new HashSet<UUID>();
        for (var one : people) {
            ids.add(one.id());
            var folk = hold.folk(one.id());
            if (folk.calling.isEmpty() && Kind.byRole(one.trade()) != null) folk.calling = one.trade();
            if (folk.wounded > 0 && level.getGameTime() >= folk.wounded) {
                folk.wounded = 0;
                Townsfolk.rest(folk.id, 0);
                if (level.getEntity(folk.id) instanceof net.minecraft.world.entity.LivingEntity body) body.setHealth(body.getMaxHealth());
            }
        }
        hold.folk.keySet().retainAll(ids);
        house(level, hold, people);
        employ(level, hold, Townsfolk.of(level, hold.center));
        people = Townsfolk.of(level, hold.center);
        hold.guarded = hold.has(Kind.BARRACKS) && people.stream().anyMatch(one -> one.role().equals(Kind.BARRACKS.role));
        moods(level, hold, people);
        stow(level, hold);
        if (hold.rank != Rank.CITY && hold.ready(hold.rank.next())) Holds.rise(level, hold);
    }

    private static void house(ServerLevel level, Hold hold, List<Neighbour> people) {
        var homes = beds(hold, Kind.HOUSE);
        var bunks = beds(hold, Kind.BARRACKS);
        var homeless = new ArrayList<Neighbour>();
        for (var one : people) {
            boolean guard = one.role().equals(Kind.BARRACKS.role);
            boolean kept = one.home() != null && (homes.remove(one.home()) != null || guard && bunks.remove(one.home()) != null);
            if (!kept) homeless.add(one);
            // A guard who lives in a house moves to the barracks when there is a bunk, and leaves the house to others.
            else if (guard && !bunks.isEmpty() && one.partner() == null && beds(hold, Kind.HOUSE).containsKey(one.home())) homeless.add(one);
        }
        for (var one : homeless) {
            var from = one.role().equals(Kind.BARRACKS.role) && !bunks.isEmpty() ? bunks : homes;
            var partner = one.partner() == null ? null : Townsfolk.find(level, one.partner());
            var near = partner != null && partner.home() != null ? partner.home() : one.work() != null ? one.work() : hold.table;
            var bed = from.keySet().stream().min(Comparator.comparingDouble(pos -> pos.distSqr(near))).orElse(null);
            if (bed == null && one.home() == null) continue;
            Townsfolk.house(level, one.id(), bed, bed == null ? null : from.get(bed));
            if (bed != null) from.remove(bed);
        }
    }

    /** A place at work that nobody has. */
    private record Post(Building building) {}

    private static void employ(ServerLevel level, Hold hold, List<Neighbour> people) {
        var left = new HashMap<BlockPos, Integer>();
        var at = new HashMap<BlockPos, Building>();
        for (var one : hold.buildings) if (one.whole() && one.jobs() > 0) {
            left.put(one.work(), one.jobs());
            at.put(one.work(), one);
        }
        var idle = new ArrayList<Neighbour>();
        for (var one : people) {
            if (!one.adult()) continue;
            var building = one.work() == null ? null : at.get(one.work());
            if (one.works() && building != null && building.kind().role.equals(one.role()) && left.merge(one.work(), -1, Integer::sum) >= 0) continue;
            if (one.works()) Townsfolk.retire(level, one.id());
            if (!hold.folk(one.id()).idle) idle.add(one);
        }
        if (idle.isEmpty()) return;
        // One for each building first, and then as many as fit.
        var posts = new ArrayList<Post>();
        for (int round = 0; round < 6; round++) for (var kind : ORDER) for (var building : hold.buildings) {
            if (building.kind() != kind || !building.whole() || left.getOrDefault(building.work(), 0) <= 0) continue;
            int taken = building.jobs() - left.get(building.work());
            if (taken > round) continue;
            left.merge(building.work(), -1, Integer::sum);
            posts.add(new Post(building));
        }
        // Whoever knows a trade has it before anybody else.
        for (int pass = 0; pass < 2; pass++) for (var post : List.copyOf(posts)) {
            var role = post.building.kind().role;
            boolean known = pass == 0;
            var one = idle.stream().filter(found -> !known || hold.folk(found.id()).calling.equals(role)).max(Comparator.comparingInt(found -> hold.folk(found.id()).skill * (known ? 1 : -1))).orElse(null);
            if (one == null) continue;
            idle.remove(one);
            posts.remove(post);
            Townsfolk.employ(level, one.id(), role, post.building.work(), post.building.area());
        }
    }

    /** {@code id} is told what to do: a kind of building with room for them, or a rest if {@code kind} is null. False if there is no room. */
    static boolean assign(ServerLevel level, Hold hold, UUID id, @org.jetbrains.annotations.Nullable Kind kind) {
        var one = Townsfolk.find(level, id);
        if (one == null || !one.adult()) return false;
        if (kind == null) {
            hold.folk(id).idle = true;
            Escort.dismiss(id);
            Townsfolk.retire(level, id);
            return true;
        }
        for (var building : hold.whole(kind)) {
            if (building.work().equals(one.work())) return true;
            long there = workers(level, hold, kind).stream().filter(other -> building.work().equals(other.work())).count();
            if (there >= building.jobs()) continue;
            hold.folk(id).idle = false;
            Escort.dismiss(id);
            if (one.works()) Townsfolk.retire(level, id);
            Townsfolk.employ(level, id, kind.role, building.work(), building.area());
            return true;
        }
        return false;
    }

    // ---- how they feel

    private static void moods(ServerLevel level, Hold hold, List<Neighbour> people) {
        int all = 40 + hold.beauty * 12 / 100 + (hold.guarded ? 8 : 0) + (staffed(level, hold, Kind.HEALER) ? 5 : 0) + (staffed(level, hold, Kind.SCHOOL) ? 5 : 0) + (staffed(level, hold, Kind.INN) ? 6 : 0)
                + (hold.kin > 0 ? 6 : 0) + (level.getDayTime() / DAY - hold.feasted <= 6 ? 12 : 0) - (hold.larder < people.size() ? 20 : 0);
        var comfort = new HashMap<BlockPos, Integer>();
        for (var building : hold.buildings) for (var bed : building.beds()) comfort.put(bed, building.comfort());
        int sum = 0;
        for (var one : people) {
            var folk = hold.folk(one.id());
            int mood = all + (one.home() == null ? -20 : comfort.getOrDefault(one.home(), 40) * 14 / 100);
            if (one.works() && folk.calling.equals(one.role())) mood += 8;
            if (one.partner() != null) mood += 4;
            folk.mood = Math.clamp(mood, 0, 100);
            sum += folk.mood;
        }
        hold.mood = people.isEmpty() ? 50 : sum / people.size();
    }

    // ---- the accounts of the day

    /** What one who works at each trade makes in a day, before what they are good at and how they feel. */
    private static final Map<Kind, Object[]> MAKES = new EnumMap<>(Map.of(
            Kind.FARM, new Object[]{Items.WHEAT, 8, Items.CARROT, 5, Items.POTATO, 5},
            Kind.LUMBER, new Object[]{Items.OAK_LOG, 14, Items.STICK, 6, Items.APPLE, 1},
            Kind.MINE, new Object[]{Items.COBBLESTONE, 20, Items.COAL, 6, Items.RAW_IRON, 5, Items.RAW_COPPER, 4},
            Kind.SMITHY, new Object[]{Items.IRON_INGOT, 3, Items.ARROW, 6},
            Kind.MARKET, new Object[]{Items.WHITE_WOOL, 4, Items.LEATHER, 2},
            Kind.INN, new Object[]{Items.COOKED_BEEF, 2},
            Kind.STABLE, new Object[]{Items.LEATHER, 2, Items.HAY_BLOCK, 1},
            Kind.HARBOUR, new Object[]{Items.COD, 6, Items.SALMON, 3},
            Kind.SCHOOL, new Object[]{Items.PAPER, 3},
            Kind.HEALER, new Object[]{Items.HONEY_BOTTLE, 1}));
    /** The meals and the copper of a day's work. */
    private static final Map<Kind, Integer> MEALS = Map.of(Kind.FARM, 7, Kind.HARBOUR, 4, Kind.INN, 2), COPPER = Map.of(Kind.MARKET, 90, Kind.INN, 80, Kind.SMITHY, 60, Kind.HARBOUR, 70, Kind.STABLE, 40, Kind.SCHOOL, 20, Kind.HEALER, 20);

    /** How much more somebody does for being good at it and for being content: never less than what anybody would. */
    static double worth(Folk folk, String role) {
        return (1 + Math.max(0, folk.mood - 50) / 50.0 * 0.6) * (1 + (folk.skill - 1) * 0.3) * (folk.calling.equals(role) ? 1.25 : 1);
    }

    static void accounts(ServerLevel level, Hold hold) {
        long today = level.getDayTime() / DAY;
        if (hold.day < 0 || today < hold.day) hold.day = today;
        // With none of its own in the world, time stands still for it.
        if (today == hold.day || Holds.members(level, hold).isEmpty()) return;
        hold.day = today;
        close(level, hold, today);
    }

    static void close(ServerLevel level, Hold hold, long today) {
        var people = Townsfolk.of(level, hold.center);
        if (people.isEmpty()) return;
        boolean weary = level.getGameTime() < hold.weary;
        var random = level.getRandom();
        var made = new HashMap<Item, Double>();
        double meals = 0, copper = 0, store = staffed(level, hold, Kind.STORE) ? 1.25 : 1;
        for (var one : people) {
            if (!one.adult() || hold.folk(one.id()).wounded > 0) continue;
            var folk = hold.folk(one.id());
            var kind = Kind.byRole(one.role());
            double worth = worth(folk, one.role());
            copper += TAX * (1 + Math.max(0, folk.mood - 50) / 50.0) * (1 + hold.rank.ordinal() * 0.25);
            if (kind == null) continue;
            learn(level, hold, one, folk, random);
            meals += MEALS.getOrDefault(kind, 0) * worth;
            copper += COPPER.getOrDefault(kind, 0) * worth;
            var makes = MAKES.get(kind);
            if (makes == null || weary) continue;
            for (int k = 0; k < makes.length; k += 2) made.merge((Item) makes[k], (Integer) makes[k + 1] * worth * store, Double::sum);
            treasure(kind, folk, random, made);
        }
        // After a hard blow they mend what is theirs first.
        if (weary) copper = 0;
        hold.larder += meals;
        if (hold.larder < people.size() * 2) hold.larder += cook(level, hold, people.size() * 3 - hold.larder);
        boolean fed = hold.larder >= people.size();
        hold.larder = Math.clamp(hold.larder - people.size(), 0, people.size() * PUT_BY);
        long earned = Math.round(copper);
        hold.copper = Math.min(rpg.medievalrpg.economy.Currency.MAX_BALANCE / 100, hold.copper + earned);
        made.forEach((item, count) -> pile(hold, item, (int) Math.round(count)));
        stow(level, hold);
        Titles.day(level, hold, today);
        var text = Component.translatable("hold.medievalrpg.news.day", money(earned), made.values().stream().mapToInt(count -> (int) Math.round(count)).sum());
        if (!fed) text.append(" ").append(Component.translatable("hold.medievalrpg.news.hungry"));
        if (weary) text.append(" ").append(Component.translatable("hold.medievalrpg.news.weary"));
        hold.tell(today, text);
        Holds.tell(level, hold, Component.literal("").append(Component.literal(hold.name + ": ").withStyle(ChatFormatting.GOLD)).append(text.copy().withStyle(ChatFormatting.GRAY)));
    }

    /** Now and then something better turns up. */
    private static void treasure(Kind kind, Folk folk, RandomSource random, Map<Item, Double> made) {
        if (random.nextInt(100) >= 6 + folk.skill * 5) return;
        var item = switch (kind) {
            case MINE -> random.nextInt(4) == 0 ? Items.DIAMOND : random.nextBoolean() ? Items.RAW_GOLD : Items.REDSTONE;
            case SMITHY -> Items.GOLD_INGOT;
            case MARKET -> Items.EMERALD;
            case LUMBER -> Items.HONEYCOMB;
            case FARM -> Items.GOLDEN_CARROT;
            case HARBOUR -> Items.NAUTILUS_SHELL;
            case SCHOOL -> Items.EXPERIENCE_BOTTLE;
            case HEALER -> Items.GOLDEN_APPLE;
            default -> null;
        };
        if (item != null) made.merge(item, (double) (item == Items.DIAMOND || item == Items.GOLDEN_APPLE || item == Items.NAUTILUS_SHELL ? 1 : 2 + random.nextInt(3)), Double::sum);
    }

    /** With time they come to know what they do, sooner with a school. */
    private static void learn(ServerLevel level, Hold hold, Neighbour one, Folk folk, RandomSource random) {
        int chance = staffed(level, hold, Kind.SCHOOL) ? 14 : 6;
        if (random.nextInt(100) >= chance) return;
        if (!folk.calling.equals(one.role())) folk.calling = one.role();
        else if (folk.skill < Folk.MASTER) folk.skill++;
        else return;
        hold.tell(level.getDayTime() / DAY, Component.translatable("hold.medievalrpg.news.learns." + folk.skill, one.name(), role(one.role())));
    }

    static MutableComponent role(String role) {
        return Component.translatable("trade.medievalrpg.role." + (role.isEmpty() ? "home" : role));
    }

    static Component money(long copper) {
        return rpg.medievalrpg.npc.NpcErrands.money(copper);
    }

    // ---- the store

    static void pile(Hold hold, Item item, int count) {
        for (var stack : hold.goods) if (stack.is(item) && stack.isComponentsPatchEmpty()) {
            // More than this nobody would ever come to fetch.
            stack.setCount(Math.min(999, stack.getCount() + count));
            return;
        }
        if (count > 0 && hold.goods.size() < Hold.PILE) hold.goods.add(new ItemStack(item, count));
    }

    /** The barrels of the store, if that part of the world is there. */
    static List<Container> barrels(ServerLevel level, Hold hold) {
        var all = new ArrayList<Container>();
        for (var store : hold.whole(Kind.STORE)) {
            if (!level.isLoaded(store.station())) continue;
            for (var thing : Rooms.around(level, store.station()).things().entrySet()) if (barrel(thing.getValue()) && level.getBlockEntity(thing.getKey()) instanceof Container container) all.add(container);
        }
        return all;
    }

    private static boolean barrel(BlockState state) {
        return state.is(Tags.Blocks.BARRELS);
    }

    /** What is piled up goes into the barrels as long as there is room. */
    static void stow(ServerLevel level, Hold hold) {
        if (hold.goods.isEmpty() || !hold.has(Kind.STORE)) return;
        var barrels = barrels(level, hold);
        for (var goods : hold.goods) for (var barrel : barrels) {
            if (goods.isEmpty()) break;
            put(barrel, goods);
        }
        hold.goods.removeIf(ItemStack::isEmpty);
    }

    private static void put(Container barrel, ItemStack goods) {
        for (int pass = 0; pass < 2; pass++) for (int slot = 0; slot < barrel.getContainerSize() && !goods.isEmpty(); slot++) {
            var there = barrel.getItem(slot);
            if (pass == 0 ? there.isEmpty() || !ItemStack.isSameItemSameComponents(there, goods) : !there.isEmpty()) continue;
            int most = Math.min(goods.getMaxStackSize(), barrel.getMaxStackSize());
            if (there.isEmpty()) barrel.setItem(slot, goods.split(most));
            else {
                int more = Math.min(goods.getCount(), most - there.getCount());
                if (more <= 0) continue;
                there.grow(more);
                goods.shrink(more);
                barrel.setChanged();
            }
        }
    }

    /** What there is to eat in the store goes to the larder, until there is enough for a few days. */
    static void cook(ServerLevel level, Hold hold) {
        if (hold.larder < hold.people * 3) hold.larder += cook(level, hold, hold.people * 3 - hold.larder);
    }

    /** What there is to eat in the store, up to {@code wanted} meals, plain things first. */
    private static double cook(ServerLevel level, Hold hold, double wanted) {
        double got = 0;
        var from = new ArrayList<Container>(barrels(level, hold));
        for (var barrel : from) for (int slot = 0; slot < barrel.getContainerSize() && got < wanted; slot++) {
            var stack = barrel.getItem(slot);
            double meal = meal(stack);
            if (meal <= 0) continue;
            int count = (int) Math.min(stack.getCount(), Math.ceil((wanted - got) / meal));
            stack.shrink(count);
            barrel.setChanged();
            got += count * meal;
        }
        for (var stack : hold.goods) {
            double meal = meal(stack);
            if (meal <= 0 || got >= wanted) continue;
            int count = (int) Math.min(stack.getCount(), Math.ceil((wanted - got) / meal));
            stack.shrink(count);
            got += count * meal;
        }
        hold.goods.removeIf(ItemStack::isEmpty);
        return got;
    }

    /** How many meals one of {@code stack} is; nothing for what does harm or is too good for every day. */
    static double meal(ItemStack stack) {
        var food = stack.get(DataComponents.FOOD);
        if (food == null || !food.effects().isEmpty() || stack.is(Items.GOLDEN_CARROT) || stack.is(Tags.Items.FOODS_GOLDEN) || !stack.isComponentsPatchEmpty()) return 0;
        return food.nutrition() / 5.0;
    }

    /** What is in the store and what is piled up, for whoever builds. */
    static int count(ServerLevel level, Hold hold, java.util.function.Predicate<ItemStack> what) {
        int count = 0;
        for (var barrel : barrels(level, hold)) for (int slot = 0; slot < barrel.getContainerSize(); slot++) if (what.test(barrel.getItem(slot))) count += barrel.getItem(slot).getCount();
        for (var stack : hold.goods) if (what.test(stack)) count += stack.getCount();
        return count;
    }

    static void take(ServerLevel level, Hold hold, java.util.function.Predicate<ItemStack> what, int count) {
        for (var barrel : barrels(level, hold)) for (int slot = 0; slot < barrel.getContainerSize() && count > 0; slot++) {
            var stack = barrel.getItem(slot);
            if (!what.test(stack)) continue;
            int some = Math.min(count, stack.getCount());
            stack.shrink(some);
            barrel.setChanged();
            count -= some;
        }
        for (var stack : hold.goods) if (count > 0 && what.test(stack)) {
            int some = Math.min(count, stack.getCount());
            stack.shrink(some);
            count -= some;
        }
        hold.goods.removeIf(ItemStack::isEmpty);
    }

    static Set<Kind> wanted(ServerLevel level, Hold hold) {
        var wanted = new HashSet<Kind>();
        for (var building : hold.buildings) if (building.whole() && building.jobs() > 0 && workers(level, hold, building.kind()).stream().filter(one -> building.work().equals(one.work())).count() < building.jobs()) wanted.add(building.kind());
        return wanted;
    }
}
