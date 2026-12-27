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
import rpg.medievalrpg.npc.NpcErrands;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Personal errands of villagers (master specification, sections 22 and 23): the journal and a villager's offer, the
 * player's answers, and the marks shown over villagers' heads. The server decides everything; the client only shows.
 */
public final class ErrandPackets {
    public static final int ACCEPT = 0, TURN_IN = 1, ABANDON = 2;
    /** Guild actions from the board or the guild master; they carry no errand. */
    public static final int JOIN = 3, LEAVE = 4, CLASS_QUESTS = 5, HALL = 6;
    /** Marks over a villager: an offer anyone may take, an errand of this player in progress, or one ready to hand in. */
    public static final int MARK_OFFER = 0, MARK_PROGRESS = 1, MARK_READY = 2;
    /** Blue mark over a guild master with contracts on the board. */
    public static final int MARK_GUILD = 3;
    /** Map targets: a place to explore, a person to visit, or the giver waiting for the hand-in. */
    public static final int TARGET_PLACE = 0, TARGET_PERSON = 1, TARGET_GIVER = 2;
    private static Consumer<Journal> journals = ignored -> {};
    private static Consumer<Marks> marks = ignored -> {};
    private static Consumer<Targets> targets = ignored -> {};

    private ErrandPackets() {}

    public static void setJournalHandler(Consumer<Journal> handler) {
        journals = handler;
    }

    public static void setMarksHandler(Consumer<Marks> handler) {
        marks = handler;
    }

    public static void setTargetsHandler(Consumer<Targets> handler) {
        targets = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Journal.TYPE, Journal.CODEC, (packet, context) -> journals.accept(packet));
        registrar.playToClient(Marks.TYPE, Marks.CODEC, (packet, context) -> marks.accept(packet));
        registrar.playToClient(Targets.TYPE, Targets.CODEC, (packet, context) -> targets.accept(packet));
        registrar.playToServer(Action.TYPE, Action.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) NpcErrands.act(player, packet.errand(), packet.action());
        });
        registrar.playToServer(OpenJournal.TYPE, OpenJournal.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) NpcErrands.showJournal(player);
        });
    }

    /**
     * One errand as the player sees it. {@code state} is the ordinal of {@link NpcErrands.State}; {@code secondsLeft}
     * is the time left to accept an offer or to finish an accepted errand, or -1 without a limit.
     */
    public record View(UUID id, String type, ItemStack icon, String label, int count, int progress, long copper,
                       int xp, int state, int secondsLeft, String giver, int rank, int reputation, String problem) {
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = new StreamCodec<>() {
            @Override
            public View decode(RegistryFriendlyByteBuf buffer) {
                return new View(UUIDUtil.STREAM_CODEC.decode(buffer), buffer.readUtf(16),
                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer), buffer.readUtf(128), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarLong(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarInt() - 1, buffer.readUtf(96), buffer.readVarInt() - 1, buffer.readVarInt(),
                        buffer.readUtf(32));
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buffer, View view) {
                UUIDUtil.STREAM_CODEC.encode(buffer, view.id);
                buffer.writeUtf(view.type, 16);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, view.icon);
                buffer.writeUtf(view.label, 128);
                buffer.writeVarInt(view.count);
                buffer.writeVarInt(view.progress);
                buffer.writeVarLong(view.copper);
                buffer.writeVarInt(view.xp);
                buffer.writeVarInt(view.state);
                buffer.writeVarInt(view.secondsLeft + 1);
                buffer.writeUtf(view.giver, 96);
                buffer.writeVarInt(view.rank + 1);
                buffer.writeVarInt(view.reputation);
                buffer.writeUtf(view.problem, 32);
            }
        };

        public boolean offer() {
            return state == NpcErrands.State.AVAILABLE.ordinal();
        }

        public boolean ready() {
            return state == NpcErrands.State.READY_TO_TURN_IN.ordinal();
        }

        /** Guild contracts carry the rank they need (0 = E); personal errands have -1. */
        public boolean contract() {
            return rank >= 0;
        }
    }

    /**
     * The errand journal. Opened from a villager, {@code entityId} is that villager and {@code offers} what it offers
     * now; from the key, {@code entityId} is -1 and there are no offers. {@code mine} are the player's errands.
     */
    public record Journal(int entityId, String villager, List<View> offers, List<View> mine, int maxActive,
                          java.util.Optional<Guild> guild)
            implements CustomPacketPayload {
        public static final Type<Journal> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:errand_journal"));
        static final StreamCodec<RegistryFriendlyByteBuf, Journal> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT.map(id -> id - 1, id -> id + 1), Journal::entityId,
                ByteBufCodecs.stringUtf8(96), Journal::villager,
                View.CODEC.apply(ByteBufCodecs.list(8)), Journal::offers,
                View.CODEC.apply(ByteBufCodecs.list(16)), Journal::mine,
                ByteBufCodecs.VAR_INT, Journal::maxActive,
                ByteBufCodecs.optional(Guild.CODEC), Journal::guild,
                Journal::new);

        @Override
        public Type<Journal> type() {
            return TYPE;
        }
    }

    public record Action(UUID errand, int action) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:errand_action"));
        static final StreamCodec<ByteBuf, Action> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Action::errand,
                ByteBufCodecs.VAR_INT, Action::action,
                Action::new);

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }

    /**
     * The guild of the village, shown when the journal is opened from its board or its master. {@code rank} is -1 for a
     * player who is not a member; {@code next} is the reputation for the next rank, or -1 at the top.
     */
    public record Guild(boolean board, int rank, int reputation, int next, String theme) {
        static final StreamCodec<ByteBuf, Guild> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Guild::board,
                ByteBufCodecs.VAR_INT.map(rank -> rank - 1, rank -> rank + 1), Guild::rank,
                ByteBufCodecs.VAR_INT, Guild::reputation,
                ByteBufCodecs.VAR_INT.map(next -> next - 1, next -> next + 1), Guild::next,
                ByteBufCodecs.stringUtf8(32), Guild::theme,
                Guild::new);

        public boolean member() {
            return rank >= 0;
        }
    }

    /** The player asks for the journal with its key. */
    public record OpenJournal() implements CustomPacketPayload {
        public static final OpenJournal INSTANCE = new OpenJournal();
        public static final Type<OpenJournal> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:errand_open_journal"));
        static final StreamCodec<ByteBuf, OpenJournal> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<OpenJournal> type() {
            return TYPE;
        }
    }

    public record Mark(int entityId, int kind) {
        static final StreamCodec<ByteBuf, Mark> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Mark::entityId,
                ByteBufCodecs.VAR_INT, Mark::kind,
                Mark::new);
    }

    /** Every mark the player should see now; it replaces the previous list. */
    public record Marks(List<Mark> marks) implements CustomPacketPayload {
        public static final Type<Marks> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:errand_marks"));
        static final StreamCodec<ByteBuf, Marks> CODEC = StreamCodec.composite(
                Mark.CODEC.apply(ByteBufCodecs.list(256)), Marks::marks,
                Marks::new);

        @Override
        public Type<Marks> type() {
            return TYPE;
        }
    }

    /** A point of one of the player's errands, for the journal and the maps: where it leads and what it is. */
    public record Target(UUID errand, net.minecraft.core.BlockPos pos, String label, int kind) {
        static final StreamCodec<ByteBuf, Target> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Target::errand,
                net.minecraft.core.BlockPos.STREAM_CODEC, Target::pos,
                ByteBufCodecs.stringUtf8(64), Target::label,
                ByteBufCodecs.VAR_INT, Target::kind,
                Target::new);
    }

    /** Every map target of the player's own errands; it replaces the previous list. Only the owner receives them. */
    public record Targets(List<Target> targets) implements CustomPacketPayload {
        public static final Type<Targets> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:errand_targets"));
        static final StreamCodec<ByteBuf, Targets> CODEC = StreamCodec.composite(
                Target.CODEC.apply(ByteBufCodecs.list(32)), Targets::targets,
                Targets::new);

        @Override
        public Type<Targets> type() {
            return TYPE;
        }
    }
}
