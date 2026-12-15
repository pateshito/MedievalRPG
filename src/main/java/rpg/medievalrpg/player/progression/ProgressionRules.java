package rpg.medievalrpg.player.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Level curve: going from level {@code L} to {@code L + 1} costs
 * {@code firstLevelXp + extraXpPerLevel × L + quadraticXpPerLevel × L²}. The squared term barely changes the first
 * levels and makes the last ones much slower (DISEÑO_PROGRESION.md, section 2).
 */
public record ProgressionRules(int maxLevel, int firstLevelXp, int extraXpPerLevel, int quadraticXpPerLevel,
                               int pointsPerLevel) {
    public static final int LEVEL_LIMIT = 500;
    public static final int POINT_LIMIT = LEVEL_LIMIT * 100;
    public static final int QUADRATIC_LIMIT = 100;
    /** Largest cost of one level: 1 000 000 + 100 000 × 499 + 100 × 499². */
    public static final int XP_PER_LEVEL_LIMIT = 76_000_000;
    public static final int DEFAULT_QUADRATIC = 1;
    public static final ProgressionRules DEFAULT = new ProgressionRules(50, 100, 25, DEFAULT_QUADRATIC, 5);
    public static final Codec<ProgressionRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.validate(version -> version == 1
                    ? DataResult.success(version)
                    : DataResult.error(() -> "Unsupported progression rules version: " + version))
                    .fieldOf("schema_version").forGetter(rules -> 1),
            Codec.intRange(1, LEVEL_LIMIT).fieldOf("max_level").forGetter(ProgressionRules::maxLevel),
            Codec.intRange(1, 1_000_000).fieldOf("first_level_xp").forGetter(ProgressionRules::firstLevelXp),
            Codec.intRange(1, 100_000).fieldOf("extra_xp_per_level").forGetter(ProgressionRules::extraXpPerLevel),
            Codec.intRange(0, QUADRATIC_LIMIT).optionalFieldOf("quadratic_xp_per_level", DEFAULT_QUADRATIC)
                    .forGetter(ProgressionRules::quadraticXpPerLevel),
            Codec.intRange(1, 100).fieldOf("points_per_level").forGetter(ProgressionRules::pointsPerLevel)
    ).apply(instance, (version, max, first, extra, quadratic, points) -> new ProgressionRules(max, first, extra, quadratic, points)));

    public int xpForNextLevel(int level) {
        return level >= maxLevel ? 0 : firstLevelXp + extraXpPerLevel * level + quadraticXpPerLevel * level * level;
    }
}
