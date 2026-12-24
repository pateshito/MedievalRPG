package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.party.Parties;

import java.util.List;
import java.util.UUID;

/** What a client knows of its party, and what it asks of it. */
public final class PartyPackets {
    /** Instead of a distance: in another world, or not connected. */
    public static final int ELSEWHERE = -1, AWAY = -2;
    public static final int INVITE = 0, ACCEPT = 1, DECLINE = 2, LEAVE = 3, KICK = 4;
    /** The last one told to this client. */
    private static volatile State shown = State.NONE;

    private PartyPackets() {}

    public static State shown() {
        return shown;
    }

    public static void show(State state) {
        shown = state;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(State.TYPE, State.CODEC, (packet, context) -> shown = packet);
        registrar.playToServer(Act.TYPE, Act.CODEC, (packet, context) -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            Parties.answer(player, switch (packet.action()) {
                case INVITE -> Parties.invite(player, player.server.getPlayerList().getPlayer(packet.who()));
                case ACCEPT -> Parties.accept(player);
                case DECLINE -> Parties.decline(player);
                case LEAVE -> Parties.leave(player);
                case KICK -> Parties.kick(player, packet.who());
                default -> "gone";
            });
        });
    }

    public static void send(ServerPlayer player, State state) {
        if (!(player instanceof FakePlayer)) PacketDistributor.sendToPlayer(player, state);
    }

    /** One of the party, with how far away in blocks, or {@link #ELSEWHERE} or {@link #AWAY}. */
    public record Member(UUID id, String name, int distance, int health, int most, int level) {
        static final StreamCodec<ByteBuf, Member> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Member::id, ByteBufCodecs.stringUtf8(64), Member::name, ByteBufCodecs.VAR_INT, Member::distance,
                ByteBufCodecs.VAR_INT, Member::health, ByteBufCodecs.VAR_INT, Member::most, ByteBufCodecs.VAR_INT, Member::level, Member::new);
    }

    /** The members, the leader first, and who invites the player to theirs, or nothing. */
    public record State(List<Member> members, String invitedBy) implements CustomPacketPayload {
        public static final State NONE = new State(List.of(), "");
        static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "party"));
        static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(Member.CODEC.apply(ByteBufCodecs.list(Parties.MOST)), State::members, ByteBufCodecs.stringUtf8(64), State::invitedBy, State::new);

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    public record Act(int action, UUID who) implements CustomPacketPayload {
        static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "party_act"));
        static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::action, UUIDUtil.STREAM_CODEC, Act::who, Act::new);

        @Override
        public Type<Act> type() {
            return TYPE;
        }
    }
}
