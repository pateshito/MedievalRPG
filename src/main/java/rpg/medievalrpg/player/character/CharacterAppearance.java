package rpg.medievalrpg.player.character;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Random;

/**
 * How a character looks: the body (man or woman), the skin, hair and eye colours, two cloth colours, a hair style and
 * a beard. The numbers index the race's choices in {@code race_appearance.json} and the race model's styles; the client
 * wraps them round its lists, so the server only keeps them small.
 */
public record CharacterAppearance(boolean female, int skin, int hair, int eyes, int cloth, int cloth2, int style, int beard) {
    /** Largest number any choice may have. */
    public static final int MAX = 63;
    public static final CharacterAppearance DEFAULT = new CharacterAppearance(false, 0, 0, 0, 0, 0, 0, 0);

    private static final Codec<Integer> CHOICE = Codec.INT.validate(value -> value >= 0 && value <= MAX
            ? DataResult.success(value) : DataResult.error(() -> "Appearance choice out of range: " + value));

    public static final Codec<CharacterAppearance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("female", false).forGetter(CharacterAppearance::female),
            CHOICE.optionalFieldOf("skin", 0).forGetter(CharacterAppearance::skin),
            CHOICE.optionalFieldOf("hair", 0).forGetter(CharacterAppearance::hair),
            CHOICE.optionalFieldOf("eyes", 0).forGetter(CharacterAppearance::eyes),
            CHOICE.optionalFieldOf("cloth", 0).forGetter(CharacterAppearance::cloth),
            CHOICE.optionalFieldOf("cloth2", 0).forGetter(CharacterAppearance::cloth2),
            CHOICE.optionalFieldOf("style", 0).forGetter(CharacterAppearance::style),
            CHOICE.optionalFieldOf("beard", 0).forGetter(CharacterAppearance::beard)
    ).apply(instance, CharacterAppearance::new));

    public static final StreamCodec<ByteBuf, CharacterAppearance> STREAM_CODEC = StreamCodec.of(
            (buffer, look) -> {
                buffer.writeBoolean(look.female);
                for (int value : look.choices()) {
                    buffer.writeByte(value);
                }
            },
            buffer -> {
                boolean female = buffer.readBoolean();
                int[] v = new int[7];
                for (int i = 0; i < v.length; i++) {
                    v[i] = buffer.readUnsignedByte();
                }
                return new CharacterAppearance(female, v[0], v[1], v[2], v[3], v[4], v[5], v[6]).clamped();
            });

    /** The seven choices in order: skin, hair, eyes, cloth, cloth2, style, beard. */
    public int[] choices() {
        return new int[] {skin, hair, eyes, cloth, cloth2, style, beard};
    }

    public static CharacterAppearance of(boolean female, int[] choices) {
        return new CharacterAppearance(female, choices[0], choices[1], choices[2], choices[3], choices[4], choices[5],
                choices[6]).clamped();
    }

    public boolean valid() {
        for (int value : choices()) {
            if (value < 0 || value > MAX) {
                return false;
            }
        }
        return true;
    }

    /** The same look with every choice brought into range. */
    public CharacterAppearance clamped() {
        int[] v = choices();
        for (int i = 0; i < v.length; i++) {
            v[i] = Math.max(0, Math.min(MAX, v[i]));
        }
        return new CharacterAppearance(female, v[0], v[1], v[2], v[3], v[4], v[5], v[6]);
    }

    public CharacterAppearance withFemale(boolean value) {
        return new CharacterAppearance(value, skin, hair, eyes, cloth, cloth2, style, beard);
    }

    /** A look picked from {@code seed}, always the same for the same seed; the client wraps it to the race's lists. */
    public static CharacterAppearance random(long seed, boolean female) {
        var random = new Random(seed * 0x9E3779B97F4A7C15L + 0x2545F4914F6CDD1DL);
        int[] v = new int[7];
        for (int i = 0; i < v.length; i++) {
            v[i] = random.nextInt(MAX + 1);
        }
        return of(female, v);
    }
}
