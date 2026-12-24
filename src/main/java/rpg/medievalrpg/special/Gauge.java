package rpg.medievalrpg.special;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.ProfileSnapshot;

import java.util.List;

/** What the screen shows of a special class: its {@code values} mean something else for each, as {@link Specials#gauge} fills them. */
public record Gauge(String archetype, List<Integer> values) implements CustomPacketPayload {
    public static final Gauge NONE = new Gauge("", List.of());
    static final Type<Gauge> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "class_gauge"));
    static final StreamCodec<ByteBuf, Gauge> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), Gauge::archetype,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(8)), Gauge::values, Gauge::new);
    /** The last one told to this client. */
    private static volatile Gauge shown = NONE;

    public static Gauge shown() {
        return shown;
    }

    /** For a world that is left. */
    public static void clear() {
        shown = NONE;
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(ProfileSnapshot.PROTOCOL).playToClient(TYPE, CODEC, (gauge, context) -> shown = gauge);
    }

    @Override
    public Type<Gauge> type() {
        return TYPE;
    }
}
