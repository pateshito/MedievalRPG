package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/** Roads on uneven ground: sloped roadsides, half steps and the cobble-to-earth surface. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class RoadTests {
    private RoadTests() {}

    @GameTest(template = "rpg_platform")
    public static void roadsidesSlopeInsteadOfWalls(GameTestHelper helper) {
        // A straight east-west road at height 70 through a ridge rising 2 blocks per column away from it.
        var roads = new HashMap<BlockPos, Integer>();
        for (int x = 0; x < 20; x++) for (int z = -1; z <= 1; z++) roads.put(new BlockPos(x, 0, z), 70);
        var kept = new BlockPos(10, 0, 3);
        var targets = StarterSettlement.roadsides(roads, kept::equals, column -> 70 + 2 * Math.abs(column.getZ()));
        for (int z = 2; z <= 5; z++) {
            int distance = z - 1;
            var column = new BlockPos(5, 0, z);
            int height = targets.getOrDefault(column, 70 + 2 * z);
            check(Math.abs(height - 70) <= distance, "cutting wall at distance " + distance + ": " + height);
        }
        check(!targets.containsKey(kept), "a building's ground was reshaped");
        check(!targets.containsKey(new BlockPos(5, 0, 0)), "the road itself was reshaped");
        check(!targets.containsKey(new BlockPos(5, 0, 9)), "ground beyond the shoulder was reshaped");
        var fill = StarterSettlement.roadsides(roads, column -> false, column -> 60);
        check(fill.get(new BlockPos(5, 0, 2)) == 69 && fill.get(new BlockPos(5, 0, 5)) == 66,
                "the embankment does not slope down: " + fill.get(new BlockPos(5, 0, 2)) + ", " + fill.get(new BlockPos(5, 0, 5)));
        helper.succeed();
    }

    @GameTest(template = "rpg_platform")
    public static void plotsSitOnSlopesNotPillars(GameTestHelper helper) {
        // A 6x6 plot levelled at 80 on ground at 70, with a road at 70 far to the west.
        var plot = new HashMap<BlockPos, Integer>();
        for (int x = 0; x < 6; x++) for (int z = 0; z < 6; z++) plot.put(new BlockPos(x, 0, z), 80);
        var roads = new HashMap<BlockPos, Integer>();
        for (int z = -10; z < 16; z++) roads.put(new BlockPos(-20, 0, z), 70);
        var targets = StarterSettlement.slopes(roads, plot, column -> false, column -> 70);
        for (int d = 1; d <= 8; d++) {
            int east = targets.getOrDefault(new BlockPos(5 + d, 0, 2), 70);
            check(east == Math.max(70, 80 - d), "embankment at distance " + d + " is " + east);
        }
        check(!targets.containsKey(new BlockPos(2, 0, 2)), "the plot itself was reshaped");
        check(!targets.containsKey(new BlockPos(15, 0, 2)), "ground beyond the shoulder was reshaped");
        // A plot cut into a hill: the ground above slopes back up.
        var cut = StarterSettlement.slopes(Map.of(), plot, column -> false, column -> 90);
        check(cut.get(new BlockPos(6, 0, 2)) == 81 && cut.get(new BlockPos(9, 0, 2)) == 84, "the cutting does not slope back up");
        helper.succeed();
    }

    @GameTest(template = "rpg_platform")
    public static void pavingHasSlabsAndBlendsToEarth(GameTestHelper helper) {
        check(StarterSettlement.slabFor(Blocks.COBBLESTONE) == Blocks.COBBLESTONE_SLAB, "cobblestone slab");
        check(StarterSettlement.slabFor(Blocks.MOSSY_COBBLESTONE) == Blocks.MOSSY_COBBLESTONE_SLAB, "mossy cobblestone slab");
        check(StarterSettlement.slabFor(Blocks.ANDESITE) == Blocks.ANDESITE_SLAB, "andesite slab");
        check(StarterSettlement.slabFor(Blocks.DEEPSLATE_BRICKS) == Blocks.DEEPSLATE_BRICK_SLAB, "deepslate brick slab");
        check(StarterSettlement.slabFor(Blocks.DIRT_PATH) == null, "dirt path has no slab");
        var center = BlockPos.ZERO;
        var stone = new HashSet<>(java.util.List.of(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.GRAVEL, Blocks.ANDESITE));
        var earth = new HashSet<>(java.util.List.of(Blocks.DIRT_PATH, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.ROOTED_DIRT));
        int coreEarth = 0, outerStone = 0;
        for (int i = 0; i < 400; i++) {
            var core = StarterSettlement.roadMaterial(center, i % 20 - 10, i / 20 - 10);
            var outer = StarterSettlement.roadMaterial(center, 80 + i % 20, i / 20);
            check(stone.contains(core) || earth.contains(core), "unexpected core paving " + core);
            if (core == Blocks.DIRT_PATH || core == Blocks.COARSE_DIRT || core == Blocks.ROOTED_DIRT) coreEarth++;
            if (outer == Blocks.COBBLESTONE || outer == Blocks.MOSSY_COBBLESTONE || outer == Blocks.ANDESITE) outerStone++;
        }
        check(coreEarth == 0, "earth paths in the village core: " + coreEarth);
        check(outerStone == 0, "cobbles on the outskirts: " + outerStone);
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
