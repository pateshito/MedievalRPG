package rpg.medievalrpg.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Development aid, in dev runs only: with MEDIEVALRPG_BENCH_EDITOR set to a label and a world without a character,
 * drags the free picker of the eye colour of an elf archer over the character screen several times and counts the
 * skins it leaves behind: textures alive, their pixels and the draw keys the game remembers for them. Then saves a
 * screenshot of every tab of every race with a fixed look, to compare one version with another, writes
 * editor_{label}.txt to the game folder and closes the game.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DevEditorBench {
    private static final String LABEL = System.getenv("MEDIEVALRPG_BENCH_EDITOR");
    private static final int WARM = 60, IDLE = 60, STEPS = 55, REST = 20, DRAGS = 5, SETTLE = 260;
    private static final StringBuilder REPORT = new StringBuilder();
    private static final List<Long> FRAMES = new ArrayList<>();
    private static int ticks;
    private static long last;

    private DevEditorBench() {}

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (LABEL == null) return;
        long now = System.nanoTime();
        if (last != 0) FRAMES.add(now - last);
        last = now;
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) throws Exception {
        var game = Minecraft.getInstance();
        if (LABEL == null || !(game.screen instanceof CharacterCreationScreen screen)) return;
        int tick = ticks++;
        if (tick == 0) {
            pose(screen, "elf", 1);
            set(screen, "picker", CharacterAppearance.EYES);
        }
        if (tick == WARM) FRAMES.clear();
        if (tick < WARM + IDLE) return;
        tick -= WARM + IDLE;
        if (tick == 0) note(game, "idle");
        int drag = tick / (STEPS + REST), step = tick % (STEPS + REST);
        if (drag < DRAGS) {
            // Every drag goes along its own height, so no colour comes back.
            int[] box = (int[]) get(screen, "svBox");
            double x = box[0] + 2 + (box[2] - box[0] - 4) * (Math.min(step, STEPS - 1) / (STEPS - 1.0));
            double y = box[1] + 1 + drag * 2; // the lower part of the square is out of view
            if (step == 0) screen.mouseClicked(x, y, 0);
            else if (step < STEPS) screen.mouseDragged(x, y, 0, 1, 0);
            else if (step == STEPS) {
                note(game, "drag " + (drag + 1));
                screen.mouseReleased(x, y, 0);
            }
            return;
        }
        tick -= DRAGS * (STEPS + REST);
        if (tick < SETTLE) return;
        tick -= SETTLE;
        if (tick == 0) {
            grab(game, "drag");
            note(game, "settled");
            set(screen, "picker", -1);
        }
        var races = (List<?>) get(screen, "races");
        int page = tick / 6, phase = tick % 6;
        if (page >= races.size() * 5) {
            note(game, "tour");
            Files.writeString(Path.of("editor_" + LABEL + ".txt"), REPORT);
            game.stop();
            return;
        }
        String race = ((ResourceLocation) races.get(page / 5)).getPath();
        if (phase == 0) pose(screen, race, page % 5);
        if (phase == 4) grab(game, race + "_" + page % 5);
    }

    private static void pose(CharacterCreationScreen screen, String race, int tab) throws Exception {
        var races = (List<?>) get(screen, "races");
        for (int i = 0; i < races.size(); i++) if (((ResourceLocation) races.get(i)).getPath().equals(race)) set(screen, "raceIndex", i);
        set(screen, "tab", tab);
        set(screen, "scroll", 0F);
        if (tab == 1) return;
        var look = CharacterAppearance.random(race.hashCode(), tab % 2 == 0);
        set(screen, "look", look.withColour(CharacterAppearance.EYES, 0x3070C0).withColour(CharacterAppearance.HAIR, 0x804020));
    }

    /** What the drags left: the race skins registered, their pixels, the draw keys, and the frames since the last note. */
    private static void note(Minecraft game, String stage) throws Exception {
        var field = TextureManager.class.getDeclaredField("byPath");
        field.setAccessible(true);
        int textures = 0;
        long bytes = 0;
        for (var entry : ((Map<?, ?>) field.get(game.getTextureManager())).entrySet()) {
            if (!ours(entry.getKey()) || !(entry.getValue() instanceof DynamicTexture texture)) continue;
            textures++;
            if (texture.getPixels() != null) bytes += 4L * texture.getPixels().getWidth() * texture.getPixels().getHeight();
        }
        long[] frames = FRAMES.stream().mapToLong(Long::longValue).sorted().toArray();
        String line = String.format(Locale.ROOT, "%s: %d textures, %.2f MiB, %d draw keys, %.1f fps, p99 %.2f ms, worst %.2f ms", stage, textures,
                bytes / 1048576.0, keys(), frames.length * 1e9 / Arrays.stream(frames).sum(), frames[frames.length * 99 / 100] / 1e6, frames[frames.length - 1] / 1e6);
        REPORT.append(line).append(System.lineSeparator());
        LogUtils.getLogger().info("Editor {}", line);
        FRAMES.clear();
    }

    private static boolean ours(Object key) {
        return key instanceof ResourceLocation id && id.getNamespace().equals(Medievalrpg.MODID) && id.getPath().startsWith("dynamic/");
    }

    /** The game keeps a render type for every texture ever drawn, in the map behind this function. */
    private static int keys() throws Exception {
        var field = RenderType.class.getDeclaredField("ENTITY_CUTOUT_NO_CULL");
        field.setAccessible(true);
        var function = field.get(null);
        for (var inside : function.getClass().getDeclaredFields()) {
            inside.setAccessible(true);
            if (inside.get(function) instanceof Map<?, ?> known) {
                int count = 0;
                for (var key : known.keySet()) if (key.toString().contains(Medievalrpg.MODID + ":dynamic/")) count++;
                return count;
            }
        }
        return -1;
    }

    private static Object get(CharacterCreationScreen screen, String name) throws Exception {
        var field = CharacterCreationScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(screen);
    }

    private static void set(CharacterCreationScreen screen, String name, Object value) throws Exception {
        var field = CharacterCreationScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(screen, value);
    }

    private static void grab(Minecraft game, String name) {
        Screenshot.grab(game.gameDirectory, "editor_" + LABEL + "_" + name + ".png", game.getMainRenderTarget(), message -> {});
    }
}
