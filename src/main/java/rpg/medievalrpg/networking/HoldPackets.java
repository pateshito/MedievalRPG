package rpg.medievalrpg.networking;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.hold.Desk;
import rpg.medievalrpg.hold.Holds;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Founding a village and running it from its table. */
public final class HoldPackets {
    /** What is asked at the table. */
    public static final int COLLECT = 0, ASSIGN = 1, DISMISS = 2, HELPER = 3, UNHELP = 4, RENAME = 5, FEAST = 6, PLAN = 7, ESCORT = 8, DELIVER = 9, ABANDON = 10, BANNER = 11, REFRESH = 12;
    private static Consumer<CustomPacketPayload> screen = ignored -> {};

    private HoldPackets() {}

    public static void setScreenHandler(Consumer<CustomPacketPayload> handler) {
        screen = handler;
    }

    public static void send(ServerPlayer player, CustomPacketPayload packet) {
        if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) PacketDistributor.sendToPlayer(player, packet);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToServer(Name.TYPE, Name.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Holds.name(player, packet.table(), packet.name(), packet.slot());
        });
        registrar.playToServer(Order.TYPE, Order.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Desk.act(player, packet);
        });
        registrar.playToClient(Found.TYPE, Found.CODEC, (packet, context) -> screen.accept(packet));
        registrar.playToClient(View.TYPE, View.CODEC, (packet, context) -> screen.accept(packet));
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name));
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, UUID> ID = StreamCodec.of((buffer, id) -> buffer.writeUUID(id), buffer -> buffer.readUUID());

    /** Somebody has used a table that is of no village: why none can be founded there, or empty, and some name for it. */
    public record Found(BlockPos table, String why, String name) implements CustomPacketPayload {
        static final Type<Found> TYPE = named("hold_found");
        static final StreamCodec<RegistryFriendlyByteBuf, Found> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Found::table, ByteBufCodecs.STRING_UTF8, Found::why, ByteBufCodecs.STRING_UTF8, Found::name, Found::new);

        @Override
        public Type<Found> type() {
            return TYPE;
        }
    }

    /** Founds a village with that name and the banner in {@code slot} of the inventory, or -1. */
    public record Name(BlockPos table, String name, int slot) implements CustomPacketPayload {
        static final Type<Name> TYPE = named("hold_name");
        static final StreamCodec<RegistryFriendlyByteBuf, Name> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Name::table, ByteBufCodecs.stringUtf8(64), Name::name, ByteBufCodecs.VAR_INT, Name::slot, Name::new);

        @Override
        public Type<Name> type() {
            return TYPE;
        }
    }

    public record Order(int action, UUID who, int value, String text) implements CustomPacketPayload {
        static final Type<Order> TYPE = named("hold_order");
        static final StreamCodec<RegistryFriendlyByteBuf, Order> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Order::action, ID, Order::who, ByteBufCodecs.VAR_INT, Order::value, ByteBufCodecs.stringUtf8(64), Order::text, Order::new);

        @Override
        public Type<Order> type() {
            return TYPE;
        }
    }

    /** A neighbour: {@code calling} is what they are good at and {@code role} what they do, kinds of building or -1; {@code state} is 1 for the wounded, 2 for who goes with somebody and 4 for children. */
    public record Person(UUID id, String name, String race, int calling, int skill, int role, int mood, int state, boolean bed) {
        static final StreamCodec<RegistryFriendlyByteBuf, Person> CODEC = StreamCodec.of((buffer, one) -> {
            buffer.writeUUID(one.id);
            buffer.writeUtf(one.name);
            buffer.writeUtf(one.race);
            buffer.writeByte(one.calling);
            buffer.writeByte(one.skill);
            buffer.writeByte(one.role);
            buffer.writeByte(one.mood);
            buffer.writeByte(one.state);
            buffer.writeBoolean(one.bed);
        }, buffer -> new Person(buffer.readUUID(), buffer.readUtf(), buffer.readUtf(), buffer.readByte(), buffer.readByte(), buffer.readByte(), buffer.readByte(), buffer.readByte(), buffer.readBoolean()));
    }

    /** A building: what it lacks as a key, with how many of it there are and how many it wants, and how many work or sleep there of how many could. */
    public record House(int kind, String lacks, int has, int wants, int there, int room, int comfort, BlockPos at) {
        static final StreamCodec<RegistryFriendlyByteBuf, House> CODEC = StreamCodec.of((buffer, one) -> {
            buffer.writeByte(one.kind);
            buffer.writeUtf(one.lacks);
            buffer.writeVarInt(one.has);
            buffer.writeVarInt(one.wants);
            buffer.writeVarInt(one.there);
            buffer.writeVarInt(one.room);
            buffer.writeByte(one.comfort);
            buffer.writeBlockPos(one.at);
        }, buffer -> new House(buffer.readByte(), buffer.readUtf(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readByte(), buffer.readBlockPos()));
    }

    public record Helper(UUID id, String name) {
        static final StreamCodec<RegistryFriendlyByteBuf, Helper> CODEC = StreamCodec.composite(ID, Helper::id, ByteBufCodecs.STRING_UTF8, Helper::name, Helper::new);
    }

    /** What the numbers of a village are, in {@link View#numbers}. */
    public static final int RANK = 0, FOLK = 1, KIN = 2, BEDS = 3, MOOD = 4, BEAUTY = 5, FAME = 6, LARDER = 7, KINDS = 8, GOODS = 9, WOOD = 10, STONE = 11, WORK = 12, FEAST_PRICE = 13, READY = 14, MINUTES = 15, DAYS = 16, LORD = 17, NUMBERS = 18;

    /**
     * All there is to know of a village. {@code notes} are what strangers wait for, why there can be no feast, what is
     * being built and who is coming to attack it, as keys that may be empty; {@code asks} what is asked of it, by whom and for what.
     */
    public record View(boolean opens, String name, String owner, ItemStack banner, int[] numbers, long copper, long funds, List<Person> people, List<House> houses, List<Helper> helpers, List<Component> news, List<String> notes, List<Component> asks, String style, String said) implements CustomPacketPayload {
        static final Type<View> TYPE = named("hold_view");
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((buffer, view) -> {
            buffer.writeBoolean(view.opens);
            buffer.writeUtf(view.name);
            buffer.writeUtf(view.owner);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, view.banner);
            buffer.writeVarIntArray(view.numbers);
            buffer.writeVarLong(view.copper);
            buffer.writeVarLong(view.funds);
            Person.CODEC.apply(ByteBufCodecs.list()).encode(buffer, view.people);
            House.CODEC.apply(ByteBufCodecs.list()).encode(buffer, view.houses);
            Helper.CODEC.apply(ByteBufCodecs.list()).encode(buffer, view.helpers);
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buffer, view.news);
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(buffer, view.notes);
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buffer, view.asks);
            buffer.writeUtf(view.style);
            buffer.writeUtf(view.said);
        }, buffer -> new View(buffer.readBoolean(), buffer.readUtf(), buffer.readUtf(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer), buffer.readVarIntArray(), buffer.readVarLong(), buffer.readVarLong(), Person.CODEC.apply(ByteBufCodecs.list()).decode(buffer),
                House.CODEC.apply(ByteBufCodecs.list()).decode(buffer), Helper.CODEC.apply(ByteBufCodecs.list()).decode(buffer), ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buffer), ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(buffer),
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buffer), buffer.readUtf(), buffer.readUtf()));

        @Override
        public Type<View> type() {
            return TYPE;
        }
    }
}
