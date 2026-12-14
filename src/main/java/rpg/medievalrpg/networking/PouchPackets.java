package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.item.CoinPouchItem;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModComponents;
import rpg.medievalrpg.registry.ModItems;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public final class PouchPackets {
    private static final Map<ServerPlayer, Offer> OFFERS = new WeakHashMap<>();
    private static Consumer<Snapshot> showPouch = ignored -> {};

    private PouchPackets() {}

    public static void setScreenHandler(Consumer<Snapshot> handler) {
        showPouch = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Snapshot.TYPE, Snapshot.CODEC, (packet, context) -> showPouch.accept(packet));
        registrar.playToServer(Open.TYPE, StreamCodec.unit(Open.INSTANCE), (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                open(player);
            }
        });
        registrar.playToServer(Withdraw.TYPE, Withdraw.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                withdraw(player, packet);
            }
        });
    }

    public static void open(ServerPlayer player) {
        if (!mayUse(player)) {
            return;
        }
        var pouch = player.getData(ModAttachments.EQUIPPED_POUCH);
        if (pouch.getItem() instanceof CoinPouchItem) {
            offer(player, pouch);
        } else {
            player.displayClientMessage(Component.translatable("pouch.medievalrpg.equip_first"), true);
        }
    }

    private static boolean mayUse(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && player.containerMenu instanceof InventoryMenu;
    }

    private static void offer(ServerPlayer player, ItemStack pouch) {
        var token = UUID.randomUUID();
        OFFERS.put(player, new Offer(token, pouch));
        PacketDistributor.sendToPlayer(player, new Snapshot(token, pouch.getOrDefault(ModComponents.POUCH_BALANCE, 0L), true));
    }

    public static void withdraw(ServerPlayer player, Withdraw packet) {
        if (!mayUse(player)) {
            return;
        }
        var offer = OFFERS.get(player);
        if (offer == null || !offer.token.equals(packet.token())) {
            return;
        }
        OFFERS.remove(player);
        var pouch = player.getData(ModAttachments.EQUIPPED_POUCH);
        if (pouch != offer.pouch || !(pouch.getItem() instanceof CoinPouchItem)) {
            PacketDistributor.sendToPlayer(player, new Snapshot(packet.token(), 0, false));
            return;
        }
        var currency = Currency.fromId(packet.denomination());
        long balance = pouch.getOrDefault(ModComponents.POUCH_BALANCE, 0L);
        if (currency == null || !currency.canWithdraw(balance, packet.count())
                || !insert(player, new ItemStack(ModItems.coin(currency), packet.count()))) {
            player.displayClientMessage(Component.translatable("pouch.medievalrpg.withdraw_failed"), true);
            offer(player, pouch);
            return;
        }

        pouch.set(ModComponents.POUCH_BALANCE, balance - (long) packet.count() * currency.copperValue());
        player.inventoryMenu.broadcastChanges();
        offer(player, pouch);
    }

    private static boolean insert(ServerPlayer player, ItemStack coins) {
        var inventory = player.getInventory();
        for (int index = 0; index < inventory.items.size(); index++) {
            var stack = inventory.getItem(index);
            if (ItemStack.isSameItemSameComponents(stack, coins)
                    && stack.getCount() + coins.getCount() <= stack.getMaxStackSize()) {
                stack.grow(coins.getCount());
                inventory.setChanged();
                return true;
            }
        }
        int empty = inventory.getFreeSlot();
        if (empty < 0) {
            return false;
        }
        inventory.setItem(empty, coins);
        inventory.setChanged();
        return true;
    }

    private record Offer(UUID token, ItemStack pouch) {}

    public record Open() implements CustomPacketPayload {
        public static final Open INSTANCE = new Open();
        private static final Type<Open> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:pouch_open"));

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    public record Withdraw(UUID token, String denomination, int count) implements CustomPacketPayload {
        private static final Type<Withdraw> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:pouch_withdraw"));
        static final StreamCodec<ByteBuf, Withdraw> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Withdraw::token, ByteBufCodecs.stringUtf8(8), Withdraw::denomination,
                ByteBufCodecs.VAR_INT, Withdraw::count, Withdraw::new);

        @Override
        public Type<Withdraw> type() {
            return TYPE;
        }
    }

    public record Snapshot(UUID token, long balance, boolean available) implements CustomPacketPayload {
        private static final Type<Snapshot> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:pouch_snapshot"));
        static final StreamCodec<ByteBuf, Snapshot> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Snapshot::token, ByteBufCodecs.VAR_LONG, Snapshot::balance,
                ByteBufCodecs.BOOL, Snapshot::available, Snapshot::new);

        @Override
        public Type<Snapshot> type() {
            return TYPE;
        }
    }
}
