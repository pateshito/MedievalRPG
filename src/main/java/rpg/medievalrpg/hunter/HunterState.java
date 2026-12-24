package rpg.medievalrpg.hunter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What a human knows of hunting: kills of each species, hunting XP and the mixes found out. The level comes from the XP. */
public record HunterState(Map<String, Integer> kills, int xp, Set<Mix> mixes) {
    public static final HunterState EMPTY = new HunterState(Map.of(), 0, Set.of());
    public static final Codec<HunterState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.intRange(0, Integer.MAX_VALUE)).optionalFieldOf("kills", Map.of()).forGetter(HunterState::kills),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("xp", 0).forGetter(HunterState::xp),
            Mix.CODEC.listOf().<Set<Mix>>xmap(Set::copyOf, List::copyOf).optionalFieldOf("mixes", Set.of()).forGetter(HunterState::mixes)
    ).apply(instance, HunterState::new));

    /** XP at which each level starts. */
    private static final int[] LEVELS = {0, 100, 350, 900, 2000};
    /** Points of essences that work at once, essences in a piece and improvements of a piece, at each level. */
    private static final int[] POINTS = {3, 6, 10, 14, 18};
    private static final int[] SLOTS = {1, 1, 2, 2, 3};
    public static final int MAX_LEVEL = LEVELS.length;

    /** Kills that open each part of a page of the bestiary: what it is, its ability, its mixes, and mastery over it. Bosses ask for fewer: see {@link Prey}. */
    public static final int KNOWN = 1, STUDIED = 10, UNDERSTOOD = 30, MASTERED = 60;

    public HunterState {
        kills = Map.copyOf(kills);
        mixes = Set.copyOf(mixes);
    }

    public int kills(String species) {
        return kills.getOrDefault(species, 0);
    }

    public int kills(Prey prey) {
        return kills(prey.species());
    }

    /** From 1 to {@link #MAX_LEVEL}. */
    public int level() {
        int level = 1;
        while (level < MAX_LEVEL && xp >= LEVELS[level]) level++;
        return level;
    }

    /** The XP at which {@code level} starts. */
    public static int start(int level) {
        return LEVELS[level - 1];
    }

    public int points() {
        return POINTS[level() - 1];
    }

    public int slots() {
        return SLOTS[level() - 1];
    }

    /** The level from which a piece holds an essence in {@code place}, counted from 0. */
    public static int opens(int place) {
        int level = 1;
        while (level < MAX_LEVEL && SLOTS[level - 1] <= place) level++;
        return level;
    }

    public int improvements() {
        return level();
    }

    /** The XP of the {@code kill}th kill of a species. New ones teach the most, and there is nothing left to learn from a herd. */
    public static int worth(int kill) {
        return kill <= 1 ? 25 : kill <= 20 ? 2 : kill <= MASTERED ? 1 : 0;
    }

    /** After one more kill of {@code species}, with {@code extra} XP for what it was. */
    public HunterState withKill(String species, int extra) {
        var next = new HashMap<>(kills);
        int count = next.merge(species, 1, (a, b) -> a == Integer.MAX_VALUE ? a : a + b);
        return new HunterState(next, (int) Math.min(Integer.MAX_VALUE, (long) xp + worth(count) + extra), mixes);
    }

    public HunterState withMixes(Set<Mix> found) {
        if (mixes.containsAll(found)) return this;
        var next = EnumSet.copyOf(found);
        next.addAll(mixes);
        return new HunterState(kills, xp, next);
    }

    /** With every page complete and the highest level, to try things out. */
    static HunterState complete() {
        var kills = new HashMap<String, Integer>();
        for (var prey : Prey.values()) kills.put(prey.species(), prey.mastered());
        return new HunterState(kills, start(MAX_LEVEL), Set.of());
    }
}
