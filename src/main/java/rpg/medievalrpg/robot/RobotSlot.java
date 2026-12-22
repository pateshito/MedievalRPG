package rpg.medievalrpg.robot;

/** The six places of a steam robot where a module fits, in the order they are saved and shown. */
public enum RobotSlot {
    RIGHT_ARM("arm"), LEFT_ARM("arm"), PLATING("plating"), BOILER("boiler"), LEGS("legs"), BACK("back");

    /** What kind of module fits: both arms take the same ones. */
    private final String kind;

    RobotSlot(String kind) {
        this.kind = kind;
    }

    public String kind() {
        return kind;
    }

    public boolean accepts(RobotModule module) {
        return module != null && module.kind().equals(kind);
    }

    public String translationKey() {
        return "robot.medievalrpg.slot." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
