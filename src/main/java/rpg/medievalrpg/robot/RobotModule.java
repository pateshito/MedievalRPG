package rpg.medievalrpg.robot;

import java.util.Locale;

/**
 * A piece that gives the robot something new to do. Every module is an item of the same name; what each one does is
 * in {@link SteamRobot} (pieces that always work) and {@link RobotArms} (tools of the arms).
 */
public enum RobotModule {
    /** Hits hard and throws enemies back. */
    IRON_FIST("arm", 16, 16),
    /** Fells whole trees and cuts enemies. */
    SAW("arm", 8, 10),
    /** Digs a square of three by three blocks. */
    DRILL("arm", 8, 10),
    /** Gathers the ripe crops around and sows them again. */
    HARVESTER("arm", 45, 20),
    /** Shoots scrap a long way. */
    STEAM_CANNON("arm", 70, 30),
    /** A cone of boiling steam that burns. */
    STEAM_JET("arm", 20, 6),
    IRON_PLATING("plating"),
    /** Whoever hits the robot gets hurt. */
    SPIKED_PLATING("plating"),
    /** Holds more pressure and makes it faster, with more fuel. */
    LARGE_BOILER("boiler"),
    /** Burns the fuel more slowly. */
    ECONOMIZER("boiler"),
    /** Charged jumps, and no damage from falls. */
    SPRING_LEGS("legs"),
    STRIDE_LEGS("legs"),
    /** Walks on water. */
    FLOATS("legs"),
    CARGO_CHEST("back"),
    /** Lights the surroundings of the robot. */
    HEADLAMP("back"),
    /** Mends the robot with scrap from its stores or the rider's inventory. */
    REPAIR_ARM("back");

    private static final RobotModule[] VALUES = values();
    private final String kind;
    private final int cost;
    private final int interval;

    RobotModule(String kind) {
        this(kind, 0, 0);
    }

    RobotModule(String kind, int cost, int interval) {
        this.kind = kind;
        this.cost = cost;
        this.interval = interval;
    }

    public String kind() {
        return kind;
    }

    /** Pressure an arm tool spends each time (per block for the saw and the drill). */
    public int cost() {
        return cost;
    }

    /** Ticks between two uses of an arm tool while its button is held. */
    public int interval() {
        return interval;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static RobotModule byOrdinal(int ordinal) {
        return ordinal < 0 || ordinal >= VALUES.length ? null : VALUES[ordinal];
    }
}
