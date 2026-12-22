package rpg.medievalrpg.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Paints the race models' skins from a look. Each model comes with a base texture and a mask, and a sheet of face
 * stamps with its own mask ({@code tools/race_models.py} writes them): the chosen marks, brows, eyes and mouth are
 * copied onto the head's front, then every texel whose colour the player chooses (its channel in the mask's red, its
 * brightness times 128 in green) is painted in the chosen colour. The skin is made once per look and kept while used.
 */
public final class RaceTextures {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String OPTIONS = "/assets/medievalrpg/race_appearance.json";
    private static final int CREAM = 0xF2E6CC;
    private static final int CACHE = 160;
    /** A skin drawn this recently is never dropped: a crowd larger than the cache would repaint them all every frame. */
    private static final long KEEP_NANOS = 10_000_000_000L;

    private static Map<String, int[][]> raceColours;
    private static int[][] shared;
    private static Map<String, int[]> classColours;
    private static final Map<String, Map<String, int[]>> outfitColours = new HashMap<>();
    private static final Map<String, Sheet[]> SOURCES = new HashMap<>();
    private static final LinkedHashMap<String, Made> MADE = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Made> eldest) {
            if (size() > CACHE && System.nanoTime() - eldest.getValue().used > KEEP_NANOS) {
                Minecraft.getInstance().getTextureManager().release(eldest.getValue().texture);
                return true;
            }
            return false;
        }
    };

    /** The pixels (ABGR) of a texture the skins are painted from. */
    private record Sheet(int width, int height, int[] pixels) {}

    private static final class Made {
        final ResourceLocation texture;
        long used = System.nanoTime();

        Made(ResourceLocation texture) {
            this.texture = texture;
        }
    }

    private RaceTextures() {}

    /** The race path of a model key such as {@code dark_elf_female}. */
    public static String race(String key) {
        return key.substring(0, key.lastIndexOf('_'));
    }

    /** The swatches offered for colour {@code index} (see {@link CharacterAppearance#SKIN}...) of this race. */
    public static int[] swatches(String key, int index) {
        load();
        if (index <= CharacterAppearance.EYES) {
            var found = raceColours.getOrDefault(race(key), raceColours.get("human"));
            return found[index];
        }
        return shared[index - CharacterAppearance.CLOTH];
    }

    /** Starting dyes for this outfit. A race may inherit the common colours of any class. */
    public static int[] classColours(ResourceLocation race, ResourceLocation archetype) {
        load();
        if (archetype == null) return null;
        String job = archetype.getPath();
        return outfitColours.getOrDefault(race.getPath(), Map.of()).getOrDefault(job, classColours.get(job));
    }

    /** The look of a villager: picked from its UUID, always the same, with colours from the race's swatches. */
    public static CharacterAppearance villager(UUID id, String key) {
        long seed = id.getMostSignificantBits() ^ id.getLeastSignificantBits();
        var look = CharacterAppearance.random(seed, key.endsWith("_female"));
        // These beards are opt-in. Preserve the appearance of existing villagers with the same UUID.
        switch (race(key)) {
            case "elf", "dark_elf", "goblin", "beastfolk" -> look = look.withChoice(CharacterAppearance.BEARD, 0);
        }
        var random = new Random(seed ^ 0x5DEECE66DL);
        for (int i = 0; i < CharacterAppearance.COLOURS; i++) {
            int[] values = swatches(key, i);
            look = look.withColour(i, values[random.nextInt(values.length)]);
        }
        // Most villagers keep their race's usual face marks and wear no accessory.
        if (random.nextInt(3) > 0) look = look.withChoice(CharacterAppearance.MARKS, CharacterAppearance.RACE_DEFAULT);
        if (random.nextInt(4) > 0) look = look.withChoice(CharacterAppearance.ACCESSORY, CharacterAppearance.RACE_DEFAULT);
        return look;
    }

    /** The skin of model {@code key} painted with {@code look}. */
    public static ResourceLocation texture(String key, CharacterAppearance look) {
        return texture(key, look, id(key, look));
    }

    /** The name of the skin of {@code look}, the same for every look painted alike. */
    public static String id(String key, CharacterAppearance look) {
        load();
        int[] colours = channels(key, look);
        int[] stamps = Looks.stamps(key, look);
        var name = new StringBuilder(key);
        for (int i = 1; i < colours.length; i++) {
            if (i != 2 && i != 3 && i != 8) { // blush, lip and light fur follow the skin
                name.append('_').append(Integer.toHexString(colours[i]));
            }
        }
        for (int stamp : stamps) {
            name.append('_').append(stamp);
        }
        return name.toString();
    }

    /** As {@link #texture(String, CharacterAppearance)}, for who already has the {@link #id} of the look. */
    public static ResourceLocation texture(String key, CharacterAppearance look, String id) {
        var made = MADE.get(id);
        if (made != null) {
            made.used = System.nanoTime();
            return made.texture;
        }
        var location = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dynamic/race/" + id);
        var image = paint(key, channels(key, look), Looks.stamps(key, look));
        if (image == null) {
            return ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
        }
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
        MADE.put(id, new Made(location));
        return location;
    }

    private static NativeImage paint(String key, int[] channels, int[] stamps) {
        var sources = SOURCES.computeIfAbsent(key, RaceTextures::read);
        if (sources == null) {
            return null;
        }
        int w = sources[0].width();
        int h = sources[0].height();
        int[] texels = sources[0].pixels().clone();
        int[] masks = sources[1].pixels().clone();
        Sheet atlas = sources[2];
        Sheet atlasMask = sources[3];
        int[] face = RaceModelLayers.FACES.get(key);
        int fu = face[0], fv = face[1], fw = face[2], fh = face[3];
        for (int kind = 0; kind < stamps.length; kind++) {
            for (int j = 0; j < fh; j++) {
                for (int i = 0; i < fw; i++) {
                    int sx = stamps[kind] * fw + i;
                    int sy = kind * fh + j;
                    int texel = atlas.pixels()[sy * atlas.width() + sx];
                    if ((texel >>> 24) != 0) {
                        texels[(fv + j) * w + fu + i] = texel;
                        masks[(fv + j) * w + fu + i] = atlasMask.pixels()[sy * atlasMask.width() + sx];
                    }
                }
            }
        }
        var out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int texel = texels[y * w + x]; // ABGR
                int m = masks[y * w + x];
                int channel = m & 0xFF;
                if ((m >>> 24) != 0 && channel > 0 && channel < channels.length) {
                    texel = shade(channels[channel], ((m >>> 8) & 0xFF) / 128F);
                }
                out.setPixelRGBA(x, y, texel);
            }
        }
        return out;
    }

    /** The colour of each mask channel; the same arithmetic as channel_colours in tools/race_models.py. */
    static int[] channels(String key, CharacterAppearance look) {
        int skin = Looks.colour(key, look, CharacterAppearance.SKIN);
        int r = skin >> 16 & 0xFF;
        int g = skin >> 8 & 0xFF;
        int b = skin & 0xFF;
        int blush = rgb(Math.min(255, r + 6), (int) (g * 0.86), (int) (b * 0.86));
        int lip = rgb(Math.round(r * 0.88F), Math.round((int) (g * 0.72) * 0.88F), Math.round((int) (b * 0.72) * 0.88F));
        int furLight = mix(skin, CREAM, 0.62F);
        return new int[] {0, skin, blush, lip, Looks.colour(key, look, CharacterAppearance.HAIR),
                Looks.colour(key, look, CharacterAppearance.EYES), Looks.colour(key, look, CharacterAppearance.CLOTH),
                Looks.colour(key, look, CharacterAppearance.CLOTH2), furLight,
                Looks.colour(key, look, CharacterAppearance.MARK_COLOUR)};
    }

    private static int shade(int rgb, float factor) {
        int r = Math.min(255, Math.round((rgb >> 16 & 0xFF) * factor));
        int g = Math.min(255, Math.round((rgb >> 8 & 0xFF) * factor));
        int b = Math.min(255, Math.round((rgb & 0xFF) * factor));
        return 0xFF000000 | b << 16 | g << 8 | r;
    }

    private static int rgb(int r, int g, int b) {
        return r << 16 | g << 8 | b;
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
        int g = Math.round((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return rgb(r, g, bl);
    }

    private static Sheet[] read(String key) {
        var resources = Minecraft.getInstance().getResourceManager();
        try {
            String[] names = {"_base", "_mask", "_face", "_face_mask"};
            Sheet[] images = new Sheet[names.length];
            for (int i = 0; i < names.length; i++) {
                var location = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/entity/race/" + key + names[i] + ".png");
                try (var stream = resources.open(location); var image = NativeImage.read(stream)) {
                    images[i] = new Sheet(image.getWidth(), image.getHeight(), image.getPixelsRGBA());
                }
            }
            return images;
        } catch (IOException exception) {
            LOGGER.error("Missing race model texture for {}", key, exception);
            return null;
        }
    }

    private static synchronized void load() {
        if (raceColours != null) {
            return;
        }
        try (var stream = RaceTextures.class.getResourceAsStream(OPTIONS)) {
            if (stream == null) {
                throw new IOException("Missing " + OPTIONS);
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            shared = new int[][] {hexes(root.getAsJsonArray("cloth")), hexes(root.getAsJsonArray("cloth2")),
                    hexes(root.getAsJsonArray("paint"))};
            classColours = dyes(root.getAsJsonObject("classes"));
            var races = new HashMap<String, int[][]>();
            for (var entry : root.getAsJsonObject("races").entrySet()) {
                var race = entry.getValue().getAsJsonObject();
                if (race.has("classes")) {
                    outfitColours.put(entry.getKey(), dyes(race.getAsJsonObject("classes")));
                }
                races.put(entry.getKey(), new int[][] {hexes(race.getAsJsonArray("skin")), hexes(race.getAsJsonArray("hair")),
                        hexes(race.getAsJsonArray("eyes"))});
            }
            raceColours = races;
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Unable to read " + OPTIONS, exception);
        }
    }

    private static Map<String, int[]> dyes(JsonObject classes) {
        var pairs = new HashMap<String, int[]>();
        for (var entry : classes.entrySet()) {
            int[] colours = hexes(entry.getValue().getAsJsonArray());
            if (colours.length != 2) throw new IllegalArgumentException("Expected two dyes for " + entry.getKey());
            pairs.put(entry.getKey(), colours);
        }
        return pairs;
    }

    private static int[] hexes(JsonArray array) {
        int[] out = new int[array.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = Integer.parseInt(array.get(i).getAsString().substring(1), 16);
        }
        return out;
    }
}
