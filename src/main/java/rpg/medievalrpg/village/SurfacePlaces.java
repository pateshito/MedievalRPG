package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;

import static rpg.medievalrpg.village.CavernPlaces.barrel;
import static rpg.medievalrpg.village.CavernPlaces.chest;
import static rpg.medievalrpg.village.CavernPlaces.ring;
import static rpg.medievalrpg.village.CavernPlaces.s;
import static rpg.medievalrpg.village.ProceduralRooms.set;

/**
 * The places worth finding in a village on the surface, {@value #KINDS} for each culture, each with something in a
 * chest; what stands in the middle of its plaza, and its trees and lamps.
 */
final class SurfacePlaces {
    static final int KINDS = 5;

    private SurfacePlaces() {}

    private static BlockState log(Block block, Direction.Axis axis) {
        return block.defaultBlockState().trySetValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState leaves(Block block) {
        return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    private static BlockPos polar(BlockPos c, double angle, double r) {
        return c.offset((int) Math.round(Math.cos(angle) * r), 0, (int) Math.round(Math.sin(angle) * r));
    }

    static void decorate(ServerLevel level, CavernLook look, Culture.Habitat habitat, int kind, BlockPos c, int radius, Direction road,
                         RandomSource random) {
        var back = road.getOpposite();
        var side = road.getClockWise();
        switch (habitat) {
            case CAMP -> {
                switch (kind) {
                    case 0 -> {
                        // A fighting pit: sand inside a ring of stakes, benches and trophies around.
                        ring(level, c, 0, 3.4, pos -> set(level, pos.below(), s(random.nextInt(6) == 0 ? Blocks.RED_SAND : Blocks.SAND)));
                        ring(level, c, 3.5, 4.4, pos -> {
                            if (pos.closerThan(c.relative(road, 4), 1.8)) return;
                            set(level, pos, s(Blocks.STRIPPED_SPRUCE_LOG));
                            int roll = random.nextInt(5);
                            if (roll == 0) set(level, pos.above(), s(Blocks.SKELETON_SKULL));
                            else if (roll < 3) set(level, pos.above(), s(Blocks.SPRUCE_FENCE));
                            else if (roll == 3) set(level, pos.above(), s(Blocks.LANTERN));
                        });
                        chest(level, c.relative(back, 3), road, habitat, "armory", random);
                    }
                    case 1 -> {
                        // The ribs of some great beast, and what it was guarding.
                        for (int k = -4; k <= 4; k++) {
                            var spine = c.relative(road, k);
                            int high = 5 - Math.abs(k) / 2;
                            set(level, spine.above(high), log(Blocks.BONE_BLOCK, road.getAxis()));
                            if (Math.floorMod(k, 2) != 0) continue;
                            for (int sign : new int[]{-1, 1}) {
                                set(level, spine.relative(side, sign).above(high), log(Blocks.BONE_BLOCK, side.getAxis()));
                                for (int h = 0; h < high; h++) {
                                    set(level, spine.relative(side, sign * (h == high - 1 || h == 0 ? 2 : 3)).above(h), s(Blocks.BONE_BLOCK));
                                }
                            }
                        }
                        var skull = c.relative(road, 5);
                        for (int w = -1; w <= 1; w++) for (int h = 3; h <= 5; h++) {
                            set(level, skull.relative(side, w).above(h), s(h == 4 && w != 0 ? Blocks.JACK_O_LANTERN : Blocks.BONE_BLOCK));
                        }
                        for (int w : new int[]{-1, 1}) set(level, skull.relative(road).relative(side, w).above(3), s(Blocks.BONE_BLOCK));
                        chest(level, c.relative(back, 3), road, habitat, "treasure", random);
                    }
                    case 2 -> tower(level, c, road, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_STAIRS,
                            Blocks.SPRUCE_PLANKS, 8 + random.nextInt(4), habitat, "armory", random);
                    case 3 -> {
                        // Totems around a bonfire.
                        bonfire(level, c, Blocks.COBBLESTONE, Blocks.CAMPFIRE);
                        for (int k = 0; k < 5; k++) {
                            var pos = polar(c, k * Math.PI * 2 / 5 + 0.3, 4.4);
                            if (pos.closerThan(c.relative(road, 4), 2)) continue;
                            totem(level, pos, habitat, 3 + random.nextInt(3), CavernPlan.towards(c.getX() - pos.getX(), c.getZ() - pos.getZ()), random);
                        }
                        chest(level, c.relative(back, 3), road, habitat, "home", random);
                    }
                    default -> {
                        // A boar over the coals, and logs to sit on.
                        for (int k = -1; k <= 1; k++) set(level, c.relative(side, k), s(Blocks.CAMPFIRE));
                        for (int sign : new int[]{-1, 1}) for (int h = 0; h < 3; h++) set(level, c.relative(side, sign * 3).above(h), s(Blocks.SPRUCE_FENCE));
                        for (int k = -2; k <= 2; k++) set(level, c.relative(side, k).above(2), log(Math.abs(k) == 2 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.BROWN_MUSHROOM_BLOCK, side.getAxis()));
                        for (int sign : new int[]{-1, 1}) for (int k = -2; k <= 2; k++) {
                            set(level, c.relative(road, sign * 3).relative(side, k), log(Blocks.STRIPPED_SPRUCE_LOG, side.getAxis()));
                        }
                        barrel(level, c.relative(back, 4), habitat, "pantry", random);
                        barrel(level, c.relative(back, 4).relative(side), habitat, "pantry", random);
                    }
                }
            }
            case LODGE -> {
                switch (kind) {
                    case 0 -> tower(level, c, road, Blocks.JUNGLE_LOG, Blocks.BAMBOO_MOSAIC, Blocks.BAMBOO_FENCE, Blocks.BAMBOO_MOSAIC_STAIRS,
                            Blocks.HAY_BLOCK, 6 + random.nextInt(4), habitat, "treasure", random);
                    case 1 -> {
                        // Racks where hides and fish dry.
                        for (int row = -1; row <= 1; row++) {
                            var line = c.relative(back, row * 3);
                            for (int k = -3; k <= 3; k++) {
                                if (Math.abs(k) == 3) for (int h = 0; h < 3; h++) set(level, line.relative(side, k).above(h), s(Blocks.BAMBOO_FENCE));
                                else set(level, line.relative(side, k).above(2), s(Blocks.BAMBOO_FENCE));
                                Block[] hides = {Blocks.BROWN_WOOL, Blocks.ORANGE_WOOL, Blocks.WHITE_WOOL, Blocks.DRIED_KELP_BLOCK};
                                if (Math.abs(k) < 3 && random.nextInt(3) > 0) set(level, line.relative(side, k).above(), s(hides[random.nextInt(hides.length)]));
                            }
                        }
                        barrel(level, c.relative(side, 4), habitat, "pantry", random);
                        barrel(level, c.relative(side, 4).relative(back), habitat, "store", random);
                    }
                    case 2 -> {
                        // The ancestors: painted totems on a mossy ring.
                        ring(level, c, 2.6, 4.4, pos -> set(level, pos.below(), s(random.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.MOSS_BLOCK)));
                        for (int k = 0; k < 6; k++) {
                            var pos = polar(c, k * Math.PI / 3 + 0.5, 4);
                            if (!pos.closerThan(c.relative(road, 4), 2)) {
                                totem(level, pos, habitat, 3 + random.nextInt(4), CavernPlan.towards(c.getX() - pos.getX(), c.getZ() - pos.getZ()), random);
                            }
                        }
                        set(level, c, s(Blocks.MOSSY_COBBLESTONE));
                        chest(level, c.above(), road, habitat, "treasure", random);
                    }
                    case 3 -> pond(level, c, road, Blocks.JUNGLE_LOG, Blocks.BAMBOO_MOSAIC, habitat, random);
                    default -> {
                        // Where they drum and dance.
                        bonfire(level, c, Blocks.MUD_BRICKS, Blocks.CAMPFIRE);
                        for (int k = 0; k < 8; k++) {
                            var pos = polar(c, k * Math.PI / 4, 4);
                            if (pos.closerThan(c.relative(road, 4), 1.5)) continue;
                            if (k % 2 == 0) set(level, pos, s(Blocks.NOTE_BLOCK));
                            else set(level, pos, s(Blocks.JUNGLE_STAIRS).setValue(StairBlock.FACING, CavernPlan.towards(pos.getX() - c.getX(), pos.getZ() - c.getZ())));
                        }
                        chest(level, c.relative(back, 3), road, habitat, "home", random);
                    }
                }
            }
            case GROVE -> {
                switch (kind) {
                    case 0 -> {
                        // A pavilion for reading.
                        ring(level, c, 0, 3.4, pos -> set(level, pos.below(), s((pos.getX() + pos.getZ()) % 2 == 0 ? Blocks.POLISHED_DIORITE : Blocks.CALCITE)));
                        for (int k = 0; k < 8; k++) {
                            var pos = polar(c, (k + 0.5) * Math.PI / 4, 3.3);
                            for (int h = 0; h < 4; h++) set(level, pos.above(h), s(h == 0 ? Blocks.QUARTZ_PILLAR : Blocks.STRIPPED_BIRCH_LOG));
                        }
                        for (int step = 0; step < 4; step++) {
                            int up = 4 + step;
                            double r = 4.3 - step * 1.2;
                            ring(level, c, Math.max(0, r - 1.6), r, pos -> set(level, pos.above(up), s(Blocks.DARK_PRISMARINE)));
                        }
                        set(level, c.above(8), s(Blocks.LANTERN));
                        set(level, c.above(6), s(Blocks.CHAIN));
                        set(level, c.above(5), RaceHouses.hangingLantern(Blocks.LANTERN));
                        set(level, c, s(Blocks.LECTERN).setValue(HorizontalDirectionalBlock.FACING, road));
                        for (int sign : new int[]{-1, 1}) set(level, c.relative(side, sign * 2), s(Blocks.BOOKSHELF));
                        chest(level, c.relative(back, 2), road, habitat, "study", random);
                    }
                    case 1 -> {
                        // The moon well.
                        ring(level, c, 0, 2.4, pos -> {
                            set(level, pos.below(2), s(random.nextInt(3) == 0 ? Blocks.SEA_LANTERN : Blocks.PRISMARINE));
                            set(level, pos.below(), s(Blocks.WATER));
                        });
                        ring(level, c, 2.5, 3.4, pos -> set(level, pos.below(), s(Blocks.POLISHED_DIORITE)));
                        for (int k = 0; k < 4; k++) {
                            var pos = polar(c, k * Math.PI / 2 + Math.PI / 4, 4.2);
                            int up = 3 + random.nextInt(2);
                            for (int h = 0; h < up; h++) set(level, pos.above(h), s(h == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.QUARTZ_PILLAR));
                            set(level, pos.above(up), s(Blocks.SEA_LANTERN));
                        }
                        chest(level, c.relative(back, 4), road, habitat, "treasure", random);
                    }
                    case 2 -> {
                        // The oldest tree, with lamps in its branches.
                        tree(level, c, habitat, 8 + random.nextInt(4), true, random);
                        chest(level, c.relative(road, 2), road, habitat, "treasure", random);
                        for (int sign : new int[]{-1, 1}) set(level, c.relative(side, sign * 3), s(Blocks.BIRCH_STAIRS).setValue(StairBlock.FACING, sign > 0 ? side.getOpposite() : side));
                    }
                    case 3 -> {
                        for (int k = -3; k <= 3; k += 3) {
                            var butt = c.relative(back, 4).relative(side, k);
                            set(level, butt, s(Blocks.HAY_BLOCK));
                            set(level, butt.above(), s(Blocks.TARGET));
                            set(level, butt.above(2), s(Blocks.BIRCH_SLAB));
                        }
                        for (int k = -3; k <= 3; k++) if (k != 0) set(level, c.relative(road, 2).relative(side, k), s(Blocks.BIRCH_FENCE));
                        for (int sign : new int[]{-1, 1}) set(level, c.relative(road, 2).relative(side, sign * 3).above(), s(Blocks.LANTERN));
                        chest(level, c.relative(road, 3).relative(side, 3), side.getOpposite(), habitat, "armory", random);
                    }
                    default -> {
                        // Hives among flowers.
                        Block[] flowers = {Blocks.ALLIUM, Blocks.LILY_OF_THE_VALLEY, Blocks.PINK_TULIP, Blocks.WHITE_TULIP, Blocks.CORNFLOWER, Blocks.AZURE_BLUET};
                        ring(level, c, 1.2, 4.4, pos -> {
                            if (Math.abs(pos.get(side.getAxis()) - c.get(side.getAxis())) == 0) return;
                            set(level, pos.below(), s(Blocks.GRASS_BLOCK));
                            if (random.nextInt(4) > 0) set(level, pos, s(flowers[random.nextInt(flowers.length)]));
                        });
                        for (int sign : new int[]{-1, 1}) {
                            var hive = c.relative(side, sign * 3);
                            set(level, hive, s(Blocks.STRIPPED_BIRCH_LOG));
                            set(level, hive.above(), s(Blocks.BEEHIVE).setValue(HorizontalDirectionalBlock.FACING, road));
                            set(level, hive.above(2), s(Blocks.BIRCH_SLAB));
                        }
                        barrel(level, c.relative(back, 3), habitat, "pantry", random);
                    }
                }
            }
            case WORKSHOP -> {
                switch (kind) {
                    case 0 -> {
                        // A robot far too big, that nobody has finished: its frame, its ladder and its tools.
                        ring(level, c, 0, radius, pos -> set(level, pos.below(), s(random.nextInt(3) == 0 ? Blocks.COBBLESTONE : Blocks.GRAVEL)));
                        colossus(level, c.relative(back), road, false, random);
                        for (int sign : new int[]{-1, 1}) {
                            for (int h = 0; h < 8; h++) set(level, c.relative(side, sign * 4).above(h), s(Blocks.DARK_OAK_FENCE));
                            set(level, c.relative(side, sign * 4).above(8), s(Blocks.LANTERN));
                        }
                        for (int k = -3; k <= 3; k++) set(level, c.relative(side, k).relative(back, 3).above(3), s(Blocks.SPRUCE_PLANKS));
                        for (int k : new int[]{-3, 3}) for (int h = 0; h < 3; h++) set(level, c.relative(side, k).relative(back, 3).above(h), s(Blocks.DARK_OAK_FENCE));
                        chest(level, c.relative(road, 3).relative(side, 2), road, habitat, "smithy", random);
                        set(level, c.relative(road, 3).relative(side, -2), s(Blocks.SMITHING_TABLE));
                        barrel(level, c.relative(road, 3).relative(side, -3), habitat, "store", random);
                    }
                    case 1 -> {
                        // The great boiler that warms the village.
                        ring(level, c, 0, 3.4, pos -> set(level, pos.below(), s(Blocks.BRICKS)));
                        ring(level, c, 0, 2.4, pos -> set(level, pos, s(Blocks.BRICKS)));
                        for (var d : Direction.Plane.HORIZONTAL) {
                            set(level, c.relative(d, 2), s(Blocks.BLAST_FURNACE).setValue(HorizontalDirectionalBlock.FACING, d).setValue(BlockStateProperties.LIT, true));
                        }
                        for (int h = 1; h < 6; h++) {
                            int up = h;
                            ring(level, c, 0, 2.4, pos -> set(level, pos.above(up), s(up == 1 || up == 5 ? Blocks.WAXED_CHISELED_COPPER : Blocks.WAXED_CUT_COPPER)));
                        }
                        ring(level, c, 0, 1.5, pos -> set(level, pos.above(6), s(Blocks.WAXED_EXPOSED_CUT_COPPER)));
                        for (int sign : new int[]{-1, 1}) RaceHouses.stack(level, c.relative(side, sign), c.getY() + 6, c.getY() + 9 + random.nextInt(3));
                        // Pipes that go down into the ground, towards the houses.
                        for (int sign : new int[]{-1, 1}) {
                            set(level, c.relative(side, sign * 3).above(3), s(Blocks.LIGHTNING_ROD).setValue(BlockStateProperties.FACING, side));
                            set(level, c.relative(side, sign * 4).above(3), s(Blocks.WAXED_COPPER_BULB).setValue(BlockStateProperties.LIT, true));
                            for (int h = 0; h < 3; h++) set(level, c.relative(side, sign * 4).above(h), s(Blocks.LIGHTNING_ROD));
                        }
                        chest(level, c.relative(back, 4), back, habitat, "treasure", random);
                    }
                    case 2 -> {
                        // The heap where every robot begins, and the crane that sorts it.
                        Block[] junk = {Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_WEATHERED_CUT_COPPER, Blocks.COBBLESTONE, Blocks.GRAVEL, Blocks.WAXED_OXIDIZED_COPPER_GRATE,
                                Blocks.WAXED_WEATHERED_COPPER, Blocks.TUFF, Blocks.PISTON, Blocks.WAXED_OXIDIZED_COPPER};
                        Block[] loose = {Blocks.CAULDRON, Blocks.DAMAGED_ANVIL, Blocks.IRON_BARS, Blocks.LIGHTNING_ROD, Blocks.HOPPER, Blocks.IRON_TRAPDOOR};
                        ring(level, c.relative(back), 0, 3.4, pos -> {
                            double far = Math.sqrt(pos.distSqr(c.relative(back)));
                            int high = Math.max(1, (int) Math.round(4 - far * 1.05 + random.nextDouble() * 0.8));
                            for (int h = 0; h < high; h++) set(level, pos.above(h), s(junk[random.nextInt(junk.length)]));
                            if (random.nextInt(3) == 0) set(level, pos.above(high), s(loose[random.nextInt(loose.length)]));
                        });
                        var mast = c.relative(side, 4);
                        for (int h = 0; h < 8; h++) set(level, mast.above(h), s(h == 0 ? Blocks.COBBLESTONE : Blocks.STRIPPED_DARK_OAK_LOG));
                        for (int k = -1; k <= 3; k++) set(level, mast.relative(side.getOpposite(), k).above(8), log(Blocks.STRIPPED_DARK_OAK_LOG, side.getAxis()));
                        for (int h = 6; h <= 7; h++) set(level, mast.relative(side.getOpposite(), 3).above(h), s(Blocks.CHAIN));
                        set(level, mast.relative(side.getOpposite(), 3).above(5), s(Blocks.WAXED_COPPER_GRATE));
                        barrel(level, c.relative(road, 3), habitat, "store", random);
                        chest(level, c.relative(road, 3).relative(side.getOpposite()), road, habitat, "smithy", random);
                    }
                    case 3 -> {
                        // A little railway around the tank that feeds its engines.
                        ring(level, c, 0, radius, pos -> set(level, pos.below(), s(Blocks.GRAVEL)));
                        for (int dx = -4; dx <= 4; dx++) for (int dz = -3; dz <= 3; dz++) {
                            boolean onX = Math.abs(dz) == 3, onZ = Math.abs(dx) == 4;
                            if (!onX && !onZ) continue;
                            var shape = onX && onZ ? dz < 0 ? dx < 0 ? RailShape.SOUTH_EAST : RailShape.SOUTH_WEST : dx < 0 ? RailShape.NORTH_EAST : RailShape.NORTH_WEST
                                    : onX ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
                            set(level, c.offset(dx, 0, dz), s(Blocks.RAIL).setValue(BlockStateProperties.RAIL_SHAPE, shape));
                        }
                        for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1}) for (int h = 0; h < 4; h++) set(level, c.offset(dx, h, dz), s(Blocks.DARK_OAK_FENCE));
                        for (int h = 4; h < 8; h++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                            boolean shell = h == 4 || dx != 0 || dz != 0;
                            set(level, c.offset(dx, h, dz), s(shell ? h == 6 ? Blocks.WAXED_CUT_COPPER : Blocks.SPRUCE_PLANKS : Blocks.WATER));
                        }
                        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(level, c.offset(dx, 8, dz), s(dx == 0 && dz == 0 ? Blocks.WAXED_CUT_COPPER : Blocks.WAXED_CUT_COPPER_SLAB));
                        for (int h = 1; h < 4; h++) set(level, c.above(h), s(Blocks.LIGHTNING_ROD));
                        chest(level, c, road, habitat, "store", random);
                        set(level, c.relative(back, 2), s(Blocks.COAL_BLOCK));
                    }
                    default -> tower(level, c, road, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_FENCE, Blocks.WAXED_CUT_COPPER_STAIRS,
                            Blocks.WAXED_CUT_COPPER, 7 + random.nextInt(4), habitat, "study", random);
                }
            }
            default -> {
                switch (kind) {
                    case 0 -> {
                        // Standing stones, some with a lintel, and an altar.
                        ring(level, c, 0, radius, pos -> { if (random.nextInt(4) == 0) set(level, pos.below(), s(Blocks.MOSSY_COBBLESTONE)); });
                        BlockPos last = null;
                        for (int k = 0; k < 9; k++) {
                            var pos = polar(c, k * Math.PI * 2 / 9 + 0.2, radius - 1);
                            boolean way = pos.closerThan(c.relative(road, radius), 2.5);
                            if (!way) for (int h = 0; h < 5; h++) {
                                set(level, pos.above(h), s(random.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE));
                                set(level, pos.relative(side).above(h), s(random.nextInt(3) == 0 ? Blocks.ANDESITE : Blocks.STONE));
                            }
                            if (last != null && !way && random.nextBoolean()) {
                                for (double t = 0; t <= 1; t += 0.1) {
                                    set(level, BlockPos.containing(last.getX() + (pos.getX() - last.getX()) * t + 0.5, c.getY() + 5,
                                            last.getZ() + (pos.getZ() - last.getZ()) * t + 0.5), s(Blocks.STONE));
                                }
                            }
                            last = way ? null : pos;
                        }
                        for (int k = -1; k <= 1; k++) set(level, c.relative(side, k), s(Blocks.CHISELED_STONE_BRICKS));
                        chest(level, c.above(), road, habitat, "treasure", random);
                    }
                    case 1 -> {
                        CavernPlaces.giant(level, look, c, road, random);
                        chest(level, c.relative(road, 3), road, habitat, "treasure", random);
                    }
                    case 2 -> {
                        // A pot for giants.
                        ring(level, c, 0, 2.4, pos -> {
                            set(level, pos, s(Blocks.CAMPFIRE));
                            set(level, pos.above(2), s(Blocks.POLISHED_DEEPSLATE));
                        });
                        for (int h = 3; h < 6; h++) {
                            int up = h;
                            ring(level, c, 2.5, 3.4, pos -> set(level, pos.above(up), s(Blocks.POLISHED_DEEPSLATE)));
                            if (h < 5) ring(level, c, 0, 2.4, pos -> set(level, pos.above(up), s(Blocks.WATER)));
                        }
                        for (int dx : new int[]{-3, 3}) for (int dz : new int[]{-3, 3}) for (int h = 0; h < 4; h++) set(level, c.offset(dx, h, dz), s(Blocks.STONE_BRICK_WALL));
                        barrel(level, c.relative(road, 5).relative(side, 2), habitat, "pantry", random);
                        barrel(level, c.relative(road, 5).relative(side, 3), habitat, "pantry", random);
                    }
                    case 3 -> {
                        // Ice that never melts.
                        ring(level, c, 0, radius - 1, pos -> set(level, pos.below(), s(random.nextInt(3) == 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK)));
                        for (int k = 0; k < 8; k++) {
                            double angle = random.nextDouble() * Math.PI * 2, lean = 0.2 + random.nextDouble() * 0.4;
                            int length = k == 0 ? 10 : 4 + random.nextInt(4);
                            for (int h = 0; h < length; h++) {
                                var pos = c.offset((int) Math.round(Math.cos(angle) * h * lean), h, (int) Math.round(Math.sin(angle) * h * lean));
                                set(level, pos, s(random.nextInt(6) == 0 ? Blocks.SEA_LANTERN : Blocks.BLUE_ICE));
                                if (h < length / 2) for (var d : Direction.Plane.HORIZONTAL) set(level, pos.relative(d), s(Blocks.PACKED_ICE));
                            }
                        }
                        chest(level, c.relative(road, radius - 1), road, habitat, "treasure", random);
                    }
                    default -> tower(level, c, road, Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.STONE_BRICK_WALL, Blocks.DARK_OAK_STAIRS,
                            Blocks.DARK_OAK_PLANKS, 12 + random.nextInt(4), habitat, "armory", random);
                }
            }
        }
    }

    // ---- pieces

    /**
     * A robot of copper and brick as high as a house, on its two legs: a boiler with a lit furnace in its belly, the empty
     * seat on top, an anvil for a fist and a stack on its back. An unfinished one has no left arm and no fire.
     */
    static void colossus(ServerLevel level, BlockPos foot, Direction facing, boolean finished, RandomSource random) {
        var side = facing.getClockWise();
        var back = facing.getOpposite();
        Block[] plates = finished ? new Block[]{Blocks.WAXED_CUT_COPPER, Blocks.WAXED_COPPER_BLOCK, Blocks.WAXED_EXPOSED_CUT_COPPER}
                : new Block[]{Blocks.WAXED_EXPOSED_CUT_COPPER, Blocks.WAXED_WEATHERED_CUT_COPPER, Blocks.WAXED_EXPOSED_COPPER_GRATE};
        for (int sign : new int[]{-1, 1}) {
            for (int h = 0; h < 3; h++) set(level, foot.relative(side, sign).above(h), s(h == 1 ? Blocks.WAXED_CHISELED_COPPER : Blocks.POLISHED_TUFF));
            set(level, foot.relative(side, sign).relative(facing), s(Blocks.POLISHED_TUFF_STAIRS).setValue(StairBlock.FACING, back));
        }
        for (int h = 3; h < 7; h++) for (int w = -2; w <= 2; w++) for (int d = -2; d <= 1; d++) {
            boolean corner = Math.abs(w) == 2 && (d == -2 || d == 1);
            boolean seat = h == 6 && Math.abs(w) < 2 && d > -2 && d < 1;
            if (corner || seat) continue;
            set(level, foot.relative(side, w).relative(facing, d).above(h), s(h == 3 ? Blocks.BRICKS : plates[random.nextInt(plates.length)]));
        }
        set(level, foot.relative(facing).above(4), s(Blocks.BLAST_FURNACE).setValue(HorizontalDirectionalBlock.FACING, facing).setValue(BlockStateProperties.LIT, finished));
        for (int sign : new int[]{-1, 1}) set(level, foot.relative(facing).relative(side, sign).above(5), s(Blocks.WAXED_COPPER_BULB).setValue(BlockStateProperties.LIT, true));
        set(level, foot.above(6), s(Blocks.DARK_OAK_STAIRS).setValue(StairBlock.FACING, back));
        for (int sign : new int[]{-1, 1}) {
            if (!finished && sign < 0) continue;
            var arm = foot.relative(side, sign * 3);
            for (int h = 3; h < 6; h++) set(level, arm.above(h), s(h == 5 ? Blocks.WAXED_CHISELED_COPPER : Blocks.POLISHED_TUFF_WALL));
            if (sign > 0) set(level, arm.above(2), s(Blocks.WAXED_COPPER_BLOCK));
            else set(level, arm.above(2), s(Blocks.LIGHTNING_ROD).setValue(BlockStateProperties.FACING, Direction.DOWN));
        }
        if (finished) RaceHouses.stack(level, foot.relative(back, 3), foot.getY() + 4, foot.getY() + 8);
        else set(level, foot.relative(back, 3).above(4), s(Blocks.WAXED_EXPOSED_COPPER_GRATE));
    }

    /** Four legs with braces, a ladder up a middle post, a railed platform with a chest and a pointed roof. */
    static void tower(ServerLevel level, BlockPos c, Direction road, Block leg, Block floor, Block rail, Block roofStairs, Block roof, int high,
                      Culture.Habitat habitat, String kind, RandomSource random) {
        for (int dx : new int[]{-2, 2}) for (int dz : new int[]{-2, 2}) {
            for (int h = -2; h < high + 4; h++) set(level, c.offset(dx, h, dz), s(h > high ? rail : leg));
        }
        for (int h = 3; h < high - 1; h += 4) for (int k = -1; k <= 1; k++) {
            for (int e : new int[]{-2, 2}) {
                set(level, c.offset(k, h, e), s(rail));
                set(level, c.offset(e, h, k), s(rail));
            }
        }
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            int edge = Math.max(Math.abs(dx), Math.abs(dz));
            set(level, c.offset(dx, high, dz), s(floor));
            if (edge == 3) set(level, c.offset(dx, high + 1, dz), s(rail));
        }
        for (int k = 0; k <= 4; k++) {
            int e = 4 - k;
            for (int dx = -e; dx <= e; dx++) for (int dz = -e; dz <= e; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != e) continue;
                var pos = c.offset(dx, high + 4 + k, dz);
                if (e == 0 || Math.abs(dx) == Math.abs(dz) && e < 4) set(level, pos, s(roof));
                else set(level, pos, s(roofStairs).setValue(StairBlock.FACING, CavernPlan.towards(-dx, -dz)));
            }
        }
        for (int h = 0; h <= high; h++) {
            set(level, c.above(h), s(leg));
            set(level, c.relative(road).above(h), s(Blocks.LADDER).setValue(HorizontalDirectionalBlock.FACING, road));
        }
        set(level, c.above(high + 1), s(Blocks.LANTERN));
        for (int h = high + 4; h < high + 6; h++) set(level, c.above(h), s(Blocks.CHAIN));
        set(level, c.above(high + 3), RaceHouses.hangingLantern(Blocks.LANTERN));
        for (var d : Direction.Plane.HORIZONTAL) set(level, c.relative(d, 4).above(high), RaceHouses.banner(habitat, random).setValue(HorizontalDirectionalBlock.FACING, d));
        chest(level, c.relative(road.getOpposite(), 2).above(high + 1), road, habitat, kind, random);
    }

    static void bonfire(ServerLevel level, BlockPos c, Block rim, Block fire) {
        ring(level, c, 1.6, 2.3, pos -> set(level, pos, s(rim)));
        ring(level, c, 0, 1.5, pos -> {
            set(level, pos.below(), s(Blocks.NETHERRACK));
            set(level, pos, s(fire));
        });
    }

    /** Carved and painted faces one over another. */
    static void totem(ServerLevel level, BlockPos foot, Culture.Habitat habitat, int height, Direction facing, RandomSource random) {
        boolean orc = habitat == Culture.Habitat.CAMP;
        Block[] paint = orc ? new Block[]{Blocks.STRIPPED_SPRUCE_LOG, Blocks.RED_TERRACOTTA, Blocks.SPRUCE_LOG, Blocks.BONE_BLOCK}
                : new Block[]{Blocks.ORANGE_TERRACOTTA, Blocks.STRIPPED_JUNGLE_LOG, Blocks.CYAN_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.STRIPPED_ACACIA_LOG};
        for (int h = 0; h < height; h++) {
            set(level, foot.above(h), h > 0 && h % 2 == 0 ? s(Blocks.CARVED_PUMPKIN).setValue(HorizontalDirectionalBlock.FACING, facing)
                    : s(paint[random.nextInt(paint.length)]));
        }
        var side = facing.getClockWise();
        for (int sign : new int[]{-1, 1}) {
            // Wings.
            set(level, foot.above(height - 1).relative(side, sign), s(orc ? Blocks.SPRUCE_STAIRS : Blocks.JUNGLE_STAIRS).setValue(StairBlock.FACING,
                    sign > 0 ? side.getOpposite() : side));
        }
        set(level, foot.above(height), s(orc ? Blocks.SKELETON_SKULL : Blocks.LANTERN));
    }

    static void pond(ServerLevel level, BlockPos c, Direction road, Block post, Block deck, Culture.Habitat habitat, RandomSource random) {
        ring(level, c, 0, 4.4, pos -> {
            boolean deep = pos.closerThan(c, 2.6);
            set(level, pos.below(3), s(Blocks.CLAY));
            set(level, pos.below(2), s(deep ? Blocks.WATER : Blocks.MUD));
            set(level, pos.below(), s(Blocks.WATER));
            if (random.nextInt(6) == 0) set(level, pos, s(Blocks.LILY_PAD));
        });
        ring(level, c, 4.5, 5.2, pos -> {
            set(level, pos.below(), s(random.nextBoolean() ? Blocks.MOSS_BLOCK : Blocks.MOSSY_COBBLESTONE));
            if (random.nextInt(3) == 0) set(level, pos, s(random.nextBoolean() ? Blocks.FERN : Blocks.BAMBOO));
        });
        var side = road.getClockWise();
        for (int k = 5; k >= 0; k--) for (int w = 0; w <= 1; w++) {
            set(level, c.relative(road, k).relative(side, w).below(), s(deck));
            set(level, c.relative(road, k).relative(side, w), s(Blocks.AIR));
        }
        for (int w : new int[]{0, 1}) for (int h = -3; h < 1; h++) set(level, c.relative(road.getOpposite()).relative(side, w).above(h), s(post));
        set(level, c.relative(road.getOpposite()).above(), s(Blocks.LANTERN));
        barrel(level, c.relative(side), habitat, "pantry", random);
    }

    /** A tree of the culture. {@code great}: a thick trunk with roots, a wide crown and lamps hanging from it. */
    static void tree(ServerLevel level, BlockPos foot, Culture.Habitat habitat, int height, boolean great, RandomSource random) {
        boolean pink = random.nextInt(3) == 0;
        Block log = switch (habitat) {
            case GROVE -> pink ? Blocks.CHERRY_LOG : Blocks.BIRCH_LOG;
            case LODGE -> Blocks.JUNGLE_LOG;
            default -> Blocks.SPRUCE_LOG;
        };
        Block[] crown = switch (habitat) {
            case GROVE -> pink ? new Block[]{Blocks.CHERRY_LEAVES} : new Block[]{Blocks.BIRCH_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES, Blocks.BIRCH_LEAVES};
            case LODGE -> new Block[]{Blocks.JUNGLE_LEAVES};
            default -> new Block[]{Blocks.SPRUCE_LEAVES};
        };
        for (int h = -1; h < height; h++) {
            set(level, foot.above(h), s(log));
            if (great) for (var d : Direction.Plane.HORIZONTAL) if (h < height - 2) set(level, foot.above(h).relative(d), s(log));
        }
        if (great) for (int k = 0; k < 5; k++) {
            // Boughs, each with its own cloud of leaves.
            double angle = k * Math.PI * 2 / 5 + random.nextDouble() * 0.6;
            int reach = 4 + random.nextInt(2), from = height - 4 + random.nextInt(2);
            for (int r = 1; r <= reach; r++) set(level, polar(foot, angle, r).above(from + r / 2), s(log));
            cloud(level, polar(foot, angle, reach).above(from + reach / 2 + 1), 2.6, crown, random);
        }
        cloud(level, foot.above(height), great ? 4 : 2.4 + random.nextDouble(), crown, random);
        if (great) for (int k = 0; k < 7; k++) {
            var pos = polar(foot, random.nextDouble() * Math.PI * 2, 2.5 + random.nextDouble() * 3).above(height + 3);
            while (pos.getY() > foot.getY() + 4 && level.getBlockState(pos).isAir()) pos = pos.below();
            while (pos.getY() > foot.getY() + 4 && !level.getBlockState(pos).isAir()) pos = pos.below();
            if (pos.getY() <= foot.getY() + 4) continue;
            set(level, pos, s(Blocks.CHAIN));
            set(level, pos.below(), RaceHouses.hangingLantern(Blocks.LANTERN));
        }
    }

    private static void cloud(ServerLevel level, BlockPos c, double r, Block[] leaves, RandomSource random) {
        int n = (int) Math.ceil(r);
        for (int dx = -n; dx <= n; dx++) for (int dz = -n; dz <= n; dz++) for (int dy = -n; dy <= n; dy++) {
            if (Math.sqrt(dx * dx + dz * dz + dy * dy * 1.9) > r + random.nextDouble() * 0.5) continue;
            var pos = c.offset(dx, dy, dz);
            if (level.getBlockState(pos).canBeReplaced()) set(level, pos, leaves(leaves[random.nextInt(leaves.length)]));
        }
    }

    /** The middle of the plaza. */
    static void centrepiece(ServerLevel level, CavernLook look, Culture.Habitat habitat, BlockPos c, RandomSource random) {
        int kind = random.nextInt(4);
        switch (habitat) {
            case GROVE -> {
                if (kind <= 1) {
                    ring(level, c, 1.5, 2.9, pos -> set(level, pos.below(), s(Blocks.MOSS_BLOCK)));
                    ring(level, c, 3, 3.7, pos -> set(level, pos, s(Blocks.STONE_BRICK_SLAB)));
                    tree(level, c, habitat, 9 + random.nextInt(4), true, random);
                } else if (kind == 2) CavernPlaces.fountain(level, look, habitat, c, random);
                else {
                    // Two crescents holding a light between them.
                    ring(level, c, 0, 2.4, pos -> set(level, pos, s(Blocks.POLISHED_DIORITE)));
                    for (int h = 0; h < 7; h++) {
                        int out = (int) Math.round(2.2 * Math.sin((h + 0.5) / 7 * Math.PI));
                        for (int sign : new int[]{-1, 1}) set(level, c.offset(sign * out, h + 1, 0), s(Blocks.QUARTZ_BLOCK));
                    }
                    set(level, c.above(4), s(Blocks.SEA_LANTERN));
                }
            }
            case CAMP -> {
                if (kind == 0) CavernPlaces.brazier(level, look, c, Blocks.CAMPFIRE);
                else if (kind == 1) {
                    ring(level, c, 0, 1.5, pos -> set(level, pos, s(Blocks.COBBLESTONE)));
                    totem(level, c.above(), habitat, 7, Direction.from2DDataValue(random.nextInt(4)), random);
                    for (var d : Direction.Plane.HORIZONTAL) set(level, c.relative(d, 3), s(Blocks.CAMPFIRE));
                } else if (kind == 2) {
                    // A cage of tusks around the great fire.
                    bonfire(level, c, Blocks.COBBLESTONE, Blocks.CAMPFIRE);
                    for (int k = 0; k < 6; k++) {
                        double angle = k * Math.PI / 3;
                        for (int h = 0; h < 7; h++) set(level, polar(c, angle, h < 4 ? 3.4 : h < 6 ? 3.4 - (h - 3) * 0.9 : 1).above(h), s(Blocks.BONE_BLOCK));
                    }
                } else {
                    for (int h = 0; h < 9; h++) set(level, c.above(h), s(Blocks.STRIPPED_SPRUCE_LOG));
                    for (int row = 0; row < 3; row++) for (var d : Direction.Plane.HORIZONTAL) {
                        set(level, c.above(8 - row * 2).relative(d), RaceHouses.banner(habitat, random).setValue(HorizontalDirectionalBlock.FACING, d));
                    }
                    set(level, c.above(9), s(Blocks.SKELETON_SKULL));
                    ring(level, c, 1, 1.5, pos -> set(level, pos, s(Blocks.COBBLESTONE)));
                    for (int dx : new int[]{-3, 3}) for (int dz : new int[]{-3, 3}) set(level, c.offset(dx, 0, dz), s(Blocks.CAMPFIRE));
                }
            }
            case LODGE -> {
                if (kind == 0) {
                    ring(level, c, 1.5, 2.9, pos -> set(level, pos.below(), s(Blocks.MOSS_BLOCK)));
                    tree(level, c, habitat, 11 + random.nextInt(4), true, random);
                } else if (kind == 1) CavernPlaces.fountain(level, look, habitat, c, random);
                else if (kind == 2) {
                    totem(level, c, habitat, 8, Direction.from2DDataValue(random.nextInt(4)), random);
                    ring(level, c, 1, 1.5, pos -> set(level, pos, s(Blocks.MOSSY_COBBLESTONE)));
                    for (int dx : new int[]{-3, 3}) for (int dz : new int[]{-3, 3}) totem(level, c.offset(dx, 0, dz), habitat, 3, CavernPlan.towards(dx, 0), random);
                } else CavernPlaces.brazier(level, look, c, Blocks.CAMPFIRE);
            }
            case WORKSHOP -> {
                if (kind <= 1) {
                    ring(level, c, 0, 3.4, pos -> set(level, pos, s(look.plazaRing())));
                    colossus(level, c.above(), Direction.from2DDataValue(random.nextInt(4)), true, random);
                } else if (kind == 2) CavernPlaces.fountain(level, look, habitat, c, random);
                else {
                    // The steam clock.
                    ring(level, c, 0, 2.4, pos -> set(level, pos, s(look.plazaRing())));
                    for (int h = 1; h < 9; h++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                        boolean corner = dx != 0 && dz != 0;
                        if (h == 8 && corner) continue;
                        set(level, c.offset(dx, h, dz), s(corner ? Blocks.WAXED_CUT_COPPER : h == 6 ? Blocks.OCHRE_FROGLIGHT : h % 3 == 0 ? Blocks.WAXED_CHISELED_COPPER : Blocks.BRICKS));
                    }
                    for (var d : Direction.Plane.HORIZONTAL) {
                        // Hands over each face, and the pipes that move them.
                        set(level, c.relative(d, 2).above(6), s(Blocks.LIGHTNING_ROD));
                        set(level, c.relative(d, 2).above(1), s(Blocks.WAXED_COPPER_BULB).setValue(BlockStateProperties.LIT, true));
                    }
                    RaceHouses.stack(level, c, c.getY() + 8, c.getY() + 11);
                }
            }
            default -> {
                if (kind <= 1) CavernPlaces.giant(level, look, c, Direction.from2DDataValue(random.nextInt(4)), random);
                else if (kind == 2) CavernPlaces.fountain(level, look, habitat, c, random);
                else CavernPlaces.brazier(level, look, c, Blocks.CAMPFIRE);
            }
        }
    }

    /** A lamp by the road; {@code roll} picks one of the kinds of the culture, the same for a whole village. */
    static void lamp(ServerLevel level, CavernLook look, Culture.Habitat habitat, BlockPos at, Direction road, int roll) {
        int high = habitat == Culture.Habitat.PEAK ? 5 : 3;
        set(level, at, s(look.post()));
        for (int h = 1; h < high; h++) set(level, at.above(h), s(look.rail()));
        if (roll == 0) {
            set(level, at.above(high), s(look.lantern()));
            return;
        }
        // An arm out over the road with the lamp hanging from it.
        set(level, at.above(high), s(roll == 1 ? look.rail() : look.post()));
        set(level, at.above(high).relative(road), s(look.rail()));
        set(level, at.above(high - 1).relative(road), RaceHouses.hangingLantern(look.lantern()));
    }

    /** An arch over the road where it enters the village. */
    static void arch(ServerLevel level, CavernLook look, Culture.Habitat habitat, BlockPos c, Direction out, int half, RandomSource random) {
        var side = out.getClockWise();
        int high = habitat == Culture.Habitat.PEAK ? 9 : 5;
        for (int sign : new int[]{-1, 1}) {
            var foot = c.relative(side, sign * (half + 1));
            for (int h = -3; h <= high; h++) {
                set(level, foot.above(h), s(look.post()));
                if (h < 2) set(level, foot.relative(side, sign).above(h), s(h < 1 ? look.plazaRing() : look.rail()));
            }
            set(level, foot.above(high - 2).relative(out), RaceHouses.banner(habitat, random).setValue(HorizontalDirectionalBlock.FACING, out));
            set(level, foot.above(high + 1), s(habitat == Culture.Habitat.CAMP ? Blocks.SKELETON_SKULL : look.lantern()));
            set(level, c.relative(side, sign).above(high - 1), RaceHouses.hangingLantern(look.lantern()));
        }
        for (int k = -half - 2; k <= half + 2; k++) {
            var beam = s(look.post());
            if (beam.hasProperty(BlockStateProperties.AXIS)) beam = beam.setValue(BlockStateProperties.AXIS, side.getAxis());
            set(level, c.relative(side, k).above(high), beam);
            if (Math.abs(k) <= half - 1) set(level, c.relative(side, k).above(high + 1), s(look.deck()));
        }
    }

    /** Something small that belongs beside a road or a house. */
    static void prop(ServerLevel level, Culture.Habitat habitat, BlockPos pos, RandomSource random) {
        int roll = random.nextInt(6);
        switch (habitat) {
            case CAMP -> {
                switch (roll) {
                    case 0, 1 -> {
                        for (int k = -1; k <= 1; k++) if (level.getBlockState(pos.east(k)).canBeReplaced() && level.getBlockState(pos.east(k).below()).isSolid()) {
                            set(level, pos.east(k), log(Blocks.SPRUCE_LOG, Direction.Axis.Z));
                            if (k == 0) set(level, pos.above(), log(Blocks.SPRUCE_LOG, Direction.Axis.Z));
                        }
                    }
                    case 2 -> {
                        set(level, pos, s(Blocks.SPRUCE_FENCE));
                        set(level, pos.above(), s(Blocks.SPRUCE_FENCE));
                        set(level, pos.above(2), s(Blocks.SKELETON_SKULL));
                    }
                    case 3 -> set(level, pos, s(Blocks.HAY_BLOCK));
                    case 4 -> set(level, pos, s(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 2));
                    default -> barrel(level, pos, habitat, "home", random);
                }
            }
            case LODGE -> {
                switch (roll) {
                    case 0 -> barrel(level, pos, habitat, "home", random);
                    case 1 -> set(level, pos, s(Blocks.MELON));
                    case 2 -> {
                        int high = 4 + random.nextInt(4);
                        for (int h = 0; h < high; h++) set(level, pos.above(h), s(Blocks.BAMBOO).setValue(BlockStateProperties.BAMBOO_LEAVES,
                                h >= high - 2 ? net.minecraft.world.level.block.state.properties.BambooLeaves.LARGE : h == high - 3
                                        ? net.minecraft.world.level.block.state.properties.BambooLeaves.SMALL : net.minecraft.world.level.block.state.properties.BambooLeaves.NONE));
                    }
                    case 3 -> set(level, pos, s(Blocks.HAY_BLOCK));
                    case 4 -> set(level, pos, s(Blocks.DECORATED_POT));
                    default -> set(level, pos, leaves(Blocks.FLOWERING_AZALEA_LEAVES));
                }
            }
            case GROVE -> {
                switch (roll) {
                    case 0, 1 -> set(level, pos, s(Blocks.FLOWERING_AZALEA));
                    case 2 -> set(level, pos, leaves(Blocks.FLOWERING_AZALEA_LEAVES));
                    case 3 -> {
                        set(level, pos, s(Blocks.MOSSY_STONE_BRICK_WALL));
                        set(level, pos.above(), s(Blocks.POTTED_ALLIUM));
                    }
                    case 4 -> set(level, pos, s(Blocks.BIRCH_STAIRS).setValue(StairBlock.FACING, Direction.from2DDataValue(random.nextInt(4))));
                    default -> set(level, pos, s(Blocks.AZALEA));
                }
            }
            case WORKSHOP -> {
                switch (roll) {
                    case 0 -> barrel(level, pos, habitat, "store", random);
                    case 1 -> {
                        set(level, pos, s(Blocks.PISTON).setValue(BlockStateProperties.FACING, Direction.UP));
                        set(level, pos.above(), s(Blocks.WAXED_COPPER_BULB).setValue(BlockStateProperties.LIT, true));
                    }
                    case 2 -> set(level, pos, s(Blocks.DAMAGED_ANVIL));
                    case 3 -> {
                        set(level, pos, s(Blocks.WAXED_WEATHERED_CUT_COPPER));
                        set(level, pos.above(), s(Blocks.IRON_BARS));
                    }
                    case 4 -> set(level, pos, s(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
                    default -> set(level, pos, s(Blocks.WAXED_EXPOSED_COPPER_GRATE));
                }
            }
            default -> {
                switch (roll) {
                    case 0, 1 -> CavernPlaces.outcrop(level, CavernLook.of(habitat, random), pos, random);
                    case 2 -> barrel(level, pos, habitat, "home", random);
                    case 3 -> set(level, pos, leaves(Blocks.SPRUCE_LEAVES));
                    case 4 -> set(level, pos, s(Blocks.HAY_BLOCK));
                    default -> tree(level, pos, habitat, 5, false, random);
                }
            }
        }
    }
}
