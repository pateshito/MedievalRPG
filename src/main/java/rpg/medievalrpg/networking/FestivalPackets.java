package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.FestivalGoods;

import java.util.List;
import java.util.function.Consumer;

/** The board of a village feast: the server shows it at a stall and the client answers with what the player wants. */
public final class FestivalPackets {
    /** To see the goods, instead of the number of a game. */
    public static final int GOODS = -1;
    private static Consumer<Board> handler = ignored -> {};

    private FestivalPackets() {}

    public static void setHandler(Consumer<Board> boards) {
        handler = boards;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToServer(Choice.TYPE, Choice.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) FestivalGoods.choose(player, packet.stall(), packet.what());
        });
        registrar.playToClient(Board.TYPE, Board.CODEC, (packet, context) -> handler.accept(packet));
    }

    public static void open(ServerPlayer player, Board board) {
        PacketDistributor.sendToPlayer(player, board);
    }

    /** A game: the player's best mark and the tokens it has given of those it may give, and the best of the feast and whose it is. */
    public record Entry(int mark, int paid, int prize, int best, String holder) {
        static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Entry::mark, ByteBufCodecs.VAR_INT, Entry::paid, ByteBufCodecs.VAR_INT, Entry::prize,
                ByteBufCodecs.VAR_INT, Entry::best, ByteBufCodecs.stringUtf8(128), Entry::holder, Entry::new);
    }

    public record Board(BlockPos stall, int custom, String village, int tokens, int seconds, List<Entry> games) implements CustomPacketPayload {
        static final Type<Board> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "festival_board"));
        static final StreamCodec<ByteBuf, Board> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Board::stall, ByteBufCodecs.VAR_INT, Board::custom, ByteBufCodecs.stringUtf8(128), Board::village,
                ByteBufCodecs.VAR_INT, Board::tokens, ByteBufCodecs.VAR_INT, Board::seconds, Entry.CODEC.apply(ByteBufCodecs.list(8)), Board::games, Board::new);

        @Override
        public Type<Board> type() {
            return TYPE;
        }
    }

    public record Choice(BlockPos stall, int what) implements CustomPacketPayload {
        static final Type<Choice> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "festival_choice"));
        static final StreamCodec<ByteBuf, Choice> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Choice::stall, ByteBufCodecs.INT, Choice::what, Choice::new);

        @Override
        public Type<Choice> type() {
            return TYPE;
        }
    }
}
