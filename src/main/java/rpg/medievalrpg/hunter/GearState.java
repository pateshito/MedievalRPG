package rpg.medievalrpg.hunter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/** What a piece of hunting gear is made of: the species that improved it, each once, and the essences grafted in it. */
public record GearState(List<Prey> improvements, List<Prey> essences) {
    public static final GearState EMPTY = new GearState(List.of(), List.of());
    public static final Codec<GearState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Prey.CODEC.listOf().optionalFieldOf("improvements", List.of()).forGetter(GearState::improvements),
            Prey.CODEC.listOf().optionalFieldOf("essences", List.of()).forGetter(GearState::essences)
    ).apply(instance, GearState::new));
    public static final StreamCodec<ByteBuf, GearState> STREAM_CODEC = StreamCodec.composite(
            Prey.STREAM_CODEC.apply(ByteBufCodecs.list()), GearState::improvements,
            Prey.STREAM_CODEC.apply(ByteBufCodecs.list()), GearState::essences, GearState::new);

    public GearState {
        improvements = improvements.stream().distinct().toList();
        essences = essences.stream().distinct().toList();
    }

    public GearState improved(Prey prey) {
        return new GearState(with(improvements, prey), essences);
    }

    public GearState grafted(Prey prey) {
        return new GearState(improvements, with(essences, prey));
    }

    public GearState without(Prey essence) {
        return new GearState(improvements, essences.stream().filter(other -> other != essence).toList());
    }

    private static List<Prey> with(List<Prey> list, Prey prey) {
        var next = new ArrayList<>(list);
        next.add(prey);
        return next;
    }
}
