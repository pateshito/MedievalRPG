package rpg.medievalrpg.accessory;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.ProfileSnapshot;

/** What the client tells of the accessories that work with its keys. */
public final class TrinketPackets {
    private TrinketPackets() {}

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(ProfileSnapshot.PROTOCOL).playToServer(Leap.TYPE, Leap.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) TrinketPowers.leap(player);
        });
    }

    /** The second jump, in the air. */
    public record Leap() implements CustomPacketPayload {
        static final Type<Leap> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "accessory_leap"));
        static final StreamCodec<ByteBuf, Leap> CODEC = StreamCodec.unit(new Leap());

        @Override
        public Type<Leap> type() {
            return TYPE;
        }
    }
}
