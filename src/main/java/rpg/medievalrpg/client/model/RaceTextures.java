package rpg.medievalrpg.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;

/**
 * Paints the race models' skins from a look. Each model comes with a base texture and a mask
 * ({@code tools/race_models.py} writes both): every texel the player chooses the colour of has, in the mask, its
 * channel in red (skin, blush, lip, hair, eyes, cloth, second cloth, light fur) and its brightness, times 128, in
 * green. The skin is the base with those texels painted in the chosen colours, made once per look and kept while it
 * is in use.
 */
public final class RaceTextures {
    public static final int SKIN = 0;
    public static final int HAIR = 1;
    public static final int EYES = 2;
    public static final int CLOTH = 3;
    public static final int CLOTH2 = 4;
    public static final int STYLE = 5;
    public static final int BEARD = 6;
    /** Choices a look has, in the order of {@link CharacterAppearance#choices()}. */
    public static final int CHOICES = 7;

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String OPTIONS = "/assets/medievalrpg/race_appearance.json";
    private static final int CREAM = 0xF2E6CC;
    private static final int CACHE = 384;

    private static Map<String, int[][]> raceColours;
    private static int[] cloth;
    private static int[] cloth2;
    private static final Map<String, NativeImage[]> SOURCES = new HashMap<>();
    private static final LinkedHashMap<String, ResourceLocation> MADE = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() > CACHE) {
                Minecraft.getInstance().getTextureManager().release(eldest.getValue());
                return true;
            }
            return false;
        }
    };

    private RaceTextures() {}

    /** The race path of a model key such as {@code dark_elf_female}. */
    public static String race(String key) {
        return key.substring(0, key.lastIndexOf('_'));
    }

    /** How many values choice {@code choice} has for this model. */
    public static int count(String key, int choice) {
        load();
        return switch (choice) {
            case STYLE -> RaceModelLayers.CHOICES.get(key)[0];
            case BEARD -> RaceModelLayers.CHOICES.get(key)[1];
            case CLOTH -> cloth.length;
            case CLOTH2 -> cloth2.length;
            default -> colours(race(key))[choice].length;
        };
    }

    /** The colour (0xRRGGBB) of a colour choice, or -1 for hair styles and beards. */
    public static int colour(String key, int choice, int value) {
        load();
        int[] values = switch (choice) {
            case CLOTH -> cloth;
            case CLOTH2 -> cloth2;
            case SKIN, HAIR, EYES -> colours(race(key))[choice];
            default -> null;
        };
        return values == null ? -1 : values[Math.floorMod(value, values.length)];
    }

    /** The look of a villager: picked from its UUID, always the same. */
    public static CharacterAppearance villager(UUID id, boolean female) {
        return CharacterAppearance.random(id.getMostSignificantBits() ^ id.getLeastSignificantBits(), female);
    }

    /** The skin of model {@code key} painted with {@code look}. */
    public static ResourceLocation texture(String key, CharacterAppearance look) {
        load();
        int[] choices = look.choices();
        var name = new StringBuilder(key);
        for (int choice = SKIN; choice <= CLOTH2; choice++) {
            name.append('_').append(Math.floorMod(choices[choice], count(key, choice)));
        }
        String id = name.toString();
        var made = MADE.get(id);
        if (made != null) {
            return made;
        }
        var location = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dynamic/race/" + id);
        var image = paint(key, look);
        if (image == null) {
            return ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
        }
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
        MADE.put(id, location);
        return location;
    }

    private static NativeImage paint(String key, CharacterAppearance look) {
        var sources = SOURCES.computeIfAbsent(key, RaceTextures::read);
        if (sources == null) {
            return null;
        }
        NativeImage base = sources[0];
        NativeImage mask = sources[1];
        int[] channels = channels(key, look);
        var out = new NativeImage(base.getWidth(), base.getHeight(), true);
        for (int y = 0; y < base.getHeight(); y++) {
            for (int x = 0; x < base.getWidth(); x++) {
                int texel = base.getPixelRGBA(x, y); // ABGR
                int m = mask.getPixelRGBA(x, y);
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
        int skin = colour(key, SKIN, look.skin());
        int r = skin >> 16 & 0xFF;
        int g = skin >> 8 & 0xFF;
        int b = skin & 0xFF;
        int blush = rgb(Math.min(255, r + 6), (int) (g * 0.86), (int) (b * 0.86));
        int lip = rgb(Math.round(r * 0.88F), Math.round((int) (g * 0.72) * 0.88F), Math.round((int) (b * 0.72) * 0.88F));
        int furLight = mix(skin, CREAM, 0.62F);
        return new int[] {0, skin, blush, lip, colour(key, HAIR, look.hair()), colour(key, EYES, look.eyes()),
                colour(key, CLOTH, look.cloth()), colour(key, CLOTH2, look.cloth2()), furLight};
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

    private static NativeImage[] read(String key) {
        var resources = Minecraft.getInstance().getResourceManager();
        try {
            NativeImage[] images = new NativeImage[2];
            String[] names = {"_base", "_mask"};
            for (int i = 0; i < 2; i++) {
                var location = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/entity/race/" + key + names[i] + ".png");
                try (var stream = resources.open(location)) {
                    images[i] = NativeImage.read(stream);
                }
            }
            return images;
        } catch (IOException exception) {
            LOGGER.error("Missing race model texture for {}", key, exception);
            return null;
        }
    }

    private static int[][] colours(String race) {
        var found = raceColours.get(race);
        return found != null ? found : raceColours.get("human");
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
            cloth = hexes(root.getAsJsonArray("cloth"));
            cloth2 = hexes(root.getAsJsonArray("cloth2"));
            var races = new HashMap<String, int[][]>();
            for (var entry : root.getAsJsonObject("races").entrySet()) {
                var race = entry.getValue().getAsJsonObject();
                races.put(entry.getKey(), new int[][] {hexes(race.getAsJsonArray("skin")), hexes(race.getAsJsonArray("hair")),
                        hexes(race.getAsJsonArray("eyes"))});
            }
            raceColours = races;
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Unable to read " + OPTIONS, exception);
        }
    }

    private static int[] hexes(JsonArray array) {
        int[] out = new int[array.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = Integer.parseInt(array.get(i).getAsString().substring(1), 16);
        }
        return out;
    }
}
