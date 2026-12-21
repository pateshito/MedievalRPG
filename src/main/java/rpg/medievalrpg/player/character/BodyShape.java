package rpg.medievalrpg.player.character;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import static rpg.medievalrpg.player.character.CharacterAppearance.STEPS;

/** Cosmetic adjustments relative to a race's cut. Zero bust uses the flat jacket. */
public record BodyShape(int shoulders, int waist, int hips, int bust) {
    public static final int CENTRE = STEPS / 2;
    public static final BodyShape DEFAULT = new BodyShape(CENTRE, CENTRE, CENTRE, CENTRE);
    private static final Codec<Integer> STEP = Codec.intRange(0, STEPS);
    public static final Codec<BodyShape> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            STEP.optionalFieldOf("shoulders", CENTRE).forGetter(BodyShape::shoulders),
            STEP.optionalFieldOf("waist", CENTRE).forGetter(BodyShape::waist),
            STEP.optionalFieldOf("hips", CENTRE).forGetter(BodyShape::hips),
            STEP.optionalFieldOf("bust", CENTRE).forGetter(BodyShape::bust)
    ).apply(instance, BodyShape::new));

    public boolean valid() {
        return shoulders >= 0 && shoulders <= STEPS && waist >= 0 && waist <= STEPS
                && hips >= 0 && hips <= STEPS && bust >= 0 && bust <= STEPS;
    }

    public BodyShape clamped() {
        return valid() ? this : new BodyShape(Math.clamp(shoulders, 0, STEPS), Math.clamp(waist, 0, STEPS),
                Math.clamp(hips, 0, STEPS), Math.clamp(bust, 0, STEPS));
    }

    public BodyShape withShoulders(int value) { return new BodyShape(value, waist, hips, bust); }
    public BodyShape withWaist(int value) { return new BodyShape(shoulders, value, hips, bust); }
    public BodyShape withHips(int value) { return new BodyShape(shoulders, waist, value, bust); }
    public BodyShape withBust(int value) { return new BodyShape(shoulders, waist, hips, value); }
}
