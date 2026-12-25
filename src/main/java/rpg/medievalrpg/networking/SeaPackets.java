package rpg.medievalrpg.networking;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.joml.Vector3f;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.sea.Deck;
import rpg.medievalrpg.sea.Gunnery;
import rpg.medievalrpg.sea.Ship;
import rpg.medievalrpg.sea.Ships;

/** What is done on a ship, and where each one stands on it. */
public final class SeaPackets {
    private SeaPackets() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToServer(Use.TYPE, Use.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player && player.level().getEntity(packet.ship()) instanceof Ship ship)
                Deck.use(player, ship, packet.at(), packet.off() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        });
        registrar.playToServer(Broadside.TYPE, Broadside.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player && player.getVehicle() instanceof Ship ship) Gunnery.fire(player, ship);
        });
        registrar.playToServer(Stand.TYPE, Stand.CODEC, (packet, context) -> {
            if (!(context.player() instanceof ServerPlayer player) || player.server.getPlayerCount() < 2 || !(player.level().getEntity(packet.ship()) instanceof Ship ship)) return;
            var at = new Vec3(packet.at());
            // Only where they may be, as far as the server knows.
            if (Double.isFinite(at.lengthSqr()) && ship.toWorld(at).distanceToSqr(player.position()) < 6 * 6) PacketDistributor.sendToPlayersTrackingEntity(player, new Stood(player.getId(), packet.ship(), packet.at()));
        });
        registrar.playToClient(Stood.TYPE, Stood.CODEC, (packet, context) -> Ships.stood(packet.player(), packet.ship(), new Vec3(packet.at()), context.player().level().getGameTime()));
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name));
    }

    /** Uses the piece {@code at} of a ship, in its own measures, with the off hand or the other. */
    public record Use(int ship, BlockPos at, boolean off) implements CustomPacketPayload {
        static final Type<Use> TYPE = named("ship_use");
        static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Use::ship, BlockPos.STREAM_CODEC, Use::at, ByteBufCodecs.BOOL, Use::off, Use::new);

        @Override
        public Type<Use> type() {
            return TYPE;
        }
    }

    /** Whoever steers fires the side they look out by. */
    public record Broadside() implements CustomPacketPayload {
        static final Type<Broadside> TYPE = named("ship_broadside");
        static final StreamCodec<RegistryFriendlyByteBuf, Broadside> CODEC = StreamCodec.unit(new Broadside());

        @Override
        public Type<Broadside> type() {
            return TYPE;
        }
    }

    /** Where I stand on a ship. */
    public record Stand(int ship, Vector3f at) implements CustomPacketPayload {
        static final Type<Stand> TYPE = named("ship_stand");
        static final StreamCodec<RegistryFriendlyByteBuf, Stand> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Stand::ship, ByteBufCodecs.VECTOR3F, Stand::at, Stand::new);

        @Override
        public Type<Stand> type() {
            return TYPE;
        }
    }

    /** Where another stands on it. */
    public record Stood(int player, int ship, Vector3f at) implements CustomPacketPayload {
        static final Type<Stood> TYPE = named("ship_stood");
        static final StreamCodec<RegistryFriendlyByteBuf, Stood> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Stood::player, ByteBufCodecs.VAR_INT, Stood::ship, ByteBufCodecs.VECTOR3F, Stood::at, Stood::new);

        @Override
        public Type<Stood> type() {
            return TYPE;
        }
    }
}
