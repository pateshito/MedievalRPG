package rpg.medievalrpg.robot;

import org.jetbrains.annotations.Nullable;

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
    REPAIR_ARM("back"),

    // Those of a single specialty of the engineer. New ones go last: the robot tells the client which it has by their order.
    /** Lobs a shell that bursts over everybody around. */
    MORTAR("arm", 130, 50, Specialty.ARTILLERY, 1),
    /** Shoots by itself at the enemies near. */
    SHOULDER_GUN("back", 20, 25, Specialty.ARTILLERY, 2),
    /** Digs a square of five by five blocks. */
    BORER("arm", 8, 0, Specialty.EXCAVATION, 1),
    /** Tells where the nearest ores are. */
    PROSPECTOR("back", 8, 40, Specialty.EXCAVATION, 2),
    /** Stops most of what comes from the front while it is held up. */
    TOWER_SHIELD("arm", 3, 5, Specialty.BULWARK, 1),
    /** Lets out a burst of steam when somebody near hits the robot. */
    REACTIVE_PLATING("plating", 110, 100, Specialty.BULWARK, 2),
    /** Follows its gnome and fights without anybody riding it. */
    CLOCKWORK_PILOT("back", 12, 24, Specialty.INVENTION, 2);

    private static final RobotModule[] VALUES = values();
    private final String kind;
    private final int cost;
    private final int interval;
    @Nullable
    private final Specialty specialty;
    private final int rank;

    RobotModule(String kind) {
        this(kind, 0, 0);
    }

    RobotModule(String kind, int cost, int interval) {
        this(kind, cost, interval, null, 0);
    }

    RobotModule(String kind, int cost, int interval, @Nullable Specialty specialty, int rank) {
        this.kind = kind;
        this.cost = cost;
        this.interval = interval;
        this.specialty = specialty;
        this.rank = rank;
    }

    /** The only specialty that can use it, or null if every engineer can. */
    @Nullable
    public Specialty specialty() {
        return specialty;
    }

    /** From which of the levels of its specialty. */
    public int rank() {
        return rank;
    }

    public String kind() {
        return kind;
    }

    /** Pressure it spends each time (per block for the saw and the drills). */
    public int cost() {
        return cost;
    }

    /** Ticks between two uses. */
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
