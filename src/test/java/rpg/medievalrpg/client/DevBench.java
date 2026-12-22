package rpg.medievalrpg.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.village.Settlements;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;

/**
 * Development aid, in dev runs only: with MEDIEVALRPG_BENCH set to a label, measures the capital (building it first if
 * the world has none) from fixed viewpoints: frame times, villagers drawn, server tick time and GPU load. Writes
 * bench_{label}.txt, every server tick since the world opened (bench_{label}_ticks.csv), a JFR profile and a
 * screenshot per viewpoint to the game folder, then closes the game. The profiler starts before the warm-up, since
 * starting it slows the game down for a while; MEDIEVALRPG_BENCH_JFR=0 leaves it out, for the reference figures.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DevBench {
    private static final String LABEL = System.getenv("MEDIEVALRPG_BENCH");
    /** With MEDIEVALRPG_BENCH_STAY set, plays the world as it is: the player stays where it was saved and only turns round. */
    private static final boolean STAY = System.getenv("MEDIEVALRPG_BENCH_STAY") != null;
    /** With MEDIEVALRPG_BENCH_ARRIVE set too, measures from the first moment, while the world and its people appear. */
    private static final boolean ARRIVE = System.getenv("MEDIEVALRPG_BENCH_ARRIVE") != null;
    private static final int WARMUP = ARRIVE ? 1 : 60, MEASURE = 60;
    private static final boolean PROFILE = !"0".equals(System.getenv("MEDIEVALRPG_BENCH_JFR"));
    /** The load of the graphics card as Linux tells it, or null: not every driver does. */
    private static final Path GPU = gpu();
    private static final long[] FRAMES = new long[1_000_000], ALL = new long[4_000_000];
    private static int allCount;
    private static final StringBuilder REPORT = new StringBuilder();
    private static volatile BlockPos capital;
    private static jdk.jfr.Recording recording;
    private static int ticks, since = -1, count, gpuSamples;
    private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();
    private static long last, lastCpu, cpu, drawn, gpu, allCpu;
    private static long allFrames, allNanos, allDrawn;
    private static double serverMs, allServer;
    private static volatile boolean measuring;
    private static boolean asked;
    /** Every server tick, on the server thread: when it began, how long it took, the players and the view measured. */
    private static final java.util.List<long[]> TICKS = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
    private static long tickStart;
    private static volatile int view = -1;

    private DevBench() {}

    private static Path gpu() {
        for (int card = 0; card < 8; card++) {
            var path = Path.of("/sys/class/drm/card" + card + "/device/gpu_busy_percent");
            if (Files.isReadable(path)) return path;
        }
        return null;
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    static void serverTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Pre event) {
        if (LABEL != null) tickStart = System.nanoTime();
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    static void serverTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (LABEL == null) return;
        boolean stands = Settlements.get(event.getServer().overworld()).capital().isPresent();
        TICKS.add(new long[] {tickStart, System.nanoTime() - tickStart, event.getServer().getPlayerCount(), measuring ? view : -1, stands ? 1 : 0});
    }

    /** Mean, 99th percentile, worst and how many over 50 ms of the ticks that {@code which} accepts. */
    private static String ticks(java.util.function.Predicate<long[]> which) {
        long[] times;
        synchronized (TICKS) {
            times = TICKS.stream().filter(which).mapToLong(tick -> tick[1]).sorted().toArray();
        }
        if (times.length == 0) return "no ticks";
        return String.format(Locale.ROOT, "%d ticks, mean %.2f ms, p99 %.2f ms, worst %.2f ms, %d over 50 ms", times.length,
                Arrays.stream(times).sum() / 1e6 / times.length, times[times.length * 99 / 100] / 1e6, times[times.length - 1] / 1e6,
                Arrays.stream(times).filter(time -> time > 50_000_000).count());
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (!measuring) return;
        long now = System.nanoTime(), cpuNow = THREADS.getCurrentThreadCpuTime();
        if (last != 0 && count < FRAMES.length) FRAMES[count++] = now - last;
        if (last != 0) cpu += cpuNow - lastCpu;
        last = now;
        lastCpu = cpuNow;
    }

    @SubscribeEvent
    static void living(RenderLivingEvent.Pre<?, ?> event) {
        if (measuring && event.getEntity() instanceof Villager) drawn++;
    }

    /** From, relative to the centre, and the yaw and pitch of each viewpoint. */
    private static final double[][] VIEWS = views();

    private static double[][] views() {
        var out = new double[11][];
        // In the streets with most villagers in view: the district, counted round the tower, and the yaw.
        int[][] streets = {{0, 90}, {0, 180}, {1, 90}, {1, 180}, {2, 270}, {3, 180}, {4, 270}, {6, 0}, {7, 0}};
        for (int i = 0; i < streets.length; i++) {
            double angle = (streets[i][0] + 0.5) * Math.PI / 4;
            out[i] = new double[] {Math.cos(angle) * 86, 1, Math.sin(angle) * 86, streets[i][1], 5};
        }
        out[9] = new double[] {0, 5, 60, 180, 5};
        out[10] = new double[] {-45, 40, 45, -135, 40};
        return out;
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) throws Exception {
        var game = Minecraft.getInstance();
        if (LABEL == null || game.player == null) return;
        if (game.screen != null) {
            if (!(game.screen instanceof net.minecraft.client.gui.screens.PauseScreen)) return;
            game.setScreen(null);
        }
        ticks++;
        var player = game.player;
        var server = game.getSingleplayerServer();
        if (ticks == 40 && !STAY) {
            for (String command : new String[] {"gamemode spectator", "time set noon", "weather clear", "gamerule doDaylightCycle false",
                    "gamerule doWeatherCycle false", "gamerule doMobSpawning false"}) player.connection.sendCommand(command);
        }
        if (ticks < (ARRIVE ? 2 : 60)) return;
        if (STAY && capital == null) capital = player.blockPosition();
        if (capital == null) {
            if (ticks % 20 == 0) server.execute(() -> Settlements.get(server.overworld()).capital().ifPresent(found -> capital = found.center));
            if (!asked && ticks > 100) {
                asked = true;
                player.connection.sendCommand("tp @s 1500 200 700");
            }
            if (asked && ticks == 200) player.connection.sendCommand("rpg settlements capital build");
            return;
        }
        since++;
        if (PROFILE && recording == null) {
            recording = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
            recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
            recording.start();
        }
        // Ten more seconds at the first view, while the world loads and the code warms up.
        int rest = ARRIVE ? 1 : 400;
        if (since > 1 && since < rest) return;
        int turn = Math.max(0, since - rest);
        int step = turn / (WARMUP + MEASURE), phase = since == 1 ? 0 : turn % (WARMUP + MEASURE);
        if (step >= (STAY ? 8 : VIEWS.length)) {
            long[] every = Arrays.copyOf(ALL, allCount);
            Arrays.sort(every);
            REPORT.append(String.format(Locale.ROOT, "frames: p99 %.2f ms, worst %.2f ms, %d over 50 ms%n", every[allCount * 99 / 100] / 1e6,
                    every[allCount - 1] / 1e6, Arrays.stream(every).filter(time -> time > 50_000_000).count()));
            REPORT.append("server, measured: ").append(ticks(tick -> tick[3] >= 0)).append(System.lineSeparator());
            REPORT.append("server, before the capital: ").append(ticks(tick -> tick[4] == 0)).append(System.lineSeparator());
            var csv = new StringBuilder("ms,duration_ms,players,view,capital\n");
            synchronized (TICKS) {
                for (var tick : TICKS) csv.append(String.format(Locale.ROOT, "%.1f,%.4f,%d,%d,%d%n", (tick[0] - TICKS.getFirst()[0]) / 1e6, tick[1] / 1e6, tick[2], tick[3], tick[4]));
            }
            Files.writeString(Path.of("bench_" + LABEL + "_ticks.csv"), csv);
            REPORT.append(String.format(Locale.ROOT, "all: %.1f fps, %.3f ms a frame, cpu %.3f ms, %.1f villagers a frame, server %.2f ms%n", allFrames * 1e9 / allNanos,
                    allNanos / 1e6 / allFrames, allCpu / 1e6 / allFrames, allDrawn / (double) allFrames, allServer / step));
            Files.writeString(Path.of("bench_" + LABEL + ".txt"), REPORT);
            if (recording != null) {
                recording.stop();
                recording.dump(Path.of("bench_" + LABEL + ".jfr"));
            }
            game.stop();
            return;
        }
        if (STAY) player.setYRot(step * 45);
        if (phase == 0 && !STAY) {
            var v = VIEWS[step];
            player.connection.sendCommand(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f %.1f %.1f", capital.getX() + v[0], capital.getY() + v[1],
                    capital.getZ() + v[2], v[3], v[4]));
        }
        if (phase == WARMUP) {
            count = 0;
            view = step;
            last = drawn = cpu = gpu = gpuSamples = 0;
            serverMs = 0;
            measuring = true;
        }
        if (measuring) {
            if (GPU != null) gpu += Integer.parseInt(Files.readString(GPU).trim());
            serverMs += server.getAverageTickTimeNanos() / 1e6;
            gpuSamples++;
        }
        if (phase == WARMUP + MEASURE - 1) {
            measuring = false;
            long total = Arrays.stream(FRAMES, 0, count).sum();
            long[] sorted = Arrays.copyOf(FRAMES, count);
            Arrays.sort(sorted);
            int loaded = 0;
            for (var entity : game.level.entitiesForRendering()) if (entity instanceof Villager) loaded++;
            String line = String.format(Locale.ROOT, "view %d: %.1f fps, median %.2f ms, cpu %.2f ms, p99 %.2f ms, %.1f villagers a frame of %d loaded, server %.2f ms, gpu %s%n",
                    step, count * 1e9 / total, sorted[count / 2] / 1e6, cpu / 1e6 / count, sorted[count * 99 / 100] / 1e6, drawn / (double) count, loaded,
                    serverMs / gpuSamples, GPU == null ? "no data" : gpu / gpuSamples + "%");
            REPORT.append(line);
            System.arraycopy(FRAMES, 0, ALL, allCount, Math.min(count, ALL.length - allCount));
            allCount += Math.min(count, ALL.length - allCount);
            allFrames += count;
            allNanos += total;
            allCpu += cpu;
            allDrawn += drawn;
            allServer += serverMs / gpuSamples;
            LogUtils.getLogger().info("Bench {}", line.trim());
            if (step % 4 == 0) Screenshot.grab(game.gameDirectory, "bench_" + LABEL + "_" + step + ".png", game.getMainRenderTarget(), message -> {});
        }
    }
}
