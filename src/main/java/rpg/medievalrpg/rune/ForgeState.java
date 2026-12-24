package rpg.medievalrpg.rune;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** What a dwarf knows of runes: forging XP and which ones have been engraved. The level comes from the XP. */
public record ForgeState(int xp, Set<Rune> known) {
    public static final ForgeState EMPTY = new ForgeState(0, Set.of());
    public static final Codec<ForgeState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("xp", 0).forGetter(ForgeState::xp),
            Rune.CODEC.listOf().<Set<Rune>>xmap(Set::copyOf, List::copyOf).optionalFieldOf("known", Set.of()).forGetter(ForgeState::known)
    ).apply(instance, ForgeState::new));

    /** XP at which each level starts, and the runes that fit in a piece at each. */
    private static final int[] LEVELS = {0, 60, 250, 700, 1500};
    private static final int[] SLOTS = {1, 1, 2, 2, 3};
    public static final int MAX_LEVEL = LEVELS.length;
    /** What engraving teaches: the first time with each rune, and the others. */
    static final int NEW_RUNE = 40, SAME_RUNE = 10;

    public ForgeState {
        known = Set.copyOf(known);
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

    public int slots() {
        return SLOTS[level() - 1];
    }

    /** The level from which a piece holds a rune in {@code place}, counted from 0. */
    public static int opens(int place) {
        int level = 1;
        while (level < MAX_LEVEL && SLOTS[level - 1] <= place) level++;
        return level;
    }

    public ForgeState gain(int more) {
        return new ForgeState((int) Math.min(Integer.MAX_VALUE, (long) xp + more), known);
    }

    public ForgeState engraved(Rune rune) {
        if (known.contains(rune)) return gain(SAME_RUNE);
        var next = EnumSet.of(rune);
        next.addAll(known);
        return new ForgeState(xp, next).gain(NEW_RUNE);
    }
}
