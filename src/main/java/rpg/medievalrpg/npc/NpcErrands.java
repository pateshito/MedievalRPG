package rpg.medievalrpg.npc;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.ErrandPackets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * Personal errands of settlement villagers (master specification, section 22).
 *
 * <p>The clock is a counter of server ticks kept in the overworld's saved data: it only moves while the server runs
 * and is not paused, and sleeping or {@code /time set} do not touch it. Every {@code interval} of that time, each
 * settlement with a player nearby picks a random adult resident with nothing pending and offers one errand that suits
 * its role, preferring materials its workshop lacks. An offer nobody accepts expires after {@code offer} minutes.
 * The next round is always scheduled from the current time, so a long pause never produces a burst of offers.
 *
 * <p>One player takes an offer; from then on only that player sees it. A shopkeeper puts the reward aside from its
 * capital when it makes the offer and gets it back if the errand expires or fails; a neighbour without capital pays
 * from the village, an explicit money source. Delivered goods go into the villager's inventory, where its workshop
 * can use them. Finished, failed and expired errands are removed and never come back.
 */
public final class NpcErrands {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** How close the player has to be to the villager to accept or hand in. */
    public static final double REACH = 8;
    /** Villagers farther than this from a player show it no marks. */
    static final double MARK_RANGE = 64;
    private static final RandomSource RANDOM = RandomSource.create();
    private static Supplier<ErrandCatalog> catalog = () -> ErrandCatalog.DEFAULT;
    /** The marks each player was last sent, so an unchanged list is not sent again. */
    private static final Map<ServerPlayer, List<ErrandPackets.Mark>> SENT_MARKS = new WeakHashMap<>();
    /** The map targets each player was last sent. */
    private static final Map<ServerPlayer, List<ErrandPackets.Target>> SENT_TARGETS = new WeakHashMap<>();
    /** Where each player opened the journal from, to refresh the same view after an answer. */
    private static final Map<ServerPlayer, Source> OPENED_FROM = new WeakHashMap<>();

    /**
     * Where the journal was opened: a villager, a guild board or both (the guild master). {@code guild} is the village
     * whose guild and contracts are shown, or null for a villager that is not a guild master.
     */
    /** Where the journal was opened: a villager, a board, and the guild ({@code theme} "" for adventurers) shown. */
    record Source(UUID villager, BlockPos board, BlockPos guild, String theme) {}

    public enum State {
        AVAILABLE, ACCEPTED, IN_PROGRESS, READY_TO_TURN_IN, COMPLETED, FAILED, EXPIRED;

        /** Taken by a player and not finished yet. */
        public boolean taken() {
            return this == ACCEPTED || this == IN_PROGRESS || this == READY_TO_TURN_IN;
        }

        public boolean open() {
            return this == AVAILABLE || taken();
        }
    }

    static final class Errand {
        final UUID id;
        final String definition;
        final String type;
        final String target;
        final int count;
        final long copper;
        final int xp;
        final int friendship;
        final int timeLimitTicks;
        /** The resident that gives it; for a contract, the guild master, replaced by a successor if it dies. */
        UUID giver;
        String giverName;
        final BlockPos village;
        final long created;
        final long offerUntil;
        /** Whether the reward was put aside from the giver's capital. */
        final boolean funded;
        State state = State.AVAILABLE;
        UUID player;
        int progress;
        /** Clock time by which an accepted errand has to be handed in; 0 without a limit. */
        long deadline;
        /** For a visit, the person's name; for an exploration, the coordinates. Empty otherwise. */
        String targetName = "";
        /** A guild contract from the board, with the rank it needs (0 = E) and the reputation it gives. */
        boolean contract;
        int rank;
        int reputation;
        /** The guild that posted the contract: "" for the adventurers' guild, else a GuildCatalog theme. */
        String guild = "";
        /** A shared hunt: up to GuildCatalog.COOP_HELPERS more members can join the player who took it. */
        boolean coop;
        final java.util.Set<UUID> helpers = new java.util.LinkedHashSet<>();

        /** Whether several share the work and the pay. */
        boolean shared() {
            return coop || !helpers.isEmpty();
        }

        /** Whether the player took this errand or helps with it. */
        boolean party(UUID someone) {
            return someone.equals(player) || helpers.contains(someone);
        }

        Errand(UUID id, String definition, String type, String target, int count, long copper, int xp, int friendship,
               int timeLimitTicks, UUID giver, String giverName, BlockPos village, long created, long offerUntil,
               boolean funded) {
            this.id = id;
            this.definition = definition;
            this.type = type;
            this.target = target;
            this.count = count;
            this.copper = copper;
            this.xp = xp;
            this.friendship = friendship;
            this.timeLimitTicks = timeLimitTicks;
            this.giver = giver;
            this.giverName = giverName;
            this.village = village;
            this.created = created;
            this.offerUntil = offerUntil;
            this.funded = funded;
        }

        boolean gather() {
            return ErrandCatalog.GATHER.equals(type) || ErrandCatalog.CRAFT.equals(type);
        }

        boolean hunt() {
            return ErrandCatalog.HUNT.equals(type);
        }

        boolean travel() {
            return ErrandCatalog.PLACE_TYPES.contains(type) || ErrandCatalog.PERSON_TYPES.contains(type);
        }

        boolean is(String kind) {
            return kind.equals(type);
        }

        /** Where an exploration, an escort or a search leads, or null. */
        BlockPos place() {
            if (!ErrandCatalog.PLACE_TYPES.contains(type)) return null;
            var parts = target.split(",");
            try {
                return new BlockPos(Integer.parseInt(parts[0]), village.getY(), Integer.parseInt(parts[1]));
            } catch (RuntimeException invalid) {
                return null;
            }
        }

        /** The resident to visit or to take a parcel to, or null. */
        UUID person() {
            if (!ErrandCatalog.PERSON_TYPES.contains(type)) return null;
            try {
                return UUID.fromString(target);
            } catch (IllegalArgumentException invalid) {
                return null;
            }
        }

        /** Translation key or, for travel errands, the literal name of what is asked. */
        String label() {
            return travel() ? targetName : ErrandCatalog.label(type, target);
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putUUID("id", id);
            tag.putString("definition", definition);
            tag.putString("type", type);
            tag.putString("target", target);
            tag.putInt("count", count);
            tag.putLong("copper", copper);
            tag.putInt("xp", xp);
            tag.putInt("friendship", friendship);
            tag.putInt("time_limit", timeLimitTicks);
            tag.putUUID("giver", giver);
            tag.putString("giver_name", giverName);
            tag.putLong("village", village.asLong());
            tag.putLong("created", created);
            tag.putLong("offer_until", offerUntil);
            tag.putBoolean("funded", funded);
            tag.putString("state", state.name());
            if (player != null) tag.putUUID("player", player);
            tag.putInt("progress", progress);
            tag.putLong("deadline", deadline);
            tag.putString("target_name", targetName);
            tag.putBoolean("contract", contract);
            tag.putInt("rank", rank);
            tag.putInt("reputation", reputation);
            if (!guild.isEmpty()) tag.putString("guild", guild);
            if (coop) tag.putBoolean("coop", true);
            if (!helpers.isEmpty()) {
                var list = new net.minecraft.nbt.ListTag();
                for (var helper : helpers) list.add(net.minecraft.nbt.NbtUtils.createUUID(helper));
                tag.put("helpers", list);
            }
            return tag;
        }

        static Errand load(CompoundTag tag) {
            var errand = new Errand(tag.getUUID("id"), tag.getString("definition"), tag.getString("type"),
                    tag.getString("target"), Math.max(1, tag.getInt("count")),
                    Math.clamp(tag.getLong("copper"), 0, Currency.MAX_BALANCE), Math.max(0, tag.getInt("xp")),
                    Math.max(0, tag.getInt("friendship")), Math.max(0, tag.getInt("time_limit")), tag.getUUID("giver"),
                    tag.getString("giver_name"), BlockPos.of(tag.getLong("village")), tag.getLong("created"),
                    tag.getLong("offer_until"), tag.getBoolean("funded"));
            try {
                errand.state = State.valueOf(tag.getString("state"));
            } catch (IllegalArgumentException unknown) {
                errand.state = State.FAILED;
            }
            errand.player = tag.hasUUID("player") ? tag.getUUID("player") : null;
            errand.progress = Math.clamp(tag.getInt("progress"), 0, errand.count);
            errand.deadline = tag.getLong("deadline");
            errand.targetName = tag.getString("target_name");
            errand.contract = tag.getBoolean("contract");
            errand.rank = Math.clamp(tag.getInt("rank"), 0, GuildCatalog.RANKS.size() - 1);
            errand.reputation = Math.max(0, tag.getInt("reputation"));
            errand.guild = GuildCatalog.THEMES.containsKey(tag.getString("guild")) ? tag.getString("guild") : "";
            errand.coop = tag.getBoolean("coop");
            for (var element : tag.getList("helpers", net.minecraft.nbt.Tag.TAG_INT_ARRAY)) {
                if (errand.helpers.size() < GuildCatalog.COOP_HELPERS) errand.helpers.add(net.minecraft.nbt.NbtUtils.loadUUID(element));
            }
            return errand;
        }
    }

    /** Errands and their clock, kept with the overworld. */
    static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        long clock;
        long nextRound = -1;
        final Map<UUID, Errand> errands = new LinkedHashMap<>();
        /** The last resident of each village that made an offer, so the next round picks someone else. */
        final Map<Long, UUID> lastGiver = new LinkedHashMap<>();

        static Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_errands");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            data.clock = Math.max(0, tag.getLong("clock"));
            data.nextRound = tag.contains("next_round") ? tag.getLong("next_round") : -1;
            for (var element : tag.getList("errands", Tag.TAG_COMPOUND)) {
                var row = (CompoundTag) element;
                if (!row.hasUUID("id") || !row.hasUUID("giver")) continue;
                var errand = Errand.load(row);
                if (errand.state.open()) data.errands.put(errand.id, errand);
            }
            var last = tag.getCompound("last_giver");
            for (String key : last.getAllKeys()) {
                try {
                    if (last.hasUUID(key)) data.lastGiver.put(Long.parseLong(key), last.getUUID(key));
                } catch (NumberFormatException ignored) {
                    // A key written by another version; dropping it only allows a repeated giver once.
                }
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("version", 1);
            tag.putLong("clock", clock);
            tag.putLong("next_round", nextRound);
            var rows = new ListTag();
            for (var errand : errands.values()) rows.add(errand.save());
            tag.put("errands", rows);
            var last = new CompoundTag();
            lastGiver.forEach((village, giver) -> last.putUUID(Long.toString(village), giver));
            tag.put("last_giver", last);
            return tag;
        }
    }

    private NpcErrands() {}

    public static void setCatalog(Supplier<ErrandCatalog> source) {
        catalog = source;
    }

    static ErrandCatalog catalog() {
        return catalog.get();
    }

    // ---- clock and rounds

    public static void onServerTick(ServerTickEvent.Post event) {
        var server = event.getServer();
        var data = Data.get(server);
        data.clock++;
        if (data.nextRound < 0) data.nextRound = data.clock + catalog().intervalTicks();
        if (data.clock % 20 == 0) {
            update(server, data);
            data.setDirty();
        }
        if (data.clock >= data.nextRound) {
            data.nextRound = data.clock + catalog().intervalTicks();
            round(server.overworld(), false);
        }
        if (data.clock % 20 == 10) NpcGuilds.tick(server.overworld(), data);
    }

    /**
     * One round of offers: one per active settlement, or one in a random active settlement with the global scope.
     * {@code force} ignores whether a player is near. Returns how many errands were offered.
     */
    public static int round(ServerLevel level, boolean force) {
        var data = Data.get(level.getServer());
        var population = NpcPopulation.get(level);
        var villages = new ArrayList<BlockPos>(new LinkedHashSet<>(population.living.stream()
                .filter(NpcPopulation.Resident::adult).map(resident -> resident.village).toList()));
        Collections.shuffle(villages, new java.util.Random(RANDOM.nextLong()));
        var settings = catalog();
        int offered = 0;
        for (var village : villages) {
            if (!force && !active(level, village, settings.activeRadius())) continue;
            String problem = offer(level, data, population, village);
            if (problem == null) {
                offered++;
                if (settings.scope().equals(ErrandCatalog.SCOPE_GLOBAL)) break;
            } else {
                LOGGER.debug("No errand offered in the village at {}: {}", village.toShortString(), problem);
            }
        }
        if (villages.isEmpty()) LOGGER.debug("No errand offered: there are no settlements");
        return offered;
    }

    private static boolean active(ServerLevel level, BlockPos village, int radius) {
        double squared = (double) radius * radius;
        return level.players().stream().anyMatch(player -> !player.isSpectator()
                && player.distanceToSqr(village.getX() + 0.5, player.getY(), village.getZ() + 0.5) <= squared);
    }

    /** Makes one offer in a village; returns why none could be made, or null. */
    static String offer(ServerLevel level, Data data, NpcPopulation population, BlockPos village) {
        return offer(level, data, population, village, definition -> true);
    }

    /** As {@link #offer(ServerLevel, Data, NpcPopulation, BlockPos)}, choosing only among {@code allowed} definitions. */
    static String offer(ServerLevel level, Data data, NpcPopulation population, BlockPos village,
                        java.util.function.Predicate<ErrandCatalog.Definition> allowed) {
        var base = catalog();
        var settings = new ErrandCatalog(base.schemaVersion(), base.intervalMinutes(), base.offerMinutes(), base.scope(),
                base.activeRadius(), base.maxAvailablePerVillage(), base.maxActivePerPlayer(),
                base.definitions().stream().filter(allowed).toList());
        long available = data.errands.values().stream().filter(errand -> !errand.contract
                && errand.state == State.AVAILABLE && errand.village.equals(village)).count();
        if (available >= settings.maxAvailablePerVillage()) return "the village already has its maximum of offers";
        var busy = new java.util.HashSet<UUID>();
        for (var errand : data.errands.values()) if (!errand.contract) busy.add(errand.giver);
        var candidates = new ArrayList<NpcPopulation.Resident>();
        for (var resident : population.living) {
            if (resident.alive && resident.adult() && resident.village.equals(village) && !busy.contains(resident.id)
                    && settings.definitions().stream().anyMatch(definition -> definition.servesRole(resident.role))) {
                candidates.add(resident);
            }
        }
        if (candidates.size() > 1) {
            var last = data.lastGiver.get(village.asLong());
            candidates.removeIf(resident -> resident.id.equals(last));
        }
        if (candidates.isEmpty()) return "no resident can make an offer";
        var giver = candidates.get(RANDOM.nextInt(candidates.size()));
        var definition = choose(level, population, giver, settings);
        if (definition == null) return "no errand suits " + giver.role;
        int count = definition.min() + RANDOM.nextInt(definition.max() - definition.min() + 1);
        String target = definition.target();
        String targetName = "";
        if (ErrandCatalog.PLACE_TYPES.contains(definition.type())) {
            double angle = RANDOM.nextDouble() * Math.PI * 2;
            int x = village.getX() + (int) Math.round(Math.cos(angle) * count);
            int z = village.getZ() + (int) Math.round(Math.sin(angle) * count);
            target = x + "," + z;
            targetName = x + ", " + z;
            count = 1;
        } else if (ErrandCatalog.PERSON_TYPES.contains(definition.type())) {
            var people = people(population, giver, definition.target());
            if (people.isEmpty()) return "nobody to visit for " + definition.id();
            var person = people.get(RANDOM.nextInt(people.size()));
            target = person.id.toString();
            targetName = fullName(person);
            count = 1;
        }
        long copper = definition.copper(count);
        boolean funded = giver.capital >= copper && copper > 0;
        if (funded) {
            giver.capital -= copper;
            population.setDirty();
        }
        String name = fullName(giver);
        var errand = new Errand(UUID.randomUUID(), definition.id(), definition.type(), target, count,
                copper, definition.xp(), definition.friendship(), definition.timeLimitMinutes() * 1_200, giver.id, name,
                village, data.clock, data.clock + settings.offerTicks(), funded);
        errand.targetName = targetName;
        data.errands.put(errand.id, errand);
        data.lastGiver.put(village.asLong(), giver.id);
        data.setDirty();
        LOGGER.debug("{} offers the errand {} ({} × {})", name, definition.id(), count, target);
        return null;
    }

    /**
     * The storekeeper asks for an escort along the first stretch of the caravan's road, to {@code stretch}. It is paid
     * from the store's capital when it can afford it, and skipped if the storekeeper already has an open errand.
     */
    static void offerCaravanEscort(ServerLevel level, NpcPopulation.Resident keeper, BlockPos stretch) {
        var data = Data.get(level.getServer());
        if (data.errands.values().stream().anyMatch(errand -> !errand.contract && errand.giver.equals(keeper.id))) return;
        long copper = 60;
        boolean funded = keeper.capital >= copper;
        if (funded) {
            keeper.capital -= copper;
            NpcPopulation.get(level).setDirty();
        }
        var errand = new Errand(UUID.randomUUID(), NpcCaravans.ESCORT_ERRAND, ErrandCatalog.ESCORT,
                stretch.getX() + "," + stretch.getZ(), 1, funded ? copper : 0, 60, 4, 20 * 1_200, keeper.id,
                fullName(keeper), keeper.village, data.clock, data.clock + catalog().offerTicks(), funded);
        errand.targetName = stretch.getX() + ", " + stretch.getZ();
        data.errands.put(errand.id, errand);
        data.setDirty();
    }

    static String fullName(NpcPopulation.Resident resident) {
        return resident.identity.name() + (resident.surname.isEmpty() ? "" : " " + resident.surname);
    }

    /**
     * Living relatives of the giver in its village (partner, parents, children), everyone else there, or for
     * {@value ErrandCatalog#WORKSHOP} the adults of the village that keep a shop or workshop.
     */
    static List<NpcPopulation.Resident> people(NpcPopulation population, NpcPopulation.Resident giver, String who) {
        var people = new ArrayList<NpcPopulation.Resident>();
        for (var other : population.living) {
            if (other == giver || !other.alive || !other.village.equals(giver.village)) continue;
            if (ErrandCatalog.WORKSHOP.equals(who)) {
                if (other.adult() && !NpcRoles.NEIGHBOR.equals(other.role) && !other.role.equals(giver.role)) people.add(other);
                continue;
            }
            boolean relative = other.id.equals(giver.partner) || other.id.equals(giver.parentA)
                    || other.id.equals(giver.parentB) || giver.id.equals(other.parentA) || giver.id.equals(other.parentB);
            if (ErrandCatalog.FAMILY.equals(who) == relative) people.add(other);
        }
        return people;
    }

    private static boolean hasYoungChildren(NpcPopulation population, NpcPopulation.Resident giver) {
        return population.living.stream().anyMatch(other -> other.alive && !other.adult()
                && (giver.id.equals(other.parentA) || giver.id.equals(other.parentB)));
    }

    /**
     * A random definition for the giver's role. Materials its workshop is short of, errands that suit its character and,
     * for parents of young children, errands about the family weigh three times as much. A visit needs someone to visit.
     */
    private static ErrandCatalog.Definition choose(ServerLevel level, NpcPopulation population,
                                                   NpcPopulation.Resident giver, ErrandCatalog settings) {
        var options = settings.definitions().stream().filter(definition -> definition.servesRole(giver.role))
                .filter(definition -> !ErrandCatalog.PERSON_TYPES.contains(definition.type())
                        || !people(population, giver, definition.target()).isEmpty())
                .toList();
        if (options.isEmpty()) return null;
        var shop = NpcTrade.catalog().shop(giver.role, giver.identity.race());
        var entity = level.getEntity(giver.id) instanceof Villager villager ? villager : null;
        int[] weights = new int[options.size()];
        int total = 0;
        for (int index = 0; index < options.size(); index++) {
            var definition = options.get(index);
            int weight = definition.weight();
            if (definition.traits().contains(giver.identity.trait())) weight *= 3;
            if (definition.withChildren() && hasYoungChildren(population, giver)) weight *= 3;
            if (shop != null && entity != null && definition.gather() && !definition.target().startsWith("#")) {
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                        net.minecraft.resources.ResourceLocation.parse(definition.target()));
                int stock = entity.getInventory().countItem(item);
                boolean short_ = shop.production().stream().flatMap(recipe -> recipe.inputs().stream())
                        .anyMatch(input -> input.resolve() == item && stock < input.count() * 2);
                if (short_) weight *= 3;
            }
            weights[index] = weight;
            total += weight;
        }
        int draw = RANDOM.nextInt(total);
        for (int index = 0; index < options.size(); index++) {
            draw -= weights[index];
            if (draw < 0) return options.get(index);
        }
        return options.getLast();
    }

    // ---- upkeep

    /** Once a second: expiry, deadlines, missing givers, the state of gather errands and the marks. */
    static void update(MinecraftServer server, Data data) {
        var level = server.overworld();
        var population = NpcPopulation.get(level);
        for (var errand : List.copyOf(data.errands.values())) {
            var giver = population.residents.get(errand.giver);
            var owner = errand.player == null ? null : server.getPlayerList().getPlayer(errand.player);
            if (errand.contract && (giver == null || !giver.present())) {
                // The guild outlives its master: the successor takes the contract over.
                var successor = NpcGuilds.master(population, errand.village, errand.guild);
                if (successor != null) {
                    errand.giver = successor.id;
                    errand.giverName = fullName(successor);
                    data.setDirty();
                    giver = successor;
                }
            }
            if (giver == null || !giver.present()) {
                close(server, data, errand, errand.state == State.AVAILABLE ? State.EXPIRED : State.FAILED,
                        "errand.medievalrpg.failed.giver", owner);
            } else if (errand.state == State.AVAILABLE && data.clock >= errand.offerUntil) {
                close(server, data, errand, State.EXPIRED, null, null);
            } else if (errand.state.taken() && errand.deadline > 0 && data.clock >= errand.deadline) {
                close(server, data, errand, State.FAILED, "errand.medievalrpg.failed.late", owner);
            } else if (errand.state.taken() && errand.gather() && owner != null) {
                refreshGather(errand, owner);
            } else if (errand.state.taken() && errand.travel()) {
                var person = errand.person() == null ? null : population.residents.get(errand.person());
                if (errand.person() != null && (person == null || !person.alive)) {
                    close(server, data, errand, State.FAILED, "errand.medievalrpg.failed.person", owner);
                } else if (errand.is(ErrandCatalog.TRANSPORT) || errand.is(ErrandCatalog.ESCORT)
                        || errand.is(ErrandCatalog.RECOVER)) {
                    if (owner != null) carry(level, data, errand, owner);
                } else if (owner != null && errand.progress < errand.count && arrived(owner, errand)) {
                    errand.progress = errand.count;
                    errand.state = State.READY_TO_TURN_IN;
                    data.setDirty();
                    owner.displayClientMessage(Component.translatable("errand.medievalrpg.ready", title(errand),
                            errand.progress, errand.count, errand.giverName), true);
                }
            }
        }
        for (var player : server.getPlayerList().getPlayers()) {
            if (data.clock % 100 == 0) dropStaleItems(player, data);
            sendMarks(player, data);
            sendTargets(player, data);
        }
    }

    // ---- parcels, escorts and lost things

    /** Whether the player carries the item of this errand. */
    static boolean carries(ServerPlayer player, Errand errand) {
        for (var stack : player.getInventory().items) {
            if (errand.id.equals(rpg.medievalrpg.item.ErrandItem.errand(stack))) return true;
        }
        return errand.id.equals(rpg.medievalrpg.item.ErrandItem.errand(player.getOffhandItem()));
    }

    /** Takes the item of this errand from the player; false if it is not there. */
    static boolean takeItem(ServerPlayer player, Errand errand) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (errand.id.equals(rpg.medievalrpg.item.ErrandItem.errand(inventory.getItem(slot)))) {
                inventory.removeItemNoUpdate(slot);
                inventory.setChanged();
                return true;
            }
        }
        return false;
    }

    /** Parcels and keepsakes of errands that are over vanish from the player's inventory. */
    static void dropStaleItems(ServerPlayer player, Data data) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var errand = rpg.medievalrpg.item.ErrandItem.errand(inventory.getItem(slot));
            if (errand != null && !data.errands.containsKey(errand)) {
                inventory.removeItemNoUpdate(slot);
                inventory.setChanged();
            }
        }
    }

    /**
     * Upkeep of a parcel, an escort or a search, once a second while its player is online. A parcel is delivered when
     * the player reaches the person with it; an escort is done when the giver stands at the place; a lost keepsake
     * appears on the ground when the player comes near the place, and the errand is ready while the player carries it.
     */
    private static void carry(ServerLevel level, Data data, Errand errand, ServerPlayer owner) {
        if (errand.is(ErrandCatalog.TRANSPORT)) {
            if (errand.progress < errand.count && arrived(owner, errand) && takeItem(owner, errand)) {
                errand.progress = errand.count;
                errand.state = State.READY_TO_TURN_IN;
                data.setDirty();
                owner.displayClientMessage(Component.translatable("errand.medievalrpg.delivered", errand.targetName,
                        errand.giverName), false);
            }
        } else if (errand.is(ErrandCatalog.ESCORT)) {
            // A caravan that is seen is escorted itself; otherwise the storekeeper goes ahead of it to look at the road.
            if (errand.progress < errand.count && (NpcCaravans.ESCORT_ERRAND.equals(errand.definition) && CaravanRoads.brought(errand.village, owner)
                    || level.getEntity(errand.giver) instanceof Villager giver
                    && near(giver.blockPosition(), errand.place(), 8) && owner.distanceToSqr(giver) <= 16 * 16)) {
                errand.progress = errand.count;
                errand.state = State.READY_TO_TURN_IN;
                data.setDirty();
                owner.displayClientMessage(Component.translatable("errand.medievalrpg.escorted" + (NpcCaravans.ESCORT_ERRAND.equals(errand.definition) ? ".caravan" : ""), errand.giverName), false);
            }
        } else {
            boolean carried = carries(owner, errand);
            var next = carried ? State.READY_TO_TURN_IN : errand.progress > 0 || errand.state == State.IN_PROGRESS
                    ? State.IN_PROGRESS : State.ACCEPTED;
            if (carried && errand.state != State.READY_TO_TURN_IN) {
                owner.displayClientMessage(Component.translatable("errand.medievalrpg.found", errand.giverName), false);
            }
            if (next != errand.state || errand.progress != (carried ? 1 : 0)) {
                errand.state = next;
                errand.progress = carried ? 1 : 0;
                data.setDirty();
            }
            if (!carried) placeLostItem(level, errand, owner);
        }
    }

    private static boolean near(BlockPos pos, BlockPos place, int radius) {
        if (place == null) return false;
        double dx = pos.getX() - place.getX();
        double dz = pos.getZ() - place.getZ();
        return dx * dx + dz * dz <= radius * radius;
    }

    /** Puts the lost keepsake on the ground at the place when the player comes within 24 blocks, unless it is there. */
    private static void placeLostItem(ServerLevel level, Errand errand, ServerPlayer owner) {
        var place = errand.place();
        if (place == null || owner.level() != level || !near(owner.blockPosition(), place, 24)
                || !level.hasChunkAt(place)) {
            return;
        }
        var ground = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, place);
        var area = new net.minecraft.world.phys.AABB(ground).inflate(12, 16, 12);
        boolean lying = !level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area,
                item -> errand.id.equals(rpg.medievalrpg.item.ErrandItem.errand(item.getItem()))).isEmpty();
        if (lying) return;
        var stack = rpg.medievalrpg.item.ErrandItem.of(rpg.medievalrpg.registry.ModItems.lostKeepsake(), errand.id,
                errand.giverName);
        var item = new net.minecraft.world.entity.item.ItemEntity(level, ground.getX() + 0.5, ground.getY() + 0.2,
                ground.getZ() + 0.5, stack, 0, 0, 0);
        item.setGlowingTag(true);
        level.addFreshEntity(item);
    }

    /** The player a resident follows on an escort errand, if that player is online and in the same level. */
    public static ServerPlayer escortLeader(ServerLevel level, UUID villager) {
        var data = Data.get(level.getServer());
        for (var errand : data.errands.values()) {
            if (errand.is(ErrandCatalog.ESCORT) && errand.state.taken() && villager.equals(errand.giver)
                    && errand.player != null) {
                if (NpcCaravans.ESCORT_ERRAND.equals(errand.definition) && (errand.progress >= errand.count || CaravanRoads.walks(errand.village))) return null;
                var player = level.getServer().getPlayerList().getPlayer(errand.player);
                return player != null && player.level() == level && !player.isSpectator() ? player : null;
            }
        }
        return null;
    }

    /** Who has undertaken to escort the caravan of {@code village} and has not done it yet, if they are there. */
    static ServerPlayer caravanEscort(ServerLevel level, BlockPos village) {
        for (var errand : Data.get(level.getServer()).errands.values()) {
            if (!NpcCaravans.ESCORT_ERRAND.equals(errand.definition) || !errand.village.equals(village) || !errand.state.taken() || errand.progress >= errand.count || errand.player == null) continue;
            var player = level.getServer().getPlayerList().getPlayer(errand.player);
            return player != null && player.level() == level && !player.isSpectator() ? player : null;
        }
        return null;
    }

    /** Walks an escorted resident after its player: it keeps close and waits when the player is too far to follow. */
    public static void follow(Villager villager, ServerPlayer leader) {
        var brain = villager.getBrain();
        double distance = villager.distanceToSqr(leader);
        if (distance <= 3 * 3 || distance > 32 * 32) {
            brain.eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET);
            return;
        }
        brain.setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET,
                new net.minecraft.world.entity.ai.memory.WalkTarget(leader, 0.65F, 2));
    }

    /**
     * Sends the player the map points of its own errands when they change: the place to explore, the person to visit
     * (rounded to 4 blocks, so a walking villager is not resent every second) and the giver of an errand ready to hand
     * in. Only loaded villagers are placed; nothing loads chunks.
     */
    static void sendTargets(ServerPlayer player, Data data) {
        if (player instanceof FakePlayer) return;
        var targets = targets(player, data);
        if (targets.equals(SENT_TARGETS.get(player))) return;
        SENT_TARGETS.put(player, targets);
        PacketDistributor.sendToPlayer(player, new ErrandPackets.Targets(targets));
    }

    static List<ErrandPackets.Target> targets(ServerPlayer player, Data data) {
        var targets = new ArrayList<ErrandPackets.Target>();
        var level = player.server.overworld();
        for (var errand : data.errands.values()) {
            if (!player.getUUID().equals(errand.player) || !errand.state.taken() || targets.size() >= 32) continue;
            String label = clip(title(errand).getString());
            if (errand.state == State.READY_TO_TURN_IN) {
                if (level.getEntity(errand.giver) instanceof Villager giver) {
                    targets.add(new ErrandPackets.Target(errand.id, rounded(giver.blockPosition()), clip(errand.giverName),
                            ErrandPackets.TARGET_GIVER));
                }
            } else if (errand.place() != null) {
                targets.add(new ErrandPackets.Target(errand.id, errand.place(), label, ErrandPackets.TARGET_PLACE));
            } else if (errand.person() != null && level.getEntity(errand.person()) instanceof Villager person) {
                targets.add(new ErrandPackets.Target(errand.id, rounded(person.blockPosition()), clip(errand.targetName),
                        ErrandPackets.TARGET_PERSON));
            }
        }
        return List.copyOf(targets);
    }

    private static String clip(String text) {
        return text.length() > 60 ? text.substring(0, 60) : text;
    }

    private static BlockPos rounded(BlockPos pos) {
        return new BlockPos(pos.getX() & ~3, pos.getY(), pos.getZ() & ~3);
    }

    /** Whether the player has reached the place to explore, or the person to visit. */
    static boolean arrived(ServerPlayer player, Errand errand) {
        if (player.level() != player.server.overworld()) return false;
        var place = errand.place();
        if (place != null) {
            double dx = player.getX() - (place.getX() + 0.5);
            double dz = player.getZ() - (place.getZ() + 0.5);
            return dx * dx + dz * dz <= 16 * 16;
        }
        var person = errand.person();
        return person != null && player.serverLevel().getEntity(person) instanceof Villager villager
                && villager.isAlive() && player.distanceToSqr(villager) <= 5 * 5;
    }

    /** A gather errand is ready while the player carries enough plain units of what is asked. */
    private static void refreshGather(Errand errand, ServerPlayer player) {
        int carried = Math.min(errand.count,
                Wallet.plainCount(player.getInventory().items, ErrandCatalog.items(errand.target)));
        errand.progress = carried;
        errand.state = carried >= errand.count ? State.READY_TO_TURN_IN
                : carried > 0 ? State.IN_PROGRESS : State.ACCEPTED;
    }

    /** Ends an errand for good: gives back the reward put aside and tells its player, if any, why. */
    private static void close(MinecraftServer server, Data data, Errand errand, State end, String message,
                              ServerPlayer owner) {
        errand.state = end;
        data.errands.remove(errand.id);
        data.setDirty();
        if (end != State.COMPLETED) {
            if (errand.contract) {
                NpcGuilds.refund(server, errand);
            } else {
                refund(server.overworld(), errand);
            }
        }
        if (owner != null && message != null) {
            owner.displayClientMessage(Component.translatable(message, title(errand), errand.giverName), false);
        }
    }

    private static void refund(ServerLevel level, Errand errand) {
        if (!errand.funded) return;
        var population = NpcPopulation.get(level);
        var giver = population.residents.get(errand.giver);
        if (giver != null) {
            giver.capital = Math.min(Currency.MAX_BALANCE, Math.max(0, giver.capital) + errand.copper);
            population.setDirty();
        }
    }

    // ---- the player

    /** Whether talking to this villager has anything to do with errands for this player. */
    static boolean concerns(ServerPlayer player, Villager villager) {
        if (guildVillage(player, villager) != null) return true;
        var data = Data.get(player.server);
        return data.errands.values().stream().anyMatch(errand -> !errand.contract && errand.giver.equals(villager.getUUID())
                && (errand.state == State.AVAILABLE || player.getUUID().equals(errand.player)));
    }

    /** The village of a guild master (or a themed guild's leader), or null for any other villager. */
    private static BlockPos guildVillage(ServerPlayer player, Villager villager) {
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        return resident != null && resident.present() && resident.adult() && NpcGuilds.themeLedBy(resident.role) != null
                ? resident.village : null;
    }

    /** The guild a villager leads: "" for the guild master, a theme for a themed guild, "" for anyone else. */
    private static String guildTheme(ServerPlayer player, Villager villager) {
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        String theme = resident == null ? null : NpcGuilds.themeLedBy(resident.role);
        return theme == null ? "" : theme;
    }

    /**
     * Opens the journal from a villager: what it offers now and the player's own errands; the guild master adds the
     * adventurers' guild, and the market, smithy and instructor their themed guild.
     */
    static void open(ServerPlayer player, Villager villager) {
        var source = new Source(villager.getUUID(), null, guildVillage(player, villager), guildTheme(player, villager));
        OPENED_FROM.put(player, source);
        send(player, source);
    }

    /** Opens the guild board at {@code pos}: the contracts of the nearest village's guild. False if there is none. */
    public static boolean openBoard(ServerPlayer player, BlockPos pos) {
        var village = NpcGuilds.villageNear(player.serverLevel(), pos, 128);
        if (village == null) return false;
        if (!player.isCreative() && NpcLaw.war(player.serverLevel(), village, player)) {
            player.displayClientMessage(Component.translatable("siege.medievalrpg.enemy.board").withStyle(net.minecraft.ChatFormatting.RED), true);
            return true;
        }
        var source = new Source(null, pos.immutable(), village, "");
        OPENED_FROM.put(player, source);
        send(player, source);
        return true;
    }

    /** Opens the journal from its key, away from any villager. */
    public static void showJournal(ServerPlayer player) {
        OPENED_FROM.remove(player);
        send(player, null);
    }

    private static void send(ServerPlayer player, Source source) {
        if (player instanceof FakePlayer) return;
        var data = Data.get(player.server);
        var villager = source == null || source.villager() == null ? null
                : player.serverLevel().getEntity(source.villager()) instanceof Villager found ? found : null;
        var guildVillage = source == null ? null : source.guild();
        String theme = source == null ? "" : source.theme();
        var offers = new ArrayList<ErrandPackets.View>();
        var mine = new ArrayList<ErrandPackets.View>();
        for (var errand : data.errands.values()) {
            if (errand.party(player.getUUID())) {
                if (mine.size() < 16) mine.add(view(player, data, errand));
            } else if ((errand.state == State.AVAILABLE || joinable(errand)) && offers.size() < 8
                    && (errand.contract ? errand.village.equals(guildVillage) && errand.guild.equals(theme)
                    : villager != null && errand.giver.equals(villager.getUUID()))) {
                offers.add(view(player, data, errand));
            }
        }
        offers.sort(java.util.Comparator.comparingInt(view -> view.rank()));
        java.util.Optional<ErrandPackets.Guild> guild = java.util.Optional.empty();
        if (guildVillage != null) {
            int reputation = NpcGuilds.reputation(player.server, guildVillage, theme, player.getUUID());
            var settings = NpcGuilds.catalog();
            guild = java.util.Optional.of(new ErrandPackets.Guild(source.board() != null,
                    reputation < 0 ? -1 : settings.rank(reputation), Math.max(0, reputation),
                    reputation < 0 ? settings.rankThresholds().get(1) : settings.nextThreshold(reputation), theme));
        }
        String name = villager == null ? "" : MedievalVillagers.identity(villager).map(NpcIdentity::name).orElse("");
        int entityId = villager != null ? villager.getId() : source != null && source.board() != null ? -2 : -1;
        PacketDistributor.sendToPlayer(player, new ErrandPackets.Journal(entityId, name, offers, mine,
                catalog().maxActivePerPlayer(), guild));
    }

    private static ErrandPackets.View view(ServerPlayer player, Data data, Errand errand) {
        long until = errand.state == State.AVAILABLE ? errand.offerUntil : errand.deadline;
        int seconds = until <= 0 ? -1 : (int) Math.max(0, (until - data.clock) / 20);
        String problem = "";
        if ((errand.state == State.AVAILABLE || joinable(errand)) && errand.contract && !errand.party(player.getUUID())) {
            String why = contractProblem(player, errand);
            if (why != null) problem = why;
        }
        String label = errand.label();
        if (errand.coop) label = label + " (" + (errand.player == null ? 0 : 1 + errand.helpers.size()) + "/"
                + (1 + GuildCatalog.COOP_HELPERS) + ")";
        return new ErrandPackets.View(errand.id, errand.type, ErrandCatalog.icon(errand.type, errand.target),
                label, errand.count, errand.progress, errand.copper,
                errand.xp, errand.state.ordinal(), seconds, errand.giverName, errand.contract ? errand.rank : -1,
                errand.contract ? errand.reputation : 0, problem);
    }

    /** Whether others can still join this shared hunt: taken, unfinished and with room in the party. */
    static boolean joinable(Errand errand) {
        return errand.coop && errand.state.taken() && errand.state != State.READY_TO_TURN_IN
                && errand.helpers.size() < GuildCatalog.COOP_HELPERS;
    }

    /** Why the player cannot take this contract (not a member, rank too low), or null. */
    static String contractProblem(ServerPlayer player, Errand errand) {
        int reputation = NpcGuilds.reputation(player.server, errand.village, errand.guild, player.getUUID());
        if (reputation < 0) return "not_member";
        if (NpcGuilds.catalog().rank(reputation) < errand.rank) return "rank";
        return null;
    }

    /** Accepts, hands in or abandons an errand, as the player asked from the journal. */
    public static void act(ServerPlayer player, UUID id, int action) {
        var data = Data.get(player.server);
        var errand = data.errands.get(id);
        var source = OPENED_FROM.get(player);
        String problem;
        if (action == ErrandPackets.JOIN || action == ErrandPackets.LEAVE || action == ErrandPackets.CLASS_QUESTS) {
            problem = guildAction(player, source, action);
            if (problem == null && action == ErrandPackets.CLASS_QUESTS) return;
        } else if (errand == null) {
            problem = "gone";
        } else {
            problem = switch (action) {
                case ErrandPackets.ACCEPT -> accept(player, data, errand);
                case ErrandPackets.TURN_IN -> turnIn(player, data, errand);
                case ErrandPackets.ABANDON -> abandon(player, data, errand);
                default -> "gone";
            };
        }
        if (problem != null) {
            player.displayClientMessage(Component.translatable("errand.medievalrpg.problem." + problem), true);
        }
        sendMarks(player, data);
        send(player, OPENED_FROM.get(player));
    }

    /** Joins or leaves the guild the journal was opened from, or opens the class quests of its board. */
    private static String guildAction(ServerPlayer player, Source source, int action) {
        if (source == null || source.guild() == null || !nearSource(player, source)) return "away";
        return switch (action) {
            case ErrandPackets.JOIN -> NpcGuilds.join(player, source.guild(), source.theme()) ? null : "already_member";
            case ErrandPackets.LEAVE -> {
                var data = Data.get(player.server);
                for (var errand : List.copyOf(data.errands.values())) {
                    if (errand.contract && errand.village.equals(source.guild()) && errand.guild.equals(source.theme())
                            && errand.party(player.getUUID())) {
                        abandon(player, data, errand);
                    }
                }
                yield NpcGuilds.leave(player, source.guild(), source.theme()) ? null : "not_member";
            }
            case ErrandPackets.HALL -> {
                rpg.medievalrpg.stronghold.GuildHalls.direct(player, source.theme());
                yield null;
            }
            default -> {
                if (source.board() == null || Medievalrpg.quests() == null) yield "away";
                Medievalrpg.quests().open(player, new rpg.medievalrpg.player.skill.ClassQuests.Giver(
                        java.util.Optional.empty(), java.util.Optional.of(source.board())), "");
                yield null;
            }
        };
    }

    private static boolean nearSource(ServerPlayer player, Source source) {
        if (source.board() != null && player.distanceToSqr(source.board().getCenter()) <= REACH * REACH) return true;
        return source.villager() != null && player.serverLevel().getEntity(source.villager()) instanceof Villager villager
                && villager.isAlive() && player.distanceToSqr(villager) <= REACH * REACH;
    }

    /** The giver, if it is loaded, alive and within reach of the player. */
    private static Villager giverNearby(ServerPlayer player, Errand errand) {
        return player.serverLevel().getEntity(errand.giver) instanceof Villager villager && villager.isAlive()
                && player.distanceToSqr(villager) <= REACH * REACH ? villager : null;
    }

    /** Whether the player stands at the board of the contract's village, or by its guild master. */
    private static boolean contractDesk(ServerPlayer player, Errand errand) {
        if (giverNearby(player, errand) != null) return true;
        var source = OPENED_FROM.get(player);
        return source != null && source.board() != null && errand.guild.isEmpty() && errand.village.equals(source.guild())
                && player.distanceToSqr(source.board().getCenter()) <= REACH * REACH;
    }

    /** Takes an offer; returns a problem key or null. Only one player can take each offer. */
    static String accept(ServerPlayer player, Data data, Errand errand) {
        if (errand.party(player.getUUID())) return "taken";
        if (joinable(errand)) return joinParty(player, data, errand);
        if (errand.state != State.AVAILABLE) return "taken";
        if (errand.contract) {
            if (!contractDesk(player, errand)) return "away";
            String problem = contractProblem(player, errand);
            if (problem != null) return problem;
        } else {
            var villager = giverNearby(player, errand);
            if (villager == null) return "away";
            if (NpcSocial.refusesToTeach(NpcSocial.friendship(player, villager))) return "distrust";
        }
        if (active(player, data) >= catalog().maxActivePerPlayer()) return "full";
        if (errand.is(ErrandCatalog.TRANSPORT)) {
            var parcel = rpg.medievalrpg.item.ErrandItem.of(rpg.medievalrpg.registry.ModItems.errandParcel(), errand.id,
                    errand.targetName);
            if (!player.getInventory().add(parcel)) return "no_room";
        }
        errand.state = State.ACCEPTED;
        errand.player = player.getUUID();
        errand.deadline = errand.timeLimitTicks > 0 ? data.clock + errand.timeLimitTicks : 0;
        if (errand.gather()) refreshGather(errand, player);
        data.setDirty();
        player.displayClientMessage(Component.translatable("errand.medievalrpg.accepted", title(errand),
                errand.giverName), false);
        if (errand.hunt()) {
            rpg.medievalrpg.stronghold.Foes.pointTo(player, errand.target);
            share(player, data, errand);
        }
        rpg.medievalrpg.manual.Manual.done(player, rpg.medievalrpg.manual.FirstStep.ERRAND);
        return null;
    }

    /** The party close by goes on the hunt too, whoever has room for it and may take it. */
    private static void share(ServerPlayer player, Data data, Errand errand) {
        for (var mate : rpg.medievalrpg.party.Parties.mates(player, SHARED)) {
            if (errand.helpers.size() >= GuildCatalog.COOP_HELPERS) return;
            if (active(mate, data) >= catalog().maxActivePerPlayer() || errand.contract && contractProblem(mate, errand) != null) continue;
            errand.helpers.add(mate.getUUID());
            mate.displayClientMessage(Component.translatable("party.medievalrpg.shares", player.getDisplayName(), title(errand)).withStyle(net.minecraft.ChatFormatting.GOLD), false);
            rpg.medievalrpg.stronghold.Foes.pointTo(mate, errand.target);
            sendMarks(mate, data);
        }
    }

    /** How near the others of the party must be to go on a hunt with who takes it. */
    private static final int SHARED = 32;

    private static long active(ServerPlayer player, Data data) {
        return data.errands.values().stream().filter(other -> other.party(player.getUUID()) && other.state.taken()).count();
    }

    /** Joins a shared hunt someone else took, as one of its helpers. */
    static String joinParty(ServerPlayer player, Data data, Errand errand) {
        if (!contractDesk(player, errand)) return "away";
        String problem = contractProblem(player, errand);
        if (problem != null) return problem;
        if (active(player, data) >= catalog().maxActivePerPlayer()) return "full";
        errand.helpers.add(player.getUUID());
        data.setDirty();
        var message = Component.translatable("guild.medievalrpg.party_joined", player.getDisplayName(), title(errand));
        for (var member : partyOnline(player.server, errand)) member.displayClientMessage(message, false);
        rpg.medievalrpg.manual.Manual.done(player, rpg.medievalrpg.manual.FirstStep.ERRAND);
        return null;
    }

    /** The members of an errand's party who are online, the one who took it first. */
    static List<ServerPlayer> partyOnline(MinecraftServer server, Errand errand) {
        var members = new ArrayList<ServerPlayer>();
        if (errand.player != null && server.getPlayerList().getPlayer(errand.player) instanceof ServerPlayer owner) {
            members.add(owner);
        }
        for (var helper : errand.helpers) {
            if (server.getPlayerList().getPlayer(helper) instanceof ServerPlayer online) members.add(online);
        }
        return members;
    }

    /** Hands in a finished errand: takes the goods once, pays the reward and the XP. */
    static String turnIn(ServerPlayer player, Data data, Errand errand) {
        if (!errand.party(player.getUUID()) || !errand.state.taken()) return "not_yours";
        var villager = giverNearby(player, errand);
        if (villager == null && !(errand.contract && contractDesk(player, errand))) return "away";
        var goods = new ArrayList<ItemStack>();
        if (errand.gather()) {
            var wanted = ErrandCatalog.items(errand.target);
            if (Wallet.plainCount(player.getInventory().items, wanted) < errand.count) return "missing_items";
            int left = errand.count;
            for (var stack : player.getInventory().items) {
                if (left == 0) break;
                if (wanted.test(stack) && stack.getComponentsPatch().isEmpty()) {
                    int taken = Math.min(left, stack.getCount());
                    goods.add(stack.copyWithCount(taken));
                    left -= taken;
                }
            }
            if (!Wallet.exchange(player, wanted, errand.count, errand.copper)) return "no_room";
        } else {
            if (errand.progress < errand.count) return "unfinished";
            if (errand.is(ErrandCatalog.RECOVER) && !carries(player, errand)) return "missing_items";
            // A shared hunt splits the money evenly; a helper whose pouch cannot take it leaves it to whoever hands in.
            var party = errand.shared() ? partyOnline(player.server, errand) : List.<ServerPlayer>of();
            long share = party.isEmpty() ? 0 : errand.copper / Math.max(1, 1 + errand.helpers.size());
            long given = 0;
            var paid = new ArrayList<ServerPlayer>();
            for (var member : party) {
                if (member != player && share > 0 && Wallet.canDeposit(member, share)) {
                    given += share;
                    paid.add(member);
                }
            }
            if (!Wallet.exchange(player, stack -> false, 0, errand.copper - given)) return "no_room";
            for (var member : paid) Wallet.deposit(member, share);
            if (errand.is(ErrandCatalog.RECOVER)) takeItem(player, errand);
            for (var member : party) {
                if (member == player) continue;
                if (errand.xp > 0 && Medievalrpg.progression() != null) Medievalrpg.progression().awardXp(member, errand.xp);
                NpcGuilds.award(member, errand.village, errand.guild, errand.reputation);
                member.displayClientMessage(Component.translatable("errand.medievalrpg.completed", title(errand),
                        money(paid.contains(member) ? share : 0), errand.xp), false);
            }
        }
        // The villager keeps what it asked for, as far as it has room: its workshop can use it. Goods for a contract
        // handed in at the board go to the guild, outside the simulation.
        if (villager != null) {
            var stock = villager.getInventory().getItems();
            for (var stack : goods) Wallet.insert(stock, stack);
            villager.getInventory().setChanged();
        }
        close(player.server, data, errand, State.COMPLETED, null, null);
        if (NpcCaravans.ESCORT_ERRAND.equals(errand.definition)) NpcCaravans.escorted(player.serverLevel(), errand.village);
        if (errand.xp > 0 && Medievalrpg.progression() != null) Medievalrpg.progression().awardXp(player, errand.xp);
        if (errand.friendship > 0 && villager != null) NpcSocial.changeFriendship(player, villager, errand.friendship);
        if (errand.contract) {
            NpcGuilds.award(player, errand.village, errand.guild, errand.reputation);
        } else {
            NpcGuilds.award(player, errand.village, NpcGuilds.HELP_REPUTATION);
            rpg.medievalrpg.player.Milestones.grant(player, "first_errand");
        }
        long bonus = rpg.medievalrpg.accessory.TrinketPowers.errandBonus(player, errand.copper);
        if (bonus > 0) {
            if (!Wallet.exchange(player, stack -> false, 0, bonus)) {
                for (long left = bonus; left > 0; left -= 64) {
                    player.drop(new ItemStack(rpg.medievalrpg.registry.ModItems.coin(rpg.medievalrpg.economy.Currency.COPPER), (int) Math.min(64, left)), false);
                }
            }
            player.sendSystemMessage(Component.translatable("accessory.medievalrpg.medal", money(bonus)));
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.3F);
        player.displayClientMessage(Component.translatable("errand.medievalrpg.completed", title(errand),
                money(errand.copper), errand.xp), false);
        return null;
    }

    /** Gives up an errand: it fails for good and the villager is a little disappointed. */
    static String abandon(ServerPlayer player, Data data, Errand errand) {
        if (errand.helpers.remove(player.getUUID())) {
            data.setDirty();
            return null;
        }
        if (player.getUUID().equals(errand.player) && !errand.helpers.isEmpty() && errand.state.taken()) {
            // The first helper leads the hunt on.
            var next = errand.helpers.iterator().next();
            errand.helpers.remove(next);
            errand.player = next;
            data.setDirty();
            return null;
        }
        if (!player.getUUID().equals(errand.player) || !errand.state.taken()) return "not_yours";
        close(player.server, data, errand, State.FAILED, "errand.medievalrpg.abandoned", player);
        if (player.serverLevel().getEntity(errand.giver) instanceof Villager villager) {
            NpcSocial.changeFriendship(player, villager, -2);
        }
        return null;
    }

    /** Counts a kill for the hunt errands of the killer and of the party close by, once for each errand. */
    public static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        var data = Data.get(player.server);
        var hunters = rpg.medievalrpg.party.Parties.hunters(player);
        for (var errand : data.errands.values()) {
            var those = hunters.stream().filter(hunter -> errand.party(hunter.getUUID())).toList();
            if (those.isEmpty() || !errand.state.taken() || !errand.hunt()
                    || errand.progress >= errand.count || !ErrandCatalog.counts(errand.target, event.getEntity())) {
                continue;
            }
            errand.progress++;
            errand.state = errand.progress >= errand.count ? State.READY_TO_TURN_IN : State.IN_PROGRESS;
            data.setDirty();
            for (var hunter : those) hunter.displayClientMessage(Component.translatable(errand.state == State.READY_TO_TURN_IN
                    ? "errand.medievalrpg.ready" : "errand.medievalrpg.progress", title(errand), errand.progress,
                    errand.count, errand.giverName), true);
        }
    }

    // ---- marks

    /** Sends the player the marks over nearby givers if they changed since the last time. */
    static void sendMarks(ServerPlayer player, Data data) {
        if (player instanceof FakePlayer) return;
        var marks = marks(player, data);
        if (marks.equals(SENT_MARKS.get(player))) return;
        SENT_MARKS.put(player, marks);
        PacketDistributor.sendToPlayer(player, new ErrandPackets.Marks(marks));
    }

    /** Ready to hand in outranks a new offer, which outranks an errand in progress. */
    static List<ErrandPackets.Mark> marks(ServerPlayer player, Data data) {
        if (player.level() != player.server.overworld()) return List.of();
        var kinds = new LinkedHashMap<Integer, Integer>();
        for (var errand : data.errands.values()) {
            int kind;
            if (errand.state == State.AVAILABLE) {
                kind = errand.contract ? ErrandPackets.MARK_GUILD : ErrandPackets.MARK_OFFER;
            } else if (player.getUUID().equals(errand.player)) {
                kind = errand.state == State.READY_TO_TURN_IN ? ErrandPackets.MARK_READY : ErrandPackets.MARK_PROGRESS;
            } else {
                continue;
            }
            var entity = player.serverLevel().getEntity(errand.giver);
            if (entity == null || entity.distanceToSqr(player) > MARK_RANGE * MARK_RANGE) continue;
            kinds.merge(entity.getId(), kind, (old, next) -> rank(next) > rank(old) ? next : old);
        }
        var marks = new ArrayList<ErrandPackets.Mark>();
        kinds.forEach((entity, kind) -> marks.add(new ErrandPackets.Mark(entity, kind)));
        return marks.size() > 256 ? List.copyOf(marks.subList(0, 256)) : List.copyOf(marks);
    }

    private static int rank(int kind) {
        return switch (kind) {
            case ErrandPackets.MARK_READY -> 3;
            case ErrandPackets.MARK_OFFER -> 2;
            case ErrandPackets.MARK_GUILD -> 1;
            default -> 0;
        };
    }

    // ---- text

    /** «Bring 6 × Iron Ingot» or «Hunt 4 × Zombie». */
    static Component title(Errand errand) {
        return Component.translatable("errand.medievalrpg.title." + (NpcCaravans.ESCORT_ERRAND.equals(errand.definition) ? "caravan" : errand.type), errand.count,
                errand.travel() ? Component.literal(errand.targetName) : Component.translatable(errand.label()));
    }

    /** Short amount such as «1p 20c», with the same keys as the shop. */
    public static Component money(long copper) {
        MutableComponent text = Component.empty();
        long gold = Currency.GOLD.units(copper);
        long silver = Currency.SILVER.units(copper % Currency.GOLD.copperValue());
        long rest = copper % Currency.SILVER.copperValue();
        boolean any = false;
        if (gold > 0) {
            text.append(Component.translatable("trade.medievalrpg.gold_short", gold));
            any = true;
        }
        if (silver > 0) {
            if (any) text.append(" ");
            text.append(Component.translatable("trade.medievalrpg.silver_short", silver));
            any = true;
        }
        if (rest > 0 || !any) {
            if (any) text.append(" ");
            text.append(Component.translatable("trade.medievalrpg.copper_short", rest));
        }
        return text;
    }

    // ---- administration and tests

    /** The open errands, for the debug command. */
    public static List<String> describe(MinecraftServer server) {
        var data = Data.get(server);
        var lines = new ArrayList<String>();
        for (var errand : data.errands.values()) {
            long left = ((errand.state == State.AVAILABLE ? errand.offerUntil : errand.deadline) - data.clock) / 20;
            lines.add(errand.giverName + " — " + errand.definition + " ×" + errand.count + " — " + errand.state
                    + (errand.player == null ? "" : " — " + errand.player) + " — " + errand.progress + "/" + errand.count
                    + (errand.state == State.AVAILABLE || errand.deadline > 0 ? " — " + left + " s" : ""));
        }
        return lines;
    }

    /** Seconds of active server time until the next round. */
    public static long secondsToNextRound(MinecraftServer server) {
        var data = Data.get(server);
        return Math.max(0, (data.nextRound - data.clock) / 20);
    }
}
