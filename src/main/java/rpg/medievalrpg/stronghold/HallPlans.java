package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import rpg.medievalrpg.block.GuildBoardBlock;
import rpg.medievalrpg.registry.ModBlocks;
import rpg.medievalrpg.stronghold.Blueprint.Brush;
import rpg.medievalrpg.stronghold.GuildHalls.Guild;

import java.util.List;

/**
 * The halls of the guilds and what is under them. Above, a house with a great room, galleries with beds and the tools of
 * its trade. Below, the same way in all four: a landing, three passages with traps, three rooms that must be won, and at the
 * bottom the altar where the founder is called. What the walls are made of, who fights in the rooms and what the traps
 * throw is of each guild. The way back is short: a door that only opens from the inside.
 */
final class HallPlans {
    static final int PAD = 24, SLOPE = 9;
    /** The floor of the rooms, that of the altar and the inner radius of its hall. */
    private static final int ROOMS = -9, DEEP = -24, HALL = 12;

    /** The make of a hall, over and under the ground. */
    private record Style(Brush wall, Brush upper, Block frame, Block roof, Block roofFull, Brush floor, Block planks, Block fence, Block glass, Block banner, Block carpet,
                         Brush deepWall, Brush deepFloor, Block pillar, BlockState light, Block step, Block pit, String trap, List<List<String>> foes) {}

    private final Blueprint b;
    private final Buildings works;
    private final Guild guild;
    private final Style style;

    private HallPlans(Guild guild, long seed) {
        this.guild = guild;
        b = new Blueprint(PAD, SLOPE, seed);
        works = new Buildings(b);
        style = switch (guild) {
            case ADVENTURERS -> new Style(b.mix(Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS), Blueprint.of(Blocks.WHITE_TERRACOTTA), Blocks.DARK_OAK_LOG,
                    Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_PLANKS, Blueprint.of(Blocks.SPRUCE_PLANKS), Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.GLASS_PANE, Blocks.RED_WALL_BANNER, Blocks.RED_CARPET,
                    b.mix(Blocks.TUFF_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.POLISHED_TUFF), b.mix(Blocks.POLISHED_TUFF, Blocks.TUFF_BRICKS, Blocks.POLISHED_ANDESITE), Blocks.CHISELED_TUFF_BRICKS,
                    Buildings.lantern(false, false), Blocks.TUFF_BRICK_STAIRS, Blocks.POINTED_DRIPSTONE, "trap_arrows",
                    List.of(List.of("zombie", "husk"), List.of("skeleton", "stray"), List.of("vindicator", "spider")));
            case MERCHANTS -> new Style(b.mix(Blocks.MUD_BRICKS, Blocks.BRICKS, Blocks.PACKED_MUD), Blueprint.of(Blocks.YELLOW_TERRACOTTA), Blocks.STRIPPED_ACACIA_LOG,
                    Blocks.WAXED_EXPOSED_CUT_COPPER_STAIRS, Blocks.WAXED_EXPOSED_CUT_COPPER, Blueprint.of(Blocks.BIRCH_PLANKS), Blocks.BIRCH_PLANKS, Blocks.BIRCH_FENCE, Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.YELLOW_WALL_BANNER, Blocks.CYAN_CARPET,
                    b.mix(Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.SPRUCE_PLANKS, Blocks.BRICKS), b.mix(Blocks.SPRUCE_PLANKS, Blocks.PACKED_MUD, Blocks.COARSE_DIRT), Blocks.STRIPPED_SPRUCE_LOG,
                    Buildings.lantern(false, false), Blocks.MUD_BRICK_STAIRS, Blocks.COBWEB, "trap_poison",
                    List.of(List.of("cave_spider", "slime"), List.of("bogged", "husk"), List.of("vindicator", "witch")));
            case SMITHS -> new Style(b.mix(Blocks.DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE, Blocks.CRACKED_DEEPSLATE_BRICKS), b.mix(Blocks.BRICKS, Blocks.GRANITE), Blocks.SPRUCE_LOG,
                    Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, b.mix(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES), Blocks.SPRUCE_PLANKS, Blocks.DEEPSLATE_BRICK_WALL, Blocks.IRON_BARS, Blocks.ORANGE_WALL_BANNER, Blocks.GRAY_CARPET,
                    b.mix(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE), b.mix(Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS), Blocks.CHISELED_POLISHED_BLACKSTONE,
                    Blocks.SHROOMLIGHT.defaultBlockState(), Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.MAGMA_BLOCK, "trap_fire",
                    List.of(List.of("magma_cube", "husk"), List.of("blaze"), List.of("wither_skeleton", "blaze")));
            case MAGES -> new Style(b.mix(Blocks.CALCITE, Blocks.POLISHED_DIORITE, Blocks.SMOOTH_QUARTZ), Blueprint.of(Blocks.PURPUR_BLOCK), Blocks.QUARTZ_PILLAR,
                    Blocks.DARK_PRISMARINE_STAIRS, Blocks.DARK_PRISMARINE, b.mix(Blocks.POLISHED_DIORITE, Blocks.SMOOTH_QUARTZ), Blocks.CHERRY_PLANKS, Blocks.CHERRY_FENCE, Blocks.PURPLE_STAINED_GLASS_PANE, Blocks.PURPLE_WALL_BANNER, Blocks.PURPLE_CARPET,
                    b.mix(Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.AMETHYST_BLOCK), b.mix(Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE), Blocks.PURPUR_PILLAR,
                    Buildings.lantern(true, false), Blocks.DEEPSLATE_TILE_STAIRS, Blocks.POWDER_SNOW, "trap_wind",
                    List.of(List.of("stray", "bogged"), List.of("witch", "zombie"), List.of("breeze")));
        };
    }

    static Blueprint draw(Guild guild, long seed) {
        var plans = new HallPlans(guild, seed);
        plans.yard();
        plans.house();
        plans.trade();
        plans.under();
        return plans.b;
    }

    // Neither silverfish nor endermites fight in the rooms: they do not come out with a player within five blocks.

    // ---- over the ground

    private void yard() {
        b.band(0, PAD + 0.01, 0, 0, Blueprint.of(Blocks.GRASS_BLOCK));
        var road = b.mix(Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.DIRT_PATH);
        b.fill(-2, 0, 12, 2, 0, PAD, road);
        b.walls(-12, 0, -13, 12, 0, 13, road);
        b.walls(-11, 0, -12, 11, 0, 12, road);
        for (int x = -2; x <= 2; x++) for (int z = PAD + 1; z <= b.reach(); z++) if (b.noise(x, 3, z) > (z - PAD) / (double) SLOPE * 0.7) b.ground(x, z, road.at(x, 0, z));
        for (int z = 14; z <= 22; z += 4) for (int x : new int[] {-4, 4}) {
            b.put(x, 1, z, style.fence);
            b.put(x, 2, z, style.fence);
            b.put(x, 3, z, Buildings.lantern(false, false));
        }
        // A low hedge around, open to the road.
        for (int x = -PAD; x <= PAD; x++) for (int z = -PAD; z <= PAD; z++) {
            double far = Blueprint.octagon(x, z);
            if (far < PAD - 1 || far >= PAD || z > 0 && Math.abs(x) < 5) continue;
            b.put(x, 1, z, b.noise(x, 1, z) < 0.75 ? Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true) : Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true));
        }
    }

    private void house() {
        var frame = Blueprint.of(style.frame);
        b.fill(-10, 0, -11, 10, 0, 11, style.floor);
        b.walls(-10, 1, -11, 10, 5, 11, style.wall);
        b.walls(-10, 6, -11, 10, 9, 11, style.upper);
        b.walls(-10, 6, -11, 10, 6, 11, Blueprint.of(style.planks));
        b.gable(-10, -11, 10, 11, 10, false, style.roof, Blueprint.of(style.roofFull), style.upper);
        for (int x = -10; x <= 10; x += 5) for (int z : new int[] {-11, 11}) b.fill(x, 1, z, x, 9, z, frame);
        for (int z = -11; z <= 11; z += 11) for (int x : new int[] {-10, 10}) b.fill(x, 1, z, x, 9, z, frame);
        for (int z : new int[] {-6, 6}) for (int x : new int[] {-10, 10}) b.fill(x, 1, z, x, 9, z, frame);
        // Windows, below and above.
        for (int side : new int[] {-10, 10}) for (int z : new int[] {-9, -3, 3, 9}) {
            b.fill(side, 2, z - 1, side, 3, z, Blueprint.of(style.glass));
            b.fill(side, 7, z - 1, side, 8, z, Blueprint.of(style.glass));
        }
        for (int end : new int[] {-11, 11}) for (int x : new int[] {-8, 7}) {
            b.fill(x, 2, end, x + 1, 3, end, Blueprint.of(style.glass));
            b.fill(x, 7, end, x + 1, 8, end, Blueprint.of(style.glass));
        }
        b.disc(0, 11, 0, 12, 12, Blueprint.of(style.glass));
        b.fill(-2, 8, 11, 2, 9, 11, Blueprint.of(style.glass));
        // The gate, under a small roof with the banners of the guild.
        b.fill(-1, 1, 11, 1, 3, 11, Blueprint.AIR);
        b.fill(-2, 1, 11, -2, 4, 11, frame);
        b.fill(2, 1, 11, 2, 4, 11, frame);
        for (int x = -3; x <= 3; x++) b.put(x, 5, 12, Blueprint.stairs(style.roof, Direction.NORTH));
        for (int x : new int[] {-4, 4}) {
            banner(x, 4, 12, Direction.SOUTH);
            b.put(x < 0 ? -3 : 3, 1, 12, style.fence);
            b.put(x < 0 ? -3 : 3, 2, 12, Buildings.lantern(false, false));
        }
        // The galleries, on columns, and what joins them at the back.
        for (int side : new int[] {-1, 1}) {
            b.fill(side * 5, 6, -10, side * 9, 6, 10, Blueprint.of(style.planks));
            for (int z = -10; z <= 10; z += 5) b.fill(side * 5, 1, z, side * 5, 9, z, frame);
            for (int z = -10; z <= 10; z++) if (z % 5 != 0 && z > -7) b.put(side * 5, 7, z, style.fence);
        }
        b.fill(-4, 6, -10, 4, 6, -7, Blueprint.of(style.planks));
        for (int x = -4; x <= 4; x++) b.put(x, 7, -7, style.fence);
        for (int side : new int[] {-1, 1}) b.fill(side * 5, 7, -9, side * 5, 9, -8, Blueprint.AIR);
        for (int k = 0; k < 6; k++) for (int x = -9; x <= -8; x++) {
            b.put(x, 1 + k, -8 + k, Blueprint.stairs(stairsOf(style.planks), Direction.SOUTH));
            if (k > 0) b.fill(x, 1, -8 + k, x, k, -8 + k, Blueprint.of(style.planks));
            for (int h = 2 + k; h <= 6 + k && h <= 9; h++) b.put(x, h, -8 + k, Blocks.AIR);
        }
        for (int z = -8; z <= -4; z++) b.put(-7, 7, z, style.fence);
        // Beams of the roof with lamps.
        for (int z = -5; z <= 10; z += 5) {
            b.fill(-9, 10, z, 9, 10, z, Blueprint.of(Buildings.log(style.frame, Direction.Axis.X)));
            for (int x : new int[] {-3, 3}) {
                b.put(x, 9, z, Buildings.chain(Direction.Axis.Y));
                b.put(x, 8, z, Buildings.lantern(false, true));
            }
        }
        for (int side : new int[] {-1, 1}) for (int z : new int[] {-3, 7}) b.put(side * 7, 5, z, Buildings.lantern(false, true));
        b.put(0, 5, -9, Buildings.lantern(false, true));
        // Beds for those who come from far away.
        for (int z = -1; z <= 8; z += 3) for (int side : new int[] {-1, 1}) bed(side * 8, 7, z, side > 0 ? Direction.EAST : Direction.WEST);
        for (int side : new int[] {-1, 1}) {
            b.chest(side * 9, 7, 10, side > 0 ? Direction.WEST : Direction.EAST, "hall/lodgings");
            b.put(side * 7, 7, 10, Buildings.lantern(false, false));
        }
        // The board, that tells what is under the floor, and the way there.
        // StrongholdPreview draws the plans without the blocks of the mod.
        if (ModBlocks.GUILD_BOARD.isBound()) for (int column = 0; column < GuildBoardBlock.WIDTH; column++) for (int row = 0; row < GuildBoardBlock.HEIGHT; row++) {
            b.put(-1 + column, 2 + row, -10, ModBlocks.GUILD_BOARD.get().defaultBlockState().setValue(GuildBoardBlock.FACING, Direction.SOUTH).setValue(GuildBoardBlock.COLUMN, column).setValue(GuildBoardBlock.ROW, row));
        }
        for (int x : new int[] {-3, 3}) banner(x, 4, -10, Direction.SOUTH);
        b.fill(-2, 1, -8, 2, 1, -8, Blueprint.of(style.carpet));
        for (int z = 3; z <= 10; z++) b.fill(-1, 1, z, 1, 1, z, Blueprint.of(style.carpet));
    }

    /** What each guild has in its house and around it. */
    private void trade() {
        switch (guild) {
            case ADVENTURERS -> {
                for (int z : new int[] {0, 5}) table(-7, z);
                b.barrel(-9, 1, 9, "pantry");
                b.barrel(-8, 1, 9, "pantry");
                b.put(-6, 1, 9, Blocks.CAULDRON);
                for (int z : new int[] {-8, -5, 2, 5}) b.put(9, 2, z, Blocks.TARGET);
                for (int z : new int[] {-8, -5, 2, 5}) b.put(9, 1, z, Blocks.HAY_BLOCK);
                b.put(9, 1, -1, Buildings.facing(Blocks.GRINDSTONE, Direction.WEST).setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
                b.put(9, 1, 8, Blocks.SMITHING_TABLE);
                b.put(9, 1, 9, Blocks.FLETCHING_TABLE);
                tower(14, -13, 2, 15);
                // The ring where the young ones fight.
                b.tube(-17, 0, 4, 1, 1, 1, Blueprint.of(Blocks.SPRUCE_FENCE));
                b.disc(-17, 0, 3, 0, 0, b.mix(Blocks.SAND, Blocks.COARSE_DIRT));
                b.fill(-13, 1, -1, -13, 1, 1, Blueprint.AIR);
                b.put(-17, 1, 0, Blocks.HAY_BLOCK);
                b.put(-17, 2, 0, Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
                for (int z : new int[] {-4, 0, 4}) {
                    b.put(20, 1, z, Blocks.HAY_BLOCK);
                    b.put(20, 2, z, Blocks.TARGET);
                }
            }
            case MERCHANTS -> {
                for (int side : new int[] {-1, 1}) for (int z = 0; z <= 9; z += 3) {
                    b.put(side * 9, 1, z, Blocks.BARREL);
                    b.put(side * 9, 2, z, z % 2 == 0 ? Blocks.BARREL : Blocks.DECORATED_POT);
                    b.put(side * 9, 1, z + 1, z % 2 == 0 ? Blocks.HAY_BLOCK : Blocks.BARREL);
                }
                b.put(6, 1, -9, Blocks.CARTOGRAPHY_TABLE);
                b.put(7, 1, -9, Buildings.facing(Blocks.LOOM, Direction.SOUTH));
                b.put(9, 1, -5, Blocks.GOLD_BLOCK);
                b.put(9, 1, -7, Buildings.facing(Blocks.LECTERN, Direction.WEST));
                b.barrel(8, 1, -9, "pantry");
                table(7, -3);
                var wools = new Block[] {Blocks.RED_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.LIME_WOOL, Blocks.ORANGE_WOOL};
                int k = 0;
                for (int x : new int[] {-16, 16}) for (int z : new int[] {-5, 5}) stall(x, z, wools[k++]);
                tower(14, -13, 2, 10);
            }
            case SMITHS -> {
                for (int z : new int[] {-1, 4}) {
                    b.put(-7, 1, z, Buildings.facing(Blocks.ANVIL, Direction.NORTH));
                    b.put(-9, 1, z, Buildings.facing(Blocks.BLAST_FURNACE, Direction.EAST));
                    b.put(-9, 1, z + 1, Blocks.LAVA_CAULDRON);
                    b.put(-9, 1, z + 2, Buildings.facing(Blocks.BLAST_FURNACE, Direction.EAST));
                }
                b.put(9, 1, -9, Blocks.SMITHING_TABLE);
                b.put(9, 1, -7, Buildings.facing(Blocks.STONECUTTER, Direction.WEST));
                b.put(9, 1, -5, Buildings.facing(Blocks.GRINDSTONE, Direction.WEST).setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
                for (int z : new int[] {0, 2, 4}) b.put(9, 1, z, z == 2 ? Blocks.RAW_COPPER_BLOCK : Blocks.RAW_IRON_BLOCK);
                b.put(9, 2, 2, Blocks.RAW_IRON_BLOCK);
                b.barrel(9, 1, 7, "smithy");
                b.barrel(9, 1, 8, "pantry");
                works.smithy(-17, 3);
                for (int z : new int[] {-6, 6}) {
                    b.fill(11, 1, z - 1, 13, 20, z + 1, b.mix(Blocks.BRICKS, Blocks.DEEPSLATE_BRICKS));
                    b.fill(12, 19, z, 12, 20, z, Blueprint.AIR);
                    b.put(12, 18, z, Blocks.HAY_BLOCK);
                    b.put(12, 19, z, Blocks.CAMPFIRE);
                }
                works.boulderPile(16, 0, 1.8);
            }
            case MAGES -> {
                for (int side : new int[] {-1, 1}) for (int z = 0; z <= 9; z++) if (z % 5 != 4) b.fill(side * 9, 1, z, side * 9, 3, z, Blueprint.of(z % 3 == 0 ? Blocks.CHISELED_BOOKSHELF : Blocks.BOOKSHELF));
                b.put(7, 1, -6, Blocks.ENCHANTING_TABLE);
                b.fill(9, 1, -8, 9, 2, -4, Blueprint.of(Blocks.BOOKSHELF));
                b.put(7, 1, 4, Buildings.facing(Blocks.LECTERN, Direction.WEST));
                b.put(-7, 1, 5, Blocks.BREWING_STAND);
                b.put(-7, 1, 3, Blocks.CAULDRON);
                b.barrel(-6, 1, 10, "pantry");
                tower(15, -12, 4, 17);
                for (int[] at : new int[][] {{-17, -6}, {-18, 5}, {17, 5}}) {
                    b.beam(at[0], 1, at[1], at[0] + 0.6, 5, at[1] - 0.6, 0.9, b.mix(Blocks.AMETHYST_BLOCK, Blocks.BUDDING_AMETHYST, Blocks.CALCITE));
                    b.put(at[0] + 2, 1, at[1], Blocks.AMETHYST_CLUSTER);
                    b.put(at[0], 1, at[1] + 2, Blocks.AMETHYST_CLUSTER);
                }
            }
        }
    }

    /** A tower beside the house, only to be seen from far away: square, or round if it is wide. */
    private void tower(int cx, int cz, int half, int height) {
        boolean round = half > 2;
        if (round) {
            b.disc(cx, cz, half, 0, height, style.wall);
            b.tube(cx, cz, half, 1, height - 5, height - 1, style.upper);
            b.disc(cx, cz, half - 1, height - 4, height - 1, Blueprint.AIR);
            for (var side : Direction.Plane.HORIZONTAL) b.fill(cx + side.getStepX() * half, height - 4, cz + side.getStepZ() * half, cx + side.getStepX() * half, height - 2, cz + side.getStepZ() * half, Blueprint.of(style.glass));
            b.put(cx, height - 4, cz, Blocks.CRYING_OBSIDIAN);
            b.put(cx, height - 3, cz, Blocks.AMETHYST_BLOCK);
            b.put(cx, height - 2, cz, Blocks.SEA_LANTERN);
            b.cone(cx, cz, half + 1, height, 9, Blueprint.of(style.roofFull));
            b.fill(cx, height + 9, cz, cx, height + 12, cz, Blueprint.of(Blocks.END_ROD));
            return;
        }
        b.fill(cx - half, 0, cz - half, cx + half, height, cz + half, style.wall);
        for (int x : new int[] {-half, half}) for (int z : new int[] {-half, half}) b.fill(cx + x, 1, cz + z, cx + x, height + 4, cz + z, Blueprint.of(style.frame));
        b.fill(cx - half - 1, height, cz - half - 1, cx + half + 1, height, cz + half + 1, Blueprint.of(style.planks));
        for (int k = 0; k <= half + 1; k++) b.fill(cx - half - 1 + k, height + 5 + k, cz - half - 1 + k, cx + half + 1 - k, height + 5 + k, cz + half + 1 - k, Blueprint.of(style.roofFull));
        b.put(cx, height + 4, cz, Blocks.BELL.defaultBlockState().setValue(BlockStateProperties.BELL_ATTACHMENT, net.minecraft.world.level.block.state.properties.BellAttachType.CEILING));
        banner(cx, height - 3, cz + half + 1, Direction.SOUTH);
    }

    private void stall(int cx, int cz, Block wool) {
        for (int x : new int[] {-2, 2}) for (int z : new int[] {-2, 2}) b.fill(cx + x, 1, cz + z, cx + x, 3, cz + z, Blueprint.of(style.fence));
        b.fill(cx - 2, 4, cz - 2, cx + 2, 4, cz + 2, (x, y, z) -> (Math.floorMod(z, 2) == 0 ? wool : Blocks.WHITE_WOOL).defaultBlockState());
        int in = cx > 0 ? -1 : 1;
        for (int z = -1; z <= 1; z++) b.put(cx + in * 2, 1, cz + z, Blocks.BARREL);
        b.put(cx - in, 1, cz, Blocks.HAY_BLOCK);
        b.put(cx - in, 1, cz + 1, Blocks.DECORATED_POT);
        b.put(cx, 3, cz, Buildings.lantern(false, true));
    }

    private void table(int cx, int cz) {
        for (int z = -1; z <= 1; z++) {
            b.put(cx, 1, cz + z, style.fence);
            b.put(cx, 2, cz + z, style.carpet);
        }
        b.put(cx, 2, cz, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true));
        b.put(cx, 1, cz, style.planks);
        for (int z = -1; z <= 1; z += 2) {
            b.put(cx - 1, 1, cz + z, Blueprint.stairs(stairsOf(style.planks), Direction.WEST));
            b.put(cx + 1, 1, cz + z, Blueprint.stairs(stairsOf(style.planks), Direction.EAST));
        }
    }

    private static Block stairsOf(Block planks) {
        return planks == Blocks.BIRCH_PLANKS ? Blocks.BIRCH_STAIRS : planks == Blocks.CHERRY_PLANKS ? Blocks.CHERRY_STAIRS : Blocks.SPRUCE_STAIRS;
    }

    private void banner(int x, int y, int z, Direction facing) {
        b.put(x, y, z, Buildings.facing(style.banner, facing));
    }

    private void bed(int x, int y, int z, Direction head) {
        var bed = (guild == Guild.ADVENTURERS ? Blocks.RED_BED : guild == Guild.MERCHANTS ? Blocks.CYAN_BED : guild == Guild.SMITHS ? Blocks.ORANGE_BED : Blocks.PURPLE_BED).defaultBlockState().setValue(BedBlock.FACING, head);
        b.put(x, y, z, bed.setValue(BedBlock.PART, BedPart.FOOT));
        b.put(x + head.getStepX(), y, z, bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    // ---- under the ground

    private void under() {
        int[][] rooms = {{0, -12}, {-12, 0}, {0, 12}, {12, 0}};
        // First all the stone and then all the air, so that no wall closes the way of another.
        for (var room : rooms) shell(room[0] - 4, ROOMS + 1, room[1] - 4, room[0] + 4, ROOMS + 5, room[1] + 4);
        for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
            shell(sx * 5, ROOMS + 1, sz * 12 - 1, sx * 13, ROOMS + 4, sz * 12 + 1);
            shell(sx * 12 - 1, ROOMS + 1, sz * 5, sx * 12 + 1, ROOMS + 4, sz * 13);
        }
        for (int k = 0; k <= 8; k++) b.fill(-3, -k - 2, 1 - k, 3, Math.min(-1, -k + 5), 1 - k, style.deepWall);
        shell(17, ROOMS + 1, -2, 22, ROOMS + 4, 2);
        b.fill(17, DEEP - 1, -3, 23, ROOMS, 3, style.deepWall);
        b.disc(0, 0, HALL + 2, DEEP - 1, DEEP + 7, style.deepWall);
        for (int x = -HALL - 2; x <= HALL + 2; x++) for (int z = -HALL - 2; z <= HALL + 2; z++) {
            double far = Math.hypot(x, z);
            if (far <= HALL + 2.4) b.fill(x, DEEP + 8, z, x, vault(far) + 1, z, style.deepWall);
        }
        // The way down from the house.
        for (int k = 0; k <= 8; k++) for (int x = -1; x <= 1; x++) {
            b.put(x, -k, 1 - k, Blueprint.stairs(style.step, Direction.SOUTH));
            b.fill(x, -k + 1, 1 - k, x, Math.min(2, -k + 4), 1 - k, Blueprint.AIR);
        }
        for (int z = -4; z <= 1; z++) for (int x : new int[] {-2, 2}) b.put(x, 1, z, style.fence);
        for (int x = -1; x <= 1; x++) b.put(x, 1, -4, style.fence);
        for (var room : rooms) room(room[0], room[1]);
        for (int sx : new int[] {-1, 1}) for (int sz : new int[] {-1, 1}) {
            carve(sx * 5, sz * 12 - 1, sx * 13, sz * 12 + 1);
            carve(sx * 12 - 1, sz * 5, sx * 12 + 1, sz * 13);
            b.put(sx * 13, ROOMS + 3, sz * 13, light());
            b.put(sx * 13, ROOMS + 4, sz * 13, style.pillar);
        }
        landing();
        for (int k = 0; k < 3; k++) {
            int cx = rooms[k + 1][0], cz = rooms[k + 1][1];
            b.put(cx, ROOMS, cz, style.pillar);
            b.spawner(cx, ROOMS + 1, cz, style.foes.get(k), 5 + k, 2 + k);
        }
        b.chest(-16, ROOMS + 1, 0, Direction.EAST, "hall/room");
        b.chest(0, ROOMS + 1, 16, Direction.NORTH, "hall/room");
        b.chest(12, ROOMS + 1, 4, Direction.NORTH, "hall/room");
        // Three passages with traps; the fourth is the way back.
        wire(-8, -12, false);
        pit(-12, -9, true);
        wire(-12, -7, true);
        wire(-12, 7, true);
        pit(-8, 12, false);
        wire(-6, 12, false);
        wire(7, 12, false);
        wire(9, 12, false);
        pit(12, 8, true);
        wire(12, 6, true);
        wayBack();
        deep();
    }

    private static int vault(double far) {
        return DEEP + 11 - (int) Math.round(Math.max(0, far - 4) * 0.5);
    }

    private BlockState light() {
        return style.light.is(Blocks.LANTERN) || style.light.is(Blocks.SOUL_LANTERN) ? style.light.setValue(BlockStateProperties.HANGING, true) : style.light;
    }

    private void shell(int x0, int y0, int z0, int x1, int y1, int z1) {
        b.fill(Math.min(x0, x1) - 2, y0 - 2, Math.min(z0, z1) - 2, Math.max(x0, x1) + 2, y1 + 2, Math.max(z0, z1) + 2, style.deepWall);
    }

    private void carve(int x0, int z0, int x1, int z1) {
        b.fill(x0, ROOMS, z0, x1, ROOMS, z1, style.deepFloor);
        b.fill(x0, ROOMS + 1, z0, x1, ROOMS + 4, z1, Blueprint.AIR);
    }

    private void room(int cx, int cz) {
        b.fill(cx - 4, ROOMS, cz - 4, cx + 4, ROOMS, cz + 4, style.deepFloor);
        b.fill(cx - 4, ROOMS + 1, cz - 4, cx + 4, ROOMS + 5, cz + 4, Blueprint.AIR);
        for (int x : new int[] {-4, 4}) for (int z : new int[] {-4, 4}) {
            b.fill(cx + x, ROOMS + 1, cz + z, cx + x, ROOMS + 5, cz + z, Blueprint.of(style.pillar));
            b.put(cx + x - Integer.signum(x), ROOMS + 5, cz + z, light());
        }
    }

    private void landing() {
        b.put(-4, ROOMS + 1, -15, Buildings.lantern(false, false));
        b.barrel(3, ROOMS + 1, -16, "hall/supplies");
        b.barrel(2, ROOMS + 1, -16, "hall/supplies");
        for (int x : new int[] {-2, 0}) banner(x, ROOMS + 4, -16, Direction.SOUTH);
        b.put(-1, ROOMS + 1, -16, Buildings.facing(Blocks.LECTERN, Direction.SOUTH));
    }

    /** A thread across a passage and, over its hooks, what it lets loose. */
    private void wire(int x, int z, boolean alongZ) {
        int y = ROOMS + 1;
        for (int side : new int[] {-1, 1}) {
            var in = alongZ ? side < 0 ? Direction.EAST : Direction.WEST : side < 0 ? Direction.SOUTH : Direction.NORTH;
            int hx = x + (alongZ ? side * 2 : 0), hz = z + (alongZ ? 0 : side * 2);
            b.put(hx, y, hz, Blocks.TRIPWIRE_HOOK.defaultBlockState().setValue(TripWireHookBlock.FACING, in).setValue(TripWireHookBlock.ATTACHED, true));
            b.trap(hx, y + 1, hz, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, in), "hall/" + style.trap);
        }
        var thread = Blocks.TRIPWIRE.defaultBlockState().setValue(TripWireBlock.ATTACHED, true);
        thread = alongZ ? thread.setValue(TripWireBlock.EAST, true).setValue(TripWireBlock.WEST, true) : thread.setValue(TripWireBlock.NORTH, true).setValue(TripWireBlock.SOUTH, true);
        for (int k = -1; k <= 1; k++) b.put(x + (alongZ ? k : 0), y, z + (alongZ ? 0 : k), thread);
    }

    /** Two blocks without a floor, to be jumped over. Whoever falls climbs out by a ladder. */
    private void pit(int x, int z, boolean alongZ) {
        for (int along = 0; along < 2; along++) for (int k = -1; k <= 1; k++) {
            int px = x + (alongZ ? k : along), pz = z + (alongZ ? along : k);
            b.fill(px, ROOMS - 3, pz, px, ROOMS - 3, pz, style.deepWall);
            b.fill(px, ROOMS - 2, pz, px, ROOMS, pz, Blueprint.AIR);
            if (style.pit == Blocks.MAGMA_BLOCK) b.put(px, ROOMS - 3, pz, style.pit);
            else if (k != 0 || style.pit != Blocks.POINTED_DRIPSTONE) b.put(px, ROOMS - 2, pz, style.pit);
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            // The stone around the hole, two blocks down.
            for (int along = -1; along <= 2; along++) for (int k = -2; k <= 2; k++) {
                int px = x + (alongZ ? k : along), pz = z + (alongZ ? along : k);
                if (along >= 0 && along < 2 && Math.abs(k) < 2) continue;
                b.fill(px, ROOMS - 3, pz, px, ROOMS - 1, pz, style.deepWall);
            }
        }
        for (int y = ROOMS - 2; y <= ROOMS; y++) for (int end = 0; end < 2; end++) {
            var facing = alongZ ? end == 0 ? Direction.SOUTH : Direction.NORTH : end == 0 ? Direction.EAST : Direction.WEST;
            b.put(x + (alongZ ? 0 : end), y, z + (alongZ ? end : 0), Buildings.facing(Blocks.LADDER, facing));
        }
    }

    /** From the last room straight to the landing, through a door with its button on the inner side. */
    private void wayBack() {
        b.fill(5, ROOMS + 1, -13, 6, ROOMS + 5, -11, style.deepWall);
        b.fill(5, ROOMS + 1, -12, 6, ROOMS + 2, -12, Blueprint.AIR);
        for (var half : DoubleBlockHalf.values()) {
            b.put(5, half == DoubleBlockHalf.LOWER ? ROOMS + 1 : ROOMS + 2, -12, Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST).setValue(DoorBlock.HALF, half));
        }
        // In a niche beside the door, on the block that touches it.
        b.fill(6, ROOMS + 1, -11, 6, ROOMS + 2, -11, Blueprint.AIR);
        b.put(6, ROOMS + 2, -11, Blocks.POLISHED_BLACKSTONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
    }

    /** The altar and the hall around it, with the vault that opens once for each. */
    private void deep() {
        for (int x = -HALL; x <= HALL; x++) for (int z = -HALL; z <= HALL; z++) {
            double far = Math.hypot(x, z);
            if (far > HALL + 0.4) continue;
            b.put(x, DEEP, z, far > 3.6 && far < 4.7 || far > 10.4 ? Blueprint.of(style.pillar) : style.deepFloor);
            b.fill(x, DEEP + 1, z, x, vault(far), z, Blueprint.AIR);
        }
        for (int k = 0; k < 8; k++) {
            double angle = (k + 0.5) * Math.PI / 4;
            int x = (int) Math.round(Math.cos(angle) * 11), z = (int) Math.round(Math.sin(angle) * 11);
            b.fill(x, DEEP + 1, z, x, vault(11), z, Blueprint.of(style.pillar));
            b.put(x - Integer.signum(x), vault(10), z, light());
            b.put(x, DEEP + 3, z, style.light.is(Blocks.SHROOMLIGHT) ? Blocks.MAGMA_BLOCK : Blocks.SEA_LANTERN);
        }
        b.put(0, DEEP + 1, 0, GuildHalls.altar(guild));
        // The way in, from the stairs.
        b.fill(HALL, DEEP, -1, 17, DEEP, 1, style.deepFloor);
        b.fill(HALL - 1, DEEP + 1, -1, 17, DEEP + 4, 1, Blueprint.AIR);
        b.fill(17, DEEP + 1, -2, 18, DEEP + 4, -1, Blueprint.AIR);
        b.fill(17, DEEP, -2, 18, DEEP, -1, style.deepFloor);
        b.fill(16, ROOMS, -2, 22, ROOMS, 2, style.deepFloor);
        b.fill(16, ROOMS + 1, -2, 22, ROOMS + 4, 2, Blueprint.AIR);
        b.helix(20, 0, 2, DEEP, ROOMS, style.step, style.deepWall);
        b.put(22, ROOMS + 4, 2, light());
        // The treasure of the guild: a vault between two pillars at the end of the hall.
        b.fill(-13, DEEP + 1, -1, -12, DEEP + 3, 1, Blueprint.AIR);
        b.fill(-13, DEEP, -1, -12, DEEP, 1, Blueprint.of(Blocks.GOLD_BLOCK));
        b.fill(-14, DEEP + 1, -1, -14, DEEP + 3, 1, Blueprint.of(style.pillar));
        b.vault(-13, DEEP + 1, 0, Direction.EAST, "hall/" + guild.getSerializedName());
        for (int z : new int[] {-1, 1}) {
            b.put(-13, DEEP + 1, z, Blocks.GOLD_BLOCK);
            b.put(-13, DEEP + 2, z, Buildings.lantern(guild == Guild.MAGES, false));
        }
    }
}
