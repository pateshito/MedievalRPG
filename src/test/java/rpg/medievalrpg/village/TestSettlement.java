package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** A tiny village that exists only while {@code during} runs, so that other tests never see it. */
public final class TestSettlement {
    private TestSettlement() {}

    public static void during(ServerLevel level, BlockPos center, ResourceLocation race, Runnable during) {
        during(level, center, race, false, during);
    }

    /** The same, of the Legion if {@code dark}: the only one there is while it lasts. */
    public static void during(ServerLevel level, BlockPos center, ResourceLocation race, boolean dark, Runnable during) {
        var registry = Settlements.get(level);
        var village = new Settlement(center, race, Culture.of(race).habitat(), false, false);
        village.dark = dark;
        village.radius = 5;
        village.below = 3;
        village.above = 6;
        var back = dark ? alone(level) : (Runnable) () -> {};
        registry.add(village);
        try {
            during.run();
        } finally {
            registry.all().remove(village);
            back.run();
        }
    }

    /** One that stays until {@link #remove}, for tests that take a while: give them a batch of their own. */
    public static void add(ServerLevel level, BlockPos center, String race, int radius) {
        var people = ResourceLocation.fromNamespaceAndPath("medievalrpg", race);
        var village = new Settlement(center, people, Culture.of(people).habitat(), false, false);
        village.radius = radius;
        village.below = 6;
        village.above = 12;
        Settlements.get(level).add(village);
    }

    /** Forgets every village there is, until what it returns is run. */
    public static Runnable alone(ServerLevel level) {
        var registry = Settlements.get(level);
        var others = java.util.List.copyOf(registry.all());
        registry.all().clear();
        return () -> others.forEach(registry::add);
    }

    public static void remove(ServerLevel level, BlockPos center) {
        Settlements.get(level).all().removeIf(village -> village.center.equals(center));
    }
}
