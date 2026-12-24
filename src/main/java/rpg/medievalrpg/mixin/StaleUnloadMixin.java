package rpg.medievalrpg.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the game from hanging on "Saving world". A chunk asked for again while it waits to be unloaded leaves its old
 * unload behind, and while the chunk generates that unload queues itself over and over. A closing server empties the
 * queue with no time limit, so it never gets to the work the chunk needs. An unload no longer pending does nothing
 * anyway: if the chunk is let go once more, the game schedules a new one.
 */
@Mixin(ChunkMap.class)
abstract class StaleUnloadMixin {
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> pendingUnloads;

    @Inject(method = "scheduleUnload", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$dropStaleUnload(long pos, ChunkHolder holder, CallbackInfo callback) {
        if (pendingUnloads.get(pos) != holder) callback.cancel();
    }
}
