package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.village.Settlements;

import java.util.Locale;

/**
 * Development aid, in dev runs only: with MEDIEVALRPG_DEVSIDES set and a world with a capital, freezes time at several
 * places among its people and compares the picture with and without the sides {@code BakedParts} leaves out, pixel by
 * pixel, with the frames right before and after. Then draws the same frozen place for a while with and without them, one
 * frame each, and times the entities alone, so nothing else the computer does favours either. Logs both, closes the game.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DevSides {
    private static final boolean ENABLED = System.getenv("MEDIEVALRPG_DEVSIDES") != null;
    private static final int VIEWS = 16, WAIT = 75;
    private static final java.lang.management.ThreadMXBean THREADS = java.lang.management.ManagementFactory.getThreadMXBean();
    /** Processor time and frames of the entities, without and with the hidden sides: of this view, and of all. */
    private static final long[] spent = new long[2], frames = new long[2], allSpent = new long[2], allFrames = new long[2];
    private static long entities;
    private static boolean timing;
    private static volatile BlockPos capital;
    private static int ticks, tries, frame = -1;
    private static boolean everything;
    private static NativeImage first, again;

    private DevSides() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void stage(RenderLevelStageEvent event) {
        if (ENABLED && everything && event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) RaceModel.fromCamera(false);
        if (!timing) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) entities = THREADS.getCurrentThreadCpuTime();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            spent[everything ? 1 : 0] += THREADS.getCurrentThreadCpuTime() - entities;
            frames[everything ? 1 : 0]++;
            everything = !everything;
        }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (!ENABLED || game.player == null) return;
        if (game.screen != null) game.setScreen(null);
        var send = game.player.connection;
        ticks++;
        if (ticks == 40) {
            game.options.hideGui = true;
            for (String command : new String[] {"gamemode spectator", "time set noon", "weather clear", "gamerule doDaylightCycle false",
                    "gamerule doMobSpawning false"}) send.sendCommand(command);
            var server = game.getSingleplayerServer();
            server.execute(() -> Settlements.get(server.overworld()).capital().ifPresent(found -> capital = found.center));
        }
        if (ticks < 100 || capital == null) return;
        int view = (ticks - 100) / WAIT, phase = (ticks - 100) % WAIT;
        if (view >= VIEWS) {
            LogUtils.getLogger().info("DevSides entities, all views: {}", times(allSpent, allFrames));
            game.stop();
            return;
        }
        if (phase == 0) {
            send.sendCommand("tick unfreeze");
            double angle = (view / 2 + .5) * Math.PI / 4;
            send.sendCommand(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f %d %d", capital.getX() + Math.cos(angle) * 86,
                    capital.getY() + (view % 2 == 0 ? 0.2 : 6), capital.getZ() + Math.sin(angle) * 86, view * 97 % 360, view % 2 == 0 ? 5 : 35));
        }
        if (phase == 35) send.sendCommand("tick freeze");
        if (phase == 45) frame = 0;
        if (phase == 52) timing = true;
        if (phase == WAIT - 1) {
            timing = everything = false;
            LogUtils.getLogger().info("DevSides view {} entities: {}", view, times(spent, frames));
            for (int i = 0; i < 2; i++) {
                allSpent[i] += spent[i];
                allFrames[i] += frames[i];
                spent[i] = frames[i] = 0;
            }
        }
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (frame < 0) return;
        var target = Minecraft.getInstance().getMainRenderTarget();
        switch (frame++) {
            case 1 -> {
                first = Screenshot.takeScreenshot(target);
                everything = true;
            }
            case 2 -> {
                again = Screenshot.takeScreenshot(target);
                everything = false;
            }
            case 3 -> {
                try (var after = Screenshot.takeScreenshot(target); var before = first; var all = again) {
                    // Lava, fire and water move on at every tick: again until a neighbour is from the same one. A side
                    // missing where it should show would never match.
                    int differing = Math.min(differ(before, all), differ(after, all));
                    if (differing > 0 && ++tries < 8) {
                        frame = 0;
                        return;
                    }
                    int people = 0;
                    for (var entity : Minecraft.getInstance().level.entitiesForRendering()) {
                        if (entity instanceof net.minecraft.world.entity.npc.Villager && entity.distanceTo(Minecraft.getInstance().player) < 40) people++;
                    }
                    LogUtils.getLogger().info("DevSides view {}: {} pixels differ with the hidden sides drawn (attempt {}), {} villagers near",
                            (ticks - 100) / WAIT, differing, tries + 1, people);
                    tries = 0;
                }
                frame = -1;
            }
            default -> {}
        }
    }

    private static String times(long[] spent, long[] frames) {
        return String.format(Locale.ROOT, "%.3f ms a frame without the hidden sides, %.3f ms with them (%d frames)",
                spent[0] / 1e6 / Math.max(1, frames[0]), spent[1] / 1e6 / Math.max(1, frames[1]), frames[0] + frames[1]);
    }

    private static int differ(NativeImage a, NativeImage b) {
        int[] x = a.getPixelsRGBA(), y = b.getPixelsRGBA();
        int count = 0;
        for (int i = 0; i < x.length; i++) if (x[i] != y[i]) count++;
        return count;
    }
}
