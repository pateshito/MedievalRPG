package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import rpg.medievalrpg.Medievalrpg;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * With MEDIEVALRPG_BENCH_VILLAGES=label a dedicated server builds one village of each race and then the capital, writes
 * villages_{label}.txt in its folder and stops. For each: where it stands, a hash of every block of its land (the same
 * before and after a change that should not alter it) and how long the ticks took while it was looked for and built.
 * Natural land is not decorated the same way twice, so both runs need a copy of the same world: with
 * MEDIEVALRPG_BENCH_LAND=x,z;x,z... the server only generates the land around those places, and stops.
 * With MEDIEVALRPG_BENCH_STARTERS=race,race... it builds those races' starting villages instead, each from the world spawn as a
 * new character's would be.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID)
public final class DevVillages {
    private static final String LABEL = System.getenv("MEDIEVALRPG_BENCH_VILLAGES");
    private static final String LAND = System.getenv("MEDIEVALRPG_BENCH_LAND");
    private static final String STARTERS = System.getenv("MEDIEVALRPG_BENCH_STARTERS");
    private static final int APART = 3_000;
    private static final ArrayDeque<String> LEFT = new ArrayDeque<>();
    private static final List<String> REPORT = new ArrayList<>();
    private static final List<Double> TICKS = new ArrayList<>();
    private static final Map<BlockState, Long> NAMES = new IdentityHashMap<>();
    private static String now;
    private static Settlement built;
    private static boolean answered;
    private static int trip, wait = 100;
    private static long started, began;

    private DevVillages() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void before(ServerTickEvent.Pre event) {
        started = System.nanoTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void after(ServerTickEvent.Post event) {
        if (LAND != null && event.getServer().isDedicatedServer() && wait > 0) {
            land(event.getServer().overworld());
            wait = 0;
            event.getServer().halt(false);
        }
        if (LABEL == null || !event.getServer().isDedicatedServer()) return;
        double ms = (System.nanoTime() - started) / 1e6;
        var level = event.getServer().overworld();
        if (wait > 0) {
            if (--wait == 0 && REPORT.isEmpty() && LEFT.isEmpty()) {
                if (STARTERS != null) {
                    for (var race : STARTERS.split(",")) LEFT.add("medievalrpg:" + race);
                    return;
                }
                new TreeSet<>(Culture.all().keySet()).forEach(race -> LEFT.add(race.toString()));
                LEFT.add("capital");
            }
            return;
        }
        if (now == null) {
            if (LEFT.isEmpty()) {
                write(event.getServer().getServerDirectory().resolve("villages_" + LABEL + ".txt"));
                event.getServer().halt(false);
                wait = Integer.MAX_VALUE;
                return;
            }
            now = LEFT.poll();
            answered = false;
            TICKS.clear();
            began = System.nanoTime();
            var origin = new BlockPos(trip++ * APART, 0, 0);
            if (STARTERS != null) {
                StarterSettlement.requestStarter(level, net.minecraft.resources.ResourceLocation.parse(now));
                return;
            }
            if (now.equals("capital")) Capital.request(origin, DevVillages::answer);
            else StarterSettlement.request(new StarterSettlement.Request(origin, net.minecraft.resources.ResourceLocation.parse(now),
                    ProceduralSettlement.Size.WORLD, DevVillages::answer));
            return;
        }
        TICKS.add(ms);
        if (STARTERS != null) {
            var race = net.minecraft.resources.ResourceLocation.parse(now);
            if (!StarterSettlement.preparing(level, race)) answer(Settlements.get(level).starter(race).orElse(null));
        }
        if (!answered) return;
        var sorted = TICKS.stream().sorted().toList();
        REPORT.add(built == null ? "%s none after %.1f s".formatted(now, (System.nanoTime() - began) / 1e9) : "%s at %s hash %016x residents %d in %.1f s | ticks %d, over 50 ms %d, worst %.0f ms".formatted(now,
                built.center.toShortString(), hash(level, built), built.inhabitants, (System.nanoTime() - began) / 1e9, sorted.size(),
                sorted.stream().filter(t -> t > 50).count(), sorted.getLast()));
        LogUtils.getLogger().info("VILLAGES {}", REPORT.getLast());
        now = null;
        wait = 20;
    }

    private static void land(ServerLevel level) {
        for (var place : LAND.split(";")) {
            int x = Integer.parseInt(place.split(",")[0]) >> 4, z = Integer.parseInt(place.split(",")[1]) >> 4;
            for (int dx = -13; dx <= 13; dx++) for (int dz = -13; dz <= 13; dz++) level.getChunk(x + dx, z + dz);
            level.save(null, true, false);
        }
    }

    private static void answer(Settlement settlement) {
        built = settlement;
        answered = true;
    }

    private static long hash(ServerLevel level, Settlement settlement) {
        int reach = settlement.radius + 16;
        long hash = 1125899906842597L;
        var pos = new BlockPos.MutableBlockPos();
        for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) {
            pos.set(settlement.center.getX() + x, 0, settlement.center.getZ() + z);
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) continue;
            for (int y = level.getMinBuildHeight(); y < level.getMaxBuildHeight(); y++) {
                hash = hash * 31 + NAMES.computeIfAbsent(chunk.getBlockState(pos.setY(y)), DevVillages::name);
            }
        }
        return hash;
    }

    private static long name(BlockState state) {
        return (BuiltInRegistries.BLOCK.getKey(state.getBlock()) + state.getValues().toString()).hashCode();
    }

    private static void write(Path file) {
        try {
            Files.write(file, REPORT);
        } catch (IOException exception) {
            LogUtils.getLogger().error("Could not write {}", file, exception);
        }
    }
}
