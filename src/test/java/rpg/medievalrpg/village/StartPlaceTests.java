package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

/** Where new characters start: the random place, and no village until somebody chooses it. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class StartPlaceTests {
    private StartPlaceTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    @GameTest(template = "rpg_platform", timeoutTicks = 1_200)
    public static void aRandomStartIsOnFirmGroundFarFromTheSpawn(GameTestHelper helper) {
        var level = helper.getLevel();
        // The size of a giant, the hardest to place.
        var search = new RandomStart(1.6);
        helper.onEachTick(() -> {
            if (search.found() != null || !search.advance(level)) return;
            var found = search.found();
            check(found != null, "no random place was found");
            var spawn = level.getSharedSpawnPos();
            double far = Math.hypot(found.getX() - spawn.getX(), found.getZ() - spawn.getZ());
            check(far > RandomStart.NEAREST - 32 && far < RandomStart.FARTHEST + 32, "the place is " + far + " blocks away");
            check(level.getBlockState(found.below()).isSolid(), "nothing to stand on at " + found);
            check(level.getBlockState(found).isAir() && level.getBlockState(found.above(2)).isAir(), "no room at " + found);
            helper.succeed();
        });
    }

    @GameTest(template = "rpg_platform")
    public static void randomSpotsKeepTheirDistance(GameTestHelper helper) {
        var random = RandomSource.create(5);
        var origin = new BlockPos(100, 70, -300);
        for (int k = 0; k < 500; k++) {
            var spot = RandomStart.spot(origin, random);
            double far = Math.hypot(spot.getX() - 100, spot.getZ() + 300);
            check(far >= RandomStart.NEAREST - 2 && far <= RandomStart.FARTHEST + 2, "a spot " + far + " blocks away");
        }
        helper.succeed();
    }
}
