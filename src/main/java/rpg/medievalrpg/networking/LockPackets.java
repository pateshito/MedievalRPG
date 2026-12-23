package rpg.medievalrpg.networking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.VillageLocks;

import java.util.function.Consumer;

/**
 * Picking a lock of a village ({@link VillageLocks}). The client says at which angle it turns the lock and the server
 * answers how far it went; the right angle is never sent.
 */
public final class LockPackets {
    private static Consumer<CustomPacketPayload> screen = ignored -> {};

    private LockPackets() {}

    public static void setScreenHandler(Consumer<CustomPacketPayload> handler) {
        screen = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Open.TYPE, Open.CODEC, (packet, context) -> screen.accept(packet));
        registrar.playToClient(Turned.TYPE, Turned.CODEC, (packet, context) -> screen.accept(packet));
        registrar.playToClient(Watched.TYPE, Watched.CODEC, (packet, context) -> screen.accept(packet));
        registrar.playToClient(Close.TYPE, Close.CODEC, (packet, context) -> screen.accept(packet));
        registrar.playToServer(Turn.TYPE, Turn.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) VillageLocks.turn(player, packet.angle());
        });
        registrar.playToServer(Leave.TYPE, Leave.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) VillageLocks.stop(player);
        });
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name));
    }

    /** Shows the lock: how good it is, the picks the thief has and how much the village suspects, 0 to 100. */
    public record Open(int tier, int picks, float suspicion) implements CustomPacketPayload {
        static final Type<Open> TYPE = named("lock_open");
        static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeVarInt(packet.tier);
            buffer.writeVarInt(packet.picks);
            buffer.writeFloat(packet.suspicion);
        }, buffer -> new Open(buffer.readVarInt(), buffer.readVarInt(), buffer.readFloat()));

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** How far the lock went, 1 for open, whether the pick snapped and what is left of the one in the lock, 0 to 1. */
    public record Turned(float turned, boolean broke, int picks, float pick, float suspicion) implements CustomPacketPayload {
        static final Type<Turned> TYPE = named("lock_turned");
        static final StreamCodec<FriendlyByteBuf, Turned> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeFloat(packet.turned);
            buffer.writeBoolean(packet.broke);
            buffer.writeVarInt(packet.picks);
            buffer.writeFloat(packet.pick);
            buffer.writeFloat(packet.suspicion);
        }, buffer -> new Turned(buffer.readFloat(), buffer.readBoolean(), buffer.readVarInt(), buffer.readFloat(), buffer.readFloat()));

        @Override
        public Type<Turned> type() {
            return TYPE;
        }
    }

    public record Watched(float suspicion) implements CustomPacketPayload {
        static final Type<Watched> TYPE = named("lock_watched");
        static final StreamCodec<FriendlyByteBuf, Watched> CODEC = StreamCodec.of((buffer, packet) -> buffer.writeFloat(packet.suspicion),
                buffer -> new Watched(buffer.readFloat()));

        @Override
        public Type<Watched> type() {
            return TYPE;
        }
    }

    /** The thief has to leave the lock, or it opened. */
    public record Close() implements CustomPacketPayload {
        public static final Close INSTANCE = new Close();
        static final Type<Close> TYPE = named("lock_close");
        static final StreamCodec<FriendlyByteBuf, Close> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Close> type() {
            return TYPE;
        }
    }

    public record Turn(float angle) implements CustomPacketPayload {
        static final Type<Turn> TYPE = named("lock_turn");
        static final StreamCodec<FriendlyByteBuf, Turn> CODEC = StreamCodec.of((buffer, packet) -> buffer.writeFloat(packet.angle),
                buffer -> new Turn(buffer.readFloat()));

        @Override
        public Type<Turn> type() {
            return TYPE;
        }
    }

    public record Leave() implements CustomPacketPayload {
        public static final Leave INSTANCE = new Leave();
        static final Type<Leave> TYPE = named("lock_leave");
        static final StreamCodec<FriendlyByteBuf, Leave> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Leave> type() {
            return TYPE;
        }
    }
}
