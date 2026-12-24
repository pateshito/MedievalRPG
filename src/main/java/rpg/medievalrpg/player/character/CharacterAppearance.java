package rpg.medievalrpg.player.character;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * How a character looks: the body, proportions, six colours, nine choices and, for the beastfolk, the species.
 * <ul>
 *     <li>Colours, 0xRRGGBB: skin, hair, eyes, first and second cloth, and the colour of face marks.</li>
 *     <li>Choices: hair style, beard, nose, ears, accessory, eye shape, brows, mouth and face marks; the numbers index
 *     the race model's lists, which the client wraps round.</li>
 * </ul>
 * {@link #RACE_DEFAULT} in a colour or a choice stands for the race's own first look, so characters saved before a
 * choice existed keep a sensible face. The clothes follow the character's class and are not part of the look.
 */
public record CharacterAppearance(boolean female, int build, int height, int[] colours, int[] choices, BodyShape shape,
                                  Breed breed) {
    public static final int RACE_DEFAULT = -1;
    public static final int SKIN = 0, HAIR = 1, EYES = 2, CLOTH = 3, CLOTH2 = 4, MARK_COLOUR = 5;
    public static final int COLOURS = 6;
    public static final int STYLE = 0, BEARD = 1, NOSE = 2, EARS = 3, ACCESSORY = 4, EYE_SHAPE = 5, BROWS = 6, MOUTH = 7,
            MARKS = 8;
    public static final int CHOICES = 9;
    /** Builds and heights go from 0 (slimmest, shortest) to this; the middle is the race's own. */
    public static final int STEPS = 4;
    /** Largest number any choice may have. */
    public static final int MAX = 63;
    public static final CharacterAppearance DEFAULT = new CharacterAppearance(false, STEPS / 2, STEPS / 2,
            filled(COLOURS), filled(CHOICES));

    private static final Codec<Integer> STEP = Codec.INT.validate(value -> value >= 0 && value <= STEPS
            ? DataResult.success(value) : DataResult.error(() -> "Build or height out of range: " + value));
    private static final Codec<int[]> COLOUR_LIST = Codec.INT.listOf().comapFlatMap(
            list -> list.size() == COLOURS && list.stream().allMatch(CharacterAppearance::validColour)
                    ? DataResult.success(list.stream().mapToInt(Integer::intValue).toArray())
                    : DataResult.error(() -> "Invalid appearance colours: " + list),
            array -> Arrays.stream(array).boxed().toList());
    private static final Codec<int[]> CHOICE_LIST = Codec.INT.listOf().comapFlatMap(
            list -> list.size() == CHOICES && list.stream().allMatch(CharacterAppearance::validChoice)
                    ? DataResult.success(list.stream().mapToInt(Integer::intValue).toArray())
                    : DataResult.error(() -> "Invalid appearance choices: " + list),
            array -> Arrays.stream(array).boxed().toList());

    public static final Codec<CharacterAppearance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("female", false).forGetter(CharacterAppearance::female),
            STEP.optionalFieldOf("build", STEPS / 2).forGetter(CharacterAppearance::build),
            STEP.optionalFieldOf("height", STEPS / 2).forGetter(CharacterAppearance::height),
            COLOUR_LIST.optionalFieldOf("colours", filled(COLOURS)).forGetter(CharacterAppearance::colours),
            CHOICE_LIST.optionalFieldOf("looks", filled(CHOICES)).forGetter(CharacterAppearance::choices),
            BodyShape.CODEC.optionalFieldOf("shape", BodyShape.DEFAULT).forGetter(CharacterAppearance::shape),
            Breed.CODEC.optionalFieldOf("breed", Breed.FOX).forGetter(CharacterAppearance::breed)
    ).apply(instance, CharacterAppearance::new));

    public static final StreamCodec<ByteBuf, CharacterAppearance> STREAM_CODEC = StreamCodec.of(
            (buffer, look) -> {
                buffer.writeBoolean(look.female);
                buffer.writeByte(look.build);
                buffer.writeByte(look.height);
                for (int colour : look.colours) {
                    buffer.writeInt(colour);
                }
                for (int choice : look.choices) {
                    buffer.writeByte(choice + 1); // RACE_DEFAULT travels as 0
                }
                buffer.writeByte(look.shape.shoulders());
                buffer.writeByte(look.shape.waist());
                buffer.writeByte(look.shape.hips());
                buffer.writeByte(look.shape.bust());
                buffer.writeByte(look.breed.ordinal());
            },
            buffer -> {
                boolean female = buffer.readBoolean();
                int build = buffer.readUnsignedByte();
                int height = buffer.readUnsignedByte();
                int[] colours = new int[COLOURS];
                for (int i = 0; i < COLOURS; i++) {
                    colours[i] = buffer.readInt();
                }
                int[] choices = new int[CHOICES];
                for (int i = 0; i < CHOICES; i++) {
                    choices[i] = buffer.readUnsignedByte() - 1;
                }
                var shape = new BodyShape(buffer.readUnsignedByte(), buffer.readUnsignedByte(),
                        buffer.readUnsignedByte(), buffer.readUnsignedByte());
                if (!shape.valid()) throw new io.netty.handler.codec.DecoderException("Invalid character proportions");
                return new CharacterAppearance(female, build, height, colours, choices, shape, Breed.of(buffer.readUnsignedByte())).clamped();
            });

    public CharacterAppearance(boolean female, int build, int height, int[] colours, int[] choices) {
        this(female, build, height, colours, choices, BodyShape.DEFAULT, Breed.FOX);
    }

    public CharacterAppearance {
        colours = colours.clone();
        choices = choices.clone();
        if (colours.length != COLOURS || choices.length != CHOICES) {
            throw new IllegalArgumentException("An appearance has " + COLOURS + " colours and " + CHOICES + " choices");
        }
    }

    private static int[] filled(int length) {
        int[] values = new int[length];
        Arrays.fill(values, RACE_DEFAULT);
        return values;
    }

    private static boolean validColour(int value) {
        return value == RACE_DEFAULT || (value >= 0 && value <= 0xFFFFFF);
    }

    private static boolean validChoice(int value) {
        return value >= RACE_DEFAULT && value <= MAX;
    }

    @Override
    public int[] colours() {
        return colours.clone();
    }

    @Override
    public int[] choices() {
        return choices.clone();
    }

    public int colour(int index) {
        return colours[index];
    }

    public int choice(int index) {
        return choices[index];
    }

    public boolean valid() {
        if (build < 0 || build > STEPS || height < 0 || height > STEPS || !shape.valid()) {
            return false;
        }
        return Arrays.stream(colours).allMatch(CharacterAppearance::validColour)
                && Arrays.stream(choices).allMatch(CharacterAppearance::validChoice);
    }

    /** The same look with everything brought into range. */
    public CharacterAppearance clamped() {
        int[] c = colours.clone();
        for (int i = 0; i < c.length; i++) {
            c[i] = validColour(c[i]) ? c[i] : c[i] < 0 ? RACE_DEFAULT : c[i] & 0xFFFFFF;
        }
        int[] v = choices.clone();
        for (int i = 0; i < v.length; i++) {
            v[i] = Math.max(RACE_DEFAULT, Math.min(MAX, v[i]));
        }
        return new CharacterAppearance(female, clampStep(build), clampStep(height), c, v, shape.clamped(), breed);
    }

    private static int clampStep(int value) {
        return Math.max(0, Math.min(STEPS, value));
    }

    public CharacterAppearance withFemale(boolean value) {
        return new CharacterAppearance(value, build, height, colours, choices, shape, breed);
    }

    public CharacterAppearance withBuild(int value) {
        return new CharacterAppearance(female, clampStep(value), height, colours, choices, shape, breed);
    }

    public CharacterAppearance withHeight(int value) {
        return new CharacterAppearance(female, build, clampStep(value), colours, choices, shape, breed);
    }

    public CharacterAppearance withShape(BodyShape value) {
        return new CharacterAppearance(female, build, height, colours, choices, value.clamped(), breed);
    }

    /** The same body as one of the {@code value}, with the coat, muzzle and ears it usually has. */
    public CharacterAppearance withBreed(Breed value) {
        if (value == breed) return this;
        int[] c = colours.clone(), v = choices.clone();
        c[SKIN] = c[HAIR] = v[NOSE] = v[EARS] = RACE_DEFAULT;
        if (value.bare() != breed.bare()) v[STYLE] = v[BEARD] = RACE_DEFAULT;
        return new CharacterAppearance(female, build, height, c, v, shape, value);
    }

    public CharacterAppearance withColour(int index, int rgb) {
        int[] c = colours.clone();
        c[index] = rgb;
        return new CharacterAppearance(female, build, height, c, choices, shape, breed).clamped();
    }

    public CharacterAppearance withChoice(int index, int value) {
        int[] v = choices.clone();
        v[index] = value;
        return new CharacterAppearance(female, build, height, colours, v, shape, breed).clamped();
    }

    /** The body and choices of the villager {@code id}: always the same, on the server and on every client. */
    public static CharacterAppearance villager(java.util.UUID id, boolean female) {
        return random(id.getMostSignificantBits() ^ id.getLeastSignificantBits(), female);
    }

    /** Random choices, build and height picked from {@code seed}, always the same for the same seed; the colours
     * stay the race's own (the client picks villagers' colours from the race's swatches). */
    public static CharacterAppearance random(long seed, boolean female) {
        var random = new Random(seed * 0x9E3779B97F4A7C15L + 0x2545F4914F6CDD1DL);
        int[] v = new int[CHOICES];
        for (int i = 0; i < v.length; i++) {
            v[i] = random.nextInt(MAX + 1);
        }
        return new CharacterAppearance(female, random.nextInt(STEPS + 1), random.nextInt(STEPS + 1), filled(COLOURS), v);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CharacterAppearance look && look.female == female && look.build == build
                && look.height == height && look.shape.equals(shape) && look.breed == breed
                && Arrays.equals(look.colours, colours) && Arrays.equals(look.choices, choices);
    }

    @Override
    public int hashCode() {
        int body = ((Boolean.hashCode(female) * 31 + build) * 31 + height) * 31 + shape.hashCode() * 31 + breed.ordinal();
        return (body * 31 + Arrays.hashCode(colours)) * 31 + Arrays.hashCode(choices);
    }

    @Override
    public String toString() {
        return "CharacterAppearance[female=" + female + ", build=" + build + ", height=" + height + ", shape=" + shape + ", breed=" + breed + ", colours="
                + List.of(Arrays.stream(colours).boxed().toArray()) + ", choices=" + Arrays.toString(choices) + "]";
    }
}
