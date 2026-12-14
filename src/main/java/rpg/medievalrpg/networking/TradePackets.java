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
    }

    /** One line of the shop. For sales {@code available} is the stock; for purchases, how many the NPC still takes. */
    public record Entry(ItemStack item, long price, int available) {
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Entry::item, ByteBufCodecs.VAR_LONG, Entry::price,
                ByteBufCodecs.VAR_INT, Entry::available, Entry::new);
    }

    public record Offer(UUID token, boolean open, String merchant, String role, long funds, long capital,
                        List<Entry> sells, List<Entry> buys) implements CustomPacketPayload {
        private static final Type<Offer> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:trade_offer"));
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Entry>> ENTRIES = Entry.CODEC.apply(ByteBufCodecs.list(8));
        private static final StreamCodec<ByteBuf, String> MERCHANT = ByteBufCodecs.stringUtf8(64);
        private static final StreamCodec<ByteBuf, String> ROLE = ByteBufCodecs.stringUtf8(32);
        private static final StreamCodec<RegistryFriendlyByteBuf, Offer> CODEC = StreamCodec.of((buffer, offer) -> {
            UUIDUtil.STREAM_CODEC.encode(buffer, offer.token);
            buffer.writeBoolean(offer.open);
            MERCHANT.encode(buffer, offer.merchant);
            ROLE.encode(buffer, offer.role);
            buffer.writeVarLong(offer.funds);
            buffer.writeVarLong(offer.capital);
            ENTRIES.encode(buffer, offer.sells);
            ENTRIES.encode(buffer, offer.buys);
        }, buffer -> new Offer(UUIDUtil.STREAM_CODEC.decode(buffer), buffer.readBoolean(), MERCHANT.decode(buffer),
                ROLE.decode(buffer), buffer.readVarLong(), buffer.readVarLong(), ENTRIES.decode(buffer), ENTRIES.decode(buffer)));

        public static Offer closed() {
            return new Offer(new UUID(0, 0), false, "", "", 0, 0, List.of(), List.of());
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
}
