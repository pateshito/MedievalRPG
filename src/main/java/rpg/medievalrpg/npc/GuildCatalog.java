package rpg.medievalrpg.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import rpg.medievalrpg.economy.Currency;

import java.util.HashSet;
import java.util.List;

/**
 * Village guilds and their board contracts (master spec, section 24). Every settlement has one guild: players join
 * it for free, earn reputation with its contracts and climb the ranks E, D, C, B, A, S and SS. The guild posts a
 * contract every {@code contractIntervalMinutes} of active server time while it has fewer than
 * {@code maxContractsPerVillage} open; a posted contract stays on the board for {@code contractOfferMinutes}, apart
 * from the 15/30-minute personal errands. Rewards come from the guild treasury, which starts at
 * {@code startingTreasury} and gets a tenth of it back once a day while it is below that.
 */
public record GuildCatalog(int schemaVersion, int contractIntervalMinutes, int contractOfferMinutes,
                           int maxContractsPerVillage, long startingTreasury, List<Integer> rankThresholds,
                           List<Contract> contracts) {
    public static final int SCHEMA_VERSION = 1;
    public static final List<String> RANKS = List.of("E", "D", "C", "B", "A", "S", "SS");

    /** A kind of contract: like an errand definition, plus the rank it needs and the reputation it gives. */
    public record Contract(String id, String type, String target, int min, int max, long baseCopper, long copperPerUnit,
                           int xp, String rank, int reputation, int timeLimitMinutes, int weight) {
        static final Codec<Contract> CODEC = RecordCodecBuilder.create(instance -> instance.group(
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
                Codec.intRange(1, 100).optionalFieldOf("weight", 1).forGetter(Contract::weight)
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
            hunt("b_evoker", "minecraft:evoker", 1, 1, 400, 0, 400, "B", 40),
            gather("b_diamonds", "minecraft:diamond", 3, 6, 100, 80, 300, "B", 40),
            hunt("a_ravager", "minecraft:ravager", 1, 1, 800, 0, 700, "A", 60),
            hunt("a_blazes", "minecraft:blaze", 6, 10, 200, 50, 600, "A", 60),
            new Contract("a_far_lands", ErrandCatalog.EXPLORE, ErrandCatalog.PLACE, 800, 1_000, 500, 0, 600, "A", 60, 240, 1),
            hunt("s_elder_guardian", "minecraft:elder_guardian", 1, 1, 2_000, 0, 1_500, "S", 90),
            hunt("ss_wither", "minecraft:wither", 1, 1, 5_000, 0, 4_000, "SS", 140)));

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
            if (ErrandCatalog.VISIT.equals(contract.type)) {
                return DataResult.error(() -> contract.id + ": contracts cannot be visits");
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
