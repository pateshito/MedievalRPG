package rpg.medievalrpg.family;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.RacePalette;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static rpg.medievalrpg.player.character.CharacterAppearance.*;

/**
 * What somebody takes after their parents. The body has four parts and each is of the race of one of them, whichever came
 * out: a human may well be born with the head of a lizard. {@link Strain} is how one looks as far as one race goes, with
 * the features they carry without showing; {@code shown} and {@code hidden} say which strain each part is of and which one
 * it could have been, so what a grandparent had can come back.
 */
public record Genes(List<Strain> strains, List<Integer> shown, List<Integer> hidden, List<Gift> gifts, List<Gift> dormant) {
    public static final int HEAD = 0, BODY = 1, ARMS = 2, LEGS = 3, PARTS = 4;
    public static final List<String> PART_NAMES = List.of("head", "body", "arms", "legs");
    /** Of a hundred: how often a part or a gift comes from what a parent carries and does not show, and a feature of the face. */
    private static final int CARRIED = 25, THROWBACK = 12;
    /** Of a hundred: how often a child has a gift none of its parents had. */
    private static final int NEW_GIFT = 10;
    /** What is taken from one parent or the other; the ornaments are nobody's. */
    private static final int[] FEATURES = {STYLE, BEARD, NOSE, EARS, EYE_SHAPE, BROWS, MOUTH, MARKS};

    /** The look of one race. The {@code carried} one is what the other parent had. */
    public record Strain(ResourceLocation race, CharacterAppearance look, CharacterAppearance carried) {
        static final Codec<Strain> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("race").forGetter(Strain::race),
                CharacterAppearance.CODEC.fieldOf("look").forGetter(Strain::look),
                CharacterAppearance.CODEC.fieldOf("carried").forGetter(Strain::carried)
        ).apply(instance, Strain::new));

        public Breed breed() {
            return race.equals(Breed.RACE) ? look.breed() : Breed.FOX;
        }

        boolean kin(Strain other) {
            return race.equals(other.race) && breed() == other.breed();
        }
    }

    private static final Codec<List<Integer>> PARTS_CODEC = Codec.INT.listOf();
    public static final Codec<Genes> CODEC = RecordCodecBuilder.<Genes>create(instance -> instance.group(
            Strain.CODEC.listOf().fieldOf("strains").forGetter(Genes::strains),
            PARTS_CODEC.fieldOf("shown").forGetter(Genes::shown),
            PARTS_CODEC.fieldOf("hidden").forGetter(Genes::hidden),
            Gift.CODEC.listOf().fieldOf("gifts").forGetter(Genes::gifts),
            Gift.CODEC.listOf().optionalFieldOf("dormant", List.of()).forGetter(Genes::dormant)
    ).apply(instance, Genes::new)).validate(genes -> genes.sound() ? DataResult.success(genes) : DataResult.error(() -> "Genes with missing parts"));

    public Genes {
        strains = List.copyOf(strains);
        shown = List.copyOf(shown);
        hidden = List.copyOf(hidden);
        gifts = List.copyOf(gifts);
        dormant = List.copyOf(dormant);
    }

    private boolean sound() {
        return shown.size() == PARTS && hidden.size() == PARTS && shown.stream().allMatch(this::known) && hidden.stream().allMatch(this::known);
    }

    private boolean known(int strain) {
        return strain >= 0 && strain < strains.size();
    }

    // ---- those who come from nobody we know

    /** Somebody all of one race, who looks like {@code look}. */
    public static Genes founder(ResourceLocation race, CharacterAppearance look, List<Gift> gifts, List<Gift> dormant) {
        var whole = List.of(0, 0, 0, 0);
        return new Genes(List.of(new Strain(race, look, look)), whole, whole, gifts, dormant);
    }

    /** The genes of the villager {@code id}, who looks the way every client has always drawn them. */
    public static Genes villager(UUID id, ResourceLocation race, boolean female, Breed breed) {
        var look = RacePalette.villager(id, race.getPath(), female, breed).withFemale(female);
        var all = Gift.values();
        var own = Gift.ofRace(race);
        // Some take after an ancestor nobody remembers.
        var other = all[Math.floorMod(id.hashCode(), all.length)];
        return founder(race, look, List.of(own), other == own ? List.of() : List.of(other));
    }

    // ---- what shows

    public Strain part(int part) {
        return strains.get(shown.get(part));
    }

    /** Whether any part is of another race, or species, than the rest. */
    public boolean mixed() {
        return shown.stream().anyMatch(strain -> !strain.equals(shown.getFirst()));
    }

    public boolean has(Gift gift) {
        return gifts.contains(gift);
    }

    // ---- children

    /** A child of both: every part, feature and gift from one or the other. */
    public static Genes child(Genes mother, Genes father, boolean female, RandomSource random) {
        var chosen = new Strain[PARTS][];
        for (int part = 0; part < PARTS; part++) {
            var one = mother.pass(part, random);
            var other = father.pass(part, random);
            chosen[part] = random.nextBoolean() ? new Strain[] {one, other} : new Strain[] {other, one};
        }
        var strains = new ArrayList<Strain>();
        var places = new int[2][PARTS];
        for (int layer = 0; layer < 2; layer++) {
            for (int part = 0; part < PARTS; part++) {
                var wanted = chosen[part][layer];
                int at = 0;
                while (at < strains.size() && !strains.get(at).kin(wanted)) at++;
                if (at == strains.size()) strains.add(mix(mother.strain(wanted), father.strain(wanted), female, random));
                places[layer][part] = at;
            }
        }
        // One body and one set of clothes, whatever its parts are.
        var first = strains.getFirst().look();
        int build = body(mother.strains.getFirst().look().build(), father.strains.getFirst().look().build(), random);
        int height = body(mother.strains.getFirst().look().height(), father.strains.getFirst().look().height(), random);
        strains.replaceAll(strain -> new Strain(strain.race(), strain.look().withBuild(build).withHeight(height)
                .withColour(CLOTH, first.colour(CLOTH)).withColour(CLOTH2, first.colour(CLOTH2)), strain.carried()));
        var gifts = new ArrayList<Gift>();
        var dormant = new ArrayList<Gift>();
        for (var parent : List.of(mother, father)) {
            var given = parent.gift(random);
            if (given != null && !gifts.contains(given)) gifts.add(given);
        }
        for (var parent : List.of(mother, father)) {
            for (var gift : parent.gifts) if (!gifts.contains(gift) && !dormant.contains(gift)) dormant.add(gift);
        }
        if (gifts.isEmpty() || random.nextInt(100) < NEW_GIFT) {
            var fresh = Gift.values()[random.nextInt(Gift.values().length)];
            if (!gifts.contains(fresh)) {
                gifts.add(fresh);
                dormant.remove(fresh);
            }
        }
        while (dormant.size() > 3) dormant.removeLast();
        return new Genes(strains, List.of(places[0][0], places[0][1], places[0][2], places[0][3]),
                List.of(places[1][0], places[1][1], places[1][2], places[1][3]), gifts, dormant);
    }

    /** What this one hands down of a part: nearly always what shows. */
    private Strain pass(int part, RandomSource random) {
        return strains.get((random.nextInt(100) < CARRIED ? hidden : shown).get(part));
    }

    private Gift gift(RandomSource random) {
        var from = dormant.isEmpty() || !gifts.isEmpty() && random.nextInt(100) >= CARRIED ? gifts : dormant;
        return from.isEmpty() ? null : from.get(random.nextInt(from.size()));
    }

    private Strain strain(Strain kin) {
        for (var strain : strains) if (strain.kin(kin)) return strain;
        return null;
    }

    private static int body(int one, int other, RandomSource random) {
        int size = random.nextBoolean() ? one : other;
        return Math.clamp(random.nextInt(5) == 0 ? size + (random.nextBoolean() ? 1 : -1) : size, 0, STEPS);
    }

    /** One look of a race out of those of the parents who have it in them; one of them may be null. */
    private static Strain mix(Strain one, Strain other, boolean female, RandomSource random) {
        if (one == null) one = other;
        if (other == null) other = one;
        if (random.nextBoolean()) {
            var swap = one;
            one = other;
            other = swap;
        }
        var look = one.look();
        var carried = other.look();
        for (int feature : FEATURES) {
            boolean back = random.nextInt(100) < THROWBACK;
            boolean turn = random.nextBoolean();
            var from = turn ? one : other;
            look = look.withChoice(feature, (back ? from.carried() : from.look()).choice(feature));
            carried = carried.withChoice(feature, (turn ? other : one).look().choice(feature));
        }
        look = look.withChoice(ACCESSORY, RACE_DEFAULT);
        carried = carried.withChoice(ACCESSORY, RACE_DEFAULT);
        for (int colour : new int[] {HAIR, EYES, MARK_COLOUR}) {
            boolean back = random.nextInt(100) < THROWBACK;
            boolean turn = random.nextBoolean();
            var from = turn ? one : other;
            look = look.withColour(colour, (back ? from.carried() : from.look()).colour(colour));
            carried = carried.withColour(colour, (turn ? other : one).look().colour(colour));
        }
        // The skin is neither of one nor of the other, but something in between.
        look = look.withColour(SKIN, blend(skin(one), skin(other), 0.25F + random.nextFloat() * 0.5F));
        return new Strain(one.race(), look.withFemale(female), carried.withFemale(female));
    }

    private static int skin(Strain strain) {
        int colour = strain.look().colour(SKIN);
        return colour != RACE_DEFAULT ? colour : RacePalette.swatches(strain.race().getPath(), strain.breed(), SKIN)[0];
    }

    static int blend(int one, int other, float share) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = one >> shift & 0xFF, b = other >> shift & 0xFF;
            out |= Math.round(a + (b - a) * share) << shift;
        }
        return out;
    }
}
