package rpg.medievalrpg.player.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

public record ProgressionState(int level, int xp, int earnedPoints, long revision, Map<RpgAttribute, Integer> invested) {
    public static final ProgressionState INITIAL = new ProgressionState(0, 0, 0, 0, Map.of());
    public static final Codec<ProgressionState> CODEC = RecordCodecBuilder.<ProgressionState>create(instance -> instance.group(
            Codec.INT.validate(version -> version == 1
                    ? DataResult.success(version)
                    : DataResult.error(() -> "Unsupported progression data version: " + version))
                    .fieldOf("schema_version").forGetter(state -> 1),
            Codec.intRange(0, ProgressionRules.LEVEL_LIMIT).fieldOf("level").forGetter(ProgressionState::level),
            Codec.intRange(0, ProgressionRules.XP_PER_LEVEL_LIMIT).fieldOf("xp").forGetter(ProgressionState::xp),
            Codec.intRange(0, ProgressionRules.POINT_LIMIT).fieldOf("earned_points").forGetter(ProgressionState::earnedPoints),
            Codec.LONG.fieldOf("revision").forGetter(ProgressionState::revision),
            Codec.unboundedMap(RpgAttribute.CODEC, Codec.intRange(1, ProgressionRules.POINT_LIMIT))
                    .fieldOf("invested").forGetter(ProgressionState::invested)
    ).apply(instance, (version, level, xp, earned, revision, invested) ->
            new ProgressionState(level, xp, earned, revision, invested))).validate(state ->
                    state.revision >= 0 && state.availablePoints() >= 0 && state.earnedPoints <= state.level * 100
                            ? DataResult.success(state)
                            : DataResult.error(() -> "Inconsistent progression point totals"));

    public ProgressionState {
        invested = Map.copyOf(invested);
    }

    public int pointsIn(RpgAttribute attribute) {
        return invested.getOrDefault(attribute, 0);
    }

    public int availablePoints() {
        return earnedPoints - invested.values().stream().mapToInt(Integer::intValue).sum();
    }

    public ProgressionState gainXp(int amount, ProgressionRules rules) {
        if (amount <= 0 || level >= rules.maxLevel()) {
            return this;
        }
        long remainder = (long) xp + amount;
        int nextLevel = level;
        while (nextLevel < rules.maxLevel() && remainder >= rules.xpForNextLevel(nextLevel)) {
            remainder -= rules.xpForNextLevel(nextLevel);
            nextLevel++;
        }
        int carried = nextLevel < rules.maxLevel() ? (int) remainder : 0;
        return new ProgressionState(nextLevel, carried,
                earnedPoints + (nextLevel - level) * rules.pointsPerLevel(), revision, invested);
    }

    public Optional<ProgressionState> refundInvestments(long expectedRevision) {
        if (expectedRevision != revision || revision == Long.MAX_VALUE || invested.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ProgressionState(level, xp, earnedPoints, revision + 1, Map.of()));
    }

    public Optional<ProgressionState> assign(long expectedRevision, Map<RpgAttribute, Integer> allocation) {
        if (expectedRevision != revision || revision == Long.MAX_VALUE || allocation.isEmpty()) {
            return Optional.empty();
        }
        int remaining = availablePoints();
        var updated = new EnumMap<RpgAttribute, Integer>(RpgAttribute.class);
        updated.putAll(invested);
        for (var entry : allocation.entrySet()) {
            int amount = entry.getValue();
            if (amount <= 0 || amount > remaining) {
                return Optional.empty();
            }
            updated.merge(entry.getKey(), amount, Integer::sum);
            remaining -= amount;
        }
        return Optional.of(new ProgressionState(level, xp, earnedPoints, revision + 1, updated));
    }
}
