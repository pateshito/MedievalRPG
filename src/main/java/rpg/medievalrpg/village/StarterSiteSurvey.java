package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Optional;
import java.util.function.IntBinaryOperator;

public final class StarterSiteSurvey {
    public static final int RADIUS = StarterVillagePlan.FOOTPRINT / 2;
    private static final int MAX_RELIEF = 6;
    private static final int SAMPLE_STEP = 8;
    private static final int[] OFFSETS = {0, -32, 32, -64, 64};
    public static final int INVALID_COLUMN = Integer.MIN_VALUE;

    private StarterSiteSurvey() {}

    public static Optional<Candidate> find(ServerLevel level, BlockPos origin) {
        if (level.dimension() != Level.OVERWORLD) {
            return Optional.empty();
        }
        return bestNear(origin, (x, z) -> sample(level, x, z));
    }

    public static Optional<Candidate> bestNear(BlockPos origin, IntBinaryOperator surface) {
        Candidate best = null;
        long bestScore = Long.MAX_VALUE;
        for (int dx : OFFSETS) {
            for (int dz : OFFSETS) {
                int x = origin.getX() + dx;
                int z = origin.getZ() + dz;
                var option = evaluate(x, z, surface);
                if (option.isPresent()) {
                    var candidate = option.orElseThrow();
                    long score = candidate.relief() * 4096L + (long) dx * dx + (long) dz * dz;
                    if (score < bestScore) {
                        best = candidate;
                        bestScore = score;
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static Optional<Candidate> evaluate(int x, int z, IntBinaryOperator surface) {
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        int center = 0;
        int steps = (RADIUS + SAMPLE_STEP - 1) / SAMPLE_STEP;
        for (int dx = -steps; dx <= steps; dx++) {
            for (int dz = -steps; dz <= steps; dz++) {
                int sampleX = x + Math.clamp(dx * SAMPLE_STEP, -RADIUS, RADIUS);
                int sampleZ = z + Math.clamp(dz * SAMPLE_STEP, -RADIUS, RADIUS);
                int y = surface.applyAsInt(sampleX, sampleZ);
                if (y == INVALID_COLUMN) {
                    return Optional.empty();
                }
                min = Math.min(min, y);
                max = Math.max(max, y);
                if (max - min > MAX_RELIEF) {
                    return Optional.empty();
                }
                if (dx == 0 && dz == 0) {
                    center = y;
                }
            }
        }
        return Optional.of(new Candidate(new BlockPos(x, center, z), max - min));
    }

    public static int sample(ServerLevel level, int x, int z) {
        var chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
        if (chunk == null) {
            return INVALID_COLUMN;
        }
        int ground = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        var floor = new BlockPos(x, ground, z);
        if (ground < level.getMinBuildHeight() || ground + 4 >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(floor)) {
            return INVALID_COLUMN;
        }
        var state = chunk.getBlockState(floor);
        if (!state.getFluidState().isEmpty() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.POWDER_SNOW)
                || !state.isFaceSturdy(chunk, floor, Direction.UP)) {
            return INVALID_COLUMN;
        }
        return ground + 1;
    }

    public record Candidate(BlockPos center, int relief) {}
}
