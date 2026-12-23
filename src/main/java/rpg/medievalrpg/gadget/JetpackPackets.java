package rpg.medievalrpg.gadget;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.ProfileSnapshot;
import rpg.medievalrpg.registry.ModAttachments;

/** The client tells when it pushes with the jetpack; the server, how hot it is and whether it can push. */
public final class JetpackPackets {
    private JetpackPackets() {}

    static void register(RegisterPayloadHandlersEvent event) {
        GadgetPackets.register(event);
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToServer(Hold.TYPE, Hold.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Jetpack.hold(player, packet.held());
        });
        registrar.playToClient(State.TYPE, State.CODEC, (packet, context) -> context.player().setData(ModAttachments.CLIENT_JETPACK, packet));
    }

    public record Hold(boolean held) implements CustomPacketPayload {
        static final Type<Hold> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "jetpack_hold"));
        static final StreamCodec<ByteBuf, Hold> CODEC = ByteBufCodecs.BOOL.map(Hold::new, Hold::held);

        @Override
        public Type<Hold> type() {
            return TYPE;
        }
    }

    public record State(int heat, boolean hot, boolean ready) implements CustomPacketPayload {
        public static final State NONE = new State(0, false, false);
        static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "jetpack_state"));
        static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, State::heat, ByteBufCodecs.BOOL, State::hot,
                ByteBufCodecs.BOOL, State::ready, State::new);

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }
}
