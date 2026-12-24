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
import rpg.medievalrpg.npc.Conquest;
import rpg.medievalrpg.npc.War;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.VillageWelcome;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The map of the war: the client asks for it with its key and the server answers with whose each village is. */
public final class WarPackets {
    private static final int LIMIT = 512;
    /** What a {@link Place} is: of the Legion, a capital, with an army on its way, or feasting today. */
    public static final int LEGION = 1, CAPITAL = 2, ATTACKED = 4, FEASTS = 8;
    private static Consumer<Chart> handler = ignored -> {};

    private WarPackets() {}

    public static void setHandler(Consumer<Chart> charts) {
        handler = charts;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToServer(Ask.TYPE, Ask.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, chart(player.getServer().overworld()));
        });
        registrar.playToClient(Chart.TYPE, Chart.CODEC, (packet, context) -> handler.accept(packet));
    }

    public static Chart chart(net.minecraft.server.level.ServerLevel level) {
        var campaign = War.campaign(level);
        var places = new ArrayList<Place>();
        for (var village : Settlements.get(level).all()) {
            if (places.size() == LIMIT) break;
            int state = (village.side() == Side.EVIL || Conquest.held(level, village) ? LEGION : 0) | (village.great() ? CAPITAL : 0)
                    | (campaign != null && campaign.village().equals(village.center) ? ATTACKED : 0) | (rpg.medievalrpg.npc.Festival.today(level, village.center) ? FEASTS : 0);
            places.add(new Place(VillageWelcome.name(level, village.nameKey()), village.great() || village.legacy() ? "" : village.race.getPath(), village.center, state));
        }
        return new Chart(places, campaign == null ? -1 : (int) Math.max(0, campaign.arrives() - level.getGameTime()) / 20);
    }

    public record Ask() implements CustomPacketPayload {
        static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "war_chart_ask"));
        static final StreamCodec<ByteBuf, Ask> CODEC = StreamCodec.unit(new Ask());

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    /** A village; {@code race} is empty where all live together. */
    public record Place(String name, String race, BlockPos pos, int state) {
        static final StreamCodec<ByteBuf, Place> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(128), Place::name, ByteBufCodecs.stringUtf8(64), Place::race,
                BlockPos.STREAM_CODEC, Place::pos, ByteBufCodecs.VAR_INT, Place::state, Place::new);

        public boolean is(int what) {
            return (state & what) != 0;
        }
    }

    /** Every village known, and the seconds until the army arrives where it goes: -1 if none marches. */
    public record Chart(List<Place> places, int seconds) implements CustomPacketPayload {
        static final Type<Chart> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "war_chart"));
        static final StreamCodec<ByteBuf, Chart> CODEC = StreamCodec.composite(Place.CODEC.apply(ByteBufCodecs.list(LIMIT)), Chart::places, ByteBufCodecs.VAR_INT, Chart::seconds, Chart::new);

        @Override
        public Type<Chart> type() {
            return TYPE;
        }
    }
}
