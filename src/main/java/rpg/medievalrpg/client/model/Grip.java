package rpg.medievalrpg.client.model;

import rpg.medievalrpg.arsenal.Kind;

/** How each weapon is held: where the second hand goes and how it rests before the eyes. */
final class Grip {
    /** The game holds things nearly square to the forearm: how much the blade drops for each step ahead. */
    static final float SLOPE = .17F;
    /** How much smaller the long weapons are drawn before the eyes. */
    static final float CLOSE = .62F;

    private static final float[] SWORD = {.42F, -.35F, -.72F, 24, -14, 38}, DAGGER = {.38F, -.33F, -.72F, 32, -18, 38}, GREAT = {.32F, -.39F, -.72F, 32, -18, 42},
            HAFT = {.36F, -.40F, -.74F, 38, -16, 40}, POLE = {.35F, -.36F, -.56F, 62, -10, 30}, TOOL = {.42F, -.36F, -.72F, 24, -12, 34};

    private Grip() {}

    /** Pixels from one hand to the other along the shaft of a weapon for both, towards its head; 0 for those of one hand. */
    static float other(Kind kind) {
        return kind == null ? 0 : switch (kind) {
            case GREATSWORD -> -4.4F;
            case KATANA -> -3.8F;
            case BATTLEAXE, WARHAMMER -> -4.6F;
            case SPEAR, HALBERD, SCYTHE -> 11;
            case QUARTERSTAFF -> 10;
            default -> 0;
        };
    }

    /** Before the eyes: the numbers of {@link InsideMove} for a hand. */
    static float[] rest(Actor.Hold hold, Kind kind) {
        if (kind != null) switch (kind) {
            case DAGGER, THROWING_KNIFE, THROWING_AXE -> { return DAGGER; }
            case GREATSWORD, KATANA -> { return GREAT; }
            case BATTLEAXE, WARHAMMER -> { return HAFT; }
            default -> {}
        }
        return switch (hold) {
            case BLADE -> SWORD;
            case POLE -> POLE;
            default -> TOOL;
        };
    }
}
