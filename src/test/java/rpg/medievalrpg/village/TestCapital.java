package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** A capital that exists only while {@code during} runs, so that other tests never see it. */
public final class TestCapital {
    private TestCapital() {}

    public static void during(ServerLevel level, BlockPos center, Runnable during) {
        var registry = Settlements.get(level);
        var capital = new Settlement(center, Culture.HUMAN, Culture.Habitat.TOWNS, false, false);
        capital.capital = true;
        capital.radius = CapitalLayout.LEVEL;
        capital.above = CapitalLayout.TOWER_TOP;
        registry.capitalSite(center);
        registry.add(capital);
        try {
            during.run();
        } finally {
            registry.all().remove(capital);
            registry.capitalSite(null);
        }
    }
}
