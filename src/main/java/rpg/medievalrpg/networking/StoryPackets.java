package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.story.Story;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** The main story: what somebody says, what the player answers, where to go next and what is asked from the journal. */
public final class StoryPackets {
    /** What is asked from the journal. */
    public static final int CALL = 0, HIDE = 1, SHOW = 2, SKIP = 3;
    private static Consumer<Talk> talk = ignored -> {};
    private static Consumer<Turn> turn = ignored -> {};
    private static Consumer<Target> target = ignored -> {};

    private StoryPackets() {}

    public static void setHandlers(Consumer<Talk> onTalk, Consumer<Turn> onTurn, Consumer<Target> onTarget) {
        talk = onTalk;
        turn = onTurn;
        target = onTarget;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Talk.TYPE, Talk.CODEC, (packet, context) -> talk.accept(packet));
        registrar.playToClient(Turn.TYPE, Turn.CODEC, (packet, context) -> turn.accept(packet));
        registrar.playToClient(Target.TYPE, Target.CODEC, (packet, context) -> target.accept(packet));
        registrar.playToServer(Finish.TYPE, Finish.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Story.finish(player, packet.entity(), packet.scene(), packet.picks());
        });
        registrar.playToServer(Act.TYPE, Act.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Story.act(player, packet.action());
        });
    }

    public static void send(ServerPlayer player, CustomPacketPayload packet) {
        if (!(player instanceof FakePlayer)) PacketDistributor.sendToPlayer(player, packet);
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name));
    }

    /** {@code entity}, who is the {@code figure} of {@link rpg.medievalrpg.story.FigureKind}, says {@code scene}; the words are in the language files. */
    public record Talk(int entity, int figure, String scene) implements CustomPacketPayload {
        static final Type<Talk> TYPE = named("story_talk");
        static final StreamCodec<ByteBuf, Talk> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Talk::entity, ByteBufCodecs.VAR_INT, Talk::figure,
                ByteBufCodecs.stringUtf8(48), Talk::scene, Talk::new);

        @Override
        public Type<Talk> type() {
            return TYPE;
        }
    }

    /** The player has heard it all, and this is what they answered each time they were asked. */
    public record Finish(int entity, String scene, List<Integer> picks) implements CustomPacketPayload {
        static final Type<Finish> TYPE = named("story_finish");
        static final StreamCodec<ByteBuf, Finish> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Finish::entity, ByteBufCodecs.stringUtf8(48), Finish::scene,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16)), Finish::picks, Finish::new);

        @Override
        public Type<Finish> type() {
            return TYPE;
        }
    }

    /** The story has gone on from the step {@code from} to {@code to}, places in {@link rpg.medievalrpg.story.StoryStep}; from −1, it begins. */
    public record Turn(int from, int to) implements CustomPacketPayload {
        static final Type<Turn> TYPE = named("story_turn");
        static final StreamCodec<ByteBuf, Turn> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT.map(value -> value - 1, value -> value + 1), Turn::from,
                ByteBufCodecs.VAR_INT, Turn::to, Turn::new);

        @Override
        public Type<Turn> type() {
            return TYPE;
        }
    }

    /** Where the story goes on, if it is somewhere. */
    public record Target(Optional<BlockPos> pos) implements CustomPacketPayload {
        static final Type<Target> TYPE = named("story_target");
        static final StreamCodec<ByteBuf, Target> CODEC = StreamCodec.composite(ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Target::pos, Target::new);

        @Override
        public Type<Target> type() {
            return TYPE;
        }
    }

    public record Act(int action) implements CustomPacketPayload {
        static final Type<Act> TYPE = named("story_act");
        static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::action, Act::new);

        @Override
        public Type<Act> type() {
            return TYPE;
        }
    }
}
