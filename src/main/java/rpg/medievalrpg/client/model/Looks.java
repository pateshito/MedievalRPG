package rpg.medievalrpg.client.model;

import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterAppearance;

/**
 * Reads a {@link CharacterAppearance} against a race model: where each choice lives (a group of bones or a face
 * stamp), how many values it has, and what {@link CharacterAppearance#RACE_DEFAULT} stands for on this model.
 */
public final class Looks {
    /** First letter of the bones of each group, in the order of {@link RaceModelLayers#CATEGORIES}. */
    public static final String LETTERS = "sbneaok";
    public static final int OUTFIT = 5, BREED = 6;
    /** For each appearance choice: its group, or -1 - face kind for face stamps. */
    private static final int[] PLACE = {0, 1, 2, 3, 4, -1 - 2, -1 - 1, -1 - 3, -1 - 0};
    /** For each appearance choice: its position among the defaults' choices (groups, then face kinds). */
    private static final int[] DEFAULT_AT = {0, 1, 2, 3, 4, 9, 8, 10, 7};

    private Looks() {}

    /** The species {@code look} has on this model: only the beastfolk have several. */
    public static Breed breed(String key, CharacterAppearance look) {
        return key.startsWith("beastfolk") ? look.breed() : Breed.FOX;
    }

    /** The muzzles, ears or, for the frogs, heads of the model a species may choose, or null for the other choices and races. */
    private static int[] own(String key, CharacterAppearance look, int choice) {
        if (!key.startsWith("beastfolk")) return null;
        if (choice == CharacterAppearance.STYLE && look.breed().bare()) return RaceModelLayers.FROG_HEADS;
        if (choice != CharacterAppearance.NOSE && choice != CharacterAppearance.EARS) return null;
        return (choice == CharacterAppearance.NOSE ? RaceModelLayers.BREED_NOSES : RaceModelLayers.BREED_EARS)[look.breed().ordinal()];
    }

    /** How many values choice {@code choice} (see {@link CharacterAppearance#STYLE}...) has for {@code look} on model {@code key}. */
    public static int count(String key, CharacterAppearance look, int choice) {
        int[] own = own(key, look, choice);
        if (own != null) return own.length;
        if ((choice == CharacterAppearance.EYE_SHAPE || choice == CharacterAppearance.BROWS) && breed(key, look).bare()) return 1;
        if (key.startsWith("beastfolk")) {
            // The styles after those of hair are the heads of the frogs, who have their patterns instead of beards.
            if (choice == CharacterAppearance.STYLE) return RaceModelLayers.FROG_HEADS[0];
            if (choice == CharacterAppearance.BEARD && look.breed().bare()) return RaceModelLayers.FROG_PATTERNS.length;
        }
        int place = PLACE[choice];
        return place >= 0 ? RaceModelLayers.GROUPS.get(key)[place] : RaceModelLayers.FACES.get(key)[4 - 1 - place];
    }

    /** The name of value {@code value} of a choice, for its label. */
    public static String name(String key, CharacterAppearance look, int choice, int value) {
        if (breed(key, look).bare()) {
            if (choice == CharacterAppearance.BEARD) return "frog_" + pattern(value);
            if (choice == CharacterAppearance.STYLE) value = RaceModelLayers.FROG_HEADS[Math.floorMod(value, RaceModelLayers.FROG_HEADS.length)];
        }
        int place = PLACE[choice];
        String[] names = RaceModelLayers.NAMES.get(key)[place >= 0 ? place : RaceModelLayers.CATEGORIES.length - 1 - place];
        return names[Math.floorMod(value, names.length)];
    }

    /** How the skin of a frog is painted. */
    static String pattern(int value) {
        return RaceModelLayers.FROG_PATTERNS[Math.floorMod(value, RaceModelLayers.FROG_PATTERNS.length)];
    }

    /** {@code look} without hair, beard or anything else on the head. */
    public static CharacterAppearance bareHead(String key, CharacterAppearance look) {
        return look.withChoice(CharacterAppearance.STYLE, breed(key, look).bare() ? 0 : RaceModelLayers.BALD_STYLE).withChoice(CharacterAppearance.ACCESSORY, 0);
    }

    /** The value of a choice on this model: the race's own when the look leaves it to the race, wrapped round. */
    public static int choice(String key, CharacterAppearance look, int choice) {
        int value = look.choice(choice);
        if (value == CharacterAppearance.RACE_DEFAULT) {
            value = breed(key, look) != Breed.FOX && own(key, look, choice) != null || choice == CharacterAppearance.BEARD && breed(key, look).bare() ? 0
                    : RaceModelLayers.DEFAULTS.get(key)[CharacterAppearance.COLOURS + DEFAULT_AT[choice]];
        }
        return Math.floorMod(value, count(key, look, choice));
    }

    /** The colour (0xRRGGBB) of a colour of the look on this model. */
    public static int colour(String key, CharacterAppearance look, int index) {
        int value = look.colour(index);
        if (value != CharacterAppearance.RACE_DEFAULT) return value;
        var breed = breed(key, look);
        return breed != Breed.FOX && index <= CharacterAppearance.HAIR ? RaceTextures.swatches(key, breed, index)[0] : RaceModelLayers.DEFAULTS.get(key)[index];
    }

    /** The chosen bone group of every category (the outfit left at 0: it follows the class). */
    public static int[] groups(String key, CharacterAppearance look) {
        return new int[] {piece(key, look, CharacterAppearance.STYLE), breed(key, look).bare() ? 0 : choice(key, look, CharacterAppearance.BEARD),
                piece(key, look, CharacterAppearance.NOSE), piece(key, look, CharacterAppearance.EARS),
                choice(key, look, CharacterAppearance.ACCESSORY), 0, breed(key, look).ordinal()};
    }

    /** The group of bones of the chosen hair style, muzzle or ears. */
    private static int piece(String key, CharacterAppearance look, int choice) {
        int[] own = own(key, look, choice);
        int value = choice(key, look, choice);
        return own == null ? value : own[value];
    }

    /** The chosen stamp of every face kind, in drawing order: marks, brows, eyes, mouth; -1 for one not drawn. */
    public static int[] stamps(String key, CharacterAppearance look) {
        boolean blank = breed(key, look).bare();
        return new int[] {choice(key, look, CharacterAppearance.MARKS), blank ? -1 : choice(key, look, CharacterAppearance.BROWS),
                blank ? -1 : choice(key, look, CharacterAppearance.EYE_SHAPE), choice(key, look, CharacterAppearance.MOUTH)};
    }

    /** Apply only the five facial choices. They remain editable and use the normal save and network codecs. */
    public static CharacterAppearance withFace(CharacterAppearance look, RaceModelLayers.FacePreset preset) {
        int[] choices = look.choices();
        choices[CharacterAppearance.EYE_SHAPE] = preset.eyes();
        choices[CharacterAppearance.BROWS] = preset.brows();
        choices[CharacterAppearance.NOSE] = preset.nose();
        choices[CharacterAppearance.MOUTH] = preset.mouth();
        choices[CharacterAppearance.MARKS] = preset.marks();
        return new CharacterAppearance(look.female(), look.build(), look.height(), look.colours(), choices, look.shape(), look.breed());
    }

    /** Resolve inherited defaults before highlighting the selected face. */
    public static boolean matchesFace(String key, CharacterAppearance look, RaceModelLayers.FacePreset preset) {
        return choice(key, look, CharacterAppearance.EYE_SHAPE) == preset.eyes()
                && choice(key, look, CharacterAppearance.BROWS) == preset.brows()
                && choice(key, look, CharacterAppearance.NOSE) == Math.floorMod(preset.nose(), count(key, look, CharacterAppearance.NOSE))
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
