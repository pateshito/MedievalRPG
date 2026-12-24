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
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Paints the race models' skins from a look. Each model comes with a base texture and a mask, and a sheet of face
 * stamps with its own mask ({@code tools/race_models.py} writes them): the chosen marks, brows, eyes and mouth are
 * copied onto the head's front, then every texel whose colour the player chooses (its channel in the mask's red, its
 * brightness times 128 in green) is painted in the chosen colour. A species of the beastfolk has a coat too: a mask with
 * only the fur it paints otherwise. The skin is made once per look and kept while used.
 */
public final class RaceTextures {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String OPTIONS = "/assets/medievalrpg/race_appearance.json";
    private static final int CREAM = 0xF2E6CC;

    /** Colours nobody chooses, as FIXED in tools/race_models.py: ink, bone and bare flesh, after the channels of the look. */
    private static final int INK = 0x1B1512, BONE = 0xE7DFC4, FLESH = 0xC48C84;
    private static final int CHOSEN = 10;

    private static Map<String, int[][]> raceColours;
    /** The coats and manes of each species, null where it has those of its race. */
    private static Map<Breed, int[][]> breedColours;
    private static int[][] shared;
    private static Map<String, int[]> classColours;
    private static final Map<String, Map<String, int[]>> outfitColours = new HashMap<>();
    private static final Map<String, Sheet[]> SOURCES = new HashMap<>();
    private static final Map<String, Sheet> COATS = new HashMap<>();
    static final ResourceLocation MISSING = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    /**
     * Names of released skins, to be used again: the game remembers a way of drawing for every texture name it has ever
     * seen, and never forgets one.
     */
    private static final ArrayDeque<ResourceLocation> FREE = new ArrayDeque<>();
    private static int named;
    private static final RaceTextureCache MADE = new RaceTextureCache(texture -> {
        Minecraft.getInstance().getTextureManager().release(texture);
        FREE.add(texture);
    });

    /** The pixels (ABGR) of a texture the skins are painted from. */
    private record Sheet(int width, int height, int[] pixels) {}

    private RaceTextures() {}

    public static void trimCache() {
        MADE.trim(System.nanoTime());
    }

    public static void clearCache() {
        MADE.clear();
    }

    /** The resource packs changed: the skins are painted again from their sheets. */
    public static void reload() {
        MADE.clear();
        SOURCES.clear();
        COATS.clear();
    }

    /** Whether every pixel of a rectangle of the skins of model {@code key} is solid, whatever the look. */
    static BakedParts.Solid solid(String key) {
        var sources = SOURCES.computeIfAbsent(key, RaceTextures::read);
        if (sources == null) return null;
        // Looks only repaint solid pixels and the face stamps only add solid ones.
        var base = sources[0];
        return (u0, v0, u1, v1) -> {
            int x0 = (int) Math.floor(u0 * base.width() + 1e-3), x1 = (int) Math.ceil(u1 * base.width() - 1e-3);
            int y0 = (int) Math.floor(v0 * base.height() + 1e-3), y1 = (int) Math.ceil(v1 * base.height() - 1e-3);
            if (x0 < 0 || y0 < 0 || x1 > base.width() || y1 > base.height()) return false;
            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) if (base.pixels()[y * base.width() + x] >>> 24 != 0xFF) return false;
            }
            return true;
        };
    }

    /** The race path of a model key such as {@code dark_elf_female}. */
    public static String race(String key) {
        return key.substring(0, key.lastIndexOf('_'));
    }

    /** The swatches offered for colour {@code index} (see {@link CharacterAppearance#SKIN}...) of this race and species. */
    public static int[] swatches(String key, Breed breed, int index) {
        load();
        if (index <= CharacterAppearance.HAIR && breed != Breed.FOX && race(key).equals("beastfolk")) {
            var own = breedColours.get(breed);
            if (own != null && own[index] != null) return own[index];
        }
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
        return villager(id, key, Breed.of(id));
    }

    /** As {@link #villager(UUID, String)}, for who is known to be of a species. It only counts for the beastfolk. */
    public static CharacterAppearance villager(UUID id, String key, Breed breed) {
        long seed = id.getMostSignificantBits() ^ id.getLeastSignificantBits();
        var whole = CharacterAppearance.villager(id, key.endsWith("_female"));
        var look = whole;
        // These beards are opt-in. Preserve the appearance of existing villagers with the same UUID.
        switch (race(key)) {
            case "elf", "dark_elf", "goblin", "beastfolk", "ratman", "lizardman" -> look = look.withChoice(CharacterAppearance.BEARD, 0);
        }
        if (race(key).equals("beastfolk")) {
            look = look.withBreed(breed);
            for (int choice : new int[] {CharacterAppearance.NOSE, CharacterAppearance.EARS, CharacterAppearance.STYLE}) look = look.withChoice(choice, whole.choice(choice));
            if (breed.bare()) look = look.withChoice(CharacterAppearance.BEARD, whole.choice(CharacterAppearance.BEARD));
        }
        var random = new Random(seed ^ 0x5DEECE66DL);
        for (int i = 0; i < CharacterAppearance.COLOURS; i++) {
            int[] values = swatches(key, look.breed(), i);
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
        for (int i = 1; i < CHOSEN; i++) {
            if (i != 2 && i != 3 && i != 8) { // blush, lip and light fur follow the skin
                name.append('_').append(Integer.toHexString(colours[i]));
            }
        }
        for (int stamp : stamps) {
            name.append('_').append(stamp);
        }
        var breed = Looks.breed(key, look);
        if (breed != Breed.FOX) name.append(coat(breed, key, look));
        return name.toString();
    }

    /** As {@link #texture(String, CharacterAppearance)}, for who already has the {@link #id} of the look. */
    public static ResourceLocation texture(String key, CharacterAppearance look, String id) {
        var made = MADE.get(id, System.nanoTime());
        if (made != null) {
            return made;
        }
        var image = paint(key, look);
        if (image == null) {
            return MISSING;
        }
        var location = FREE.isEmpty() ? ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dynamic/race/" + named++) : FREE.poll();
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
        MADE.put(id, location, System.nanoTime());
        return location;
    }

    /** A new image with the skin of {@code look}, or null without the model's textures. */
    static NativeImage paint(String key, CharacterAppearance look) {
        var sources = SOURCES.computeIfAbsent(key, RaceTextures::read);
        if (sources == null) {
            return null;
        }
        var out = new NativeImage(sources[0].width(), sources[0].height(), true);
        repaint(key, look, out);
        return out;
    }

    /**
     * Paints the skin of {@code look} over {@code out}. Returns the rectangle that changed (left, top, right and bottom,
     * the last two outside it), empty when nothing did, or null when the image cannot hold this model's skin.
     */
    static int[] repaint(String key, CharacterAppearance look, NativeImage out) {
        var sources = SOURCES.computeIfAbsent(key, RaceTextures::read);
        if (sources == null || out == null || out.getWidth() != sources[0].width() || out.getHeight() != sources[0].height()) {
            return null;
        }
        int[] channels = channels(key, look);
        int[] stamps = Looks.stamps(key, look);
        int w = sources[0].width();
        int h = sources[0].height();
        int[] texels = sources[0].pixels().clone();
        int[] masks = sources[1].pixels().clone();
        var breed = Looks.breed(key, look);
        if (breed != Breed.FOX) {
            var coat = COATS.computeIfAbsent(key + coat(breed, key, look), RaceTextures::sheet);
            if (coat != null && coat.pixels().length == masks.length) {
                for (int i = 0; i < masks.length; i++) if (coat.pixels()[i] >>> 24 != 0) masks[i] = coat.pixels()[i];
            }
        }
        Sheet atlas = sources[2];
        Sheet atlasMask = sources[3];
        int[] face = RaceModelLayers.FACES.get(key);
        int fu = face[0], fv = face[1], fw = face[2], fh = face[3];
        for (int kind = 0; kind < stamps.length; kind++) {
            if (stamps[kind] < 0) continue;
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
        int left = w, top = h, right = 0, bottom = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int texel = texels[y * w + x]; // ABGR
                int m = masks[y * w + x];
                int channel = m & 0xFF;
                if ((m >>> 24) != 0 && channel > 0 && channel < channels.length) {
                    texel = shade(channels[channel], ((m >>> 8) & 0xFF) / 128F);
                }
                if (out.getPixelRGBA(x, y) == texel) continue;
                out.setPixelRGBA(x, y, texel);
                left = Math.min(left, x);
                right = Math.max(right, x + 1);
                top = Math.min(top, y);
                bottom = y + 1;
            }
        }
        return right == 0 ? new int[0] : new int[] {left, top, right, bottom};
    }

    /** The end of the name of the coat of {@code look}; the frogs choose theirs. */
    private static String coat(Breed breed, String key, CharacterAppearance look) {
        return "_coat_" + breed.getSerializedName() + (breed.bare() ? "_" + Looks.pattern(Looks.choice(key, look, CharacterAppearance.BEARD)) : "");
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
                Looks.colour(key, look, CharacterAppearance.MARK_COLOUR), INK, BONE, FLESH};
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
        String[] names = {"_base", "_mask", "_face", "_face_mask"};
        Sheet[] images = new Sheet[names.length];
        for (int i = 0; i < names.length; i++) {
            images[i] = sheet(key + names[i]);
            if (images[i] == null) return null;
        }
        return images;
    }

    private static Sheet sheet(String name) {
        var location = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/entity/race/" + name + ".png");
        try (var stream = Minecraft.getInstance().getResourceManager().open(location); var image = NativeImage.read(stream)) {
            return new Sheet(image.getWidth(), image.getHeight(), image.getPixelsRGBA());
        } catch (IOException exception) {
            LOGGER.error("Missing race model texture {}", name, exception);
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
            var breeds = new java.util.EnumMap<Breed, int[][]>(Breed.class);
            var own = root.getAsJsonObject("races").getAsJsonObject("beastfolk").getAsJsonObject("breeds");
            for (var breed : Breed.values()) {
                if (!own.has(breed.getSerializedName())) continue;
                var colours = own.getAsJsonObject(breed.getSerializedName());
                breeds.put(breed, new int[][] {colours.has("skin") ? hexes(colours.getAsJsonArray("skin")) : null,
                        colours.has("hair") ? hexes(colours.getAsJsonArray("hair")) : null});
            }
            breedColours = breeds;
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
