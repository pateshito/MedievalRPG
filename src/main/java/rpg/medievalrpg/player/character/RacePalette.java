package rpg.medievalrpg.player.character;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The colours each race and species is offered, and with them the look of every villager. Both sides know them: the client
 * paints with them and the server needs them for what children take after their parents.
 */
public final class RacePalette {
    private static final String OPTIONS = "/assets/medievalrpg/race_appearance.json";
    private static Map<String, int[][]> raceColours;
    /** The coats and manes of each species, null where it has those of its race. */
    private static Map<Breed, int[][]> breedColours;
    private static int[][] shared;
    private static Map<String, int[]> classColours;
    private static final Map<String, Map<String, int[]>> outfitColours = new HashMap<>();

    private RacePalette() {}

    /** The swatches offered for colour {@code index} (see {@link CharacterAppearance#SKIN}...) of this race and species. */
    public static int[] swatches(String race, Breed breed, int index) {
        load();
        if (index <= CharacterAppearance.HAIR && breed != Breed.FOX && race.equals("beastfolk")) {
            var own = breedColours.get(breed);
            if (own != null && own[index] != null) return own[index];
        }
        if (index <= CharacterAppearance.EYES) return raceColours.getOrDefault(race, raceColours.get("human"))[index];
        return shared[index - CharacterAppearance.CLOTH];
    }

    /** Starting dyes for this outfit. A race may inherit the common colours of any class. */
    public static int[] classColours(ResourceLocation race, ResourceLocation archetype) {
        load();
        if (archetype == null) return null;
        String job = archetype.getPath();
        return outfitColours.getOrDefault(race.getPath(), Map.of()).getOrDefault(job, classColours.get(job));
    }

    /** The look of a villager: picked from its UUID, always the same, with colours from the race's swatches. The species only counts for the beastfolk. */
    public static CharacterAppearance villager(UUID id, String race, boolean female, Breed breed) {
        long seed = id.getMostSignificantBits() ^ id.getLeastSignificantBits();
        var whole = CharacterAppearance.villager(id, female);
        var look = whole;
        // These beards are opt-in. Preserve the appearance of existing villagers with the same UUID.
        switch (race) {
            case "elf", "dark_elf", "goblin", "beastfolk", "ratman", "lizardman" -> look = look.withChoice(CharacterAppearance.BEARD, 0);
        }
        if (race.equals("beastfolk")) {
            look = look.withBreed(breed);
            for (int choice : new int[] {CharacterAppearance.NOSE, CharacterAppearance.EARS, CharacterAppearance.STYLE}) look = look.withChoice(choice, whole.choice(choice));
            if (breed.bare()) look = look.withChoice(CharacterAppearance.BEARD, whole.choice(CharacterAppearance.BEARD));
        }
        var random = new Random(seed ^ 0x5DEECE66DL);
        for (int i = 0; i < CharacterAppearance.COLOURS; i++) {
            int[] values = swatches(race, look.breed(), i);
            look = look.withColour(i, values[random.nextInt(values.length)]);
        }
        // Most villagers keep their race's usual face marks and wear no accessory.
        if (random.nextInt(3) > 0) look = look.withChoice(CharacterAppearance.MARKS, CharacterAppearance.RACE_DEFAULT);
        if (random.nextInt(4) > 0) look = look.withChoice(CharacterAppearance.ACCESSORY, CharacterAppearance.RACE_DEFAULT);
        return look;
    }

    private static synchronized void load() {
        if (raceColours != null) {
            return;
        }
        try (var stream = RacePalette.class.getResourceAsStream(OPTIONS)) {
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
