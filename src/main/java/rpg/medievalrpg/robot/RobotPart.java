package rpg.medievalrpg.robot;

import net.minecraft.world.item.Item;

import java.util.function.Supplier;

/** The pieces hung on a frame, one by one, to put a robot together. Each is a bit of what the robot remembers. */
public enum RobotPart {
    BOILER(Robots.BOILER), RIGHT_ARM(Robots.ARM), LEFT_ARM(Robots.ARM), RIGHT_LEG(Robots.LEG), LEFT_LEG(Robots.LEG);

    static final int ALL = (1 << values().length) - 1;
    private final Supplier<? extends Item> item;

    RobotPart(Supplier<? extends Item> item) {
        this.item = item;
    }

    public Item item() {
        return item.get();
    }

    int bit() {
        return 1 << ordinal();
    }
}
