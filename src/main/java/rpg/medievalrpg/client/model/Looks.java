package rpg.medievalrpg.client.model;

import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.player.character.CharacterAppearance;

/**
 * Reads a {@link CharacterAppearance} against a race model: where each choice lives (a group of bones or a face
 * stamp), how many values it has, and what {@link CharacterAppearance#RACE_DEFAULT} stands for on this model.
 */
public final class Looks {
    /** First letter of the bones of each group, in the order of {@link RaceModelLayers#CATEGORIES}. */
    public static final String LETTERS = "sbneao";
    public static final int OUTFIT = 5;
    /** For each appearance choice: its group, or -1 - face kind for face stamps. */
    private static final int[] PLACE = {0, 1, 2, 3, 4, -1 - 2, -1 - 1, -1 - 3, -1 - 0};
    /** For each appearance choice: its position among the defaults' choices (groups, then face kinds). */
    private static final int[] DEFAULT_AT = {0, 1, 2, 3, 4, 8, 7, 9, 6};

    private Looks() {}

    /** How many values choice {@code choice} (see {@link CharacterAppearance#STYLE}...) has on model {@code key}. */
    public static int count(String key, int choice) {
        int place = PLACE[choice];
        return place >= 0 ? RaceModelLayers.GROUPS.get(key)[place] : RaceModelLayers.FACES.get(key)[4 - 1 - place];
    }

    /** The name of value {@code value} of a choice, for its label. */
    public static String name(String key, int choice, int value) {
        int place = PLACE[choice];
        String[] names = RaceModelLayers.NAMES.get(key)[place >= 0 ? place : 6 - 1 - place];
        return names[Math.floorMod(value, names.length)];
    }

    /** The value of a choice on this model: the race's own when the look leaves it to the race, wrapped round. */
    public static int choice(String key, CharacterAppearance look, int choice) {
        int value = look.choice(choice);
        if (value == CharacterAppearance.RACE_DEFAULT) {
            value = RaceModelLayers.DEFAULTS.get(key)[CharacterAppearance.COLOURS + DEFAULT_AT[choice]];
        }
        return Math.floorMod(value, count(key, choice));
    }

    /** The colour (0xRRGGBB) of a colour of the look on this model. */
    public static int colour(String key, CharacterAppearance look, int index) {
        int value = look.colour(index);
        return value == CharacterAppearance.RACE_DEFAULT ? RaceModelLayers.DEFAULTS.get(key)[index] : value;
    }

    /** The chosen bone group of every category (the outfit left at 0: it follows the class). */
    public static int[] groups(String key, CharacterAppearance look) {
        return new int[] {choice(key, look, CharacterAppearance.STYLE), choice(key, look, CharacterAppearance.BEARD),
                choice(key, look, CharacterAppearance.NOSE), choice(key, look, CharacterAppearance.EARS),
                choice(key, look, CharacterAppearance.ACCESSORY), 0};
    }

    /** The chosen stamp of every face kind, in drawing order: marks, brows, eyes, mouth. */
    public static int[] stamps(String key, CharacterAppearance look) {
        return new int[] {choice(key, look, CharacterAppearance.MARKS), choice(key, look, CharacterAppearance.BROWS),
                choice(key, look, CharacterAppearance.EYE_SHAPE), choice(key, look, CharacterAppearance.MOUTH)};
    }

    /** Apply only the five facial choices. They remain editable and use the normal save and network codecs. */
    public static CharacterAppearance withFace(CharacterAppearance look, RaceModelLayers.FacePreset preset) {
        int[] choices = look.choices();
        choices[CharacterAppearance.EYE_SHAPE] = preset.eyes();
        choices[CharacterAppearance.BROWS] = preset.brows();
        choices[CharacterAppearance.NOSE] = preset.nose();
        choices[CharacterAppearance.MOUTH] = preset.mouth();
        choices[CharacterAppearance.MARKS] = preset.marks();
        return new CharacterAppearance(look.female(), look.build(), look.height(), look.colours(), choices, look.shape());
    }

    /** Resolve inherited defaults before highlighting the selected face. */
    public static boolean matchesFace(String key, CharacterAppearance look, RaceModelLayers.FacePreset preset) {
        return choice(key, look, CharacterAppearance.EYE_SHAPE) == preset.eyes()
                && choice(key, look, CharacterAppearance.BROWS) == preset.brows()
                && choice(key, look, CharacterAppearance.NOSE) == preset.nose()
                && choice(key, look, CharacterAppearance.MOUTH) == preset.mouth()
                && choice(key, look, CharacterAppearance.MARKS) == preset.marks();
    }

    /** For every outfit of {@link RaceModelLayers#OUTFITS}, its place in model {@code key}: 0, everyday clothes, if it has none. */
    public static int[] wardrobe(String key) {
        var own = java.util.List.of(RaceModelLayers.NAMES.get(key)[OUTFIT]);
        int[] found = new int[RaceModelLayers.OUTFITS.length];
        for (int i = 0; i < found.length; i++) found[i] = Math.max(0, own.indexOf(RaceModelLayers.OUTFITS[i]));
        return found;
    }

    /** The outfit a class wears: its own, or the everyday clothes for no class. */
    public static int outfit(ResourceLocation archetype) {
        if (archetype != null) {
            var outfits = RaceModelLayers.OUTFITS;
            for (int i = 1; i < outfits.length; i++) {
                if (outfits[i].equals(archetype.getPath())) {
                    return i;
                }
            }
        }
        return 0;
    }

    /** The races whose chosen height is the size of the body itself, which the game already draws. */
    private static final java.util.Set<String> SIZED = rpg.medievalrpg.player.character.CharacterCatalog.loadBuiltIn().races().entrySet().stream()
            .filter(race -> race.getValue().heightStep() > 0).map(race -> race.getKey().getPath()).collect(java.util.stream.Collectors.toUnmodifiableSet());

    /** How much to stretch the drawing of model {@code key} for its chosen height. */
    public static float height(String key, CharacterAppearance look) {
        return SIZED.contains(RaceTextures.race(key)) ? 1 : height(look);
    }

    /** How much taller or shorter than the race this look stands. */
    public static float height(CharacterAppearance look) {
        return 1 + (look.height() - CharacterAppearance.STEPS / 2) * 0.03F;
    }
}
