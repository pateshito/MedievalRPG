package rpg.medievalrpg.networking;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.Families;
import rpg.medievalrpg.npc.NpcIdentity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/** The family of a player, as their screen shows it, and what they ask of it. */
public final class KinPackets {
    /** How somebody of the tree is. */
    public static final int PLAYER = 0, HOME = 1, ALONG = 2, WOUNDED = 3, GONE = 4, ELSEWHERE = 5, DEAD = 6;
    public static final int CHILD = 0, ADOPT = 1, FOLLOW = 2, STAY = 3, TRADE = 4, UNDRESS = 5, FAREWELL = 6;
    public static final int MOST = 128;
    private static Consumer<State> screen = ignored -> {};

    private KinPackets() {}

    public static void setScreenHandler(Consumer<State> handler) {
        screen = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(State.TYPE, State.CODEC, (packet, context) -> screen.accept(packet));
        registrar.playToServer(Act.TYPE, Act.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Families.act(player, packet.action(), packet.who());
        });
    }

    public static void send(ServerPlayer player, State state) {
        if (!(player instanceof FakePlayer)) PacketDistributor.sendToPlayer(player, state);
    }

    /** One of the tree; {@code age} counts generations, 0 that of the players. Those with an identity can be drawn. */
    public record Person(UUID id, String name, int years, int age, Optional<UUID> parentA, Optional<UUID> parentB, Optional<UUID> partner, int state, int trade, Optional<NpcIdentity> identity,
                         ResourceLocation race) {
        private static final StreamCodec<io.netty.buffer.ByteBuf, NpcIdentity> IDENTITY = ByteBufCodecs.fromCodec(NpcIdentity.CODEC);

        void write(FriendlyByteBuf buffer) {
            buffer.writeUUID(id);
            buffer.writeUtf(name);
            buffer.writeVarInt(years);
            buffer.writeByte(age);
            for (var other : List.of(parentA, parentB, partner)) buffer.writeOptional(other, UUIDUtil.STREAM_CODEC);
            buffer.writeByte(state);
            buffer.writeByte(trade);
            buffer.writeOptional(identity, IDENTITY);
            buffer.writeResourceLocation(race);
        }

        static Person read(FriendlyByteBuf buffer) {
            return new Person(buffer.readUUID(), buffer.readUtf(), buffer.readVarInt(), buffer.readByte(), buffer.readOptional(UUIDUtil.STREAM_CODEC), buffer.readOptional(UUIDUtil.STREAM_CODEC),
                    buffer.readOptional(UUIDUtil.STREAM_CODEC), buffer.readByte(), buffer.readByte(), buffer.readOptional(IDENTITY), buffer.readResourceLocation());
        }
    }

    /** {@code childProblem} and {@code adoptProblem} say why not, or nothing. */
    public record State(boolean show, String surname, boolean home, int beds, int needed, int expected, String childProblem, String adoptProblem, List<Person> people) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "kin"));
        static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.ofMember(State::write, State::read);

        private void write(RegistryFriendlyByteBuf buffer) {
            buffer.writeBoolean(show);
            buffer.writeUtf(surname);
            buffer.writeBoolean(home);
            buffer.writeVarInt(beds);
            buffer.writeVarInt(needed);
            buffer.writeVarInt(expected);
            buffer.writeUtf(childProblem);
            buffer.writeUtf(adoptProblem);
            buffer.writeCollection(people, (target, person) -> person.write(target));
        }

        private static State read(RegistryFriendlyByteBuf buffer) {
            return new State(buffer.readBoolean(), buffer.readUtf(), buffer.readBoolean(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readUtf(), buffer.readUtf(),
                    buffer.readCollection(ArrayList::new, Person::read));
        }

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    public record Act(int action, UUID who) implements CustomPacketPayload {
        static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "kin_act"));
        static final StreamCodec<io.netty.buffer.ByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::action, UUIDUtil.STREAM_CODEC, Act::who, Act::new);

        @Override
        public Type<Act> type() {
            return TYPE;
        }
    }
}
