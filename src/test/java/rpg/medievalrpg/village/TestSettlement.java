package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** A tiny village that exists only while {@code during} runs, so that other tests never see it. */
public final class TestSettlement {
    private TestSettlement() {}

    public static void during(ServerLevel level, BlockPos center, ResourceLocation race, Runnable during) {
        var registry = Settlements.get(level);
        var village = new Settlement(center, race, Culture.of(race).habitat(), false, false);
        village.radius = 5;
        village.below = 3;
        village.above = 6;
        registry.add(village);
        try {
            during.run();
        } finally {
            registry.all().remove(village);
        }
    }
}
