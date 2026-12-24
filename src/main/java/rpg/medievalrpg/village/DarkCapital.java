package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.stronghold.DarkThrone;
import rpg.medievalrpg.stronghold.House;
import rpg.medievalrpg.stronghold.StrongholdPiece;
import rpg.medievalrpg.stronghold.StrongholdStructure;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * The people of the capital of the Legion. Its walls and houses are those of the dark fortress, which the world makes like any
 * other structure; the first time somebody comes near, or wants to start there, all its land is loaded and it gets its residents,
 * its guild and its place among the settlements. From then on this only looks after its king.
 */
public final class DarkCapital {
    /** How far the land goes that has to be loaded, and how near a player has to be. */
    static final int REACH = 112, NEAR = 260;
    private static final int EVERY = 20;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("medievalrpg_dark_capital", Comparator.comparingLong(ChunkPos::toLong));
    private static boolean wanted;

    private final MedievalVillagers villagers;
    private CompletableFuture<Optional<BlockPos>> site;
    private List<ChunkPos> tickets = List.of();

    public DarkCapital(MedievalVillagers villagers) {
        this.villagers = villagers;
    }

    /** Someone chose to start in the dark capital: nobody has to be near it. */
    public static void want() {
        wanted = true;
    }

    /** Whether this world may still get its dark capital. */
    public static boolean pending(ServerLevel level) {
        var settlements = Settlements.get(level);
        return settlements.dark().isEmpty() && !settlements.darkFailed() && !(level.getChunkSource().getGenerator() instanceof FlatLevelSource);
    }

    /** Where the throne is. */
    static BlockPos throne(Settlement capital) {
        return capital.gate == null ? capital.center : capital.landmarks.stream().filter(mark -> mark.role().equals("throne")).findFirst().map(VillageLandmark::pos).orElse(capital.center);
    }

    public void onTick(ServerTickEvent.Post event) {
        var level = event.getServer().overworld();
        if (event.getServer() instanceof net.minecraft.gametest.framework.GameTestServer) return;
        if (tickets.isEmpty() && level.getGameTime() % EVERY != 0 && !(wanted && level.players().isEmpty())) return;
        var settlements = Settlements.get(level);
        var capital = settlements.dark().orElse(null);
        if (capital != null) {
            wanted = false;
            release(level);
            DarkThrone.ensure(level, throne(capital));
            return;
        }
        if (!pending(level) || !wanted && level.players().isEmpty()) return;
        if (site == null) site = CompletableFuture.supplyAsync(() -> StrongholdStructure.capital(level), Util.backgroundExecutor());
        if (!site.isDone()) return;
        var at = site.isCompletedExceptionally() ? null : site.join().orElse(null);
        if (at == null) {
            LogUtils.getLogger().warn("This world has no land for the dark capital");
            settlements.darkFailed(true);
            return;
        }
        if (tickets.isEmpty()) {
            if (!wanted && level.players().stream().noneMatch(player -> Math.hypot(player.getX() - at.getX(), player.getZ() - at.getZ()) < NEAR)) return;
            tickets = ChunkPos.rangeClosed(new ChunkPos(at), (REACH >> 4) + 1).toList();
            tickets.forEach(pos -> level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos));
            return;
        }
        for (var pos : tickets) if (level.getChunkSource().getChunkNow(pos.x, pos.z) == null) return;
        if (!open(level, at)) {
            // The land was made by an older version, or without structures.
            LogUtils.getLogger().warn("The dark capital does not stand at {}, {}", at.getX(), at.getZ());
            settlements.darkFailed(true);
            release(level);
        }
    }

    public void onStopping(ServerStoppingEvent event) {
        release(event.getServer().overworld());
        site = null;
        wanted = false;
    }

    private void release(ServerLevel level) {
        tickets.forEach(pos -> level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos));
        tickets = List.of();
    }

    private boolean open(ServerLevel level, BlockPos at) {
        var chunk = new ChunkPos(at);
        for (var start : level.structureManager().startsForStructure(SectionPos.of(chunk, 0).chunk(), structure ->
                structure instanceof StrongholdStructure stronghold && stronghold.kind() == StrongholdStructure.Kind.CAPITAL)) {
            var piece = piece(start);
            if (piece == null) continue;
            register(level, piece, villagers);
            return true;
        }
        return false;
    }

    private static StrongholdPiece piece(StructureStart start) {
        return start.getPieces().stream().filter(StrongholdPiece.class::isInstance).map(StrongholdPiece.class::cast).findFirst().orElse(null);
    }

    /** Gives the fortress of {@code piece}, whose land is loaded, its people and its place among the settlements. */
    static Settlement register(ServerLevel level, StrongholdPiece piece, MedievalVillagers villagers) {
        var houses = piece.houses();
        // In a fortress older than its people, there are no shops: its guild meets in the throne hall.
        if (houses.stream().noneMatch(house -> house.role().equals("guild") && level.getBlockState(house.station()).is(net.minecraft.world.level.block.Blocks.LECTERN))) {
            var door = piece.place(12, 1, 8);
            houses = List.of(new House("guild", rpg.medievalrpg.stronghold.Faction.ORC, door, net.minecraft.core.Direction.SOUTH, door, List.of(), door.offset(-3, 0, -3), door.offset(3, 0, 3)));
        }
        var settlement = new Settlement(piece.centre(), Culture.HUMAN, Culture.Habitat.TOWNS, false, false);
        settlement.dark = true;
        settlement.radius = REACH;
        settlement.below = 24;
        settlement.above = 125;
        settlement.spawn = piece.place(0, 1, 62);
        settlement.gate = piece.place(0, 1, 112);
        settlement.patrol = List.of(piece.place(0, 1, 60), piece.place(60, 1, 0), piece.place(0, 1, -60), piece.place(-60, 1, 0));
        var landmarks = new ArrayList<VillageLandmark>();
        landmarks.add(new VillageLandmark("plaza", piece.place(0, 1, 56)));
        landmarks.add(new VillageLandmark("throne", piece.place(0, 4, -13)));
        houses.stream().sorted(Comparator.comparing(house -> house.role().equals("home"))).forEach(house -> landmarks.add(new VillageLandmark(house.role().toUpperCase(Locale.ROOT), house.door())));
        settlement.landmarks = landmarks.stream().limit(VillageLandmark.LIMIT).toList();
        Settlements.get(level).add(settlement);
        int count = 0;
        for (var house : houses) {
            var room = new ProceduralRooms.Room(house.from().getX(), house.from().getZ(), house.to().getX(), house.to().getZ(), house.door().getY(), house.front(),
                    house.door().relative(house.front().getOpposite()));
            var building = new ProceduralRooms.Building(StarterVillagePlan.Role.valueOf(house.role().toUpperCase(Locale.ROOT)), room, house.station(), house.beds(), List.of());
            count += ProceduralSettlement.inhabit(level, building, settlement.center, house.faction().race(), villagers);
        }
        settlement.inhabitants = count;
        Settlements.get(level).setDirty();
        LogUtils.getLogger().info("The dark capital stands at {} with {} houses and {} residents", settlement.center.toShortString(), houses.size(), count);
        rpg.medievalrpg.networking.MapPackets.broadcast(level.getServer());
        return settlement;
    }
}
