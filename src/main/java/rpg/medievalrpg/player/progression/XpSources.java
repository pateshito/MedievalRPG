package rpg.medievalrpg.player.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * How much general RPG XP each activity gives (DISEÑO_PROGRESION.md, section 2). Loaded from {@code xp_sources.json}.
 * Profession XP is separate and is not affected. An activity of a profession the player has learned (ores for mining,
 * crops for farming, trades for trading) gives {@link #professionMultiplier} times its general XP.
 */
public record XpSources(double monsterHealthFactor, Map<ResourceLocation, Integer> oreXp, int defaultOreXp, int cropXp,
                        int fishingXp, int fishingTreasureXp, int tradeXp, int tradeDailyLimit,
                        double professionMultiplier) {
    public static final int REWARD_LIMIT = 10_000;
    public static final XpSources DEFAULT = new XpSources(0.5, defaultOres(), 1, 1, 2, 5, 1, 20, 2.0);
    public static final Codec<XpSources> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.validate(version -> version == 1
                    ? DataResult.success(version)
                    : DataResult.error(() -> "Unsupported XP sources version: " + version))
                    .fieldOf("schema_version").forGetter(sources -> 1),
            Codec.doubleRange(0, 100).fieldOf("monster_health_factor").forGetter(XpSources::monsterHealthFactor),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.intRange(0, REWARD_LIMIT)).fieldOf("ore_xp")
                    .forGetter(XpSources::oreXp),
            Codec.intRange(0, REWARD_LIMIT).fieldOf("default_ore_xp").forGetter(XpSources::defaultOreXp),
            Codec.intRange(0, REWARD_LIMIT).fieldOf("crop_xp").forGetter(XpSources::cropXp),
            Codec.intRange(0, REWARD_LIMIT).fieldOf("fishing_xp").forGetter(XpSources::fishingXp),
            Codec.intRange(0, REWARD_LIMIT).fieldOf("fishing_treasure_xp").forGetter(XpSources::fishingTreasureXp),
            Codec.intRange(0, REWARD_LIMIT).fieldOf("trade_xp").forGetter(XpSources::tradeXp),
            Codec.intRange(0, 10_000).fieldOf("trade_daily_limit").forGetter(XpSources::tradeDailyLimit),
            Codec.doubleRange(1, 10).optionalFieldOf("profession_multiplier", 2.0)
                    .forGetter(XpSources::professionMultiplier)
    ).apply(instance, (version, health, ores, defaultOre, crop, fishing, treasure, trade, limit, profession) ->
            new XpSources(health, ores, defaultOre, crop, fishing, treasure, trade, limit, profession)));

    public XpSources {
        oreXp = Map.copyOf(oreXp);
    }

    /** XP for killing a monster with {@code maxHealth}: zombie (20) gives 10, the Wither (300) gives 150. */
    public int monsterXp(float maxHealth) {
        if (monsterHealthFactor <= 0) {
            return 0;
        }
        return (int) Math.max(1, Math.min(REWARD_LIMIT, Math.round(maxHealth * monsterHealthFactor)));
    }

    /**
     * XP for mining a block. Only blocks in the {@code c:ores} tag count, because only those are protected against
     * placing and breaking them again; listed blocks use their value and the rest {@link #defaultOreXp}.
     */
    public int oreXp(ResourceLocation block, boolean taggedOre) {
        return taggedOre ? oreXp.getOrDefault(block, defaultOreXp) : 0;
    }

    private static Map<ResourceLocation, Integer> defaultOres() {
        var ores = new LinkedHashMap<ResourceLocation, Integer>();
        ore(ores, 1, "coal_ore", "deepslate_coal_ore", "copper_ore", "deepslate_copper_ore", "nether_quartz_ore");
        ore(ores, 2, "redstone_ore", "deepslate_redstone_ore", "nether_gold_ore");
        ore(ores, 3, "iron_ore", "deepslate_iron_ore");
        ore(ores, 4, "lapis_ore", "deepslate_lapis_ore");
        ore(ores, 5, "gold_ore", "deepslate_gold_ore");
        ore(ores, 15, "diamond_ore", "deepslate_diamond_ore");
        ore(ores, 20, "emerald_ore", "deepslate_emerald_ore");
        ore(ores, 30, "ancient_debris");
        return ores;
    }

    private static void ore(Map<ResourceLocation, Integer> ores, int xp, String... blocks) {
        for (String block : blocks) {
            ores.put(ResourceLocation.withDefaultNamespace(block), xp);
        }
    }
}
