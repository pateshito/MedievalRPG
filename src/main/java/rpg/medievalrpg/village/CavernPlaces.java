package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RailShape;

import static rpg.medievalrpg.village.ProceduralRooms.set;

/**
 * The places worth finding in a cavern village, {@value #KINDS} for each culture, each with something in a chest, and
 * what stands in the middle of its plaza. They stand on a level disc of the cave floor.
 */
final class CavernPlaces {
    static final int KINDS = 6;

    private CavernPlaces() {}

    static BlockState s(Block block) {
        return block.defaultBlockState();
    }

    static void ring(ServerLevel level, BlockPos centre, double from, double to, java.util.function.Consumer<BlockPos> each) {
        int r = (int) Math.ceil(to);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.hypot(dx, dz);
                if (d >= from && d <= to) each.accept(centre.offset(dx, 0, dz));
            }
        }
    }

    static void chest(ServerLevel level, BlockPos pos, Direction facing, Culture.Habitat habitat, String kind, RandomSource random) {
        set(level, pos, s(Blocks.CHEST).setValue(HorizontalDirectionalBlock.FACING, facing));
        ProceduralRooms.loot(level, pos, habitat, kind, random);
    }

    static void barrel(ServerLevel level, BlockPos pos, Culture.Habitat habitat, String kind, RandomSource random) {
        set(level, pos, s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.getRandom(random)));
        ProceduralRooms.loot(level, pos, habitat, kind, random);
    }

    /** {@code road}: the side people come from, kept clear; {@code headroom}: free blocks up to the ceiling. */
    static void decorate(ServerLevel level, VillageStyle style, CavernLook look, Culture.Habitat habitat, int kind, BlockPos c,
                         int radius, int headroom, Direction road, RandomSource random) {
        var back = road.getOpposite();
        var side = road.getClockWise();
        ring(level, c, 0, radius + 0.3, pos -> set(level, pos.below(), s(habitat == Culture.Habitat.HOLD
                ? look.road()[random.nextInt(look.road().length)] : look.soil()[random.nextInt(2)])));
        switch (habitat) {
            case WORKSHOP -> workshop(level, look, habitat, kind, c, radius, headroom, road, random);
            case HOLD -> {
                switch (kind) {
                    case 0 -> forge(level, look, habitat, c, headroom, road, random);
                    case 1 -> {
                        // A king of stone on a stepped plinth, an offering at his feet.
                        ring(level, c.relative(back), 0, 2.9, pos -> set(level, pos, s(look.plaza())));
                        king(level, look, c.relative(back).above(), road, headroom - 1);
                        for (int sign : new int[]{-1, 1}) {
                            set(level, c.relative(road, 2).relative(side, sign * 3), s(look.post()));
                            set(level, c.relative(road, 2).relative(side, sign * 3).above(), s(Blocks.CAMPFIRE));
                        }
                        chest(level, c.relative(road, 2), road, habitat, "treasure", random);
                    }
                    case 2 -> diggings(level, habitat, c, headroom, road, random, Blocks.IRON_ORE, Blocks.GOLD_ORE, Blocks.COPPER_ORE, Blocks.COAL_ORE,
                            Blocks.STONE, Blocks.TUFF, Blocks.IRON_ORE);
                    case 3 -> {
                        // The hoard, behind bars.
                        ring(level, c, 2.6, 3.5, pos -> {
                            boolean gate = pos.equals(c.relative(road, 3));
                            for (int k = 0; k < 3; k++) if (!gate || k == 2) set(level, pos.above(k), s(Blocks.IRON_BARS));
                        });
                        ring(level, c, 0, 2.3, pos -> {
                            Block[] gold = {Blocks.GILDED_BLACKSTONE, Blocks.GILDED_BLACKSTONE, Blocks.RAW_COPPER_BLOCK, Blocks.WAXED_COPPER_BLOCK, Blocks.OCHRE_FROGLIGHT};
                            if (random.nextInt(9) == 0) gold[0] = Blocks.RAW_GOLD_BLOCK;
                            set(level, pos.below(), s(look.plaza()));
                            if (!pos.closerThan(c.relative(road, 2), 1.5) && random.nextInt(3) > 0) set(level, pos, s(gold[random.nextInt(gold.length)]));
                        });
                        set(level, c.above(), s(Blocks.LANTERN));
                        if (level.getBlockState(c).isAir()) set(level, c, s(look.post()));
                        chest(level, c.relative(back, 2), road, habitat, "treasure", random);
                        chest(level, c.relative(side, 2), side.getOpposite(), habitat, "treasure", random);
                    }
                    case 4 -> tavern(level, look, habitat, c, road, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, random);
                    default -> {
                        // An arena of the guard: targets, dummies and a rack.
                        ring(level, c, radius - 1, radius - 0.1, pos -> {
                            if (!pos.closerThan(c.relative(road, radius), 2.5)) set(level, pos, s(look.rail()));
                        });
                        ring(level, c, 0, radius - 1.4, pos -> set(level, pos.below(), s(Blocks.GRAVEL)));
                        for (int k = -2; k <= 2; k += 2) {
                            set(level, c.relative(back, 3).relative(side, k), s(Blocks.HAY_BLOCK));
                            set(level, c.relative(back, 3).relative(side, k).above(), s(k == 0 ? Blocks.TARGET : Blocks.CARVED_PUMPKIN));
                        }
                        chest(level, c.relative(side, 3), side.getOpposite(), habitat, "armory", random);
                    }
                }
            }
            case WARREN -> {
                switch (kind) {
                    case 0 -> {
                        // A grove of great toadstools.
                        for (int k = 0; k < 4; k++) {
                            double angle = k * Math.PI / 2 + 0.7;
                            mushroom(level, c.offset((int) Math.round(Math.cos(angle) * 3), 0, (int) Math.round(Math.sin(angle) * 3)),
                                    Math.min(headroom - 2, 3 + random.nextInt(5)), random);
                        }
                        ring(level, c, 1, radius, pos -> {
                            if (level.getBlockState(pos).isAir() && random.nextInt(4) == 0) set(level, pos, s(random.nextBoolean() ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM));
                        });
                        chest(level, c, road, habitat, "pantry", random);
                    }
                    case 1 -> {
                        // The heap: whatever goblins drag home.
                        Block[] junk = {Blocks.HAY_BLOCK, Blocks.OAK_PLANKS, Blocks.WAXED_OXIDIZED_COPPER, Blocks.BONE_BLOCK, Blocks.COMPOSTER, Blocks.CRACKED_STONE_BRICKS,
                                Blocks.BROWN_WOOL, Blocks.WAXED_CUT_COPPER, Blocks.PUMPKIN};
                        ring(level, c, 0, 3.4, pos -> {
                            double d = Math.sqrt(pos.distSqr(c));
                            int up = (int) Math.round(4 - d * 1.1 + random.nextDouble());
                            for (int k = 0; k < up; k++) set(level, pos.above(k), s(junk[random.nextInt(junk.length)]));
                            if (up > 0 && random.nextInt(3) == 0) {
                                Block[] top = {Blocks.DECORATED_POT, Blocks.LANTERN, Blocks.COBWEB, Blocks.SKELETON_SKULL, Blocks.FLOWER_POT};
                                set(level, pos.above(up), s(top[random.nextInt(top.length)]));
                            }
                        });
                        chest(level, c.relative(road, 3), road, habitat, "treasure", random);
                        barrel(level, c.relative(side, 3), habitat, "store", random);
                        barrel(level, c.relative(side, -3), habitat, "store", random);
                    }
                    case 2 -> {
                        // The great pot over its fire, with logs to sit on.
                        ring(level, c, 1.9, 2.3, pos -> {
                            set(level, pos.above(), s(Blocks.WAXED_EXPOSED_CUT_COPPER));
                            set(level, pos.above(2), s(Blocks.WAXED_EXPOSED_CUT_COPPER));
                        });
                        ring(level, c, 0, 1.5, pos -> {
                            set(level, pos.below(), s(Blocks.NETHERRACK));
                            set(level, pos, s(Blocks.CAMPFIRE));
                            set(level, pos.above(), s(Blocks.WAXED_EXPOSED_CUT_COPPER));
                            set(level, pos.above(2), s(Blocks.WATER));
                        });
                        for (var d : Direction.Plane.HORIZONTAL) {
                            for (int sign : new int[]{-1, 1}) set(level, c.relative(d, 2).relative(d.getClockWise(), sign), s(Blocks.COBBLESTONE_WALL));
                            if (d != road) for (int k = -1; k <= 1; k++) set(level, c.relative(d, 4).relative(d.getClockWise(), k),
                                    s(Blocks.STRIPPED_OAK_LOG).setValue(RotatedPillarBlock.AXIS, d.getClockWise().getAxis()));
                        }
                        barrel(level, c.relative(road, 3).relative(side, 3), habitat, "pantry", random);
                    }
                    case 3 -> {
                        // The shaman's ring of poles and skulls.
                        for (int k = 0; k < 7; k++) {
                            double angle = k * Math.PI * 2 / 7;
                            var pos = c.offset((int) Math.round(Math.cos(angle) * 4), 0, (int) Math.round(Math.sin(angle) * 4));
                            if (pos.closerThan(c.relative(road, 4), 2)) continue;
                            int up = 2 + random.nextInt(3);
                            for (int h = 0; h < up; h++) set(level, pos.above(h), s(Blocks.STRIPPED_OAK_LOG));
                            set(level, pos.above(up), s(random.nextBoolean() ? Blocks.SKELETON_SKULL : Blocks.CARVED_PUMPKIN));
                        }
                        set(level, c, s(Blocks.SOUL_CAMPFIRE));
                        set(level, c.relative(back, 2), s(Blocks.BREWING_STAND));
                        set(level, c.relative(side, 2), s(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
                        chest(level, c.relative(back, 2).relative(side), road, habitat, "study", random);
                    }
                    case 4 -> tavern(level, look, habitat, c, road, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, random);
                    default -> {
                        // A crooked lookout of planks and ladders with the best view of the cave.
                        int high = Math.clamp(headroom - 6, 3, 8);
                        for (int dx : new int[]{-2, 2}) for (int dz : new int[]{-2, 2}) for (int h = 0; h < high + 3; h++) {
                            set(level, c.offset(dx, h, dz), s(h > high ? Blocks.OAK_FENCE : Blocks.OAK_LOG));
                        }
                        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                            boolean edge = Math.max(Math.abs(dx), Math.abs(dz)) == 3;
                            if (!edge || random.nextInt(4) > 0) set(level, c.offset(dx, high, dz), s(random.nextBoolean() ? Blocks.OAK_PLANKS : Blocks.SPRUCE_PLANKS));
                            if (edge && level.getBlockState(c.offset(dx, high, dz)).isSolid()) set(level, c.offset(dx, high + 1, dz), s(Blocks.OAK_FENCE));
                            set(level, c.offset(dx, high + 3 + (edge ? 0 : 1), dz), s(edge ? Blocks.HAY_BLOCK : Blocks.MOSS_BLOCK));
                        }
                        for (int h = 0; h <= high; h++) {
                            set(level, c.above(h), s(Blocks.STRIPPED_SPRUCE_LOG));
                            set(level, c.relative(road).above(h), s(Blocks.LADDER).setValue(HorizontalDirectionalBlock.FACING, road));
                        }
                        set(level, c.above(high + 1), s(Blocks.LANTERN));
                        chest(level, c.relative(back, 2).above(high + 1), road, habitat, "treasure", random);
                    }
                }
            }
            default -> {
                switch (kind) {
                    case 0 -> {
                        // Crystals bursting out of the ground.
                        for (int k = 0; k < 7; k++) {
                            double angle = random.nextDouble() * Math.PI * 2, lean = 0.25 + random.nextDouble() * 0.35;
                            int length = Math.min(headroom - 2, k == 0 ? 9 : 3 + random.nextInt(5));
                            for (int h = -1; h < length; h++) {
                                var pos = c.offset((int) Math.round(Math.cos(angle) * h * lean), h, (int) Math.round(Math.sin(angle) * h * lean));
                                set(level, pos, s(random.nextInt(5) == 0 ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.AMETHYST_BLOCK));
                                if (h < length / 2) for (var d : Direction.Plane.HORIZONTAL) if (random.nextInt(3) > 0) set(level, pos.relative(d), s(Blocks.AMETHYST_BLOCK));
                                if (h == length - 1) set(level, pos.above(), s(Blocks.AMETHYST_CLUSTER));
                            }
                        }
                        ring(level, c, 2, radius, pos -> {
                            set(level, pos.below(), s(random.nextInt(3) == 0 ? Blocks.AMETHYST_BLOCK : Blocks.CALCITE));
                            if (level.getBlockState(pos).isAir() && random.nextInt(5) == 0) set(level, pos, s(Blocks.AMETHYST_CLUSTER));
                        });
                        chest(level, c.relative(road, 3), road, habitat, "treasure", random);
                    }
                    case 1 -> {
                        // An obelisk of runes among bookcases.
                        int high = Math.min(headroom - 2, 9);
                        ring(level, c, 0, 2.3, pos -> set(level, pos, s(look.plaza())));
                        for (int h = 1; h < high; h++) {
                            set(level, c.above(h), s(h % 3 == 0 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN));
                            if (h < 4) for (var d : Direction.Plane.HORIZONTAL) set(level, c.relative(d).above(h), s(h == 2 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN));
                        }
                        set(level, c.above(high), s(Blocks.AMETHYST_CLUSTER));
                        for (int sign : new int[]{-1, 1}) {
                            for (int k = -1; k <= 1; k++) {
                                set(level, c.relative(side, sign * 4).relative(road, k), s(Blocks.BOOKSHELF));
                                if (k == 0) set(level, c.relative(side, sign * 4).above(), s(Blocks.SOUL_LANTERN));
                            }
                        }
                        set(level, c.relative(road, 3), s(Blocks.ENCHANTING_TABLE));
                        chest(level, c.relative(back, 3), back, habitat, "study", random);
                    }
                    case 2 -> {
                        // The spiders' larder.
                        ring(level, c, 0, radius, pos -> {
                            if (pos.closerThan(c.relative(road, 4), 2.2)) return;
                            int roll = random.nextInt(9);
                            if (roll == 0) {
                                int up = 1 + random.nextInt(3);
                                for (int h = 0; h < up; h++) set(level, pos.above(h), s(Blocks.WHITE_WOOL));
                                set(level, pos.above(up), s(Blocks.COBWEB));
                            } else if (roll <= 3) set(level, pos.above(random.nextInt(3)), s(Blocks.COBWEB));
                            else if (roll == 4) set(level, pos, s(Blocks.BONE_BLOCK));
                        });
                        chest(level, c, road, habitat, "treasure", random);
                        set(level, c.above(), s(Blocks.COBWEB));
                    }
                    case 3 -> {
                        // A garden of glowing fungi around a basin.
                        ring(level, c, 0, 1.5, pos -> set(level, pos, s(Blocks.WATER)));
                        ring(level, c, 1.6, 2.4, pos -> set(level, pos, s(look.deck())));
                        set(level, c, s(look.post()));
                        set(level, c.above(), s(Blocks.SEA_LANTERN));
                        set(level, c.above(2), s(Blocks.AMETHYST_CLUSTER));
                        for (int k = 0; k < 3; k++) {
                            double angle = Math.atan2(back.getStepZ(), back.getStepX()) + (k - 1) * 1.3;
                            fungus(level, c.offset((int) Math.round(Math.cos(angle) * 4), 0, (int) Math.round(Math.sin(angle) * 4)),
                                    Math.min(headroom - 2, 4 + random.nextInt(5)), k % 2 == 0, random);
                        }
                        barrel(level, c.relative(side, 4), habitat, "pantry", random);
                    }
                    case 4 -> {
                        // A moon gate over an altar.
                        int r = Math.min(4, (headroom - 2) / 2);
                        for (int k = -r; k <= r; k++) for (int h = 0; h <= r * 2; h++) {
                            double d = Math.hypot(k, h - r);
                            if (d > r - 0.6 && d < r + 0.5) set(level, c.relative(back).relative(side, k).above(h), s(random.nextInt(4) == 0 ? Blocks.CRYING_OBSIDIAN : look.post()));
                        }
                        set(level, c, s(Blocks.CHISELED_POLISHED_BLACKSTONE));
                        set(level, c.above(), s(Blocks.PURPLE_CANDLE).setValue(BlockStateProperties.CANDLES, 4).setValue(BlockStateProperties.LIT, true));
                        for (int sign : new int[]{-1, 1}) set(level, c.relative(side, sign * 3).relative(road), s(Blocks.SOUL_CAMPFIRE));
                        chest(level, c.relative(back, 3), road, habitat, "treasure", random);
                    }
                    default -> tavern(level, look, habitat, c, road, Blocks.WARPED_STAIRS, Blocks.CRIMSON_SLAB, random);
                }
            }
        }
    }

    /**
     * A robot of tuff and brick as high as a house, on its two legs: a boiler with a lit furnace in its belly, the empty
     * seat on top, an anvil for a fist and a stack on its back. An unfinished one has no left arm and no fire.
     */
    static void colossus(ServerLevel level, BlockPos foot, Direction facing, boolean finished, RandomSource random) {
        var side = facing.getClockWise();
        var back = facing.getOpposite();
        Block[] plates = finished ? new Block[]{Blocks.POLISHED_TUFF, Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF, Blocks.CHISELED_TUFF}
                : new Block[]{Blocks.TUFF, Blocks.POLISHED_TUFF, Blocks.COBBLED_DEEPSLATE};
        for (int sign : new int[]{-1, 1}) {
            for (int h = 0; h < 3; h++) set(level, foot.relative(side, sign).above(h), s(h == 1 ? Blocks.CHISELED_TUFF_BRICKS : Blocks.POLISHED_DEEPSLATE));
            set(level, foot.relative(side, sign).relative(facing), s(Blocks.POLISHED_DEEPSLATE_STAIRS).setValue(StairBlock.FACING, back));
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
            for (int h = 3; h < 6; h++) set(level, arm.above(h), s(h == 5 ? Blocks.CHISELED_TUFF_BRICKS : Blocks.POLISHED_TUFF_WALL));
            if (sign > 0) set(level, arm.above(2), s(Blocks.DAMAGED_ANVIL).setValue(HorizontalDirectionalBlock.FACING, side));
            else set(level, arm.above(2), s(Blocks.LIGHTNING_ROD).setValue(BlockStateProperties.FACING, Direction.DOWN));
        }
        if (finished) RaceHouses.stack(level, foot.relative(back, 3), foot.getY() + 4, foot.getY() + 8);
        else set(level, foot.relative(back, 3).above(4), s(Blocks.WAXED_EXPOSED_COPPER_GRATE));
    }

    /** A crack that lets out the steam of the deep: a cone of basalt that smokes. */
    static void vent(ServerLevel level, BlockPos foot, RandomSource random) {
        ring(level, foot, 0, 1.5, pos -> {
            if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.below()).isSolid()) return;
            set(level, pos, s(pos.equals(foot) || random.nextInt(3) > 0 ? Blocks.SMOOTH_BASALT : Blocks.BASALT));
        });
        set(level, foot.above(), s(Blocks.CAMPFIRE));
        for (var d : Direction.Plane.HORIZONTAL) {
            if (random.nextInt(3) > 0 && level.getBlockState(foot.relative(d)).isSolid() && level.getBlockState(foot.relative(d).above()).isAir()) {
                set(level, foot.relative(d).above(), s(Blocks.COBBLED_DEEPSLATE_WALL));
            }
        }
    }

    /** The diggings: a face of ore, rails, a crane and crates. */
    private static void diggings(ServerLevel level, Culture.Habitat habitat, BlockPos c, int headroom, Direction road, RandomSource random, Block... ores) {
        var back = road.getOpposite();
        var side = road.getClockWise();
        ring(level, c.relative(back, 3), 0, 2.6, pos -> {
            int up = 1 + random.nextInt(3);
            for (int k = 0; k < up; k++) set(level, pos.above(k), s(ores[random.nextInt(ores.length)]));
        });
        for (int k = -1; k <= 4; k++) set(level, c.relative(road, k), s(Blocks.RAIL).setValue(BlockStateProperties.RAIL_SHAPE,
                road.getAxis() == Direction.Axis.X ? RailShape.EAST_WEST
                        : RailShape.NORTH_SOUTH));
        var mast = c.relative(side, 3);
        int high = Math.min(6, headroom - 2);
        for (int k = 0; k < high; k++) set(level, mast.above(k), s(Blocks.STRIPPED_SPRUCE_LOG));
        for (int k = 1; k <= 3; k++) set(level, mast.above(high - 1).relative(side.getOpposite(), k),
                s(Blocks.STRIPPED_SPRUCE_LOG).setValue(RotatedPillarBlock.AXIS, side.getAxis()));
        var hook = mast.relative(side.getOpposite(), 2).above(high - 2);
        for (int k = 0; k < 2; k++) if (hook.getY() - k > c.getY() + 1) set(level, hook.below(k), s(Blocks.CHAIN));
        chest(level, c.relative(side.getOpposite(), 3), side, habitat, "smithy", random);
        barrel(level, c.relative(side.getOpposite(), 3).relative(road), habitat, "store", random);
        set(level, c.relative(side.getOpposite(), 4), s(Blocks.SCAFFOLDING));
    }

    /** The places of the gnomes. */
    private static void workshop(ServerLevel level, CavernLook look, Culture.Habitat habitat, int kind, BlockPos c, int radius, int headroom,
                                 Direction road, RandomSource random) {
        var back = road.getOpposite();
        var side = road.getClockWise();
        switch (kind) {
            case 0 -> {
                // A robot far too big, that nobody has finished: its frame, its ladder and its tools.
                ring(level, c, 0, radius, pos -> set(level, pos.below(), s(random.nextInt(3) == 0 ? Blocks.COBBLESTONE : Blocks.GRAVEL)));
                colossus(level, c.relative(back), road, false, random);
                int high = Math.min(8, headroom - 2);
                for (int sign : new int[]{-1, 1}) {
                    for (int h = 0; h < high; h++) set(level, c.relative(side, sign * 4).above(h), s(Blocks.DARK_OAK_FENCE));
                    set(level, c.relative(side, sign * 4).above(high), s(Blocks.LANTERN));
                }
                for (int k = -3; k <= 3; k++) set(level, c.relative(side, k).relative(back, 3).above(3), s(Blocks.DARK_OAK_PLANKS));
                for (int k : new int[]{-3, 3}) for (int h = 0; h < 3; h++) set(level, c.relative(side, k).relative(back, 3).above(h), s(Blocks.DARK_OAK_FENCE));
                chest(level, c.relative(road, 3).relative(side, 2), road, habitat, "smithy", random);
                set(level, c.relative(road, 3).relative(side, -2), s(Blocks.SMITHING_TABLE));
                barrel(level, c.relative(road, 3).relative(side, -3), habitat, "store", random);
            }
            case 1 -> {
                // The great boiler that drives the village, its stack going up through the roof of the cave.
                ring(level, c, 0, 3.4, pos -> set(level, pos.below(), s(Blocks.BRICKS)));
                ring(level, c, 0, 2.4, pos -> set(level, pos, s(Blocks.BRICKS)));
                for (var d : Direction.Plane.HORIZONTAL) {
                    set(level, c.relative(d, 2), s(Blocks.BLAST_FURNACE).setValue(HorizontalDirectionalBlock.FACING, d).setValue(BlockStateProperties.LIT, true));
                }
                for (int h = 1; h < 6; h++) {
                    int up = h;
                    ring(level, c, 0, 2.4, pos -> set(level, pos.above(up), s(up == 1 || up == 5 ? Blocks.POLISHED_DEEPSLATE : Blocks.BRICKS)));
                }
                ring(level, c, 0, 1.5, pos -> set(level, pos.above(6), s(Blocks.DEEPSLATE_TILES)));
                for (int h = 7; h < headroom; h++) set(level, c.above(h), s(h % 4 == 3 ? Blocks.POLISHED_DEEPSLATE : Blocks.BRICKS));
                // Pipes that go down into the ground, towards the houses.
                for (int sign : new int[]{-1, 1}) {
                    set(level, c.relative(side, sign * 3).above(3), s(Blocks.LIGHTNING_ROD).setValue(BlockStateProperties.FACING, side));
                    set(level, c.relative(side, sign * 4).above(3), s(Blocks.WAXED_COPPER_BULB).setValue(BlockStateProperties.LIT, true));
                    for (int h = 0; h < 3; h++) set(level, c.relative(side, sign * 4).above(h), s(Blocks.LIGHTNING_ROD));
                }
                chest(level, c.relative(back, 4), back, habitat, "treasure", random);
            }
            case 2 -> {
                // The heap where every robot begins, picked clean long ago, and the crane that sorts it.
                Block[] junk = {Blocks.COBBLED_DEEPSLATE, Blocks.GRAVEL, Blocks.TUFF, Blocks.COBBLESTONE, Blocks.SMOOTH_BASALT, Blocks.COBBLED_DEEPSLATE, Blocks.TUFF};
                Block[] loose = {Blocks.DAMAGED_ANVIL, Blocks.IRON_BARS, Blocks.LIGHTNING_ROD, Blocks.WAXED_OXIDIZED_COPPER_GRATE, Blocks.CHAIN};
                ring(level, c.relative(back), 0, 3.4, pos -> {
                    double far = Math.sqrt(pos.distSqr(c.relative(back)));
                    int high = Math.max(1, (int) Math.round(4 - far * 1.05 + random.nextDouble() * 0.8));
                    for (int h = 0; h < high; h++) set(level, pos.above(h), s(junk[random.nextInt(junk.length)]));
                    if (random.nextInt(4) == 0) set(level, pos.above(high), s(loose[random.nextInt(loose.length)]));
                });
                var mast = c.relative(side, 4);
                int top = Math.min(8, headroom - 2);
                for (int h = 0; h < top; h++) set(level, mast.above(h), s(h == 0 ? Blocks.COBBLESTONE : Blocks.STRIPPED_DARK_OAK_LOG));
                for (int k = -1; k <= 3; k++) {
                    set(level, mast.relative(side.getOpposite(), k).above(top), s(Blocks.STRIPPED_DARK_OAK_LOG).setValue(RotatedPillarBlock.AXIS, side.getAxis()));
                }
                set(level, mast.relative(side.getOpposite(), 3).above(top - 1), s(Blocks.CHAIN));
                set(level, mast.relative(side.getOpposite(), 3).above(top - 2), s(Blocks.WAXED_COPPER_GRATE));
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
                    boolean shell = h == 4 || h == 7 || dx != 0 || dz != 0;
                    set(level, c.offset(dx, h, dz), s(shell ? h == 6 ? Blocks.POLISHED_TUFF : Blocks.BRICKS : Blocks.WATER));
                }
                for (int h = 1; h < 4; h++) set(level, c.above(h), s(Blocks.LIGHTNING_ROD));
                chest(level, c, road, habitat, "store", random);
            }
            case 4 -> diggings(level, habitat, c, headroom, road, random, Blocks.COAL_ORE, Blocks.COPPER_ORE, look.rock()[0], Blocks.COAL_ORE, look.rock()[1], look.rock()[0]);
            default -> forge(level, look, habitat, c, headroom, road, random);
        }
    }

    private static void forge(ServerLevel level, CavernLook look, Culture.Habitat habitat, BlockPos c, int headroom, Direction road, RandomSource random) {
        var back = road.getOpposite();
        var side = road.getClockWise();
        var trim = habitat == Culture.Habitat.WORKSHOP ? Blocks.BRICKS : Blocks.WAXED_CUT_COPPER;
        // A basin of lava under a hood that goes up into the ceiling; anvils and tanks around it.
        var fire = c.relative(back);
        ring(level, fire, 0, 1.5, pos -> {
            set(level, pos.below(), s(Blocks.POLISHED_DEEPSLATE));
            set(level, pos, s(Blocks.LAVA));
        });
        ring(level, fire, 1.6, 2.9, pos -> set(level, pos, s(Blocks.POLISHED_DEEPSLATE)));
        ring(level, fire, 2.7, 2.9, pos -> {
            for (int h = 1; h < 4; h++) set(level, pos.above(h), s(Blocks.POLISHED_DEEPSLATE_WALL));
        });
        ring(level, fire, 0, 2.9, pos -> set(level, pos.above(4), s(Math.sqrt(pos.distSqr(fire)) < 1.1 ? Blocks.AIR : trim)));
        for (int h = 5; h < headroom; h++) {
            int up = h;
            ring(level, fire, 0.9, 1.5, pos -> set(level, pos.above(up), s(up % 4 == 1 ? trim : Blocks.DEEPSLATE_BRICKS)));
        }
        for (int sign : new int[]{-1, 1}) {
            set(level, c.relative(road, 3).relative(side, sign * 2), s(Blocks.ANVIL).setValue(HorizontalDirectionalBlock.FACING, side));
            set(level, c.relative(side, sign * 4), s(Blocks.BLAST_FURNACE).setValue(HorizontalDirectionalBlock.FACING, sign > 0 ? side.getOpposite() : side)
                    .setValue(BlockStateProperties.LIT, true));
            set(level, c.relative(side, sign * 4).above(), s(look.rail()));
        }
        set(level, c.relative(side, 4).relative(road), s(Blocks.WATER_CAULDRON).setValue(LayeredCauldronBlock.LEVEL, 3));
        chest(level, c.relative(side, -4).relative(road), side, habitat, "smithy", random);
    }

    /** Barrels stacked behind a counter, tables with seats and lamps. */
    private static void tavern(ServerLevel level, CavernLook look, Culture.Habitat habitat, BlockPos c, Direction road, Block stairs, Block slab,
                               RandomSource random) {
        var back = road.getOpposite();
        var side = road.getClockWise();
        for (int k = -2; k <= 2; k++) {
            var pos = c.relative(back, 3).relative(side, k);
            for (int h = 0; h < (Math.abs(k) == 2 ? 1 : 2); h++) {
                set(level, pos.above(h), s(Blocks.BARREL).setValue(BlockStateProperties.FACING, road));
                if (h == 0 && k != 1) ProceduralRooms.loot(level, pos, habitat, "pantry", random);
            }
            if (Math.abs(k) < 2) set(level, c.relative(back).relative(side, k), s(slab).setValue(BlockStateProperties.SLAB_TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.TOP));
        }
        set(level, c.relative(back).above(), s(look.lantern()));
        for (int sign : new int[]{-1, 1}) {
            var table = c.relative(road, 2).relative(side, sign * 2);
            set(level, table, s(slab).setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
            set(level, table.above(), s(Blocks.CANDLE).setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true));
            set(level, table.relative(side, sign), s(stairs).setValue(StairBlock.FACING, sign > 0 ? side : side.getOpposite()));
            set(level, table.relative(back), s(stairs).setValue(StairBlock.FACING, back));
        }
        for (int sign : new int[]{-1, 1}) {
            var post = c.relative(side, sign * 4);
            for (int h = 0; h < 3; h++) set(level, post.above(h), s(h == 0 ? look.post() : look.rail()));
            set(level, post.above(3), s(look.lantern()));
        }
    }

    // ---- pieces used in several places

    /** A boulder veined with ore. */
    static void outcrop(ServerLevel level, CavernLook look, BlockPos foot, RandomSource random) {
        var ore = look.speck()[random.nextInt(look.speck().length)];
        double r = 1.3 + random.nextDouble() * 1.3;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int h = -2; h <= 3; h++) {
            var pos = foot.offset(dx, h, dz);
            if (Math.sqrt(dx * dx + dz * dz + h * h * 1.2) > r + random.nextDouble() * 0.5 || !level.getBlockState(pos).isAir()) continue;
            set(level, pos, s(random.nextInt(4) == 0 ? ore : look.rock()[random.nextInt(2)]));
        }
    }

    /** A toadstool of {@code height}: a stem, a domed cap with its brim hanging and light under it. */
    static void mushroom(ServerLevel level, BlockPos foot, int height, RandomSource random) {
        if (height < 3) return;
        boolean red = random.nextBoolean();
        var cap = s(red ? Blocks.RED_MUSHROOM_BLOCK : Blocks.BROWN_MUSHROOM_BLOCK);
        int r = height >= 6 ? 3 : 2;
        for (int h = 0; h < height; h++) set(level, foot.above(h), s(Blocks.MUSHROOM_STEM));
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > r + 0.4) continue;
                boolean brim = d > r - 0.7;
                var pos = foot.offset(dx, height - (brim ? 1 : 0), dz);
                if (level.getBlockState(pos).isAir()) set(level, pos, cap);
                if (r > 2 && d < 1.6 && level.getBlockState(pos.above()).isAir()) set(level, pos.above(), cap);
            }
        }
        for (var d : Direction.Plane.HORIZONTAL) {
            var pos = foot.above(height - 1).relative(d);
            if (random.nextBoolean() && level.getBlockState(pos).isAir()) set(level, pos, s(Blocks.SHROOMLIGHT));
        }
    }

    /** A giant fungus of the deep: a stem and a ragged layered cap full of lights. */
    static void fungus(ServerLevel level, BlockPos foot, int height, boolean warped, RandomSource random) {
        if (height < 4) return;
        var wart = s(warped ? Blocks.WARPED_WART_BLOCK : Blocks.NETHER_WART_BLOCK);
        for (int h = 0; h < height; h++) set(level, foot.above(h), s(warped ? Blocks.WARPED_STEM : Blocks.CRIMSON_STEM));
        int layers = Math.min(4, height - 2);
        for (int k = 0; k < layers; k++) {
            double r = k == 0 ? 1.2 : Math.min(3.2, 1.4 + k * 0.7);
            int y = height - k;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d > r || k > 0 && d < r - 1.3) continue;
                    var pos = foot.offset(dx, y, dz);
                    if (!level.getBlockState(pos).isAir()) continue;
                    set(level, pos, random.nextInt(10) == 0 ? s(Blocks.SHROOMLIGHT) : wart);
                    if (!warped && k == layers - 1 && random.nextInt(3) == 0 && level.getBlockState(pos.below()).isAir()) {
                        set(level, pos.below(), s(Blocks.WEEPING_VINES));
                    }
                }
            }
        }
    }

    /** A stone warrior five blocks high leaning on an axe, looking towards {@code facing}. */
    static void guardian(ServerLevel level, CavernLook look, BlockPos foot, Direction facing) {
        var side = facing.getClockWise();
        var stone = s(look.road()[1]);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            for (int h = -2; h <= 0; h++) set(level, foot.offset(dx, h, dz), s(look.plazaRing()));
        }
        figure(level, look, foot.above(), facing, stone);
        var axe = foot.above().relative(facing);
        for (int h = 0; h < 4; h++) set(level, axe.above(h), s(look.rail()));
        set(level, axe.above(4), s(Blocks.WAXED_CUT_COPPER));
        for (int sign : new int[]{-1, 1}) set(level, axe.above(4).relative(side, sign), s(Blocks.WAXED_CUT_COPPER_STAIRS)
                .setValue(StairBlock.FACING, sign > 0 ? side.getOpposite() : side).setValue(StairBlock.HALF, Half.TOP));
    }

    private static void figure(ServerLevel level, CavernLook look, BlockPos foot, Direction facing, BlockState stone) {
        var side = facing.getClockWise();
        for (int sign : new int[]{-1, 1}) {
            set(level, foot.relative(side, sign), stone);
            set(level, foot.relative(side, sign).above(), stone);
            set(level, foot.relative(side, sign).above(2), stone);
            set(level, foot.relative(side, sign).above(3), s(look.plazaRing()));
        }
        set(level, foot.above(), stone);
        set(level, foot.above(2), stone);
        set(level, foot.above(3), stone);
        // The beard, the face and the helmet.
        set(level, foot.above(3).relative(facing), s(look.rock()[0]));
        set(level, foot.above(4), s(look.plaza()));
        set(level, foot.above(5), s(Blocks.WAXED_CUT_COPPER));
    }

    /** A giant of stone twice the size of a giant, on a stepped plinth. */
    static void giant(ServerLevel level, CavernLook look, BlockPos c, Direction facing, RandomSource random) {
        var side = facing.getClockWise();
        ring(level, c, 0, 3.4, pos -> set(level, pos, s(look.plazaRing())));
        var foot = c.above();
        for (int w = -3; w <= 3; w++) for (int d = 0; d <= 1; d++) for (int h = 0; h < 12; h++) {
            int a = Math.abs(w);
            boolean part = h < 4 ? a == 1 : h < 9 ? a <= 1 || a == 2 && h >= 7 || a == 3 && (h == 7 || h == 8) || a == 3 && h >= 4 : a <= 1;
            if (!part) continue;
            boolean mossy = random.nextInt(9) == 0;
            set(level, foot.relative(side, w).relative(facing, d).above(h), s(h == 4 ? Blocks.CHISELED_STONE_BRICKS : mossy ? Blocks.MOSSY_COBBLESTONE
                    : h == 11 ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE));
        }
        // Eyes, beard, and a club on the ground.
        for (int w : new int[]{-1, 1}) set(level, foot.relative(side, w).relative(facing).above(10), s(Blocks.SEA_LANTERN));
        for (int w = -1; w <= 1; w++) for (int h = 7; h <= 9; h++) if (h > 7 || w == 0) set(level, foot.relative(side, w).relative(facing, 2).above(h), s(Blocks.STONE));
        for (int h = 0; h < 5; h++) set(level, foot.relative(side, 3).relative(facing, 2).above(h), s(h < 2 ? Blocks.SPRUCE_WOOD : Blocks.STRIPPED_SPRUCE_LOG));
    }

    private static void king(ServerLevel level, CavernLook look, BlockPos foot, Direction facing, int headroom) {
        figure(level, look, foot, facing, s(look.road()[1]));
        if (headroom > 7) set(level, foot.above(5), s(Blocks.GOLD_BLOCK));
        var side = facing.getClockWise();
        // A sword held out to his right.
        var hand = foot.above(2).relative(side, 2);
        set(level, hand, s(look.road()[1]));
        for (int h = 1; h < Math.min(5, headroom - 3); h++) set(level, hand.above(h), s(h == 1 ? Blocks.GOLD_BLOCK : Blocks.IRON_BARS));
    }

    /** The middle of the plaza. {@code c} is the ground at its centre. */
    static void centrepiece(ServerLevel level, CavernLook look, Culture.Habitat habitat, BlockPos c, int headroom, RandomSource random) {
        int kind = random.nextInt(4);
        if (kind == 0) {
            fountain(level, look, habitat, c, random);
            return;
        }
        switch (habitat) {
            case HOLD -> {
                if (kind == 1) {
                    ring(level, c, 0, 2.9, pos -> set(level, pos, s(look.plazaRing())));
                    ring(level, c, 0, 1.5, pos -> set(level, pos.above(), s(look.plaza())));
                    king(level, look, c.above(2), Direction.from2DDataValue(random.nextInt(4)), headroom - 2);
                } else if (kind == 2) {
                    // A great anvil.
                    ring(level, c, 0, 2.4, pos -> set(level, pos, s(look.plazaRing())));
                    for (int k = -1; k <= 1; k++) set(level, c.offset(k, 1, 0), s(Blocks.POLISHED_DEEPSLATE));
                    set(level, c.above(2), s(Blocks.POLISHED_DEEPSLATE));
                    for (int k = -2; k <= 2; k++) for (int w = -1; w <= 1; w++) set(level, c.offset(k, 3, w), s(Blocks.SMOOTH_STONE));
                    set(level, c.offset(3, 3, 0), s(Blocks.POLISHED_DEEPSLATE_STAIRS).setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, Half.TOP));
                    set(level, c.offset(-2, 4, 0), s(Blocks.LANTERN));
                } else {
                    brazier(level, look, c, Blocks.CAMPFIRE);
                }
            }
            case WORKSHOP -> {
                if (kind == 1) {
                    ring(level, c, 0, 3.4, pos -> set(level, pos, s(look.plazaRing())));
                    colossus(level, c.above(), Direction.from2DDataValue(random.nextInt(4)), true, random);
                } else if (kind == 2) {
                    // The steam clock.
                    ring(level, c, 0, 2.4, pos -> set(level, pos, s(look.plazaRing())));
                    for (int h = 1; h < 9; h++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                        boolean corner = dx != 0 && dz != 0;
                        if (h == 8 && corner) continue;
                        set(level, c.offset(dx, h, dz), s(corner ? Blocks.POLISHED_DEEPSLATE : h == 6 ? Blocks.OCHRE_FROGLIGHT : h % 3 == 0 ? Blocks.CHISELED_TUFF_BRICKS : Blocks.BRICKS));
                    }
                    for (var d : Direction.Plane.HORIZONTAL) {
                        // Hands over each face, and the lamps that light them.
                        set(level, c.relative(d, 2).above(6), s(Blocks.LIGHTNING_ROD));
                        set(level, c.relative(d, 2).above(1), s(Blocks.WAXED_COPPER_BULB).setValue(BlockStateProperties.LIT, true));
                    }
                    RaceHouses.stack(level, c, c.getY() + 8, c.getY() + 11);
                } else {
                    brazier(level, look, c, Blocks.CAMPFIRE);
                }
            }
            case WARREN -> {
                if (kind == 1) {
                    mushroom(level, c, Math.min(headroom - 2, 8), random);
                    ring(level, c, 1, 1.5, pos -> set(level, pos, s(Blocks.MOSS_BLOCK)));
                    ring(level, c, 1.9, 2.3, pos -> set(level, pos, s(Blocks.OAK_STAIRS).setValue(StairBlock.FACING,
                            CavernPlan.towards(c.getX() - pos.getX(), c.getZ() - pos.getZ()))));
                } else if (kind == 2) {
                    // A pole hung with lamps, a bonfire at each side.
                    int high = Math.min(headroom - 2, 7);
                    for (int h = 0; h < high; h++) set(level, c.above(h), s(Blocks.STRIPPED_OAK_LOG));
                    for (var d : Direction.Plane.HORIZONTAL) {
                        set(level, c.above(high - 1).relative(d), s(Blocks.OAK_FENCE));
                        set(level, c.above(high - 1).relative(d, 2), s(Blocks.OAK_FENCE));
                        set(level, c.above(high - 2).relative(d, 2), RaceHouses.hangingLantern(Blocks.LANTERN));
                        set(level, c.above(high - 3).relative(d), RaceHouses.banner(habitat, random).setValue(HorizontalDirectionalBlock.FACING, d));
                    }
                    set(level, c.above(high), s(Blocks.CARVED_PUMPKIN));
                } else {
                    brazier(level, look, c, Blocks.CAMPFIRE);
                }
            }
            default -> {
                if (kind == 1) {
                    // A cluster of crystal.
                    ring(level, c, 0, 2.4, pos -> set(level, pos, s(look.plazaRing())));
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                        int high = dx == 0 && dz == 0 ? Math.min(headroom - 3, 8) : 1 + random.nextInt(5);
                        for (int h = 1; h <= high; h++) set(level, c.offset(dx, h, dz), s(random.nextInt(4) == 0 ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.AMETHYST_BLOCK));
                        set(level, c.offset(dx, high + 1, dz), s(Blocks.AMETHYST_CLUSTER));
                    }
                } else if (kind == 2) {
                    fungus(level, c, Math.min(headroom - 2, 10), look.soil()[0] != Blocks.CRIMSON_NYLIUM, random);
                    ring(level, c, 1, 1.5, pos -> set(level, pos, s(look.deck())));
                } else {
                    brazier(level, look, c, Blocks.SOUL_CAMPFIRE);
                }
            }
        }
    }

    /** A basin with a column in the middle, the water running down its sides. */
    static void fountain(ServerLevel level, CavernLook look, Culture.Habitat habitat, BlockPos c, RandomSource random) {
        ring(level, c, 0, 2.4, pos -> set(level, pos, s(Blocks.WATER)));
        ring(level, c, 2.5, 3.5, pos -> set(level, pos, s(look.road()[1] == Blocks.PACKED_MUD ? Blocks.MOSSY_COBBLESTONE : look.road()[1])));
        for (int h = 0; h < 3; h++) set(level, c.above(h), s(look.plazaRing()));
        set(level, c.above(3), s(look.glow()));
        for (var d : Direction.Plane.HORIZONTAL) {
            set(level, c.above(2).relative(d), s(look.rail()));
            set(level, c.relative(d, 3).above(), s(look.lantern()));
        }
        if (habitat == Culture.Habitat.WARREN) set(level, c.offset(1, 1, 1), s(Blocks.LILY_PAD));
    }

    /** A wide fire on a stepped base between four posts with chains. */
    static void brazier(ServerLevel level, CavernLook look, BlockPos c, Block fire) {
        ring(level, c, 0, 2.3, pos -> set(level, pos, s(look.plazaRing())));
        ring(level, c, 0, 1.1, pos -> set(level, pos.above(), s(fire)));
        for (int dx : new int[]{-2, 2}) {
            for (int dz : new int[]{-2, 2}) {
                for (int h = 0; h < 4; h++) set(level, c.offset(dx, h, dz), s(look.post()));
                set(level, c.offset(dx, 4, dz), s(look.lantern()));
            }
        }
    }
}
