package rpg.medievalrpg.stronghold;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import rpg.medievalrpg.Medievalrpg;

import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * Development aid: with MEDIEVALRPG_SURVEY set to a distance in blocks, a server counts the strongholds of its world that
 * far around the origin when it starts, without making any land, says how far apart they are and stops.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID)
final class StrongholdSurvey {
    private StrongholdSurvey() {}

    @SubscribeEvent
    static void started(ServerStartedEvent event) {
        String asked = System.getenv("MEDIEVALRPG_SURVEY");
        if (asked == null) return;
        int reach = Integer.parseInt(asked);
        var level = event.getServer().overworld();
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        for (var set : registry) {
            if (set.structures().stream().noneMatch(entry -> entry.structure().value() instanceof StrongholdStructure)
                    || !(set.placement() instanceof RandomSpreadStructurePlacement placement)) continue;
            int cells = reach / 16 / placement.spacing() + 1;
            long start = System.nanoTime();
            Map<String, Integer> kinds = new TreeMap<>();
            var found = new ArrayList<ChunkPos>();
            int[] tried = {0};
            IntStream.range(-cells, cells).parallel().forEach(cx -> {
                for (int cz = -cells; cz < cells; cz++) {
                    var chunk = placement.getPotentialStructureChunk(level.getSeed(), cx * placement.spacing(), cz * placement.spacing());
                    if (Math.max(Math.abs(chunk.getMiddleBlockX()), Math.abs(chunk.getMiddleBlockZ())) > reach) continue;
                    boolean allowed = placement.isStructureChunk(level.getChunkSource().getGeneratorState(), chunk.x, chunk.z);
                    String kind = allowed ? kind(level, set, chunk) : null;
                    synchronized (found) {
                        tried[0]++;
                        if (kind == null) continue;
                        kinds.merge(kind, 1, Integer::sum);
                        found.add(chunk);
                    }
                }
            });
            double apart = found.stream().mapToDouble(one -> found.stream().filter(other -> other != one)
                    .mapToDouble(other -> Math.hypot(one.x - other.x, one.z - other.z) * 16).min().orElse(0)).average().orElse(0);
            double nearest = found.stream().mapToDouble(one -> Math.hypot(one.getMiddleBlockX(), one.getMiddleBlockZ())).min().orElse(0);
            LogUtils.getLogger().info("Survey of {}: {} of {} places, {}; one every {} blocks squared, nearest other {} blocks, nearest to the origin {}; {} ms", registry.getKey(set),
                    found.size(), tried[0], kinds, (int) (2 * reach / Math.sqrt(Math.max(1, found.size()))), (int) apart, (int) nearest, (System.nanoTime() - start) / 1_000_000);
        }
        event.getServer().halt(false);
    }

    /** The first structure of the set, in its own order, that would stand on {@code chunk}. */
    private static String kind(ServerLevel level, net.minecraft.world.level.levelgen.structure.StructureSet set, ChunkPos chunk) {
        var chunks = level.getChunkSource();
        for (var entry : set.structures()) {
            var structure = entry.structure().value();
            var context = new Structure.GenerationContext(level.registryAccess(), chunks.getGenerator(), chunks.getGenerator().getBiomeSource(), chunks.randomState(),
                    level.getStructureManager(), level.getSeed(), chunk, level, structure.biomes()::contains);
            if (structure.findValidGenerationPoint(context).isPresent()) return ((StrongholdStructure) structure).plan();
        }
        return null;
    }
}
