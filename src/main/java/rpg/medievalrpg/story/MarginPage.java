package rpg.medievalrpg.story;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * A page of the Margin: an illuminated book, open, as large as a plaza. One arrives on the wax seal at the end of its ribbon; on
 * the pages there are a capital, a crown in two halves and what was once written; its vines have outgrown the paper and are
 * now cherry trees. At the far end, before five windows, stand the five chairs, and around float other books, each with its
 * story standing on it. Whoever comes looks to the south: the left of what is drawn is the east.
 */
final class MarginPage {
    static final int FLOOR = 65, HALF_WIDE = 23, HALF_LONG = 30, RIBBON = 26;
    /** Where the platform of the chairs begins, and half its width. */
    private static final int STAGE = 21, STAGE_WIDE = 19;
    private static final Block PAPER = Blocks.SMOOTH_QUARTZ, AGED = Blocks.SMOOTH_SANDSTONE, OLD = Blocks.CUT_SANDSTONE, INK = Blocks.BROWN_TERRACOTTA, FAINT = Blocks.PACKED_MUD, RUBRIC = Blocks.RED_TERRACOTTA,
            GOLD = Blocks.GOLD_BLOCK, BLUE = Blocks.LAPIS_BLOCK, VINE = Blocks.GREEN_TERRACOTTA, LEATHER = Blocks.BLUE_WOOL;

    private static final String[] CROWN = {
            "G.....G.....G",
            "GG...GGG...GG",
            "GGG.GG.GG.GGG",
            "GGGGG.GGGGGGG",
            "GGGGGG.GGGGGG",
            "GRGGB.GGBGGRG",
            "GGGGGG.GGGGGG"};
    private static final String[] CAPITAL = {
            "WWWWWWW",
            "WW...GW",
            "WW.G...",
            "WWWWWG.",
            "WW.G...",
            "WW...GW",
            "WWWWWWW"};
    /** What each window shows: a sword, a coin, a hammer, a star, and in the middle a quill. */
    private static final String[] SWORD = {"..#..", "..#..", "..#..", "..#..", "#####", "..#..", "..#.."}, COIN = {".....", ".###.", "##.##", "#.#.#", "##.##", ".###.", "....."},
            HAMMER = {".....", "####.", "####.", "..#..", "..#..", "..#..", "..#.."}, STAR = {"..#..", "..#..", ".###.", "#####", ".###.", "..#..", "..#.."},
            QUILL = {".....##", "....###", "...####", "...###.", "..###..", "..##...", ".##....", ".#.....", "#......"};

    private MarginPage() {}

    /** Where one stands on arriving: the wax seal at the end of the ribbon. */
    static BlockPos gate(BlockPos page) {
        return page.offset(0, 0, -HALF_LONG - RIBBON + 3);
    }

    /** The seat of the fifth chair, that nobody has used for a long time. */
    static BlockPos chair(BlockPos page) {
        return page.offset(0, 1, HALF_LONG - 5);
    }

    /** Draws from a corner of its own: nothing is told to anybody, for nobody is there yet. */
    private record Pen(ServerLevel level, BlockPos at) {
        Pen move(int x, int y, int z) {
            return new Pen(level, at.offset(x, y, z));
        }

        void put(int x, int y, int z, BlockState state) {
            var pos = at.offset(x, y, z);
            if (level.getBlockState(pos) != state) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        void put(int x, int y, int z, Block block) {
            put(x, y, z, block.defaultBlockState());
        }

        void box(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(x, y, z, block);
        }

        void column(int x, int z, int from, int to, Block block) {
            box(x, from, z, x, to, z, block);
        }
    }

    /** Writes the page, or puts right what is wrong in it. */
    static void write(ServerLevel level, BlockPos page) {
        var random = RandomSource.create(page.asLong());
        var pen = new Pen(level, page);
        paper(pen, random);
        binding(pen);
        ribbon(pen);
        stage(pen);
        garden(pen, random);
        inkwell(pen.move(-HALF_WIDE - 13, -6, 14));
        castle(island(pen.move(-46, 1, 44)), false);
        castle(island(pen.move(46, 1, 44)), true);
        village(island(pen.move(47, -7, -6)));
        sea(island(pen.move(-47, -10, -14)));
        wood(island(pen.move(-34, -5, -50)), random);
        mountain(island(pen.move(34, -2, -50)));
        // The loose pages go up around it all, as if somebody had blown on them.
        for (int k = 0; k < 30; k++) {
            double angle = k * 0.62, far = 64 + k % 3 * 5;
            sheet(pen.move((int) (Math.cos(angle) * far), -22 + k * 3, (int) (Math.sin(angle) * far)), random, k % 2 == 0);
        }
    }

    // ---- the book

    private static void paper(Pen pen, RandomSource random) {
        for (int x = -HALF_WIDE; x <= HALF_WIDE; x++) for (int z = -HALF_LONG; z <= HALF_LONG; z++) {
            int in = Math.min(HALF_WIDE - Math.abs(x), HALF_LONG - Math.abs(z));
            // It is darker the nearer to the edge and to the fold, as all old paper is.
            boolean dark = in < 1 || x == 0 || in < 2 && random.nextInt(3) > 0 || Math.abs(x) == 1 && random.nextInt(2) == 0 || in < 8 && random.nextInt(in + 3) == 0;
            pen.put(x, -1, z, in == 0 && random.nextInt(3) == 0 ? OLD : dark ? AGED : PAPER);
            for (int y = 0; y <= 6; y++) if (in > 5 && z < STAGE - 2) pen.put(x, y, z, y == 5 && Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0
                    ? Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 14) : Blocks.AIR.defaultBlockState());
        }
        words(pen, random);
        border(pen);
        // The capital at the head of the left page.
        for (int x = 0; x < 11; x++) for (int z = 0; z < 11; z++) {
            boolean frame = x == 0 || z == 0 || x == 10 || z == 10;
            char mark = frame || x == 1 || z == 1 || x == 9 || z == 9 ? '.' : CAPITAL[z - 2].charAt(x - 2);
            pen.put(16 - x, -1, 16 - z, frame ? GOLD : mark == 'W' ? PAPER : mark == 'G' ? GOLD : (x + z) % 2 == 0 && (x == 1 || z == 1 || x == 9 || z == 9) ? BLUE : Blocks.RED_CONCRETE);
        }
        // And on the right one, the crown that was split.
        for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            double far = Math.hypot(x, z);
            if (far > 9.3) continue;
            int column = 6 - x, row = 3 - z;
            char mark = column < 0 || column > 12 || row < 0 || row > 6 ? '.' : CROWN[row].charAt(column);
            pen.put(x - 11, -1, z + 5, far > 8.3 ? GOLD : far > 7.4 ? Blocks.RED_CONCRETE : mark == 'G' ? GOLD : mark == 'R' ? Blocks.REDSTONE_BLOCK : mark == 'B' ? Blocks.EMERALD_BLOCK : BLUE);
        }
    }

    /** What was written: lines of ink gone pale, with something in red now and then. */
    private static void words(Pen pen, RandomSource random) {
        for (int side = 1; side >= -1; side -= 2) for (int z = 16; z >= -22; z -= 2) {
            int start = side > 0 ? 16 : -3, end = side > 0 ? 3 : -16;
            for (int x = start; x > end; ) {
                int length = 2 + random.nextInt(4);
                var ink = random.nextInt(9) == 0 ? RUBRIC : random.nextInt(3) == 0 ? INK : FAINT;
                boolean inside = side > 0 ? z > 4 && x > 4 : z > -6 && z < 16;
                for (int k = 0; k < length && x - k > end; k++) if (!(side > 0 ? z > 4 && x - k > 4 : z > -6 && z < 16)) pen.put(x - k, -1, z, ink);
                x -= length + 1;
                // The last line of a paragraph ends early.
                if (!inside && Math.floorMod(z, 10) == 0 && random.nextInt(3) == 0) break;
            }
        }
    }

    /** A vine with flowers between two lines, all around. */
    private static void border(Pen pen) {
        for (int x = -HALF_WIDE; x <= HALF_WIDE; x++) for (int z = -HALF_LONG; z <= HALF_LONG; z++) {
            int dx = HALF_WIDE - Math.abs(x), dz = HALF_LONG - Math.abs(z), in = Math.min(dx, dz);
            if (in == 1) pen.put(x, -1, z, GOLD);
            if (in == 6) pen.put(x, -1, z, BLUE);
            if (in < 2 || in > 5) continue;
            int along = dx <= dz ? z : x;
            double vine = 3.5 + Math.sin(along * 0.52) * 1.3;
            int phase = Math.floorMod(along, 12);
            double flower = Math.hypot(phase - 6, in - 3.5);
            if (flower < 0.8) pen.put(x, -1, z, GOLD);
            else if (flower < 1.7) pen.put(x, -1, z, Math.floorMod(along, 24) < 12 ? Blocks.RED_CONCRETE : Blocks.BLUE_CONCRETE);
            else if (Math.abs(in - vine) < 0.6) pen.put(x, -1, z, VINE);
            else if (phase % 3 == 0 && Math.abs(in - vine) < 1.5) pen.put(x, -1, z, Blocks.LIME_TERRACOTTA);
        }
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            double far = Math.hypot(x, z);
            if (far < 3.7) pen.put(sx * (HALF_WIDE - 4) + x, -1, sz * (HALF_LONG - 4) + z, far > 2.7 ? GOLD : far < 0.5 ? GOLD : x == 0 || z == 0 ? Blocks.RED_CONCRETE : BLUE);
        }
    }

    /** The other pages, seen from the side, and the leather of the cover with its corners of gold. */
    private static void binding(Pen pen) {
        for (int y = -2; y >= -6; y--) for (int x = -HALF_WIDE; x <= HALF_WIDE; x++) for (int z = -HALF_LONG; z <= HALF_LONG; z++) {
            if (HALF_WIDE - Math.abs(x) > 1 && HALF_LONG - Math.abs(z) > 1) continue;
            pen.put(x, y, z, y % 2 == 0 ? Blocks.BIRCH_PLANKS : Math.floorMod(x + z, 7) == 0 ? AGED : PAPER);
        }
        cover(pen.move(0, -7, 0), HALF_WIDE + 2, HALF_LONG + 2, 7);
    }

    private static void cover(Pen pen, int wide, int far, int corner) {
        for (int x = -wide; x <= wide; x++) for (int z = -far; z <= far; z++) {
            int in = wide - Math.abs(x) + far - Math.abs(z);
            pen.put(x, 0, z, in < corner ? GOLD : LEATHER);
        }
    }

    /** The ribbon that marks the page, with candles on piles of books at both sides, and the seal it ends in. */
    private static void ribbon(Pen pen) {
        for (int z = -HALF_LONG - RIBBON + 6; z < -HALF_LONG; z++) for (int x = -2; x <= 2; x++) {
            pen.put(x, -1, z, Math.abs(x) == 2 ? GOLD : Math.floorMod(z, 6) == 0 && x == 0 ? Blocks.YELLOW_WOOL : Blocks.RED_WOOL);
            pen.put(x, -2, z, Blocks.RED_NETHER_BRICKS);
        }
        var seal = pen.move(0, -1, -HALF_LONG - RIBBON + 3);
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
            double angle = Math.atan2(z, x), far = Math.hypot(x, z), edge = 7.1 + Math.sin(angle * 5 + 1) * 0.7;
            if (far > edge) continue;
            boolean star = far < 4.6 && far < 1.9 + 2.7 * Math.pow(Math.abs(Math.cos((angle - Math.PI / 2) * 2.5)), 3);
            seal.put(x, 0, z, far > edge - 1.4 ? Blocks.RED_NETHER_BRICKS : far > 4.7 ? Blocks.RED_CONCRETE : star ? GOLD : Blocks.RED_TERRACOTTA);
            if (far < edge - 1) seal.put(x, -1, z, Blocks.RED_NETHER_BRICKS);
        }
        for (int k = 0; k < 3; k++) for (int side = -1; side <= 1; side += 2) books(pen.move(side * 7, -8 + k % 2, -HALF_LONG - 4 - k * 6), k + (side > 0 ? 3 : 0));
    }

    /** Three books, one on top of the other, and a candle as tall as a person. */
    private static void books(Pen pen, int kind) {
        Block[] covers = {Blocks.RED_WOOL, Blocks.GREEN_WOOL, Blocks.BLUE_WOOL, Blocks.PURPLE_WOOL, Blocks.BROWN_WOOL, Blocks.CYAN_WOOL};
        for (int k = 0; k < 2; k++) {
            var cover = covers[(kind + k * 2) % covers.length];
            int wide = 2 - k % 2, far = 1 + k % 2;
            pen.box(-wide, k * 3, -far, wide, k * 3, far, cover);
            pen.box(-wide, k * 3 + 1, -far, wide, k * 3 + 1, far, PAPER);
            pen.box(-wide, k * 3 + 2, -far, wide, k * 3 + 2, far, cover);
            pen.box(-wide, k * 3 + 1, far, wide, k * 3 + 1, far, cover);
        }
        pen.column(0, 0, 6, 9, Blocks.BONE_BLOCK);
        pen.put(0, 10, 0, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4).setValue(CandleBlock.LIT, true));
    }

    // ---- the chairs

    private static int front(int x) {
        return STAGE + (int) Math.round(x * x / (double) (STAGE_WIDE * STAGE_WIDE) * 4);
    }

    private static void stage(Pen pen) {
        for (int x = -STAGE_WIDE; x <= STAGE_WIDE; x++) {
            int front = front(x);
            pen.put(x, 0, front - 1, Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
            for (int z = front; z <= HALF_LONG; z++) {
                pen.put(x, 0, z, z == front ? GOLD : (x + z) % 4 == 0 ? Blocks.CHISELED_QUARTZ_BLOCK : PAPER);
                if (Math.abs(x) <= 1 && z < HALF_LONG - 5) pen.put(x, 1, z, Blocks.RED_CARPET);
            }
        }
        window(pen.move(0, 1, HALF_LONG), 3, 11, QUILL, Blocks.BLUE_STAINED_GLASS, Blocks.LIGHT_BLUE_STAINED_GLASS);
        window(pen.move(8, 1, HALF_LONG), 2, 8, COIN, Blocks.ORANGE_STAINED_GLASS, Blocks.YELLOW_STAINED_GLASS);
        window(pen.move(-8, 1, HALF_LONG), 2, 8, HAMMER, Blocks.RED_STAINED_GLASS, Blocks.ORANGE_STAINED_GLASS);
        window(pen.move(15, 1, HALF_LONG), 2, 6, SWORD, Blocks.CYAN_STAINED_GLASS, Blocks.WHITE_STAINED_GLASS);
        window(pen.move(-15, 1, HALF_LONG), 2, 6, STAR, Blocks.PURPLE_STAINED_GLASS, Blocks.MAGENTA_STAINED_GLASS);
        for (int side = -1; side <= 1; side += 2) {
            pillar(pen.move(side * 4, 1, HALF_LONG), 15);
            pillar(pen.move(side * 5, 1, HALF_LONG), 12);
            pillar(pen.move(side * 11, 1, HALF_LONG), 11);
            pillar(pen.move(side * 12, 1, HALF_LONG), 9);
            pillar(pen.move(side * 18, 1, HALF_LONG), 9);
        }
        int row = HALF_LONG - 5;
        throne(pen.move(15, 1, row + 1), Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.IRON_BLOCK, Blocks.LIGHT_BLUE_WOOL, 4);
        throne(pen.move(8, 1, row), Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS, GOLD, Blocks.YELLOW_WOOL, 4);
        throne(pen.move(-8, 1, row), Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.WAXED_COPPER_BLOCK, Blocks.ORANGE_WOOL, 4);
        throne(pen.move(-15, 1, row + 1), Blocks.PURPUR_BLOCK, Blocks.PURPUR_STAIRS, Blocks.AMETHYST_BLOCK, Blocks.PURPLE_WOOL, 4);
        var hers = pen.move(0, 1, row);
        throne(hers, Blocks.CHERRY_PLANKS, Blocks.CHERRY_STAIRS, GOLD, Blocks.BLUE_WOOL, 5);
        // Hers has books at both sides, and something has flowered on them in all this time.
        for (int side = -1; side <= 1; side += 2) {
            hers.column(side * 2, 1, 0, 2, Blocks.BOOKSHELF);
            hers.put(side * 2, 3, 1, Blocks.FLOWERING_AZALEA);
            hers.put(side * 3, 0, 1, Blocks.BOOKSHELF);
            hers.put(side * 3, 1, 1, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        }
    }

    /** A pointed window {@code half} blocks to each side of its middle, straight up to {@code high}, with {@code picture} in its glass. */
    private static void window(Pen pen, int half, int high, String[] picture, Block glass, Block light) {
        int top = high + half * 2;
        for (int y = 0; y <= top + 1; y++) {
            int open = y < high ? half : half - (y - high) / 2 - (y == top ? 1 : 0);
            for (int x = -half - 1; x <= half + 1; x++) {
                int across = Math.abs(x);
                if (y >= high && across > open && across <= open + 1 || y == top + 1 && across == 0) pen.put(x, y, 0, Blocks.QUARTZ_BRICKS);
                if (across > open || y > top) continue;
                int column = half - x, row = high - 1 - y;
                boolean drawn = row >= 0 && row < picture.length && column < picture[row].length() && picture[row].charAt(column) == '#';
                pen.put(x, y, 0, drawn ? light : (across + y) % 5 == 0 ? light == Blocks.WHITE_STAINED_GLASS ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.WHITE_STAINED_GLASS : glass);
            }
        }
        pen.put(0, top + 2, 0, GOLD);
        pen.put(0, top + 3, 0, Blocks.LIGHTNING_ROD);
        // Light behind it, so that the glass shines.
        pen.put(0, high / 2, 1, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15));
    }

    private static void pillar(Pen pen, int high) {
        pen.put(0, 0, 0, Blocks.CHISELED_QUARTZ_BLOCK);
        pen.column(0, 0, 1, high - 1, Blocks.QUARTZ_PILLAR);
        pen.put(0, high, 0, Blocks.CHISELED_QUARTZ_BLOCK);
        pen.put(0, high + 1, 0, Blocks.QUARTZ_SLAB);
        pen.put(0, 4, -1, Blocks.QUARTZ_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        pen.put(0, 3, -1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    /** A chair that looks at whoever comes, with its back {@code high} blocks up. */
    private static void throne(Pen pen, Block wood, Block stairs, Block jewel, Block cloth, int high) {
        var step = stairs.defaultBlockState();
        for (int x = -1; x <= 1; x++) {
            pen.put(x, 0, 1, wood);
            for (int y = 1; y <= high; y++) pen.put(x, y, 1, x == 0 && y < high ? cloth : wood);
            pen.put(x, 0, 0, x == 0 ? step.setValue(StairBlock.FACING, Direction.SOUTH) : wood.defaultBlockState());
            if (x != 0) pen.put(x, 1, 0, step.setValue(StairBlock.FACING, Direction.SOUTH));
        }
        pen.put(0, high, 1, jewel);
        pen.put(0, high + 1, 1, wood);
        pen.put(0, high + 2, 1, jewel);
        pen.put(-1, high + 1, 1, step.setValue(StairBlock.FACING, Direction.EAST));
        pen.put(1, high + 1, 1, step.setValue(StairBlock.FACING, Direction.WEST));
    }

    // ---- what grows on it

    /** In the corners the vines are not drawn any more: there is moss, there are flowers and there are trees. */
    private static void garden(Pen pen, RandomSource random) {
        int[][] beds = {{-20, -26, 6}, {20, -26, 6}, {-22, 8, 4}, {22, -2, 4}, {-21, 26, 4}, {21, 26, 4}};
        for (var bed : beds) {
            for (int x = -bed[2]; x <= bed[2]; x++) for (int z = -bed[2]; z <= bed[2]; z++) {
                int px = bed[0] + x, pz = bed[1] + z;
                if (Math.abs(px) > HALF_WIDE || Math.abs(pz) > HALF_LONG || Math.abs(px) < 17 || Math.hypot(x, z) > bed[2] - 0.4 + random.nextDouble() * 1.2) continue;
                pen.put(px, -1, pz, Blocks.MOSS_BLOCK);
                int what = random.nextInt(14);
                var grown = what < 6 ? Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + random.nextInt(4)) : (switch (what) {
                    case 6 -> Blocks.LILY_OF_THE_VALLEY;
                    case 7 -> Blocks.CORNFLOWER;
                    case 8 -> Blocks.RED_TULIP;
                    case 9 -> Blocks.AZURE_BLUET;
                    case 10 -> Blocks.ALLIUM;
                    case 11 -> Blocks.FLOWERING_AZALEA;
                    default -> Blocks.AIR;
                }).defaultBlockState();
                pen.put(px, 0, pz, grown);
            }
        }
        cherry(pen.move(-21, 0, -27), 6, 4.2, random);
        cherry(pen.move(21, 0, -27), 7, 4.6, random);
        cherry(pen.move(-22, 0, 8), 5, 3.4, random);
        cherry(pen.move(22, 0, -2), 5, 3.6, random);
    }

    private static void cherry(Pen pen, int high, double reach, RandomSource random) {
        tree(pen, high, reach, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, random);
        int side = random.nextBoolean() ? 1 : -1;
        for (int k = 1; k <= 2; k++) pen.put(side * k, high - 3 + k, 0, Blocks.CHERRY_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, k == 1 ? Direction.Axis.X : Direction.Axis.Y));
    }

    private static void tree(Pen pen, int high, double reach, Block log, Block leaves, RandomSource random) {
        var leaf = leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        int most = (int) Math.ceil(reach);
        for (int x = -most; x <= most; x++) for (int z = -most; z <= most; z++) for (int y = -most; y <= most; y++) {
            double far = Math.sqrt(x * x + z * z + y * y * 2.6);
            if (far < reach - 0.7 || far < reach && random.nextInt(3) > 0) pen.put(x, high + y, z, leaf);
        }
        pen.column(0, 0, 0, high, log);
    }

    // ---- the other books

    /** Another book, open in the air. What stands on it is drawn from its middle, on its pages. */
    private static Pen island(Pen pen) {
        cover(pen.move(0, -4, 0), 12, 9, 4);
        for (int x = -11; x <= 11; x++) for (int z = -8; z <= 8; z++) {
            // Both pages rise a little before the fold.
            int rise = Math.abs(x) > 1 && Math.abs(x) < 6 ? 0 : -1;
            for (int y = -3; y <= -1; y++) pen.put(x, y, z, y == -2 ? Blocks.BIRCH_PLANKS : Math.abs(x) == 11 || Math.abs(z) == 8 ? AGED : PAPER);
            if (rise == 0 && Math.abs(z) == 8) pen.put(x, 0, z, Blocks.QUARTZ_SLAB);
            if (Math.abs(z) == 7 && Math.abs(x) > 1 && Math.abs(x) < 10) pen.put(x, -1, z, Math.floorMod(x, 4) == 0 ? PAPER : FAINT);
        }
        return pen;
    }

    private static void tower(Pen pen, double reach, int high, Block wall, Block roof) {
        int most = (int) Math.ceil(reach + 1);
        for (int x = -most; x <= most; x++) for (int z = -most; z <= most; z++) {
            double far = Math.hypot(x, z);
            if (far <= reach) for (int y = 0; y < high; y++) if (far > reach - 1.1) pen.put(x, y, z, y % 4 == 2 && (x == 0 || z == 0) ? Blocks.GLOWSTONE : wall);
            for (int y = 0; y <= reach * 2 + 2; y++) if (far <= reach + 0.8 - y * 0.5) pen.put(x, high + y, z, roof);
        }
        pen.put(0, high + (int) (reach * 2 + 2), 0, GOLD);
    }

    /** The tower of the king, white and blue, or that of his brother, black and red. */
    private static void castle(Pen pen, boolean dark) {
        var wall = dark ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.QUARTZ_BRICKS;
        var roof = dark ? Blocks.RED_NETHER_BRICKS : Blocks.LAPIS_BLOCK;
        for (int x = -8; x <= 8; x++) for (int z = -5; z <= 5; z++) {
            if (Math.abs(x) != 8 && Math.abs(z) != 5) continue;
            pen.column(x, z, 0, 3, wall);
            if ((x + z) % 2 == 0) pen.put(x, 4, z, wall);
        }
        for (int x = -8; x <= 8; x += 16) for (int z = -5; z <= 5; z += 10) tower(pen.move(x, 0, z), 1.5, 7, wall, roof);
        tower(pen, 3.3, 15, wall, roof);
        tower(pen.move(5, 0, 2), 1.5, 10, wall, roof);
        tower(pen.move(-4, 0, -2), 1.5, 9, wall, roof);
        for (int y = 0; y < 3; y++) for (int x = -1; x <= 1; x++) if (y < 2 || x == 0) pen.put(x, y, -5, Blocks.DARK_OAK_PLANKS);
        for (int side = -1; side <= 1; side += 2) pen.put(side * 3, 4, -5, Blocks.LANTERN);
    }

    private static void house(Pen pen, int wide, int far, int high, Block wall, Block roof) {
        for (int x = -wide; x <= wide; x++) for (int z = -far; z <= far; z++) for (int y = 0; y < high; y++) {
            boolean corner = Math.abs(x) == wide && Math.abs(z) == far;
            if (Math.abs(x) == wide || Math.abs(z) == far) pen.put(x, y, z, corner ? Blocks.STRIPPED_OAK_LOG : y == 1 && (x + z) % 2 == 0 ? Blocks.YELLOW_STAINED_GLASS : wall);
            else if (y == 0) pen.put(x, y, z, Blocks.GLOWSTONE);
        }
        for (int k = 0; k <= wide + 1; k++) for (int z = -far - 1; z <= far + 1; z++) for (int side = -1; side <= 1; side += 2) {
            var state = roof.defaultBlockState();
            pen.put(side * (wide + 1 - k), high - 1 + k, z, k > wide ? Blocks.SPRUCE_PLANKS.defaultBlockState() : state.setValue(StairBlock.FACING, side > 0 ? Direction.WEST : Direction.EAST));
            if (Math.abs(z) == far) for (int x = 0; x < wide + 1 - k; x++) pen.put(side * x, high - 1 + k, z, wall);
        }
        pen.put(0, 0, -far, Blocks.SPRUCE_PLANKS);
        pen.put(0, 1, -far, Blocks.SPRUCE_PLANKS);
    }

    /** A village with its bakery, where somebody buys bread twice. */
    private static void village(Pen pen) {
        pen.box(-9, -1, -5, 9, -1, 5, Blocks.MOSS_BLOCK);
        pen.box(-9, -1, 0, 9, -1, 1, Blocks.DIRT_PATH);
        house(pen.move(-5, 0, 4), 2, 2, 3, Blocks.WHITE_TERRACOTTA, Blocks.BRICK_STAIRS);
        house(pen.move(5, 0, 4), 3, 2, 4, Blocks.WHITE_TERRACOTTA, Blocks.DARK_OAK_STAIRS);
        house(pen.move(7, 0, -4), 2, 1, 3, Blocks.OAK_PLANKS, Blocks.BRICK_STAIRS);
        pen.column(-7, 4, 3, 7, Blocks.BRICKS);
        pen.put(-7, 8, 4, Blocks.CAMPFIRE);
        pen.box(-8, -1, -5, -4, -1, -2, Blocks.FARMLAND);
        pen.box(-8, 0, -5, -4, 0, -2, Blocks.HAY_BLOCK);
        pen.box(-7, 0, -4, -5, 0, -3, Blocks.AIR);
        pen.put(1, 0, -3, Blocks.COBBLESTONE_WALL);
        pen.put(1, 1, -3, Blocks.LANTERN);
        tree(pen.move(0, 0, 5), 4, 2.6, Blocks.OAK_LOG, Blocks.OAK_LEAVES, RandomSource.create(3));
    }

    /** A sea of glass with a ship on it. */
    private static void sea(Pen pen) {
        for (int x = -10; x <= 10; x++) for (int z = -7; z <= 7; z++) {
            double wave = Math.sin(x * 0.7 + z * 0.3) + Math.sin(z * 0.9);
            pen.put(x, -1, z, wave > 0.6 ? Blocks.LIGHT_BLUE_CONCRETE : Blocks.BLUE_CONCRETE);
            if (wave > 1.1) pen.put(x, 0, z, wave > 1.6 ? Blocks.WHITE_STAINED_GLASS : Blocks.LIGHT_BLUE_STAINED_GLASS);
        }
        for (int x = -6; x <= 6; x++) for (int y = 0; y <= 2; y++) {
            int half = Math.min(2, (7 - Math.abs(x)) / 2 + y / 2);
            for (int z = -half; z <= half; z++) if (y == 1 || Math.abs(z) == half || y == 0 && half > 0) pen.put(x, y, z, y == 2 ? Blocks.STRIPPED_SPRUCE_WOOD : Blocks.DARK_OAK_PLANKS);
        }
        pen.box(-6, 3, -1, -4, 3, 1, Blocks.DARK_OAK_PLANKS);
        pen.put(-6, 4, 0, Blocks.LANTERN);
        for (int mast = -2; mast <= 3; mast += 5) {
            int top = mast < 0 ? 13 : 11;
            pen.column(mast, 0, 2, top, Blocks.SPRUCE_LOG);
            for (int y = 4; y < top; y++) {
                int half = 1 + (top - y) / 3;
                for (int z = -half; z <= half; z++) pen.put(mast + (y % 5 == 0 ? 1 : 2), y, z, y % 5 == 0 ? Blocks.SPRUCE_PLANKS : y % 5 == 2 ? Blocks.RED_WOOL : Blocks.WHITE_WOOL);
            }
            pen.put(mast + 1, top, 0, Blocks.RED_WOOL);
        }
    }

    private static void wood(Pen pen, RandomSource random) {
        pen.box(-10, -1, -6, 10, -1, 6, Blocks.MOSS_BLOCK);
        for (int z = -6; z <= 6; z++) for (int x = 0; x <= 1; x++) pen.put(x + (int) Math.round(Math.sin(z * 0.6) * 2), -1, z, Blocks.LIGHT_BLUE_CONCRETE);
        tree(pen.move(-7, 0, 2), 6, 3.4, Blocks.OAK_LOG, Blocks.OAK_LEAVES, random);
        tree(pen.move(7, 0, -2), 7, 3.6, Blocks.BIRCH_LOG, Blocks.FLOWERING_AZALEA_LEAVES, random);
        tree(pen.move(-5, 0, -4), 4, 2.6, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, random);
        tree(pen.move(5, 0, 4), 5, 3, Blocks.OAK_LOG, Blocks.AZALEA_LEAVES, random);
        for (int k = 0; k < 24; k++) {
            int x = random.nextInt(19) - 9, z = random.nextInt(11) - 5;
            if (pen.level.isEmptyBlock(pen.at.offset(x, 0, z)) && pen.level.getBlockState(pen.at.offset(x, -1, z)).is(Blocks.MOSS_BLOCK)) pen.put(x, 0, z, random.nextBoolean() ? Blocks.POPPY : Blocks.OXEYE_DAISY);
        }
    }

    private static void mountain(Pen pen) {
        int[][] tops = {{-3, 1, 13}, {4, -1, 10}, {7, 3, 6}, {-7, -2, 7}};
        for (int x = -10; x <= 10; x++) for (int z = -7; z <= 7; z++) {
            double high = 0;
            for (var top : tops) high = Math.max(high, top[2] - Math.hypot(x - top[0], (z - top[1]) * 1.3) * 1.75 + Math.sin(x * 1.7 + z * 2.3) * 0.6);
            for (int y = -1; y < high; y++) pen.put(x, y, z, y > 7 ? Blocks.SNOW_BLOCK : y > 5 && (x + z + y) % 3 != 0 ? Blocks.SNOW_BLOCK : y > 2 ? Blocks.STONE : (x * 3 + z) % 4 == 0 ? Blocks.STONE : Blocks.MOSS_BLOCK);
            if (high < 1) pen.put(x, -1, z, Blocks.MOSS_BLOCK);
        }
        for (var at : new int[][] {{0, -6}, {-9, 4}, {9, -5}, {2, 6}}) {
            for (int y = 0; y < 5; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (y > 0 && Math.abs(x) + Math.abs(z) <= (5 - y) / 2) pen.put(at[0] + x, y, at[1] + z, Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
            pen.column(at[0], at[1], 0, 3, Blocks.SPRUCE_LOG);
        }
    }

    // ---- ink and loose pages

    /** An inkwell as large as a house, with a rim of gold and the quill still in it. */
    private static void inkwell(Pen pen) {
        for (int y = 0; y <= 10; y++) {
            double reach = y == 0 ? 4.6 : y < 7 ? 5.6 : y == 7 ? 4.6 : y < 10 ? 3.3 : 4.2;
            for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
                double far = Math.hypot(x, z);
                if (far > reach || y > 8 && far < reach - 1.4) continue;
                pen.put(x, y, z, y == 0 || y == 7 || y == 10 ? GOLD : far > reach - 1.2 ? Blocks.BLUE_STAINED_GLASS : y < 6 ? Blocks.BLUE_CONCRETE : Blocks.AIR);
            }
        }
        for (int k = 0; k < 36; k++) {
            int x = (int) Math.round(-k * 0.2 - k * k * 0.011), y = 5 + k, z = (int) Math.round(k * 0.16);
            pen.put(x, y, z, k < 9 ? GOLD : Blocks.QUARTZ_BLOCK);
            pen.put(x, y, z + 1, k < 9 ? Blocks.AIR : Blocks.QUARTZ_BLOCK);
            if (k < 10) continue;
            int wide = (int) Math.round(Math.pow(Math.sin((k - 9) / 28.0 * Math.PI), 0.7) * 4.4);
            for (int w = 1; w <= wide; w++) if ((k * 2 + w) % 11 != 0) for (int side = -1; side <= 1; side += 2) {
                pen.put(x, y - w / 2, side > 0 ? z + 1 + w : z - w, w == wide ? BLUE : w == wide - 1 ? Blocks.LIGHT_BLUE_WOOL : Blocks.WHITE_WOOL);
            }
        }
    }

    /** A loose page that bends in the wind. */
    private static void sheet(Pen pen, RandomSource random, boolean across) {
        int bend = random.nextBoolean() ? 1 : -1;
        for (int a = -4; a <= 4; a++) for (int b = -6; b <= 6; b++) {
            var block = Math.floorMod(b, 2) != 0 || Math.abs(a) == 4 || Math.abs(b) == 6 || random.nextInt(5) == 0 ? Math.abs(b) == 6 || Math.abs(a) == 4 && b % 3 == 0 ? AGED : PAPER : random.nextInt(8) == 0 ? RUBRIC : FAINT;
            int off = bend * (int) Math.round(b * b / 14.0);
            pen.put(across ? a : off, b, across ? off : a, block);
        }
    }
}
