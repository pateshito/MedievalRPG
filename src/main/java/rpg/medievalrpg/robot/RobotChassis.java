package rpg.medievalrpg.robot;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** The body of the robot. It starts as scrap and is rebuilt with better metal, keeping everything it carries. */
public enum RobotChassis {
    SCRAP(40, 4, 0, 0.115, Items.STONE_PICKAXE, 20, List.of()),
    COPPER(60, 7, 2, 0.122, Items.IRON_PICKAXE, 16, List.of(cost(Robots.SCRAP, 12), cost(() -> Items.COPPER_INGOT, 16), cost(Robots.GEAR, 2))),
    IRON(85, 10, 4, 0.13, Items.DIAMOND_PICKAXE, 12, List.of(cost(Robots.SCRAP, 20), cost(() -> Items.IRON_INGOT, 20), cost(Robots.GEAR, 4))),
    STEEL(120, 14, 7, 0.138, Items.NETHERITE_PICKAXE, 9,
            List.of(cost(Robots.SCRAP, 32), cost(() -> Items.IRON_INGOT, 36), cost(() -> Items.DIAMOND, 4), cost(Robots.GEAR, 8)));

    public record Cost(Supplier<? extends Item> item, int count) {}

    public final double health;
    public final double armor;
    /** Added to every blow and shot. */
    public final double damage;
    public final double speed;
    /** What the drill digs like. */
    public final Item drill;
    public final int drillInterval;
    /** What it takes to rebuild the one before into this one. */
    public final List<Cost> costs;

    RobotChassis(double health, double armor, double damage, double speed, Item drill, int drillInterval, List<Cost> costs) {
        this.health = health;
        this.armor = armor;
        this.damage = damage;
        this.speed = speed;
        this.drill = drill;
        this.drillInterval = drillInterval;
        this.costs = costs;
    }

    private static Cost cost(Supplier<? extends Item> item, int count) {
        return new Cost(item, count);
    }

    public static RobotChassis byOrdinal(int ordinal) {
        return values()[Math.clamp(ordinal, 0, values().length - 1)];
    }

    /** The next one, or null for the best. */
    public RobotChassis next() {
        return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
    }

    public String translationKey() {
        return "robot.medievalrpg.chassis." + name().toLowerCase(Locale.ROOT);
    }
}
