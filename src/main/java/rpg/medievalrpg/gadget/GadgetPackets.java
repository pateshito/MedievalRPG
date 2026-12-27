package rpg.medievalrpg.gadget;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ByIdMap;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.ProfileSnapshot;

/** What the client asks of its gadgets with a key. */
public final class GadgetPackets {
    private GadgetPackets() {}

    public enum Action {
        /** Let go of the cable. */
        LET_GO
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(ProfileSnapshot.PROTOCOL).playToServer(Ask.TYPE, Ask.CODEC, (packet, context) -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            switch (packet.action()) {
                case LET_GO -> CableHook.letGo(player);
            }
        }).playToServer(Rush.TYPE, Rush.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) SteamThrusters.rush(player, packet.yaw());
        });
    }

    /** A rush with the thrusters towards {@code yaw}. */
    public record Rush(float yaw) implements CustomPacketPayload {
        static final Type<Rush> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "gadget_rush"));
        static final StreamCodec<ByteBuf, Rush> CODEC = ByteBufCodecs.FLOAT.map(Rush::new, Rush::yaw);

        @Override
        public Type<Rush> type() {
            return TYPE;
        }
    }

    public record Ask(Action action) implements CustomPacketPayload {
        static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "gadget_ask"));
        static final StreamCodec<ByteBuf, Ask> CODEC = ByteBufCodecs.idMapper(ByIdMap.continuous(Action::ordinal, Action.values(),
                ByIdMap.OutOfBoundsStrategy.ZERO), Action::ordinal).map(Ask::new, Ask::action);

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }
}
