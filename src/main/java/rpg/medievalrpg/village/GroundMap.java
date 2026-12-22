package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;

/**
 * The natural ground of loaded chunks: the height people would stand at, skipping trees, plants and snow. Water or lava
 * on top makes a column {@link #WET}.
 */
final class GroundMap {
    static final int WET = Integer.MIN_VALUE;
    private final ServerLevel level;
    private final Map<Long, Integer> heights = new HashMap<>();

    GroundMap(ServerLevel level) {
        this.level = level;
    }

    /** The y a person stands at on column {@code x, z}, or {@link #WET}. */
    int at(int x, int z) {
        return heights.computeIfAbsent(ChunkPos.asLong(x, z), ignored -> measure(x, z));
    }

    private final Map<Long, Integer> beds = new HashMap<>();

    /**
     * The first y over solid ground on column {@code x, z}, under any water; {@link #WET} where the chunk is not loaded,
     * so planning over a wide map never loads chunks.
     */
    int bed(int x, int z) {
        return beds.computeIfAbsent(ChunkPos.asLong(x, z), ignored -> {
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) return WET;
            var pos = new BlockPos.MutableBlockPos(x, chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15), z);
            while (pos.getY() > level.getMinBuildHeight()) {
                var state = chunk.getBlockState(pos);
                if (state.getFluidState().isEmpty() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)
                        && !state.canBeReplaced() && state.isSolid()) {
                    return pos.getY() + 1;
                }
                pos.move(Direction.DOWN);
            }
            return WET;
        });
    }

    void forget() {
        beds.clear();
        heights.clear();
    }

    /** Plans column {@code x, z} at height {@code y} before anything is built there. */
    void assume(int x, int z, int y) {
        heights.put(ChunkPos.asLong(x, z), y);
    }

    private int measure(int x, int z) {
        var chunk = level.getChunk(x >> 4, z >> 4);
        var pos = new BlockPos.MutableBlockPos(x, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), z);
        while (pos.getY() > level.getMinBuildHeight()) {
            var state = chunk.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) return WET;
            if (!state.isAir() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.is(Blocks.SNOW)
                    && !state.canBeReplaced() && state.isFaceSturdy(level, pos, Direction.UP)) {
                return pos.getY() + 1;
            }
            pos.move(Direction.DOWN);
        }
        return WET;
    }
}
