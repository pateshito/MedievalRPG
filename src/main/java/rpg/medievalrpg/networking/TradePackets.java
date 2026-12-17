package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.npc.NpcTrade;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

public final class TradePackets {
    private static Consumer<Offer> showTrade = ignored -> {};

    private TradePackets() {}

    public static void setScreenHandler(Consumer<Offer> handler) {
        showTrade = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Offer.TYPE, Offer.CODEC, (packet, context) -> showTrade.accept(packet));
        registrar.playToServer(Request.TYPE, Request.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                NpcTrade.request(player, packet);
            }
        });
        registrar.playToServer(Hire.TYPE, Hire.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                NpcTrade.hire(player, packet);
            }
        });
        registrar.playToServer(Learn.TYPE, Learn.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                NpcTrade.learn(player, packet);
            }
        });
    }

    /** One line of the shop. For sales {@code available} is the stock; for purchases, how many the NPC still takes. */
    /** {@code available} es {@link #REFUSED} si el aldeano no quiere vender eso a este jugador. */
    public record Entry(ItemStack item, long price, int available) {
        public static final int REFUSED = -1;

        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Entry::item, ByteBufCodecs.VAR_LONG, Entry::price,
                ByteBufCodecs.VAR_INT, Entry::available, Entry::new);
    }

    /** A profession the resident teaches: what it costs (any one stack is enough) and whether the player has it. */
    public record Lesson(String profession, List<ItemStack> costs, boolean affordable) {
        static final StreamCodec<RegistryFriendlyByteBuf, Lesson> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), Lesson::profession,
                ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(4)), Lesson::costs,
                ByteBufCodecs.BOOL, Lesson::affordable, Lesson::new);
    }

    /**
     * A service the NPC offers: its id, an icon, the price for this player right now and, when it cannot be hired, the
     * reason as a translation key suffix (empty when it can).
     */
    public record Service(String id, ItemStack icon, long price, String problem) {
        static final StreamCodec<RegistryFriendlyByteBuf, Service> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), Service::id, ItemStack.OPTIONAL_STREAM_CODEC, Service::icon,
                ByteBufCodecs.VAR_LONG, Service::price, ByteBufCodecs.stringUtf8(32), Service::problem, Service::new);
    }

    /** A profession the player knows, with its XP. */
    public record Known(String profession, int xp) {
        static final StreamCodec<ByteBuf, Known> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), Known::profession, ByteBufCodecs.VAR_INT, Known::xp, Known::new);
    }

    public record Offer(UUID token, boolean open, String merchant, String role, long funds, long capital,
                        List<Entry> sells, List<Entry> buys, List<Lesson> lessons, List<Known> known,
                        int maxProfessions, List<Service> services) implements CustomPacketPayload {
        private static final Type<Offer> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:trade_offer"));
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Entry>> ENTRIES = Entry.CODEC.apply(ByteBufCodecs.list(8));
        private static final StreamCodec<ByteBuf, String> MERCHANT = ByteBufCodecs.stringUtf8(64);
        private static final StreamCodec<ByteBuf, String> ROLE = ByteBufCodecs.stringUtf8(32);
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Lesson>> LESSONS = Lesson.CODEC.apply(ByteBufCodecs.list(8));
        private static final StreamCodec<ByteBuf, List<Known>> KNOWN = Known.CODEC.apply(ByteBufCodecs.list(16));
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Service>> SERVICES = Service.CODEC.apply(ByteBufCodecs.list(8));
        private static final StreamCodec<RegistryFriendlyByteBuf, Offer> CODEC = StreamCodec.of((buffer, offer) -> {
            UUIDUtil.STREAM_CODEC.encode(buffer, offer.token);
            buffer.writeBoolean(offer.open);
            MERCHANT.encode(buffer, offer.merchant);
            ROLE.encode(buffer, offer.role);
            buffer.writeVarLong(offer.funds);
            buffer.writeVarLong(offer.capital);
            ENTRIES.encode(buffer, offer.sells);
            ENTRIES.encode(buffer, offer.buys);
            LESSONS.encode(buffer, offer.lessons);
            KNOWN.encode(buffer, offer.known);
            buffer.writeVarInt(offer.maxProfessions);
            SERVICES.encode(buffer, offer.services);
        }, buffer -> new Offer(UUIDUtil.STREAM_CODEC.decode(buffer), buffer.readBoolean(), MERCHANT.decode(buffer),
                ROLE.decode(buffer), buffer.readVarLong(), buffer.readVarLong(), ENTRIES.decode(buffer), ENTRIES.decode(buffer),
                LESSONS.decode(buffer), KNOWN.decode(buffer), buffer.readVarInt(), SERVICES.decode(buffer)));

        public static Offer closed() {
            return new Offer(new UUID(0, 0), false, "", "", 0, 0, List.of(), List.of(), List.of(), List.of(), 0, List.of());
        }

        @Override
        public Type<Offer> type() {
            return TYPE;
        }
    }

    /** {@code buy} is from the player's side: true buys from the NPC, false sells to it. */
    public record Request(UUID token, boolean buy, int index, int quantity) implements CustomPacketPayload {
        private static final Type<Request> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:trade_request"));
        static final StreamCodec<ByteBuf, Request> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Request::token, ByteBufCodecs.BOOL, Request::buy,
                ByteBufCodecs.VAR_INT, Request::index, ByteBufCodecs.VAR_INT, Request::quantity, Request::new);

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    /** Hires the service at {@code index} of the open screen. */
    public record Hire(UUID token, int index) implements CustomPacketPayload {
        private static final Type<Hire> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:hire_service"));
        static final StreamCodec<ByteBuf, Hire> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Hire::token, ByteBufCodecs.VAR_INT, Hire::index, Hire::new);

        @Override
        public Type<Hire> type() {
            return TYPE;
        }
    }

    /** Learn ({@code learn} true) a profession the resident teaches, or forget one the player knows. */
    public record Learn(UUID token, String profession, boolean learn) implements CustomPacketPayload {
        private static final Type<Learn> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:learn_profession"));
        static final StreamCodec<ByteBuf, Learn> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Learn::token, ByteBufCodecs.stringUtf8(32), Learn::profession,
                ByteBufCodecs.BOOL, Learn::learn, Learn::new);

        @Override
        public Type<Learn> type() {
            return TYPE;
        }
    }
}
