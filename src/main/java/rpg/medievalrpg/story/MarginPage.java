package rpg.medievalrpg.story;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A page of the Margin: a sheet of paper as large as a plaza, ruled in blue, with its red line down the left side and what was once
 * written on it, crossed out. One comes along the ribbon that marks the page; at the far end stand the five chairs, and all
 * around, in the white, float others that nobody has read.
 */
final class MarginPage {
    static final int FLOOR = 65, HALF_WIDE = 23, HALF_LONG = 30, RIBBON = 26;
    private static final BlockState PAPER = Blocks.WHITE_CONCRETE.defaultBlockState(), RULE = Blocks.LIGHT_BLUE_TERRACOTTA.defaultBlockState(), LINE = Blocks.RED_CONCRETE.defaultBlockState(),
            INK = Blocks.BLACK_CONCRETE.defaultBlockState(), EDGE = Blocks.BIRCH_PLANKS.defaultBlockState(), RED = Blocks.RED_WOOL.defaultBlockState(), DARK_RED = Blocks.RED_NETHER_BRICKS.defaultBlockState();

    private MarginPage() {}

    /** Where one stands on arriving: the end of the ribbon. */
    static BlockPos gate(BlockPos page) {
        return page.offset(0, 0, -HALF_LONG - RIBBON + 3);
    }

    /** The seat of the fifth chair, that nobody has used for a long time. */
    static BlockPos chair(BlockPos page) {
        return page.offset(0, 1, HALF_LONG - 5);
    }

    private static void put(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockState(pos) != state) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Writes the page, or puts right what is wrong in it. */
    static void write(ServerLevel level, BlockPos page) {
        var random = RandomSource.create(page.asLong());
        var floor = page.below();
        for (int x = -HALF_WIDE; x <= HALF_WIDE; x++) for (int z = -HALF_LONG; z <= HALF_LONG; z++) {
            // The edge at the right was torn out of the book.
            if (x > HALF_WIDE - 1 - tear(z)) continue;
            put(level, floor.offset(x, 0, z), x == -HALF_WIDE + 6 ? LINE : Math.floorMod(z, 4) == 0 ? RULE : PAPER);
            put(level, floor.offset(x, -1, z), EDGE);
            for (int y = 1; y <= 6; y++) if (Math.abs(x) < HALF_WIDE - 6 && z < HALF_LONG - 9) put(level, floor.offset(x, y, z), Blocks.AIR.defaultBlockState());
        }
        words(level, floor, random);
        // The ribbon that marks the page.
        for (int z = -HALF_LONG - RIBBON; z < -HALF_LONG; z++) for (int x = -2; x <= 2; x++) {
            if (z == -HALF_LONG - RIBBON && Math.abs(x) < 2 || z == -HALF_LONG - RIBBON + 1 && x == 0) continue;
            put(level, floor.offset(x, 0, z), Math.abs(x) == 2 ? DARK_RED : RED);
        }
        // The five chairs: four of those who sat in them, and hers in the middle, a little larger than it seemed.
        var row = page.offset(0, 0, HALF_LONG - 5);
        throne(level, row.offset(-12, 0, -2), Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.IRON_BLOCK, Blocks.LIGHT_BLUE_WOOL, 4);
        throne(level, row.offset(-6, 0, 0), Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS, Blocks.GOLD_BLOCK, Blocks.YELLOW_WOOL, 4);
        throne(level, row.offset(6, 0, 0), Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.COPPER_BLOCK, Blocks.ORANGE_WOOL, 4);
        throne(level, row.offset(12, 0, -2), Blocks.PURPUR_BLOCK, Blocks.PURPUR_STAIRS, Blocks.AMETHYST_BLOCK, Blocks.PURPLE_WOOL, 4);
        throne(level, row, Blocks.OAK_PLANKS, Blocks.OAK_STAIRS, Blocks.BOOKSHELF, Blocks.BLUE_WOOL, 5);
        inkwell(level, page.offset(-HALF_WIDE - 9, -4, 14));
        for (int k = 0; k < 14; k++) {
            double angle = k * Math.PI * 2 / 14 + random.nextDouble() * 0.3, far = 48 + random.nextInt(26);
            sheet(level, page.offset((int) (Math.cos(angle) * far), random.nextInt(34) - 10, (int) (Math.sin(angle) * far)), random);
        }
    }

    private static int tear(int z) {
        return (int) Math.round(1.4 + Math.sin(z * 0.9) * 0.9 + Math.sin(z * 2.3 + 1) * 0.8);
    }

    /** What was written: words of ink on the lines, some of them struck through. */
    private static void words(ServerLevel level, BlockPos floor, RandomSource random) {
        for (int z = -HALF_LONG + 3; z < HALF_LONG - 11; z++) {
            if (Math.floorMod(z, 4) != 2) continue;
            for (int x = -HALF_WIDE + 8; x < HALF_WIDE - 5; ) {
                int long_ = 2 + random.nextInt(5);
                boolean struck = random.nextInt(5) == 0, blank = random.nextInt(4) == 0;
                for (int k = 0; k < long_ && x + k < HALF_WIDE - 5; k++) {
                    if (blank) continue;
                    if (random.nextInt(6) > 0) put(level, floor.offset(x + k, 0, z), struck ? LINE : INK);
                    if (random.nextInt(4) == 0) put(level, floor.offset(x + k, 0, z + (random.nextBoolean() ? 1 : -1)), struck ? LINE : INK);
                }
                x += long_ + 2;
            }
        }
    }

    /** A chair that looks south, towards whoever comes, with its back {@code high} blocks up. */
    private static void throne(ServerLevel level, BlockPos seat, Block wood, Block stairs, Block jewel, Block cloth, int high) {
        var step = stairs.defaultBlockState();
        for (int x = -1; x <= 1; x++) {
            put(level, seat.offset(x, 0, 1), wood.defaultBlockState());
            for (int y = 1; y <= high; y++) put(level, seat.offset(x, y, 1), x == 0 && y < high ? cloth.defaultBlockState() : wood.defaultBlockState());
            put(level, seat.offset(x, 0, 0), x == 0 ? step.setValue(StairBlock.FACING, Direction.SOUTH) : wood.defaultBlockState());
        }
        put(level, seat.offset(0, high + 1, 1), jewel.defaultBlockState());
        put(level, seat.offset(-1, high + 1, 1), step.setValue(StairBlock.FACING, Direction.EAST));
        put(level, seat.offset(1, high + 1, 1), step.setValue(StairBlock.FACING, Direction.WEST));
    }

    /** An inkwell as large as a house, with the quill still in it. */
    private static void inkwell(ServerLevel level, BlockPos at) {
        for (int y = 0; y <= 9; y++) {
            double reach = y < 7 ? 5.4 : y == 7 ? 4.2 : 3;
            for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
                double far = Math.hypot(x, z);
                if (far > reach) continue;
                put(level, at.offset(x, y, z), far > reach - 1.2 ? Blocks.TINTED_GLASS.defaultBlockState() : y < 6 ? INK : Blocks.AIR.defaultBlockState());
            }
        }
        for (int k = 0; k < 30; k++) {
            int x = (int) Math.round(-k * 0.42), y = 5 + k, z = (int) Math.round(k * 0.12);
            put(level, at.offset(x, y, z), k < 9 ? Blocks.BONE_BLOCK.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState());
            if (k < 9) continue;
            int wide = (int) Math.round(Math.sin((k - 8) / 22.0 * Math.PI) * 3.4);
            for (int w = -wide; w <= wide; w++) if (w != 0 && (k + Math.abs(w)) % 7 != 0) put(level, at.offset(x, y - Math.abs(w) / 2, z + w), Math.abs(w) == wide ? Blocks.LIGHT_BLUE_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState());
        }
    }

    /** A loose page, standing or lying in the air. */
    private static void sheet(ServerLevel level, BlockPos at, RandomSource random) {
        boolean flat = random.nextInt(3) == 0, across = random.nextBoolean();
        int wide = 4 + random.nextInt(3), high = 6 + random.nextInt(4), lean = random.nextInt(3) - 1;
        for (int a = -wide; a <= wide; a++) for (int b = -high; b <= high; b++) {
            var state = Math.floorMod(b, 3) != 0 || Math.abs(a) >= wide - 1 || Math.abs(b) >= high - 1 ? PAPER : random.nextInt(5) == 0 ? PAPER : random.nextInt(9) == 0 ? LINE : INK;
            int off = flat ? 0 : lean * Math.floorDiv(b, 4);
            put(level, flat ? at.offset(a, 0, b) : across ? at.offset(a, b, off) : at.offset(off, b, a), state);
        }
    }
}
