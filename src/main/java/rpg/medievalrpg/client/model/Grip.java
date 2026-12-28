package rpg.medievalrpg.client.model;

import rpg.medievalrpg.arsenal.Kind;

/** How each weapon is held: where the second hand goes. */
final class Grip {
    /** The game holds things nearly square to the forearm: how much the blade drops for each step ahead. */
    static final float SLOPE = .17F;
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
}
