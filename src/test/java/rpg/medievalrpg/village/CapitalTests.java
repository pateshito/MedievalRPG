package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.village.StarterVillagePlan.Role;

import java.util.Set;

/** The capital: its record, the ban on its tower, and its own houses. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class CapitalTests {
    private CapitalTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    @GameTest(template = "rpg_platform")
    public static void theCapitalSurvivesSaving(GameTestHelper helper) {
        var post = new BlockPos(2004, 81, 20);
        var capital = new Settlement(new BlockPos(2000, 80, 0), Culture.HUMAN, Culture.Habitat.TOWNS, false, false);
        capital.capital = true;
        capital.radius = CapitalLayout.LEVEL;
        capital.above = CapitalLayout.TOWER_TOP;
        capital.sentries = Set.of(post);
        var registry = new Settlements();
        registry.capitalSite(new BlockPos(2000, 74, 0));
        check(registry.capital().isEmpty(), "a site is not a capital until it is built");
        registry.add(capital);
        var loaded = Settlements.load(registry.save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        check(loaded.capital().isPresent(), "the capital was lost");
        check(loaded.capital().get().sentry(post), "the sentry posts were lost");
        check(new BlockPos(2000, 74, 0).equals(loaded.capitalSite()), "the site was lost");
        check(loaded.nearCapital(2300, 0) && !loaded.nearCapital(2500, 0), "villages must keep away from the capital, and only from it");
        check(loaded.containing(new BlockPos(2100, 200, 0)).isPresent(), "the district must reach the top of the tower");
        helper.succeed();
    }

    /** Sites lie on square rings moved to a grid, so the distance of each one is what counts. */
    @GameTest(template = "rpg_platform")
    public static void theCapitalKeepsItsDistance(GameTestHelper helper) {
        check(!Capital.inRange(-896, 256, false), "the site of seed 6504, 932 blocks away, is too near");
        check(Capital.inRange(-960, 288, false) && Capital.inRange(0, 1_000, false), "a site just past the nearest distance must do");
        check(!Capital.inRange(2_400, 2_400, false) && !Capital.inRange(2_400, 2_400, true), "a corner may be too far too");
        check(Capital.inRange(0, 0, true), "a command builds where its caller stands");
        helper.succeed();
    }

    @GameTest(template = "rpg_platform")
    public static void theTowerIsClosedFromEverySide(GameTestHelper helper) {
        var c = new BlockPos(100, 80, -100);
        check(CapitalTower.forbidden(c, 100.5, 83, -99.5), "the throne");
        check(CapitalTower.forbidden(c, 100.5, 84, -99.5 + 16), "the doorway");
        check(CapitalTower.forbidden(c, 100.5, 230, -99.5), "the spire");
        check(CapitalTower.forbidden(c, 100.5, 60, -99.5), "a tunnel under it");
        check(!CapitalTower.forbidden(c, 100.5, 83, -99.5 + 19), "the steps before the door are open to all");
        check(!CapitalTower.forbidden(c, 140, 83, -99.5), "the citadel is open to all");
        check(CapitalLayout.coversEveryCulture(), "every race has a district in the capital");
        helper.succeed();
    }

    @GameTest(template = "rpg_platform", timeoutTicks = 60)
    public static void everyCapitalHouseHasAnUpperFloor(GameTestHelper helper) {
        var level = helper.getLevel();
        var style = VillageStyle.capital(VillageStyle.Stature.NORMAL);
        var room = ProceduralRooms.Room.facing(helper.absolutePos(new BlockPos(4, 1, 1)), Direction.NORTH, 7, 7);
        var walls = new net.minecraft.world.level.block.Block[]{Blocks.CALCITE};
        for (var design : RaceHouses.capital()) {
            RaceHouses.house(level, style, design, room, room.y() - 1, false, walls, level.random);
            ProceduralRooms.doorway(level, style, room, true);
            var home = ProceduralRooms.furnish(level, style, Role.HOME, room, false);
            RaceHouses.decorate(level, style, new net.minecraft.world.level.block.Block[]{Blocks.CYAN_CARPET, Blocks.GRAY_CARPET},
                    Blocks.CYAN_WALL_BANNER.defaultBlockState(), Role.HOME, room, level.random);
            RaceHouses.upstairs(level, style, room, new net.minecraft.world.level.block.Block[]{Blocks.CYAN_CARPET}, level.random);
            check(home.beds().size() == 2, "a home sleeps two");
            check(level.getBlockState(room.door()).getBlock() instanceof DoorBlock, "the house must have a door");
            int ceiling = room.y() + style.height();
            boolean plaster = false, light = false;
            for (var pos : BlockPos.betweenClosed(room.x0(), ceiling + 1, room.z0(), room.x1(), ceiling + RaceHouses.UPPER, room.z1())) {
                plaster |= level.getBlockState(pos).is(Blocks.CALCITE);
                light |= level.getBlockState(pos).is(Blocks.LANTERN);
            }
            check(plaster && light, "no lit upper storey in " + design.shape());
        }
        helper.succeed();
    }
}
