package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The mod's own lamps, wells and gardens for the human villages, with the names and footprints of the pieces of ChoiceTheorem's
 * Overhauled Village. They are built when that mod, which is optional, is missing or brings other pieces.
 */
public final class VillageDecor {
    private static final Block[] FLOWERS = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.ALLIUM};

    /** What goes where before turning it; y 0 is the first block over the ground. */
    private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();

    private VillageDecor() {}

    /** Builds a piece turned about {@code origin}, its corner before turning, as a structure template would be; false for an unknown name. */
    public static boolean place(ServerLevel level, String name, BlockPos origin, Rotation rotation, int flags) {
        var decor = new VillageDecor();
        if (!decor.draw(name, RandomSource.create(origin.asLong()))) return false;
        decor.blocks.forEach((pos, state) -> level.setBlock(origin.offset(pos.rotate(rotation)), state.rotate(rotation), flags));
        // Fences and walls join once all of it is there.
        for (var pos : decor.blocks.keySet()) {
            var at = origin.offset(pos.rotate(rotation));
            var state = level.getBlockState(at);
            var joined = Block.updateFromNeighbourShapes(state, level, at);
            if (joined != state) level.setBlock(at, joined, flags);
        }
        return true;
    }

    private boolean draw(String name, RandomSource random) {
        switch (name) {
            case "lamp_1" -> post(0, 0, Direction.SOUTH);
            case "lamp_2" -> post(0, 0, Direction.SOUTH, Direction.EAST);
            case "lamp_3" -> {
                set(0, 0, 0, Blocks.STONE_BRICKS);
                set(0, 1, 0, Blocks.STONE_BRICK_WALL);
                set(0, 2, 0, Blocks.LANTERN);
                set(1, 0, 0, flower(random));
                set(0, 0, 1, flower(random));
            }
            case "lamp_4" -> post(1, 0, Direction.WEST, Direction.EAST);
            case "lamp_5" -> post(1, 1, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);
            case "well" -> well(random);
            case "fountain" -> fountain();
            case "bench" -> {
                for (int x = 1; x <= 2; x++) set(x, 0, 0, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
                set(0, 0, 0, Blocks.STRIPPED_SPRUCE_LOG);
                set(0, 1, 0, Blocks.LANTERN);
                set(3, 0, 0, Blocks.STRIPPED_SPRUCE_LOG);
                set(3, 1, 0, Blocks.POTTED_POPPY);
            }
            case "flowerbed" -> {
                for (int x = 0; x < 4; x++) for (int z = 0; z < 5; z++) {
                    if (x == 0 || x == 3 || z == 0 || z == 4) set(x, 0, z, random.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE_SLAB : Blocks.COBBLESTONE_SLAB);
                    else {
                        set(x, 0, z, Blocks.GRASS_BLOCK);
                        set(x, 1, z, flower(random));
                    }
                }
                set(0, 0, 0, Blocks.COBBLESTONE_WALL);
                set(0, 1, 0, Blocks.LANTERN);
            }
            case "campfire_2" -> {
                set(1, 0, 1, Blocks.CAMPFIRE);
                for (int z = 0; z < 3; z++) set(3, 0, z, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** A wooden post on a stone foot with a lantern hanging from each arm. */
    private void post(int x, int z, Direction... arms) {
        set(x, 0, z, Blocks.COBBLESTONE_WALL);
        for (int y = 1; y <= 3; y++) set(x, y, z, Blocks.SPRUCE_FENCE);
        for (var arm : arms) {
            set(x + arm.getStepX(), 3, z + arm.getStepZ(), Blocks.SPRUCE_FENCE);
            set(x + arm.getStepX(), 2, z + arm.getStepZ(), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    /** Two blocks of water in a stone shaft, under a gabled roof on four posts. */
    private void well(RandomSource random) {
        for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
            boolean rim = x == 0 || x == 3 || z == 0 || z == 3;
            for (int y = -3; y <= 0; y++) {
                if (rim || y == -3) set(x, y, z, random.nextInt(4) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE);
                else set(x, y, z, y == 0 ? Blocks.AIR : Blocks.WATER);
            }
            if (x % 3 == 0 && z % 3 == 0) for (int y = 1; y <= 2; y++) set(x, y, z, Blocks.SPRUCE_FENCE);
            if (x == 0 || x == 3) set(x, 3, z, stairs(Blocks.SPRUCE_STAIRS, x == 0 ? Direction.EAST : Direction.WEST));
            else {
                set(x, 4, z, Blocks.SPRUCE_SLAB);
                if (z == 0 || z == 3) set(x, 3, z, Blocks.SPRUCE_PLANKS);
            }
        }
        set(1, 3, 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    /** A basin with steps to sit on and a lit pillar in the middle. */
    private void fountain() {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            boolean sideX = x == 0 || x == 4, sideZ = z == 0 || z == 4;
            if (sideX && sideZ) {
                set(x, 0, z, Blocks.STONE_BRICKS);
                set(x, 1, z, Blocks.STONE_BRICK_SLAB);
            } else if (sideX) set(x, 0, z, stairs(Blocks.STONE_BRICK_STAIRS, x == 0 ? Direction.EAST : Direction.WEST));
            else if (sideZ) set(x, 0, z, stairs(Blocks.STONE_BRICK_STAIRS, z == 0 ? Direction.SOUTH : Direction.NORTH));
            else {
                set(x, -1, z, Blocks.STONE_BRICKS);
                set(x, 0, z, Blocks.WATER);
            }
        }
        set(2, 0, 2, Blocks.STONE_BRICKS);
        set(2, 1, 2, Blocks.CHISELED_STONE_BRICKS);
        set(2, 2, 2, Blocks.STONE_BRICK_WALL);
        set(2, 3, 2, Blocks.LANTERN);
    }

    private static Block flower(RandomSource random) {
        return FLOWERS[random.nextInt(FLOWERS.length)];
    }

    private static BlockState stairs(Block block, Direction high) {
        return block.defaultBlockState().setValue(StairBlock.FACING, high);
    }

    private void set(int x, int y, int z, Block block) {
        set(x, y, z, block.defaultBlockState());
    }

    private void set(int x, int y, int z, BlockState state) {
        blocks.put(new BlockPos(x, y, z), state);
    }
}
