package rpg.medievalrpg.sound;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.king.King;
import rpg.medievalrpg.networking.ProfileSnapshot;
import rpg.medievalrpg.npc.Festival;
import rpg.medievalrpg.npc.Siege;
import rpg.medievalrpg.npc.War;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.stronghold.Lord;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.story.Margin;
import rpg.medievalrpg.stronghold.StrongholdStructure;
import rpg.medievalrpg.village.Settlements;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Tells each player's game what they are living, so that it plays the music of it. */
public final class Moods {
    /** A fight goes on for a while after the last blow: whoever steps back to drink a potion hears no silence. */
    private static final int EVERY = 20, LINGERS = 120, DEEP = 7;

    private record Heard(Mood mood, long at) {}

    private static final Map<UUID, Heard> HEARD = new HashMap<>();
    private static Consumer<Mood> handler = ignored -> {};

    private Moods() {}

    public static void setHandler(Consumer<Mood> moods) {
        handler = moods;
    }

    public static void register(IEventBus game) {
        game.addListener(Moods::onPlayerTick);
        game.addListener((PlayerEvent.PlayerLoggedInEvent event) -> HEARD.remove(event.getEntity().getUUID()));
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> HEARD.remove(event.getEntity().getUUID()));
        game.addListener((ServerStoppedEvent event) -> HEARD.clear());
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(ProfileSnapshot.PROTOCOL).playToClient(Change.TYPE, Change.CODEC, (packet, context) -> handler.accept(Mood.values()[Math.floorMod(packet.mood(), Mood.values().length)]));
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || (player.tickCount + player.getId()) % EVERY != 0) return;
        long now = player.server.getTickCount();
        var heard = HEARD.get(player.getUUID());
        var mood = of(player);
        if (heard != null && heard.mood().fight() && !mood.fight() && now - heard.at() < LINGERS && player.isAlive()) return;
        HEARD.put(player.getUUID(), new Heard(mood, now));
        if (mood != (heard == null ? Mood.NONE : heard.mood())) PacketDistributor.sendToPlayer(player, new Change(mood.ordinal()));
    }

    public static Mood of(ServerPlayer player) {
        var level = player.serverLevel();
        var pos = player.blockPosition();
        if (King.fighting(player)) return Mood.KING;
        for (var lord : level.getEntitiesOfClass(Lord.class, player.getBoundingBox().inflate(48), lord -> lord.fights(player))) return lord.kind() == LordKind.DARK_KING ? Mood.KING : Mood.BOSS;
        for (var dragon : level.getEntitiesOfClass(rpg.medievalrpg.dragon.Dragon.class, player.getBoundingBox().inflate(56), dragon -> dragon.fights(player))) return Mood.DRAGON;
        if (rpg.medievalrpg.dragon.Raids.around(player)) return Mood.DRAGON;
        if (rpg.medievalrpg.sea.Pirates.around(player)) return Mood.CORSAIRS;
        if (Margin.in(level)) return Mood.MARGIN;
        if (level.dimension() == Level.OVERWORLD && (Siege.around(player) || War.around(player) || rpg.medievalrpg.hold.Perils.around(player))) return Mood.WAR;
        if (deep(level, pos)) return Mood.DUNGEON;
        if (level.dimension() != Level.OVERWORLD) return Mood.NONE;
        var village = Settlements.get(level).containing(pos).orElse(null);
        if (village == null) return rpg.medievalrpg.sea.Ships.sailing(player) ? Mood.SEA : Mood.NONE;
        boolean dark = village.side() == Side.EVIL;
        if (Festival.on(level, village.center)) return dark ? Mood.FESTIVAL_DARK : Mood.FESTIVAL;
        return !village.great() ? Mood.NONE : dark ? Mood.LEGION : Mood.CROWN;
    }

    /** Whether {@code pos} is in the vaults under the hall of a guild. */
    private static boolean deep(ServerLevel level, BlockPos pos) {
        if (level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) - pos.getY() < DEEP || !level.structureManager().hasAnyStructureAt(pos)) return false;
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var start : level.structureManager().startsForStructure(new ChunkPos(pos), structure -> structures.wrapAsHolder(structure).is(StrongholdStructure.TAG))) {
            if (start.getBoundingBox().isInside(pos) && start.getStructure() instanceof StrongholdStructure stronghold && stronghold.kind() == StrongholdStructure.Kind.HALL
                    && start.getBoundingBox().minY() + DEEP * 2 >= pos.getY()) return true;
        }
        return false;
    }

    public record Change(int mood) implements CustomPacketPayload {
        static final Type<Change> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "mood"));
        static final StreamCodec<ByteBuf, Change> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Change::mood, Change::new);

        @Override
        public Type<Change> type() {
            return TYPE;
        }
    }
}
