package rpg.medievalrpg.npc;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;
import rpg.medievalrpg.economy.Currency;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The guild of every settlement (master spec, section 24): its members and their reputation, its treasury and the
 * contracts it posts on its board. Joining is free and a player may belong to the guild of several villages; the
 * rank (E to SS) follows the reputation earned in each one and never limits attributes. Contracts are errands of the
 * {@link NpcErrands} engine marked as contracts: the guild master is their giver (a successor takes them over), they
 * need a rank, give reputation, are paid from the treasury and follow their own posting and expiry times.
 */
public final class NpcGuilds {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final RandomSource RANDOM = RandomSource.create();
    static final String MASTER_ROLE = "guild";
    /** Reputation for each personal errand a member finishes in the guild's village: helping counts too. */
    static final int HELP_REPUTATION = 2;
    private static Supplier<GuildCatalog> catalog = () -> GuildCatalog.DEFAULT;

    private NpcGuilds() {}

    public static void setCatalog(Supplier<GuildCatalog> source) {
        catalog = source;
    }

    static GuildCatalog catalog() {
        return catalog.get();
    }

    static final class Guild {
        long treasury = -1;
        long refilledDay = -1;
        long nextPost = -1;
        final Map<UUID, Integer> members = new LinkedHashMap<>();
    }

    static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        final Map<Long, Guild> guilds = new LinkedHashMap<>();
        /** The themed guilds (GuildCatalog.THEMES) of each village, by theme. */
        final Map<String, Map<Long, Guild>> themed = new LinkedHashMap<>();

        Map<Long, Guild> of(String theme) {
            return theme.isEmpty() ? guilds : themed.computeIfAbsent(theme, key -> new LinkedHashMap<>());
        }

        static Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_guilds");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            for (var element : tag.getList("guilds", Tag.TAG_COMPOUND)) {
                var row = (CompoundTag) element;
                String theme = row.getString("theme");
                if (!theme.isEmpty() && !GuildCatalog.THEMES.containsKey(theme)) continue;
                var guild = new Guild();
                guild.treasury = row.contains("treasury") ? Math.clamp(row.getLong("treasury"), 0, Currency.MAX_BALANCE) : -1;
                guild.refilledDay = row.getLong("refilled_day");
                guild.nextPost = row.contains("next_post") ? row.getLong("next_post") : -1;
                for (var member : row.getList("members", Tag.TAG_COMPOUND)) {
                    var entry = (CompoundTag) member;
                    if (entry.hasUUID("player")) {
                        guild.members.put(entry.getUUID("player"), Math.max(0, entry.getInt("reputation")));
                    }
                }
                data.of(theme).put(row.getLong("village"), guild);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var rows = new ListTag();
            var all = new LinkedHashMap<String, Map<Long, Guild>>();
            all.put("", guilds);
            all.putAll(themed);
            all.forEach((theme, byVillage) -> byVillage.forEach((village, guild) -> {
                var row = new CompoundTag();
                row.putLong("village", village);
                if (!theme.isEmpty()) row.putString("theme", theme);
                if (guild.treasury >= 0) row.putLong("treasury", guild.treasury);
                row.putLong("refilled_day", guild.refilledDay);
                row.putLong("next_post", guild.nextPost);
                var members = new ListTag();
                guild.members.forEach((player, reputation) -> {
                    var entry = new CompoundTag();
                    entry.putUUID("player", player);
                    entry.putInt("reputation", reputation);
                    members.add(entry);
                });
                row.put("members", members);
                rows.add(row);
            }));
            tag.putInt("version", 1);
            tag.put("guilds", rows);
            return tag;
        }
    }

    /** The guild of a village, created with its starting treasury the first time it is needed. */
    static Guild guild(MinecraftServer server, BlockPos village) {
        return guild(server, village, "");
    }

    /** A guild of a village: the adventurers' ({@code theme} empty) or a themed one. */
    static Guild guild(MinecraftServer server, BlockPos village, String theme) {
        var data = Data.get(server);
        var guild = data.of(theme).computeIfAbsent(village.asLong(), key -> new Guild());
        if (guild.treasury < 0) {
            guild.treasury = catalog().startingTreasury();
            data.setDirty();
        }
        return guild;
    }

    /** The living adult guild master of a village, or null. */
    static NpcPopulation.Resident master(NpcPopulation population, BlockPos village) {
        return master(population, village, "");
    }

    /** The role that leads a guild: the guild master, or the worker of a themed guild's building. */
    static String masterRole(String theme) {
        return theme.isEmpty() ? MASTER_ROLE : GuildCatalog.THEMES.getOrDefault(theme, MASTER_ROLE);
    }

    /** The guild a resident of this role leads: "" for the guild master, a theme, or null for none. */
    static String themeLedBy(String role) {
        if (MASTER_ROLE.equals(role)) return "";
        for (var entry : GuildCatalog.THEMES.entrySet()) if (entry.getValue().equals(role)) return entry.getKey();
        return null;
    }

    /** The living adult who leads the village's guild of {@code theme}, or null. */
    static NpcPopulation.Resident master(NpcPopulation population, BlockPos village, String theme) {
        String role = masterRole(theme);
        for (var resident : population.living) {
            if (resident.alive && resident.adult() && resident.village.equals(village) && role.equals(resident.role)) {
                return resident;
            }
        }
        return null;
    }

    /** The settlement whose centre is nearest to {@code pos}, within {@code radius} blocks, or null. */
    static BlockPos villageNear(ServerLevel level, BlockPos pos, int radius) {
        BlockPos best = null;
        double nearest = (double) radius * radius;
        for (var village : new LinkedHashSet<>(NpcPopulation.get(level).living.stream().map(resident -> resident.village)
                .toList())) {
            double dx = village.getX() - pos.getX();
            double dz = village.getZ() - pos.getZ();
            double distance = dx * dx + dz * dz;
            if (distance <= nearest) {
                nearest = distance;
                best = village;
            }
        }
        return best;
    }

    /** The player's reputation in the village's guild, or -1 if not a member. */
    static int reputation(MinecraftServer server, BlockPos village, UUID player) {
        return reputation(server, village, "", player);
    }

    public static int reputation(MinecraftServer server, BlockPos village, String theme, UUID player) {
        var guild = Data.get(server).of(theme).get(village.asLong());
        return guild == null ? -1 : guild.members.getOrDefault(player, -1);
    }

    /** The player's rank index in a guild, or -1 if not a member. */
    static int rank(MinecraftServer server, BlockPos village, String theme, UUID player) {
        int reputation = reputation(server, village, theme, player);
        return reputation < 0 ? -1 : catalog().rank(reputation);
    }

    /** The best rank index the player holds in any guild, or -1 without one. */
    public static int bestRank(ServerPlayer player) {
        var data = Data.get(player.server);
        int best = -1;
        var all = new ArrayList<>(data.guilds.values());
        data.themed.values().forEach(guilds -> all.addAll(guilds.values()));
        for (var guild : all) {
            var reputation = guild.members.get(player.getUUID());
            if (reputation != null) best = Math.max(best, catalog().rank(reputation));
        }
        return best;
    }

    /** Whether {@code villager} leads the adventurers' guild of the capital. */
    public static boolean capitalMaster(ServerLevel level, net.minecraft.world.entity.npc.Villager villager) {
        var resident = NpcPopulation.get(level).residents.get(villager.getUUID());
        return resident != null && resident.alive && resident.adult() && MASTER_ROLE.equals(resident.role)
                && rpg.medievalrpg.village.Settlements.get(level).at(resident.village)
                .filter(rpg.medievalrpg.village.Settlement::great).isPresent();
    }

    // ---- what the themed guilds give their members

    /** Better prices: 2 % per merchant rank in the village, plus 4 % per smith rank at the smithy. */
    public static double priceBonus(ServerPlayer player, NpcPopulation.Resident seller) {
        if (seller == null) return 0;
        double bonus = 0.02 * Math.max(0, rank(player.server, seller.village, GuildCatalog.MERCHANTS, player.getUUID()));
        if ("smithy".equals(seller.role)) {
            bonus += 0.04 * Math.max(0, rank(player.server, seller.village, GuildCatalog.SMITHS, player.getUUID()));
        }
        return bonus;
    }

    /** Skill cooldowns shrink 3 % per rank in the best mages' guild the player belongs to. */
    public static double cooldownFactor(ServerPlayer player) {
        var guilds = Data.get(player.server).themed.get(GuildCatalog.MAGES);
        int best = -1;
        if (guilds != null) {
            for (var guild : guilds.values()) {
                Integer reputation = guild.members.get(player.getUUID());
                if (reputation != null) best = Math.max(best, catalog().rank(reputation));
            }
        }
        return 1 - 0.03 * Math.max(0, best);
    }

    static boolean join(ServerPlayer player, BlockPos village) {
        return join(player, village, "");
    }

    public static boolean join(ServerPlayer player, BlockPos village, String theme) {
        var guild = guild(player.server, village, theme);
        if (guild.members.containsKey(player.getUUID())) return false;
        guild.members.put(player.getUUID(), 0);
        Data.get(player.server).setDirty();
        player.displayClientMessage(Component.translatable("guild.medievalrpg.joined"), false);
        rpg.medievalrpg.manual.Manual.done(player, rpg.medievalrpg.manual.FirstStep.GUILD);
        rpg.medievalrpg.player.Milestones.grant(player, "join_guild");
        return true;
    }

    /** Leaving keeps nothing: rejoining starts again at rank E. */
    static boolean leave(ServerPlayer player, BlockPos village) {
        return leave(player, village, "");
    }

    static boolean leave(ServerPlayer player, BlockPos village, String theme) {
        var guild = guild(player.server, village, theme);
        if (guild.members.remove(player.getUUID()) == null) return false;
        Data.get(player.server).setDirty();
        player.displayClientMessage(Component.translatable("guild.medievalrpg.left"), false);
        return true;
    }

    /** Adds reputation to a member and announces a new rank. Does nothing for a player who is not a member. */
    static void award(ServerPlayer player, BlockPos village, int amount) {
        award(player, village, "", amount);
    }

    static void award(ServerPlayer player, BlockPos village, String theme, int amount) {
        var guild = Data.get(player.server).of(theme).get(village.asLong());
        if (guild == null || amount <= 0 || !guild.members.containsKey(player.getUUID())) return;
        int before = guild.members.get(player.getUUID());
        int after = Math.min(1_000_000, before + amount);
        guild.members.put(player.getUUID(), after);
        Data.get(player.server).setDirty();
        var settings = catalog();
        if (settings.rank(after) > settings.rank(before)) {
            player.displayClientMessage(Component.translatable("guild.medievalrpg.rank_up",
                    GuildCatalog.RANKS.get(settings.rank(after))), false);
            rpg.medievalrpg.player.Milestones.guildRank(player, settings.rank(after));
        }
    }

    /** Fame for what {@code player} has done outside the villages: it counts in every guild of {@code theme} they are in. Returns whether there is any. */
    public static boolean glory(ServerPlayer player, String theme, int amount) {
        boolean any = false;
        for (var entry : List.copyOf(Data.get(player.server).of(theme).entrySet())) if (entry.getValue().members.containsKey(player.getUUID())) {
            award(player, BlockPos.of(entry.getKey()), theme, amount);
            any = true;
        }
        return any;
    }

    // ---- posting contracts

    /** Called every tick with the errand clock: posts a contract in each guild whose turn has come. */
    static void tick(ServerLevel level, NpcErrands.Data errands) {
        var settings = catalog();
        var data = Data.get(level.getServer());
        var population = NpcPopulation.get(level);
        var villages = new LinkedHashSet<>(population.living.stream().filter(NpcPopulation.Resident::adult)
                .map(resident -> resident.village).toList());
        var themes = new ArrayList<String>();
        themes.add("");
        themes.addAll(GuildCatalog.THEMES.keySet().stream().sorted().toList());
        for (var village : villages) {
            for (var theme : themes) {
                var guild = data.of(theme).get(village.asLong());
                if (guild == null) {
                    if (master(population, village, theme) == null) continue;
                    guild = guild(level.getServer(), village, theme);
                }
                if (guild.nextPost < 0) {
                    guild.nextPost = errands.clock;
                    data.setDirty();
                }
                if (errands.clock < guild.nextPost) continue;
                guild.nextPost = errands.clock + settings.contractIntervalTicks();
                data.setDirty();
                refill(level, guild, data);
                String problem = post(level, errands, population, village, theme);
                if (problem != null) {
                    LOGGER.debug("No contract posted by the {} guild at {}: {}", theme.isEmpty() ? "adventurers'" : theme,
                            village.toShortString(), problem);
                }
            }
        }
    }

    /** Controlled source of money: once a day, a treasury below its start gets a tenth of it back. */
    private static void refill(ServerLevel level, Guild guild, Data data) {
        long day = level.getGameTime() / 24_000L;
        long start = catalog().startingTreasury();
        if (guild.refilledDay < day && guild.treasury < start) {
            guild.refilledDay = day;
            guild.treasury = Math.min(start, guild.treasury + Math.max(1, start / 10));
            data.setDirty();
        }
    }

    /** Posts one contract on the village's board; returns why none could be posted, or null. */
    static String post(ServerLevel level, NpcErrands.Data errands, NpcPopulation population, BlockPos village) {
        return post(level, errands, population, village, "");
    }

    /** Posts one contract of the village's guild of {@code theme}; returns why none could be posted, or null. */
    static String post(ServerLevel level, NpcErrands.Data errands, NpcPopulation population, BlockPos village,
                       String theme) {
        var settings = catalog();
        var master = master(population, village, theme);
        if (master == null) return "the guild has no master";
        var open = errands.errands.values().stream()
                .filter(errand -> errand.contract && errand.village.equals(village) && errand.guild.equals(theme)
                        && errand.state == NpcErrands.State.AVAILABLE)
                .toList();
        if (open.size() >= settings.maxContractsPerVillage()) return "the board is full";
        var posted = new java.util.HashSet<String>();
        open.forEach(errand -> posted.add(errand.definition));
        var options = new ArrayList<GuildCatalog.Contract>();
        int total = 0;
        for (var contract : settings.contracts()) {
            if (posted.contains(contract.id()) || !contract.guild().equals(theme)) continue;
            options.add(contract);
            total += contract.weight();
        }
        if (options.isEmpty()) return "every contract is already posted";
        int draw = RANDOM.nextInt(total);
        var chosen = options.getLast();
        for (var contract : options) {
            draw -= contract.weight();
            if (draw < 0) {
                chosen = contract;
                break;
            }
        }
        return publish(level, errands, village, master, chosen);
    }

    /** Puts a given contract on the board, paid from the treasury when it can. */
    static String publish(ServerLevel level, NpcErrands.Data errands, BlockPos village, NpcPopulation.Resident master,
                          GuildCatalog.Contract contract) {
        var settings = catalog();
        int count = contract.min() + RANDOM.nextInt(contract.max() - contract.min() + 1);
        String target = contract.target();
        String targetName = "";
        if (ErrandCatalog.EXPLORE.equals(contract.type())) {
            double angle = RANDOM.nextDouble() * Math.PI * 2;
            int x = village.getX() + (int) Math.round(Math.cos(angle) * count);
            int z = village.getZ() + (int) Math.round(Math.sin(angle) * count);
            target = x + "," + z;
            targetName = x + ", " + z;
            count = 1;
        }
        long copper = contract.copper(count);
        var guild = guild(level.getServer(), village, contract.guild());
        boolean funded = guild.treasury >= copper && copper > 0;
        if (funded) {
            guild.treasury -= copper;
            Data.get(level.getServer()).setDirty();
        }
        var errand = new NpcErrands.Errand(UUID.randomUUID(), contract.id(), contract.type(), rpg.medievalrpg.stronghold.Foes.facing(target,
                rpg.medievalrpg.village.Settlements.get(level).at(village).map(found -> found.side()).orElse(rpg.medievalrpg.player.character.Side.GOOD)), count, copper,
                contract.xp(), 0, contract.timeLimitMinutes() * 1_200, master.id, NpcErrands.fullName(master), village,
                errands.clock, errands.clock + settings.contractOfferTicks(), funded);
        errand.targetName = targetName;
        errand.contract = true;
        errand.rank = contract.rankIndex();
        errand.reputation = contract.reputation();
        errand.guild = contract.guild();
        errand.coop = contract.coop();
        errands.errands.put(errand.id, errand);
        errands.setDirty();
        return null;
    }

    /** Gives a contract's reward back to the treasury when it expires or fails. */
    static void refund(MinecraftServer server, NpcErrands.Errand errand) {
        if (!errand.funded) return;
        var guild = guild(server, errand.village, errand.guild);
        guild.treasury = Math.min(Currency.MAX_BALANCE, guild.treasury + errand.copper);
        Data.get(server).setDirty();
    }

    /** Posts one contract in every guild now, for the administration command. Returns how many were posted. */
    public static int postAll(ServerLevel level) {
        var errands = NpcErrands.Data.get(level.getServer());
        var population = NpcPopulation.get(level);
        int posted = 0;
        for (var village : new LinkedHashSet<>(population.living.stream().map(resident -> resident.village).toList())) {
            if (post(level, errands, population, village) == null) posted++;
            for (var theme : GuildCatalog.THEMES.keySet()) {
                if (post(level, errands, population, village, theme) == null) posted++;
            }
        }
        return posted;
    }

    /** Strikes {@code player} off the guilds of every village of {@code side}. */
    public static void expel(ServerPlayer player, rpg.medievalrpg.player.character.Side side) {
        var data = Data.get(player.server);
        var villages = rpg.medievalrpg.village.Settlements.get(player.server.overworld());
        var all = new ArrayList<Map<Long, Guild>>(data.themed.values());
        all.add(data.guilds);
        for (var guilds : all) guilds.forEach((village, guild) -> {
            if (villages.at(BlockPos.of(village)).map(found -> found.side()).orElse(rpg.medievalrpg.player.character.Side.GOOD) == side) guild.members.remove(player.getUUID());
        });
        data.setDirty();
    }

    /**
     * Sets the player's reputation in the guild of the village nearest to it (joining it if needed), for the
     * administration command. Returns the village, or null if there is none within 256 blocks.
     */
    public static BlockPos setReputation(ServerPlayer player, int reputation) {
        var village = villageNear(player.serverLevel(), player.blockPosition(), 256);
        if (village == null) return null;
        guild(player.server, village).members.put(player.getUUID(), Math.max(0, reputation));
        Data.get(player.server).setDirty();
        return village;
    }

    /** Lines for the debug command. */
    public static java.util.List<String> describe(MinecraftServer server) {
        var lines = new ArrayList<String>();
        var data = Data.get(server);
        data.guilds.forEach((village, guild) -> lines.add(BlockPos.of(village).toShortString()
                + " — " + guild.treasury + " c — " + guild.members.size() + " members"));
        data.themed.forEach((theme, byVillage) -> byVillage.forEach((village, guild) -> lines.add(
                BlockPos.of(village).toShortString() + " — " + theme + " — " + guild.treasury + " c — "
                        + guild.members.size() + " members")));
        return lines;
    }
}
