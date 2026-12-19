package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.village.StarterSettlement;
import rpg.medievalrpg.village.VillageLandmark;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Server to client: the buildings of the starter village (overworld), for the client's map markers, and the name of the
 * village the player just reached, for the welcome sign.
 */
public final class MapPackets {
    private static Consumer<String> welcomeHandler = village -> {};

    private MapPackets() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(ProfileSnapshot.PROTOCOL).playToClient(Landmarks.TYPE, Landmarks.CODEC, (packet, context) -> {
            var player = context.player();
            if (player.level().isClientSide()) {
                player.setData(ModAttachments.CLIENT_LANDMARKS, Optional.of(packet));
            }
        });
        event.registrar(ProfileSnapshot.PROTOCOL).playToClient(Welcome.TYPE, Welcome.CODEC, (packet, context) -> {
            if (context.player().level().isClientSide()) {
                welcomeHandler.accept(packet.village());
            }
        });
    }

    /** Lo fija el cliente: muestra el cartel de bienvenida con el nombre del pueblo. */
    public static void setWelcomeHandler(Consumer<String> handler) {
        welcomeHandler = handler;
    }

    /** Muestra a {@code player} el cartel «Bienvenido a {@code village}». */
    public static void welcome(ServerPlayer player, String village) {
        if (!(player instanceof FakePlayer)) {
            PacketDistributor.sendToPlayer(player, new Welcome(village));
        }
    }

    public static void synchronize(ServerPlayer player) {
        if (!(player instanceof FakePlayer)) {
            PacketDistributor.sendToPlayer(player, new Landmarks(StarterSettlement.landmarks(player.getServer().overworld())));
        }
    }

    public static void broadcast(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(MapPackets::synchronize);
    }

    public record Landmarks(List<VillageLandmark> landmarks) implements CustomPacketPayload {
        static final Type<Landmarks> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "village_landmarks"));
        private static final StreamCodec<ByteBuf, VillageLandmark> LANDMARK = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), VillageLandmark::role, BlockPos.STREAM_CODEC, VillageLandmark::pos, VillageLandmark::new);
        static final StreamCodec<ByteBuf, Landmarks> CODEC = LANDMARK.apply(ByteBufCodecs.list(VillageLandmark.MAP_LIMIT))
                .map(Landmarks::new, Landmarks::landmarks);

        public Landmarks {
            landmarks = List.copyOf(landmarks);
        }

        @Override
        public Type<Landmarks> type() {
            return TYPE;
        }
    }

    public record Welcome(String village) implements CustomPacketPayload {
        static final Type<Welcome> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "village_welcome"));
        static final StreamCodec<ByteBuf, Welcome> CODEC = ByteBufCodecs.stringUtf8(64).map(Welcome::new, Welcome::village);

        @Override
        public Type<Welcome> type() {
            return TYPE;
        }
    }
}
