package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.village.StarterVillagePlan.Role;

import java.util.HashSet;

/** The procedural builder: house pieces, furniture, styles per habitat, village sizes and world village spots. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class ProceduralBuildTests {
    private ProceduralBuildTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }

    private static ProceduralRooms.Room room(GameTestHelper helper) {
        var door = helper.absolutePos(new BlockPos(4, 1, 1));
        return ProceduralRooms.Room.facing(door, Direction.NORTH, 7, 7);
    }

    @GameTest(template = "rpg_platform", timeoutTicks = 40)
    public static void aHomeHasADoorTwoBedsAndAChest(GameTestHelper helper) {
        var level = helper.getLevel();
        var style = VillageStyle.of(Culture.Habitat.GROVE);
        var room = room(helper);
        ProceduralRooms.house(level, style, room, room.y() - 1);
        ProceduralRooms.doorway(level, style, room, true);
        var home = ProceduralRooms.furnish(level, style, Role.HOME, room, false);
        check(level.getBlockState(room.door()).getBlock() instanceof DoorBlock, "the house must have a door");
        check(home.beds().size() == 2, "a home sleeps two, got " + home.beds().size());
        for (var bed : home.beds()) {
            check(level.getBlockState(bed).getBlock() instanceof BedBlock, "no bed at " + bed);
            check(room.inside(bed.getX(), bed.getZ()), "bed outside the room at " + bed);
        }
        boolean chest = false;
        for (var pos : BlockPos.betweenClosed(room.x0(), room.y(), room.z0(), room.x1(), room.y() + 1, room.z1())) {
            chest |= level.getBlockState(pos).is(Blocks.CHEST);
        }
        check(chest, "a home keeps a chest");
        check(!level.getBlockState(room.door().relative(Direction.SOUTH)).isSolid(), "the way in must be clear");
        helper.succeed();
    }

    @GameTest(template = "rpg_platform", timeoutTicks = 40)
    public static void aWorkshopGetsItsStationBlock(GameTestHelper helper) {
        var level = helper.getLevel();
        var style = VillageStyle.of(Culture.Habitat.CAMP);
        var room = room(helper);
        ProceduralRooms.house(level, style, room, room.y() - 1);
        ProceduralRooms.doorway(level, style, room, true);
        var smithy = ProceduralRooms.furnish(level, style, Role.SMITHY, room, false);
        check(level.getBlockState(smithy.station()).is(Blocks.SMITHING_TABLE), "a smithy works at a smithing table");
        check(smithy.beds().size() == 1, "the smith sleeps at work");
        for (var role : Role.values()) {
            check(ProceduralRooms.stationBlock(role) != null, "no station block for " + role);
        }
        helper.succeed();
    }

    @GameTest(template = "rpg_platform")
    public static void everyHabitatHasAStyleAndVillagesHaveTheirServices(GameTestHelper helper) {
        for (var habitat : Culture.Habitat.values()) {
            var style = VillageStyle.of(habitat);
            check(style != null && style.door() != null && style.bed() != null, "no style for " + habitat);
            for (var size : ProceduralSettlement.Size.values()) {
                var roles = size.roles(habitat);
                for (var service : new Role[]{Role.MARKET, Role.SMITHY, Role.INN, Role.GUILD, Role.FARM}) {
                    check(roles.contains(service), size + " " + habitat + " village without " + service);
                }
                check(roles.stream().filter(role -> role == Role.HOME).count() >= 4, size + " " + habitat + " village without homes");
            }
            check(ProceduralSettlement.Size.STARTER.roles(habitat).size() > ProceduralSettlement.Size.WORLD.roles(habitat).size(),
                    "a starter village must be bigger than a world village");
        }
        var giant = VillageStyle.of(Culture.Habitat.PEAK);
        var dwarf = VillageStyle.of(Culture.Habitat.HOLD);
        check(giant.doorHeight() >= 4 && giant.height() > dwarf.height(), "giants need tall doors and rooms");
        helper.succeed();
    }

    @GameTest(template = "rpg_platform")
    public static void worldVillageSpotsAreFixedAndInsideTheirCell(GameTestHelper helper) {
        var seen = new HashSet<BlockPos>();
        for (int cx = -6; cx <= 6; cx++) {
            for (int cz = -6; cz <= 6; cz++) {
                var spot = WorldVillages.spot(12345L, cx, cz);
                check(spot.equals(WorldVillages.spot(12345L, cx, cz)), "a cell must always pick the same spot");
                int margin = WorldVillages.CELL / 5;
                check(spot.getX() >= cx * WorldVillages.CELL + margin && spot.getX() < (cx + 1) * WorldVillages.CELL - margin
                        && spot.getZ() >= cz * WorldVillages.CELL + margin && spot.getZ() < (cz + 1) * WorldVillages.CELL - margin,
                        "spot " + spot + " outside cell " + cx + "," + cz);
                seen.add(spot);
            }
        }
        check(seen.size() == 13 * 13, "every cell needs its own spot");
        check(!WorldVillages.spot(1L, 0, 0).equals(WorldVillages.spot(2L, 0, 0)), "the seed must move the spots");
        helper.succeed();
    }
}
