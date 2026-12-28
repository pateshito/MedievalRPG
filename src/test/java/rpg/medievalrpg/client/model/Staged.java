package rpg.medievalrpg.client.model;

import net.minecraft.world.entity.LivingEntity;

/** Makes a character give a certain blow, as slowly as wanted, for the photographs of {@code DevMotion}. */
public final class Staged {
    private Staged() {}

    public static String[] blades() {
        return names(Move.CUT_DOWN, Move.CUT_BACK, Move.CUT_FLAT, Move.CUT_RISING, Move.THRUST, Move.STAB_LOW, Move.STAB_OVER, Move.FLURRY, Move.CHOP, Move.CLEAVE, Move.SWEEP,
                Move.UPSWING, Move.LUNGE, Move.REAP, Move.TWIRL, Move.POUNCE);
    }

    public static String[] fists() {
        return names(Move.JAB, Move.CROSS, Move.HOOK, Move.UPPERCUT, Move.PALM, Move.KNIFE_HAND, Move.SHOVE, Move.HEADBUTT, Move.KICK, Move.SHOULDER, Move.HAYMAKER, Move.BACKFIST,
                Move.SLAM, Move.CLAW, Move.SCRATCH, Move.POUNCE);
    }

    private static String[] names(Move... moves) {
        return java.util.Arrays.stream(moves).map(Enum::name).toArray(String[]::new);
    }

    /** From now on {@code who} gives the blow, {@code slow} times slower than usual. */
    public static void strike(LivingEntity who, String move, float slow) {
        var state = Actors.state(who);
        state.stage(Move.valueOf(move), slow);
    }
}
