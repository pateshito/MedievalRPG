package rpg.medievalrpg.player.wardrobe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.HashMap;
import java.util.Map;

/** A set of looks, one for each part at most, and the dyes of the armour. A part without a look shows the clothes of the class. */
public record Outfit(Map<Part, String> looks, Map<Part, Dye> dyes) {
    /** The colours of the plates and of the trims, or {@link #NATURAL} for those of the armour. */
    public record Dye(int plates, int trims) {
        public static final int NATURAL = -1;
        public static final Dye NONE = new Dye(NATURAL, NATURAL);
        static final Codec<Dye> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.optionalFieldOf("plates", NATURAL).forGetter(Dye::plates),
                Codec.INT.optionalFieldOf("trims", NATURAL).forGetter(Dye::trims)).apply(instance, Dye::new));

        public Dye {
            plates = plates < 0 ? NATURAL : plates & 0xFFFFFF;
            trims = trims < 0 ? NATURAL : trims & 0xFFFFFF;
        }
    }

    public static final Outfit CLASS_CLOTHES = new Outfit(Map.of(), Map.of());
    static final MapCodec<Outfit> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.unboundedMap(Part.CODEC, Codec.STRING).optionalFieldOf("chosen", Map.of()).forGetter(Outfit::looks),
            Codec.unboundedMap(Part.CODEC, Dye.CODEC).optionalFieldOf("dyes", Map.of()).forGetter(Outfit::dyes)).apply(instance, Outfit::new));
    public static final StreamCodec<ByteBuf, Outfit> STREAM_CODEC = ByteBufCodecs.fromCodec(MAP_CODEC.codec());

    public Outfit {
        looks = Map.copyOf(looks);
        dyes = Map.copyOf(dyes);
    }

    /** The look of {@code part}, or an empty text if it has none. */
    public String look(Part part) {
        return looks.getOrDefault(part, "");
    }

    public Dye dye(Part part) {
        return dyes.getOrDefault(part, Dye.NONE);
    }

    /** With {@code key} on {@code part}, or nothing there if it is empty. */
    public Outfit with(Part part, String key) {
        var now = new HashMap<>(looks);
        if (key.isEmpty()) now.remove(part);
        else now.put(part, key);
        return new Outfit(now, dyes);
    }

    /** Only armour is dyed. */
    public Outfit with(Part part, Dye dye) {
        if (part.weapon()) return this;
        var now = new HashMap<>(dyes);
        if (dye.equals(Dye.NONE)) now.remove(part);
        else now.put(part, dye);
        return new Outfit(looks, now);
    }
}
