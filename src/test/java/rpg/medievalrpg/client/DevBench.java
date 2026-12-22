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
 * bench_{label}.txt, a JFR profile and a screenshot per viewpoint to the game folder, then closes the game.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DevBench {
    private static final String LABEL = System.getenv("MEDIEVALRPG_BENCH");
    /** With MEDIEVALRPG_BENCH_STAY set, plays the world as it is: the player stays where it was saved and only turns round. */
    private static final boolean STAY = System.getenv("MEDIEVALRPG_BENCH_STAY") != null;
    /** With MEDIEVALRPG_BENCH_ARRIVE set too, measures from the first moment, while the world and its people appear. */
    private static final boolean ARRIVE = System.getenv("MEDIEVALRPG_BENCH_ARRIVE") != null;
    private static final int WARMUP = ARRIVE ? 1 : 60, MEASURE = 60;
    private static final Path GPU = Path.of("/sys/class/drm/card1/device/gpu_busy_percent");
    private static final long[] FRAMES = new long[1_000_000];
    private static final StringBuilder REPORT = new StringBuilder();
    private static volatile BlockPos capital;
    private static jdk.jfr.Recording recording;
    private static int ticks, since = -1, count, gpuSamples;
    private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();
    private static long last, lastCpu, cpu, drawn, gpu, allCpu;
    private static long allFrames, allNanos, allDrawn;
    private static double serverMs, allServer;
    private static boolean measuring, asked;

    private DevBench() {}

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
        // Ten more seconds at the first view, while the world loads and the code warms up.
        int rest = ARRIVE ? 1 : 400;
        if (since > 1 && since < rest) return;
        int turn = Math.max(0, since - rest);
        int step = turn / (WARMUP + MEASURE), phase = since == 1 ? 0 : turn % (WARMUP + MEASURE);
        if (step >= (STAY ? 8 : VIEWS.length)) {
            REPORT.append(String.format(Locale.ROOT, "all: %.1f fps, %.3f ms a frame, cpu %.3f ms, %.1f villagers a frame, server %.2f ms%n", allFrames * 1e9 / allNanos,
                    allNanos / 1e6 / allFrames, allCpu / 1e6 / allFrames, allDrawn / (double) allFrames, allServer / step));
            Files.writeString(Path.of("bench_" + LABEL + ".txt"), REPORT);
            recording.stop();
            recording.dump(Path.of("bench_" + LABEL + ".jfr"));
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
            if (recording == null) {
                recording = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
                recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
                recording.start();
            }
            count = 0;
            last = drawn = cpu = gpu = gpuSamples = 0;
            serverMs = 0;
            measuring = true;
        }
        if (measuring) {
            if (Files.exists(GPU)) gpu += Integer.parseInt(Files.readString(GPU).trim());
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
            String line = String.format(Locale.ROOT, "view %d: %.1f fps, median %.2f ms, cpu %.2f ms, p99 %.2f ms, %.1f villagers a frame of %d loaded, server %.2f ms, gpu %d%%%n",
                    step, count * 1e9 / total, sorted[count / 2] / 1e6, cpu / 1e6 / count, sorted[count * 99 / 100] / 1e6, drawn / (double) count, loaded,
                    serverMs / gpuSamples, gpu / gpuSamples);
            REPORT.append(line);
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
