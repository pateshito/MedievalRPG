package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.mount.MountGifts;
import rpg.medievalrpg.mount.Stable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** The stable of a player, as their screen shows it, and what they ask of their mounts. */
public final class MountPackets {
    /** Where one is. */
    public static final int HERE = 0, AWAY = 1, HOME = 2, HEALING = 3;
    /** What is asked: the gift of the one ridden, the last one to come, the list, or something of one of them. */
    public static final int GIFT = 0, CALL_LAST = 1, LIST = 2, CALL = 3, SEND = 4, RELEASE = 5;
    private static Consumer<State> screen = ignored -> {};

    private MountPackets() {}

    public static void setScreenHandler(Consumer<State> handler) {
        screen = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(State.TYPE, State.CODEC, (packet, context) -> screen.accept(packet));
        registrar.playToServer(Act.TYPE, Act.CODEC, (packet, context) -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            switch (packet.action()) {
                case GIFT -> MountGifts.use(player);
                case CALL_LAST -> Stable.call(player);
                default -> Stable.act(player, packet.action(), packet.which());
            }
        });
    }

    public static void send(ServerPlayer player, State state) {
        if (!(player instanceof FakePlayer)) PacketDistributor.sendToPlayer(player, state);
    }

    /** One of the stable; {@code stage} and {@code grown} are those of a dragon, and {@code stars} are those of its speed, health and leap. */
    public record Info(UUID id, int kind, Component name, int grade, int xp, int coat, boolean baby, int stage, int grown, boolean chosen, int state, int heals, int health, int most, List<Integer> stars, boolean saddled, ItemStack armor) {
        void write(RegistryFriendlyByteBuf buffer) {
            buffer.writeUUID(id);
            buffer.writeByte(kind);
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buffer, name);
            for (int number : new int[]{grade, xp, coat, state, heals, health, most, stars.get(0), stars.get(1), stars.get(2), stage, grown}) buffer.writeVarInt(number);
            buffer.writeBoolean(baby);
            buffer.writeBoolean(chosen);
            buffer.writeBoolean(saddled);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, armor);
        }

        static Info read(RegistryFriendlyByteBuf buffer) {
            var id = buffer.readUUID();
            int kind = buffer.readByte();
            var name = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buffer);
            int[] n = new int[12];
            for (int i = 0; i < n.length; i++) n[i] = buffer.readVarInt();
            boolean baby = buffer.readBoolean(), chosen = buffer.readBoolean(), saddled = buffer.readBoolean();
            return new Info(id, kind, name, n[0], n[1], n[2], baby, n[10], n[11], chosen, n[3], n[4], n[5], n[6], List.of(n[7], n[8], n[9]), saddled, ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer));
        }
    }

    public record State(List<Info> mounts) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "mounts"));
        static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.ofMember(
                (state, buffer) -> buffer.writeCollection(state.mounts, (target, one) -> one.write((RegistryFriendlyByteBuf) target)),
                buffer -> new State(buffer.readCollection(ArrayList::new, from -> Info.read((RegistryFriendlyByteBuf) from))));

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    public record Act(int action, UUID which) implements CustomPacketPayload {
        static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "mount_act"));
        static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::action, UUIDUtil.STREAM_CODEC, Act::which, Act::new);

        @Override
        public Type<Act> type() {
            return TYPE;
        }
    }
}
