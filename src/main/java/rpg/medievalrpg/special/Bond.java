package rpg.medievalrpg.special;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * What a beast master shares with their beasts. Each species keeps its own experience and name, so changing companion
 * loses nothing. {@code health} is the share of health of the current one, {@code back} the game time at which it can come
 * back after falling, {@code out} whether it goes with its master.
 */
public record Bond(Optional<Species> species, Map<Species, Integer> xp, Map<Species, String> names, float health, long back, boolean out) {
    public static final Bond EMPTY = new Bond(Optional.empty(), Map.of(), Map.of(), 1, 0, false);
    public static final Codec<Bond> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Species.CODEC.optionalFieldOf("species").forGetter(Bond::species),
            Codec.unboundedMap(Species.CODEC, Codec.INT).optionalFieldOf("xp", Map.of()).forGetter(Bond::xp),
            Codec.unboundedMap(Species.CODEC, Codec.STRING).optionalFieldOf("names", Map.of()).forGetter(Bond::names),
            Codec.floatRange(0, 1).optionalFieldOf("health", 1F).forGetter(Bond::health),
            Codec.LONG.optionalFieldOf("back", 0L).forGetter(Bond::back),
            Codec.BOOL.optionalFieldOf("out", false).forGetter(Bond::out)
    ).apply(instance, Bond::new));
    public static final int MAX_LEVEL = 20;
    /** Levels at which it learns something: to draw enemies to itself, a bite that weakens, to leap, and to heal fast. */
    public static final int[] TRICKS = {5, 10, 15, 20};

    public Bond {
        xp = Map.copyOf(xp);
        names = Map.copyOf(names);
    }

    /** Experience with which {@code level} starts. */
    static int start(int level) {
        return 10 * level * (level - 1) / 2;
    }

    public static int level(int xp) {
        int level = 1;
        while (level < MAX_LEVEL && xp >= start(level + 1)) level++;
        return level;
    }

    public int experience() {
        return species.map(kind -> xp.getOrDefault(kind, 0)).orElse(0);
    }

    public int level() {
        return level(experience());
    }

    Bond with(Species chosen) {
        return new Bond(Optional.of(chosen), xp, names, 1, 0, true);
    }

    Bond taught(int more) {
        if (species.isEmpty()) return this;
        var next = new HashMap<>(xp);
        next.merge(species.get(), more, (had, add) -> Math.min(start(MAX_LEVEL), had + add));
        return new Bond(species, next, names, health, back, out);
    }

    Bond named(String name) {
        if (species.isEmpty()) return this;
        var next = new HashMap<>(names);
        next.put(species.get(), name);
        return new Bond(species, xp, next, health, back, out);
    }

    Bond state(float health, long back, boolean out) {
        return new Bond(species, xp, names, Math.clamp(health, 0, 1), back, out);
    }
}
