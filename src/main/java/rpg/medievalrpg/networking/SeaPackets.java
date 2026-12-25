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
import rpg.medievalrpg.sea.Shipyard;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What is done on a ship, and where each one stands on it. */
public final class SeaPackets {
    /** Where a ship is for the shipwright who is asked. */
    public static final int HERE = 0, AWAY = 1, SUNK = 2;
    /** What is asked of them. */
    public static final int BUY = 0, IMPROVE = 1, REPAIR = 2, RENAME = 3, PAINT = 4, BRING = 5;
    private static java.util.function.Consumer<Yard> screen = ignored -> {};

    private SeaPackets() {}

    public static void setScreenHandler(java.util.function.Consumer<Yard> handler) {
        screen = handler;
    }

    public static void send(ServerPlayer player, Yard yard) {
        if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) PacketDistributor.sendToPlayer(player, yard);
    }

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
        registrar.playToServer(Order.TYPE, Order.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Shipyard.act(player, packet);
        });
        registrar.playToClient(Yard.TYPE, Yard.CODEC, (packet, context) -> screen.accept(packet));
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

    /** One of the ships of a player; {@code prices} are those of improving each thing once more, and {@code cargo} the places of its hold that are taken. */
    public record Info(UUID id, int kind, String name, int[] better, int cloth, float health, float most, int state, long repair, long[] prices, int cargo) {
        void write(RegistryFriendlyByteBuf buffer) {
            buffer.writeUUID(id);
            buffer.writeByte(kind);
            buffer.writeUtf(name);
            buffer.writeVarIntArray(better);
            buffer.writeByte(cloth);
            buffer.writeFloat(health);
            buffer.writeFloat(most);
            buffer.writeByte(state);
            buffer.writeVarLong(repair);
            buffer.writeLongArray(prices);
            buffer.writeVarInt(cargo);
        }

        static Info read(RegistryFriendlyByteBuf buffer) {
            return new Info(buffer.readUUID(), buffer.readByte(), buffer.readUtf(), buffer.readVarIntArray(3), buffer.readByte(), buffer.readFloat(), buffer.readFloat(), buffer.readByte(), buffer.readVarLong(), buffer.readLongArray(), buffer.readVarInt());
        }
    }

    /** The ships of who asks, what new ones cost and what there is to pay with. The {@code chosen} one is shown; it only opens the screen if it {@code opens}. */
    public record Yard(List<Info> ships, List<Long> prices, long funds, UUID chosen, boolean opens) implements CustomPacketPayload {
        static final Type<Yard> TYPE = named("shipyard");
        static final StreamCodec<RegistryFriendlyByteBuf, Yard> CODEC = StreamCodec.ofMember((yard, buffer) -> {
            buffer.writeCollection(yard.ships, (target, one) -> one.write((RegistryFriendlyByteBuf) target));
            buffer.writeCollection(yard.prices, (target, one) -> target.writeVarLong(one));
            buffer.writeVarLong(yard.funds);
            buffer.writeUUID(yard.chosen);
            buffer.writeBoolean(yard.opens);
        }, buffer -> new Yard(buffer.readCollection(ArrayList::new, from -> Info.read((RegistryFriendlyByteBuf) from)), buffer.readCollection(ArrayList::new, from -> from.readVarLong()), buffer.readVarLong(), buffer.readUUID(), buffer.readBoolean()));

        @Override
        public Type<Yard> type() {
            return TYPE;
        }
    }

    public record Order(int action, UUID which, int value, String text) implements CustomPacketPayload {
        static final Type<Order> TYPE = named("ship_order");
        static final StreamCodec<RegistryFriendlyByteBuf, Order> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Order::action, net.minecraft.core.UUIDUtil.STREAM_CODEC, Order::which, ByteBufCodecs.VAR_INT, Order::value, ByteBufCodecs.stringUtf8(64), Order::text, Order::new);

        @Override
        public Type<Order> type() {
            return TYPE;
        }
    }
}
