package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.item.RebirthScrollItem;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public final class RebirthPackets {
    private static final Map<ServerPlayer, Offer> OFFERS = new WeakHashMap<>();
    private static Consumer<Prompt> showPrompt = ignored -> {};

    private RebirthPackets() {}

    public static void setPromptHandler(Consumer<Prompt> handler) {
        showPrompt = handler;
    }

    public static void offer(ServerPlayer player, InteractionHand hand) {
        var state = player.getData(ModAttachments.PLAYER_PROFILE).progression().orElse(null);
        if (state == null || state.invested().isEmpty()) {
            player.displayClientMessage(Component.translatable("rebirth.medievalrpg.empty"), true);
            return;
        }
        var token = UUID.randomUUID();
        OFFERS.put(player, new Offer(token, hand, player.getItemInHand(hand), state.revision(), player.tickCount));
        PacketDistributor.sendToPlayer(player, new Prompt(token, state.earnedPoints() - state.availablePoints()));
    }

    public static void register(RegisterPayloadHandlersEvent event, ProgressionService progression) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Prompt.TYPE, Prompt.CODEC, (packet, context) -> showPrompt.accept(packet));
        registrar.playToServer(Decision.TYPE, Decision.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                decide(player, packet, progression);
            }
        });
    }

    public static void decide(ServerPlayer player, Decision packet, ProgressionService progression) {
        var offer = OFFERS.get(player);
        if (offer == null || !offer.token.equals(packet.token())) {
            return;
        }
        OFFERS.remove(player);
        if (!packet.confirm()) {
            return;
        }
        var stack = player.getItemInHand(offer.hand);
        if (player.isAlive() && player.tickCount - offer.openedAt <= 600 && stack == offer.stack
                && !stack.isEmpty() && stack.getItem() instanceof RebirthScrollItem
                && progression.rebirth(player, offer.revision, stack)) {
            player.displayClientMessage(Component.translatable("rebirth.medievalrpg.success"), true);
        } else {
            player.displayClientMessage(Component.translatable("rebirth.medievalrpg.invalid"), true);
        }
    }

    private record Offer(UUID token, InteractionHand hand, ItemStack stack, long revision, int openedAt) {}

    public record Prompt(UUID token, int points) implements CustomPacketPayload {
        private static final Type<Prompt> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:rebirth_prompt"));
        private static final StreamCodec<ByteBuf, Prompt> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Prompt::token, ByteBufCodecs.VAR_INT, Prompt::points, Prompt::new);

        @Override
        public Type<Prompt> type() {
            return TYPE;
        }
    }

    public record Decision(UUID token, boolean confirm) implements CustomPacketPayload {
        private static final Type<Decision> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:rebirth_decision"));
        private static final StreamCodec<ByteBuf, Decision> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Decision::token, ByteBufCodecs.BOOL, Decision::confirm, Decision::new);

        @Override
        public Type<Decision> type() {
            return TYPE;
        }
    }
}
