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
        RaceHouses.house(level, style, RaceHouses.designs(style.habitat()).getFirst(), room, room.y() - 1, false, level.random);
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
        RaceHouses.house(level, style, RaceHouses.designs(style.habitat()).getFirst(), room, room.y() - 1, false, level.random);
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
    public static void everyKindOfChestHasLootInEveryCulture(GameTestHelper helper) {
        var level = helper.getLevel();
        var kinds = new HashSet<String>();
        for (var role : Role.values()) kinds.add(ProceduralRooms.lootKind(role));
        kinds.add("treasure");
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        for (var habitat : Culture.Habitat.values()) {
            for (var kind : kinds) {
                var table = level.getServer().reloadableRegistries().getLootTable(ProceduralRooms.lootTable(habitat, kind));
                check(table != net.minecraft.world.level.storage.loot.LootTable.EMPTY, "no loot table for " + habitat + " " + kind);
                level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
                ProceduralRooms.loot(level, pos, habitat, kind, level.random);
                var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(pos);
                chest.unpackLootTable(null);
                check(!chest.isEmpty(), "an empty chest of " + habitat + " " + kind);
                chest.clearContent();
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
        helper.succeed();
    }

    /** Walks a planned cavern from its middle, a block up or down per step, and returns the columns it reaches. */
    private static int walk(CavernPlan plan) {
        var seen = new boolean[plan.open.length];
        var queue = new java.util.ArrayDeque<Integer>();
        int start = plan.at(plan.cx, plan.cz), count = 0;
        seen[start] = true;
        queue.add(start);
        while (!queue.isEmpty()) {
            int i = queue.poll();
            count++;
            for (int next : plan.around(i)) {
                if (next < 0 || seen[next] || !plan.open[next] || Math.abs(plan.floor[next] - plan.floor[i]) > 1) continue;
                seen[next] = true;
                queue.add(next);
            }
        }
        return count;
    }

    @GameTest(template = "rpg_platform")
    public static void everyCornerOfACavernCanBeWalkedToAndNoTwoAreAlike(GameTestHelper helper) {
        var shapes = new HashSet<Integer>();
        for (int seed = 0; seed < 12; seed++) {
            var random = net.minecraft.util.RandomSource.create(seed);
            var plan = new CavernPlan(0, 0, 20, 50, 18, (x, z) -> 90, random);
            plan.carve(java.util.List.of(new double[]{0, 0, 24}, new double[]{18, 6, 16}, new double[]{-12, -20, 15}));
            // A plaza and two terraces, as the layouts pin them.
            plan.pin(java.util.List.of(plan.at(0, 0), plan.at(1, 0), plan.at(0, 1)), 20);
            int far = plan.at(18, 8);
            plan.pin(java.util.List.of(far), Math.min(plan.highest(far), 26));
            plan.settle();
            check(plan.openCells() > 1000, "a cavern of only " + plan.openCells() + " columns");
            check(walk(plan) == plan.openCells(), "seed " + seed + ": only " + walk(plan) + " of " + plan.openCells() + " columns can be reached");
            for (int i = 0; i < plan.open.length; i++) {
                if (!plan.open[i]) continue;
                check(plan.ceiling[i] - plan.floor[i] >= CavernPlan.LOW, "a ceiling too low to stand under");
                check(plan.ceiling[i] <= 90 - CavernPlan.COVER, "the ceiling breaks through the ground");
            }
            shapes.add(java.util.Arrays.hashCode(plan.open));
        }
        check(shapes.size() == 12, "two seeds gave the same cavern");
        helper.succeed();
    }

    @GameTest(template = "rpg_platform", timeoutTicks = 100)
    public static void everyDesignOfHouseCanBeEntered(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var habitat : Culture.Habitat.values()) {
            if (habitat == Culture.Habitat.TOWNS || habitat == Culture.Habitat.PEAK) continue;
            var style = VillageStyle.of(habitat);
            for (var design : RaceHouses.designs(habitat)) {
                var room = room(helper);
                RaceHouses.house(level, style, design, room, room.y() - 1, false, level.random);
                ProceduralRooms.doorway(level, style, room, true);
                ProceduralRooms.furnish(level, style, Role.HOME, room, false);
                RaceHouses.decorate(level, habitat, Role.HOME, room, level.random);
                for (int step = 1; step <= 3; step++) {
                    for (int up = 0; up < 2; up++) {
                        var pos = room.door().relative(Direction.SOUTH, step).above(up);
                        check(level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y) < 0.6,
                                habitat + " " + design.shape() + ": " + level.getBlockState(pos) + " blocks the way in");
                    }
                }
                var step = room.step();
                check(!level.getBlockState(step.above()).isSolid(), habitat + " " + design.shape() + ": the porch blocks the door");
                for (var pos : BlockPos.betweenClosed(room.x0() - 4, room.y(), room.z0() - 4, room.x1() + 4, room.y() + 24, room.z1() + 4)) {
                    if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), ProceduralRooms.FLAGS);
                }
            }
        }
        ProceduralRooms.settle(level);
        helper.succeed();
    }

    /** Every place, in every culture and with each of its looks: they are picked at random, so a broken one shows up late. */
    @GameTest(template = "rpg_platform", timeoutTicks = 200)
    public static void everyPlaceCanBeBuiltAndHoldsSomething(GameTestHelper helper) {
        var level = helper.getLevel();
        var c = helper.absolutePos(new BlockPos(4, 1, 4)).above(90);
        for (var habitat : Culture.Habitat.values()) {
            if (habitat == Culture.Habitat.TOWNS) continue;
            boolean under = habitat.underground();
            for (int seed = 0; seed < 12; seed++) {
                var random = net.minecraft.util.RandomSource.create(seed * 7919L);
                var look = CavernLook.of(habitat, random);
                var road = Direction.from2DDataValue(seed);
                for (int kind = 0; kind < (under ? CavernPlaces.KINDS : SurfacePlaces.KINDS); kind++) {
                    if (under) CavernPlaces.decorate(level, VillageStyle.of(habitat), look, habitat, kind, c, 5, 12, road, random);
                    else SurfacePlaces.decorate(level, look, habitat, kind, c, 5, road, random);
                    check(clear(level, c) > 0, habitat + " place " + kind + " has nothing in a chest");
                }
                if (under) {
                    CavernPlaces.centrepiece(level, look, habitat, c, 12, random);
                    CavernPlaces.outcrop(level, look, c.offset(6, 0, 6), random);
                } else {
                    SurfacePlaces.centrepiece(level, look, habitat, c, random);
                    SurfacePlaces.arch(level, look, habitat, c.offset(6, 0, 6), road, 2, random);
                    SurfacePlaces.tree(level, c.offset(-6, 0, 6), habitat, 7, seed % 2 == 0, random);
                    for (int roll = 0; roll < 6; roll++) {
                        SurfacePlaces.lamp(level, look, habitat, c.offset(-7, 0, roll * 2 - 6), road, roll);
                        SurfacePlaces.prop(level, habitat, c.offset(7, 0, roll * 2 - 8), random);
                    }
                }
                clear(level, c);
            }
        }
        helper.succeed();
    }

    /** Nobody should take a gnome village apart for its metal: nothing in it goes back to ingots, fuel or parts of a robot. */
    @GameTest(template = "rpg_platform", timeoutTicks = 200)
    public static void gnomeBuildingsAreNoMine(GameTestHelper helper) {
        var level = helper.getLevel();
        var habitat = Culture.Habitat.WORKSHOP;
        var style = VillageStyle.of(habitat);
        var c = helper.absolutePos(new BlockPos(4, 1, 4)).above(130);
        for (int seed = 0; seed < 12; seed++) {
            var random = net.minecraft.util.RandomSource.create(seed * 104729L);
            var look = CavernLook.of(habitat, random);
            for (int kind = 0; kind <= CavernPlaces.KINDS; kind++) {
                if (kind == CavernPlaces.KINDS) CavernPlaces.centrepiece(level, look, habitat, c, 14, random);
                else CavernPlaces.decorate(level, style, look, habitat, kind, c, 5, 12, Direction.NORTH, random);
                noMetal(level, c, "place " + kind);
                clear(level, c);
            }
            for (var design : RaceHouses.designs(habitat)) {
                var room = ProceduralRooms.Room.facing(c, Direction.NORTH, 7, 7);
                RaceHouses.house(level, style, design, room, room.y() - 1, false, random);
                noMetal(level, c, "house " + design.shape());
                clear(level, c);
            }
        }
        ProceduralRooms.settle(level);
        helper.succeed();
    }

    private static void noMetal(net.minecraft.server.level.ServerLevel level, BlockPos c, String where) {
        int trim = 0;
        for (var pos : BlockPos.betweenClosed(c.offset(-13, -6, -13), c.offset(13, 26, 13))) {
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            var name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            boolean solid = name.matches("(waxed_)?((exposed|weathered|oxidized)_copper|copper_block)|raw_.*_block|(iron|coal|gold|redstone)_block|.*piston|cauldron");
            check(!solid, where + " has a " + name);
            if (name.contains("cut_copper") || name.contains("chiseled_copper")) trim++;
        }
        check(trim == 0, where + " is built of " + trim + " blocks of cut copper");
    }

    /** Empties the air around a spot and says how many containers with loot it had. */
    private static int clear(net.minecraft.server.level.ServerLevel level, BlockPos c) {
        int loot = 0;
        for (var pos : BlockPos.betweenClosed(c.offset(-13, -6, -13), c.offset(13, 26, 13))) {
            if (level.getBlockState(pos).isAir()) continue;
            if (level.getBlockEntity(pos) instanceof net.minecraft.world.RandomizableContainer container) {
                if (container.getLootTable() != null) loot++;
                container.setLootTable(null);
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), ProceduralRooms.FLAGS);
        }
        return loot;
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
