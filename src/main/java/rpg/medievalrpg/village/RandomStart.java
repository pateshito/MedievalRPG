package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;

/**
 * Looks for open, dry ground somewhere between {@value #NEAREST} and {@value #FARTHEST} blocks from the world spawn,
 * for a character that starts in a random place. One chunk is loaded at a time, without holding up the server.
 */
public final class RandomStart {
    static final int NEAREST = 500, FARTHEST = 5_000;
    private static final int TRIES = 200, CHUNKS = 16;
    /** The ticket runs out by itself; it lasts long enough for the player to join. */
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("medievalrpg_random_start", Comparator.comparingLong(ChunkPos::toLong), 1_200);

    private final RandomSource random = RandomSource.create();
    private final double scale;
    private int tries, chunks;
    private ChunkPos loading;
    private BlockPos found;

    public RandomStart(double scale) {
        this.scale = scale;
    }

    /** The place found; null while looking and if there was none. */
    public BlockPos found() {
        return found;
    }

    /** Takes one step; true once the search is over. */
    public boolean advance(ServerLevel level) {
        if (loading != null) {
            if (level.getChunkSource().getChunkNow(loading.x, loading.z) == null) return false;
            found = ground(level, loading, scale);
            loading = null;
            return found != null || chunks >= CHUNKS;
        }
        // A few columns of terrain noise a tick rule out the sea without loading anything.
        for (int k = 0; k < 4; k++) {
            if (tries++ >= TRIES) return true;
            var spot = spot(level.getSharedSpawnPos(), random);
            if (!suits(level, spot)) continue;
            loading = new ChunkPos(spot);
            chunks++;
            level.getChunkSource().addRegionTicket(TICKET, loading, 1, loading);
            return false;
        }
        return false;
    }

    static BlockPos spot(BlockPos origin, RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2, far = NEAREST + random.nextDouble() * (FARTHEST - NEAREST);
        return new BlockPos(origin.getX() + (int) (Math.cos(angle) * far), 0, origin.getZ() + (int) (Math.sin(angle) * far));
    }

    private static boolean suits(ServerLevel level, BlockPos spot) {
        if (!level.getWorldBorder().isWithinBounds(new AABB(spot).inflate(32))) return false;
        var settlements = Settlements.get(level);
        // Neither in a village nor where the capital is being built.
        if (settlements.nearCapital(spot.getX(), spot.getZ()) || settlements.all().stream()
                .anyMatch(other -> Math.hypot(other.center.getX() - spot.getX(), other.center.getZ() - spot.getZ()) < 200)) return false;
        var chunks = level.getChunkSource();
        int surface = chunks.getGenerator().getBaseHeight(spot.getX(), spot.getZ(), Heightmap.Types.WORLD_SURFACE_WG, level, chunks.randomState());
        int bed = chunks.getGenerator().getBaseHeight(spot.getX(), spot.getZ(), Heightmap.Types.OCEAN_FLOOR_WG, level, chunks.randomState());
        return surface == bed;
    }

    /** A spot of the chunk under the open sky with room for someone {@code scale} times the size of a player, or null. */
    static BlockPos ground(ServerLevel level, ChunkPos chunk, double scale) {
        double half = 0.3 * scale + 0.1, high = 1.8 * scale + 0.4;
        for (int k = 0; k < 256; k++) {
            // From the middle of the chunk outwards, so that the neighbours are rarely touched.
            int x = chunk.getMinBlockX() + (k * 7 + 8) % 16, z = chunk.getMinBlockZ() + (k / 16 * 5 + 8) % 16;
            var pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            var floor = level.getBlockState(pos.below());
            if (floor.isFaceSturdy(level, pos.below(), Direction.UP) && floor.getFluidState().isEmpty()
                    && level.getFluidState(pos).isEmpty() && level.canSeeSky(pos)
                    && level.noCollision(new AABB(x + 0.5 - half, pos.getY(), z + 0.5 - half, x + 0.5 + half, pos.getY() + high, z + 0.5 + half))) {
                return pos;
            }
        }
        return null;
    }
}
