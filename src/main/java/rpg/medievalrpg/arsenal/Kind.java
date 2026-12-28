package rpg.medievalrpg.arsenal;

import rpg.medievalrpg.player.training.TrainingTrack;

import java.util.Locale;

import static rpg.medievalrpg.player.training.TrainingTrack.*;

/**
 * The sorts of weapon. {@code damage} goes on top of what the material adds and of the one point of a bare hand, {@code speed} is taken from
 * the four blows a second of a bare hand and {@code reach} is in blocks. What each does besides is in {@link Fighting}.
 */
public enum Kind {
    // Light.
    /** From behind it hits twice as hard. */
    DAGGER(Family.LIGHT, 1, -2, -0.5, false, SWORDS),
    /** Its point goes through half of the armour. */
    RAPIER(Family.LIGHT, 2, -2.2, 0.25, false, SWORDS),
    /** The first blow after a rest is the strongest. */
    KATANA(Family.LIGHT, 3, -2.5, 0.25, true, SWORDS),
    /** Leaves wounds that bleed. */
    SCIMITAR(Family.LIGHT, 2, -2.2, 0, false, SWORDS),
    // Heavy.
    /** Goes through all that is in front. */
    GREATSWORD(Family.HEAVY, 6, -3, 0.5, true, SWORDS),
    /** Splits shields and cracks armour. */
    BATTLEAXE(Family.HEAVY, 8, -3.2, 0.25, true, AXES),
    /** Stuns. */
    WARHAMMER(Family.HEAVY, 7, -3.2, 0, true, MACES),
    // Of pole.
    /** The longest: from a mount, or against one, it hits harder. */
    SPEAR(Family.POLE, 2.5F, -2.5, 1.5, false, POLEARMS),
    /** Brings riders down. */
    HALBERD(Family.POLE, 5.5F, -3, 1.25, true, POLEARMS),
    /** Reaches everybody around. */
    SCYTHE(Family.POLE, 4, -2.9, 0.75, true, POLEARMS),
    /** Blocks like a shield and pushes back. */
    QUARTERSTAFF(Family.POLE, 1.5F, -2.1, 0.75, true, POLEARMS),
    // From afar.
    /** Slow to draw: far and hard. */
    LONGBOW(Family.RANGED, 0, 0, 0, true, BOWS),
    /** Quick to draw, also at a run. */
    SHORTBOW(Family.RANGED, 0, 0, 0, true, BOWS),
    /** One bolt that goes through several, and then time to breathe. */
    HEAVY_CROSSBOW(Family.RANGED, 0, 0, 0, true, BOWS),
    THROWING_KNIFE(Family.RANGED, 3, -2, 0, false, BOWS),
    THROWING_AXE(Family.RANGED, 6, -3, 0, false, AXES);

    public enum Family { LIGHT, HEAVY, POLE, RANGED }

    /** What those that are not {@link #simple} are made of at the least. */
    public static final Make LEAST = Make.BRONZE;

    public final Family family;
    public final float damage;
    public final double speed, reach;
    /** Its special blow asks for the other hand to be free. */
    public final boolean twoHanded;
    public final TrainingTrack track;

    Kind(Family family, float damage, double speed, double reach, boolean twoHanded, TrainingTrack track) {
        this.family = family;
        this.damage = damage;
        this.speed = speed;
        this.reach = reach;
        this.twoHanded = twoHanded;
        this.track = track;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public boolean melee() {
        return family != Family.RANGED;
    }

    /** Whether anyone can make it, of anything. The others hit too hard for a plank and a stick, and want {@link #LEAST} or better. */
    public boolean simple() {
        return switch (this) {
            case DAGGER, SPEAR, QUARTERSTAFF, SHORTBOW, THROWING_KNIFE -> true;
            default -> false;
        };
    }

    /** Whether there is one made of {@code make}. */
    public boolean comesIn(Make make) {
        return make != Make.RELIC && (simple() || make.ordinal() >= LEAST.ordinal());
    }

    public boolean thrown() {
        return this == THROWING_KNIFE || this == THROWING_AXE;
    }
}
