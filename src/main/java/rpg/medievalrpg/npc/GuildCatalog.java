package rpg.medievalrpg.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.stronghold.Foes;

import java.util.HashSet;
import java.util.List;

/**
 * Village guilds and their board contracts (master spec, section 24). Every settlement has one guild: players join
 * it for free, earn reputation with its contracts and climb the ranks E, D, C, B, A, S and SS. The guild posts a
 * contract every {@code contractIntervalMinutes} of active server time while it has fewer than
 * {@code maxContractsPerVillage} open; a posted contract stays on the board for {@code contractOfferMinutes}, apart
 * from the 15/30-minute personal errands. Rewards come from the guild treasury, which starts at
 * {@code startingTreasury} and gets a tenth of it back once a day while it is below that.
 *
 * <p>Besides the adventurers' guild of the board, three themed guilds work from existing buildings, with their own
 * members, ranks and contracts: the merchants at the market, the smiths at the smithy and the mages with the class
 * instructor ({@link #THEMES}). A contract's {@code guild} says which one posts it; empty is the adventurers' guild.
 * A {@code coop} hunt can be shared by up to {@value #COOP_HELPERS} more members.
 */
public record GuildCatalog(int schemaVersion, int contractIntervalMinutes, int contractOfferMinutes,
                           int maxContractsPerVillage, long startingTreasury, List<Integer> rankThresholds,
                           List<Contract> contracts) {
    public static final int SCHEMA_VERSION = 4;
    public static final List<String> RANKS = List.of("E", "D", "C", "B", "A", "S", "SS");
    public static final String MERCHANTS = "merchants";
    public static final String SMITHS = "smiths";
    public static final String MAGES = "mages";
    /** Themed guilds and the role of the resident who leads each one. */
    public static final java.util.Map<String, String> THEMES = java.util.Map.of(MERCHANTS, "market", SMITHS, "smithy",
            MAGES, NpcRoles.INSTRUCTOR);
    public static final int COOP_HELPERS = 2;

    /** A kind of contract: like an errand definition, plus the rank it needs and the reputation it gives. */
    public record Contract(String id, String type, String target, int min, int max, long baseCopper, long copperPerUnit,
                           int xp, String rank, int reputation, int timeLimitMinutes, int weight, String guild,
                           boolean coop) {
        public Contract(String id, String type, String target, int min, int max, long baseCopper, long copperPerUnit,
                        int xp, String rank, int reputation, int timeLimitMinutes, int weight) {
            this(id, type, target, min, max, baseCopper, copperPerUnit, xp, rank, reputation, timeLimitMinutes, weight,
                    "", false);
        }

        public static final Codec<Contract> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Contract::id),
                Codec.STRING.fieldOf("type").forGetter(Contract::type),
                Codec.STRING.fieldOf("target").forGetter(Contract::target),
                Codec.intRange(1, 1_000).fieldOf("min").forGetter(Contract::min),
                Codec.intRange(1, 1_000).fieldOf("max").forGetter(Contract::max),
                Codec.LONG.optionalFieldOf("base_copper", 0L).forGetter(Contract::baseCopper),
                Codec.LONG.optionalFieldOf("copper_per_unit", 0L).forGetter(Contract::copperPerUnit),
                Codec.intRange(0, 100_000).optionalFieldOf("xp", 0).forGetter(Contract::xp),
                Codec.STRING.fieldOf("rank").forGetter(Contract::rank),
                Codec.intRange(0, 10_000).optionalFieldOf("reputation", 10).forGetter(Contract::reputation),
                Codec.intRange(0, 10_080).optionalFieldOf("time_limit_minutes", 120).forGetter(Contract::timeLimitMinutes),
                Codec.intRange(1, 100).optionalFieldOf("weight", 1).forGetter(Contract::weight),
                Codec.STRING.optionalFieldOf("guild", "").forGetter(Contract::guild),
                Codec.BOOL.optionalFieldOf("coop", false).forGetter(Contract::coop)
        ).apply(instance, Contract::new));

        public int rankIndex() {
            return Math.max(0, RANKS.indexOf(rank));
        }

        /** The same contract as an errand definition, to share the engine's checks and helpers. */
        ErrandCatalog.Definition definition() {
            return new ErrandCatalog.Definition(id, List.of(ErrandCatalog.ANY_ROLE), type, target, min, max, baseCopper,
                    copperPerUnit, xp, 0, timeLimitMinutes, weight);
        }

        long copper(int count) {
            return Math.min(Currency.MAX_BALANCE, baseCopper + copperPerUnit * count);
        }
    }

    public static final Codec<GuildCatalog> CODEC = RecordCodecBuilder.<GuildCatalog>create(instance -> instance.group(
            Codec.INT.fieldOf("schema_version").forGetter(GuildCatalog::schemaVersion),
            Codec.intRange(1, 1_440).fieldOf("contract_interval_minutes").forGetter(GuildCatalog::contractIntervalMinutes),
            Codec.intRange(1, 10_080).fieldOf("contract_offer_minutes").forGetter(GuildCatalog::contractOfferMinutes),
            Codec.intRange(1, 8).optionalFieldOf("max_contracts_per_village", 4).forGetter(GuildCatalog::maxContractsPerVillage),
            Codec.LONG.optionalFieldOf("starting_treasury", 5_000L).forGetter(GuildCatalog::startingTreasury),
            Codec.INT.listOf().fieldOf("rank_thresholds").forGetter(GuildCatalog::rankThresholds),
            Contract.CODEC.listOf().fieldOf("contracts").forGetter(GuildCatalog::contracts)
    ).apply(instance, GuildCatalog::new)).validate(GuildCatalog::validate);

    public static final GuildCatalog DEFAULT = new GuildCatalog(SCHEMA_VERSION, 20, 120, 4, 5_000,
            List.of(0, 50, 150, 300, 600, 1_000, 1_600), List.of(
            hunt("e_monsters", ANY(), 6, 10, 40, 6, 60, "E", 10),
            gather("e_timber", "#minecraft:logs", 48, 64, 30, 2, 50, "E", 10),
            gather("e_wheat", "minecraft:wheat", 48, 64, 30, 1, 40, "E", 10),
            hunt("d_zombies", "minecraft:zombie", 10, 16, 60, 8, 90, "D", 15),
            hunt("d_spiders", "minecraft:spider", 8, 12, 60, 9, 90, "D", 15),
            gather("d_iron", "minecraft:iron_ingot", 16, 24, 50, 15, 100, "D", 15),
            hunt("c_creepers", "minecraft:creeper", 6, 10, 80, 15, 150, "C", 25),
            hunt("c_witches", "minecraft:witch", 1, 2, 150, 60, 180, "C", 25),
            new Contract("c_ruins", ErrandCatalog.EXPLORE, ErrandCatalog.PLACE, 300, 500, 120, 0, 150, "C", 25, 180, 1),
            hunt("b_endermen", "minecraft:enderman", 3, 5, 150, 50, 300, "B", 40),
            hunt("c_fort", "#medievalrpg:raiders", 6, 10, 120, 18, 200, "C", 25),
            hunt("b_shamans", Foes.SHAMAN, 2, 3, 200, 100, 400, "B", 40),
            gather("b_diamonds", "minecraft:diamond", 3, 6, 100, 80, 300, "B", 40),
            hunt("a_captain", Foes.CAPTAIN, 1, 1, 1_000, 0, 700, "A", 60),
            hunt("a_blazes", "minecraft:blaze", 6, 10, 200, 50, 600, "A", 60),
            new Contract("a_far_lands", ErrandCatalog.EXPLORE, ErrandCatalog.PLACE, 800, 1_000, 500, 0, 600, "A", 60, 240, 1),
            hunt("s_elder_guardian", "minecraft:elder_guardian", 1, 1, 2_000, 0, 1_500, "S", 90),
            hunt("b_champion", "medievalrpg:fallen_champion", 1, 1, 1_500, 0, 900, "B", 70),
            hunt("s_warlord", "#medievalrpg:lords", 1, 1, 3_000, 0, 2_000, "S", 110),
            hunt("ss_wither", "minecraft:wither", 1, 1, 5_000, 0, 4_000, "SS", 140),
            // Shared hunts for groups of members.
            coop("c_raid_party", "#medievalrpg:raiders", 8, 12, 150, 20, 250, "C", 30),
            coop("b_blaze_party", "minecraft:blaze", 12, 16, 300, 40, 500, "B", 45),
            // The merchants' guild, at the market.
            themed(MERCHANTS, "merchant_paper", ErrandCatalog.GATHER, "minecraft:paper", 32, 48, 30, 2, 40, "E", 10),
            themed(MERCHANTS, "merchant_leather", ErrandCatalog.GATHER, "minecraft:leather", 16, 24, 40, 6, 70, "D", 15),
            themed(MERCHANTS, "merchant_route", ErrandCatalog.EXPLORE, ErrandCatalog.PLACE, 250, 400, 120, 0, 150, "C", 25),
            themed(MERCHANTS, "merchant_emeralds", ErrandCatalog.GATHER, "minecraft:emerald", 8, 16, 100, 25, 250, "B", 40),
            themed(MERCHANTS, "merchant_founder", ErrandCatalog.HUNT, "medievalrpg:smuggler_queen", 1, 1, 1_500, 0, 900, "B", 70),
            // The smiths' guild, at the smithy.
            themed(SMITHS, "smith_coal_bulk", ErrandCatalog.GATHER, "minecraft:coal", 48, 64, 30, 1, 40, "E", 10),
            themed(SMITHS, "smith_iron_bulk", ErrandCatalog.GATHER, "minecraft:iron_ingot", 24, 32, 50, 12, 90, "D", 15),
            themed(SMITHS, "smith_gold", ErrandCatalog.GATHER, "minecraft:gold_ingot", 8, 16, 80, 20, 150, "C", 25),
            themed(SMITHS, "smith_diamonds", ErrandCatalog.GATHER, "minecraft:diamond", 3, 5, 150, 90, 350, "A", 60),
            themed(SMITHS, "smith_founder", ErrandCatalog.HUNT, "medievalrpg:forge_master", 1, 1, 1_500, 0, 900, "B", 70),
            // The mages' guild, with the class instructor.
            themed(MAGES, "mage_lapis", ErrandCatalog.GATHER, "minecraft:lapis_lazuli", 16, 32, 30, 3, 50, "E", 10),
            themed(MAGES, "mage_amethyst", ErrandCatalog.GATHER, "minecraft:amethyst_shard", 12, 24, 40, 5, 80, "D", 15),
            themed(MAGES, "mage_witches", ErrandCatalog.HUNT, "minecraft:witch", 2, 3, 150, 60, 200, "C", 25),
            themed(MAGES, "mage_pearls", ErrandCatalog.GATHER, "minecraft:ender_pearl", 4, 8, 120, 40, 300, "B", 40),
            themed(MAGES, "mage_founder", ErrandCatalog.HUNT, "medievalrpg:lost_archmage", 1, 1, 1_500, 0, 900, "B", 70)));

    private static Contract coop(String id, String target, int min, int max, long base, long perUnit, int xp,
                                 String rank, int reputation) {
        return new Contract(id, ErrandCatalog.HUNT, target, min, max, base, perUnit, xp, rank, reputation, 180, 1, "", true);
    }

    private static Contract themed(String guild, String id, String type, String target, int min, int max, long base,
                                   long perUnit, int xp, String rank, int reputation) {
        return new Contract(id, type, target, min, max, base, perUnit, xp, rank, reputation, 180, 1, guild, false);
    }

    private static String ANY() {
        return ErrandCatalog.ANY_MONSTER;
    }

    private static Contract hunt(String id, String target, int min, int max, long base, long perUnit, int xp,
                                 String rank, int reputation) {
        return new Contract(id, ErrandCatalog.HUNT, target, min, max, base, perUnit, xp, rank, reputation, 120, 1);
    }

    private static Contract gather(String id, String target, int min, int max, long base, long perUnit, int xp,
                                   String rank, int reputation) {
        return new Contract(id, ErrandCatalog.GATHER, target, min, max, base, perUnit, xp, rank, reputation, 120, 1);
    }

    public int contractIntervalTicks() {
        return contractIntervalMinutes * 1_200;
    }

    public int contractOfferTicks() {
        return contractOfferMinutes * 1_200;
    }

    /** Rank index (0 = E) reached with {@code reputation}. */
    public int rank(int reputation) {
        int rank = 0;
        for (int index = 0; index < rankThresholds.size(); index++) {
            if (reputation >= rankThresholds.get(index)) rank = index;
        }
        return rank;
    }

    /** Reputation needed for the next rank, or -1 at the top. */
    public int nextThreshold(int reputation) {
        int rank = rank(reputation);
        return rank + 1 < rankThresholds.size() ? rankThresholds.get(rank + 1) : -1;
    }

    private static DataResult<GuildCatalog> validate(GuildCatalog catalog) {
        if (catalog.schemaVersion != SCHEMA_VERSION) {
            return DataResult.error(() -> "schema_version must be " + SCHEMA_VERSION);
        }
        var thresholds = catalog.rankThresholds;
        if (thresholds.size() != RANKS.size() || thresholds.getFirst() != 0) {
            return DataResult.error(() -> "rank_thresholds needs 7 values starting at 0");
        }
        for (int index = 1; index < thresholds.size(); index++) {
            if (thresholds.get(index) <= thresholds.get(index - 1)) {
                return DataResult.error(() -> "rank_thresholds must grow");
            }
        }
        if (catalog.startingTreasury < 0 || catalog.startingTreasury > Currency.MAX_BALANCE) {
            return DataResult.error(() -> "starting_treasury out of range");
        }
        var ids = new HashSet<String>();
        for (var contract : catalog.contracts) {
            if (!ids.add(contract.id)) return DataResult.error(() -> "repeated contract id " + contract.id);
            if (!RANKS.contains(contract.rank)) return DataResult.error(() -> contract.id + ": unknown rank " + contract.rank);
            if (!List.of(ErrandCatalog.GATHER, ErrandCatalog.CRAFT, ErrandCatalog.HUNT, ErrandCatalog.EXPLORE)
                    .contains(contract.type)) {
                return DataResult.error(() -> contract.id + ": contracts are gather, craft, hunt or explore");
            }
            if (!contract.guild.isEmpty() && !THEMES.containsKey(contract.guild)) {
                return DataResult.error(() -> contract.id + ": guild must be empty or one of " + THEMES.keySet());
            }
            if (contract.coop && !ErrandCatalog.HUNT.equals(contract.type)) {
                return DataResult.error(() -> contract.id + ": only hunts can be shared");
            }
            if (contract.max < contract.min) return DataResult.error(() -> contract.id + ": max below min");
            if (!ErrandCatalog.EXPLORE.equals(contract.type) && contract.max > 256) {
                return DataResult.error(() -> contract.id + ": at most 256 units");
            }
            if (contract.baseCopper < 0 || contract.copperPerUnit < 0
                    || contract.baseCopper + contract.copperPerUnit * contract.max > Currency.MAX_BALANCE) {
                return DataResult.error(() -> contract.id + ": reward out of range");
            }
        }
        var definitions = catalog.contracts.stream().map(Contract::definition).toList();
        var asErrands = new ErrandCatalog(ErrandCatalog.SCHEMA_VERSION, 15, 30, ErrandCatalog.SCOPE_VILLAGE, 160, 3, 3,
                definitions.stream().map(definition -> ErrandCatalog.EXPLORE.equals(definition.type())
                        ? new ErrandCatalog.Definition(definition.id(), definition.roles(), definition.type(),
                        definition.target(), Math.min(256, definition.min()), Math.min(256, definition.max()),
                        definition.baseCopper(), definition.copperPerUnit(), definition.xp(), 0, 0, 1)
                        : definition).toList());
        return ErrandCatalog.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, asErrands)
                .flatMap(json -> ErrandCatalog.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json))
                .map(ignored -> catalog);
    }

    /** Checks, once the registries are loaded, that every item and creature named exists. */
    public static DataResult<GuildCatalog> validateTargets(GuildCatalog catalog) {
        var asErrands = new ErrandCatalog(ErrandCatalog.SCHEMA_VERSION, 15, 30, ErrandCatalog.SCOPE_VILLAGE, 160, 3, 3,
                catalog.contracts.stream().map(Contract::definition).toList());
        return ErrandCatalog.validateTargets(asErrands).map(ignored -> catalog);
    }
}
