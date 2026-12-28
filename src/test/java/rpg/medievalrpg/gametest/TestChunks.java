package rpg.medievalrpg.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** The tests go through their ticks as fast as they can, and chunks take their time whatever the ticks: no number of ticks is enough for them. */
public final class TestChunks {
    private TestChunks() {}

    /** Waits until what is in the chunks from one corner to the other moves. Something has to keep them loaded. */
    public static void awake(ServerLevel level, BlockPos from, BlockPos to) {
        level.getServer().managedBlock(() -> {
            // The server leaves the chunks for later once the time of its tick is over, and here there is no later.
            level.getChunkSource().pollTask();
            return ChunkPos.rangeClosed(new ChunkPos(from), new ChunkPos(to)).allMatch(chunk -> level.isPositionEntityTicking(chunk.getWorldPosition()));
        });
    }
}
