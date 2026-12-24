package rpg.medievalrpg.networking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.king.RoyalState;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The pass to the tower and the king. The server sends the owner a {@link Snapshot} after every change and
 * {@link Open} when it talks to the king or to the guild master of the capital; the client asks for one of the
 * {@link Action.Kind actions} and the server validates it.
 */
public final class RoyalPackets {
    private static final int ID = 64;
    private static Consumer<Open> show = ignored -> {};

    private RoyalPackets() {}

    public static void setScreenHandler(Consumer<Open> handler) {
        show = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Snapshot.TYPE, Snapshot.CODEC, (packet, context) -> {
            if (context.player().level().isClientSide()) context.player().setData(ModAttachments.CLIENT_ROYAL, Optional.of(packet));
        });
        registrar.playToClient(Open.TYPE, Open.CODEC, (packet, context) -> show.accept(packet));
        registrar.playToServer(Action.TYPE, Action.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Medievalrpg.royal().act(player, packet.kind(), packet.quest());
        });
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name));
    }

    /**
     * How the owner stands with the king, and what the server asks for: {@code rank} is its best guild rank (−1 for
     * none), {@code waiting} the days left for each quest done before.
     */
    public record Snapshot(Side side, boolean pass, boolean suspended, boolean approved, boolean duelUsed, int rank, int neededRank,
                           int neededLevel, int duelSeconds, int duelDamage, int trust, Optional<RoyalState.Active> quest,
                           Map<String, Integer> waiting) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = named("royal");
        static final StreamCodec<FriendlyByteBuf, Snapshot> CODEC = StreamCodec.of((buffer, packet) -> packet.write(buffer), Snapshot::read);

        private void write(FriendlyByteBuf buffer) {
            buffer.writeEnum(side);
            buffer.writeBoolean(pass);
            buffer.writeBoolean(suspended);
            buffer.writeBoolean(approved);
            buffer.writeBoolean(duelUsed);
            for (int value : new int[]{rank, neededRank, neededLevel, duelSeconds, duelDamage, trust}) buffer.writeVarInt(value);
            buffer.writeOptional(quest, (out, active) -> {
                out.writeUtf(active.id(), ID);
                out.writeCollection(active.progress(), FriendlyByteBuf::writeVarInt);
            });
            buffer.writeMap(waiting, (out, id) -> out.writeUtf(id, ID), FriendlyByteBuf::writeVarInt);
        }

        private static Snapshot read(FriendlyByteBuf buffer) {
            return new Snapshot(buffer.readEnum(Side.class), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readOptional(in -> new RoyalState.Active(in.readUtf(ID), List.copyOf(in.readList(FriendlyByteBuf::readVarInt)))),
                    buffer.readMap(HashMap::new, in -> in.readUtf(ID), FriendlyByteBuf::readVarInt));
        }

        @Override
        public Type<Snapshot> type() {
            return TYPE;
        }
    }

    /** Opens the screen of the king, or of the pass to his tower at the guild master. */
    public record Open(boolean king, String name, String race) implements CustomPacketPayload {
        static final Type<Open> TYPE = named("royal_open");
        static final StreamCodec<FriendlyByteBuf, Open> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeBoolean(packet.king);
            buffer.writeUtf(packet.name, 128);
            buffer.writeUtf(packet.race, 128);
        }, buffer -> new Open(buffer.readBoolean(), buffer.readUtf(128), buffer.readUtf(128)));

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** {@code quest} is the quest to accept; the others act on the duel or on the quest in progress. */
    public record Action(Kind kind, String quest) implements CustomPacketPayload {
        public enum Kind { DUEL, ACCEPT, TURN_IN, ABANDON }

        static final Type<Action> TYPE = named("royal_action");
        static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeEnum(packet.kind);
            buffer.writeUtf(packet.quest, ID);
        }, buffer -> new Action(buffer.readEnum(Kind.class), buffer.readUtf(ID)));

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }
}
