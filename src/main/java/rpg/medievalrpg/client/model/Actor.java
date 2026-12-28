package rpg.medievalrpg.client.model;

import rpg.medievalrpg.arsenal.Kind;

/** What {@link RaceMotion} needs to know of who it is posing, filled in again for every one drawn. */
final class Actor {
    /** What a hand holds, as far as moving it goes. */
    enum Hold { NONE, ITEM, BLOCK, BLADE, AXE, MACE, POLE, PICK, SHOVEL, HOE, SHIELD, CROSSBOW }

    enum Use { NONE, EAT, DRINK, BLOCK, BOW, SPEAR, CROSSBOW, SPYGLASS, HORN, BRUSH }

    /** The game's walk cycle: distance walked and how much of it to show. */
    float swing, intensity;
    float ticks;
    int seed;
    /** Blocks a tick along the ground and upwards; how much of the first is ahead and to the right of the body. */
    float speed, rise, ahead, aside;
    /** Degrees, as the game keeps it. */
    float bodyYaw;
    /** Radians, relative to the body. */
    float lookYaw, lookPitch;
    boolean sprinting, grounded, crouching, riding, climbing, wet, hovering, gliding, sleeping, spinning, leftHanded, child;
    /** Works for a living: bare hands mean a craft and not a fight. */
    boolean worker;
    /** Strikes click by click: the blows take turns from one side and the other. */
    boolean player;
    /** 0 to 1: lying in the water, and recoiling from a blow. */
    float swim, hurt;
    Hold main, off;
    /** Which weapon of the mod it is, or null: each sort has blows of its own. */
    Kind mainKind, offKind;
    Use use;
    boolean useOff;
    float useTicks;
    boolean swinging, swingOff, placing;
    int swingTime;

    Actor() {
        reset();
    }

    void reset() {
        swing = intensity = ticks = speed = rise = aside = bodyYaw = lookYaw = lookPitch = swim = hurt = useTicks = 0;
        ahead = 1;
        seed = swingTime = 0;
        grounded = true;
        sprinting = crouching = riding = climbing = wet = hovering = gliding = sleeping = spinning = leftHanded = child = false;
        worker = player = useOff = swinging = swingOff = placing = false;
        main = off = Hold.NONE;
        mainKind = offKind = null;
        use = Use.NONE;
    }
}
