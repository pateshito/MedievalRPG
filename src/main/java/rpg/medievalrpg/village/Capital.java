package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.stronghold.StrongholdStructure;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The one capital of the world, between {@value #NEAREST} and {@value #FARTHEST} blocks from the spawn. Once the
 * starting villages are done its site is looked for in the terrain noise (level ground, little water), its chunks are
 * loaded and {@link CapitalLayout} raises it over the following ticks. The site is saved before the first block, so a
 * city cut short by a stop is finished after the restart. Land where players have been, or with a village on it, is
 * never used.
 */
public final class Capital {
    static final int NEAREST = 1_000, FARTHEST = 3_200;
    /** No village stands closer to the centre of the capital than this. */
    static final int GAP = 360;
    /** Land left between the capital and the strongholds of the evil peoples. */
    private static final int STRONGHOLD_GAP = CapitalLayout.REACH + 60;
    private static final int STEP = 128, GRID = 32, WINDOW = 160;
    private static final long PLAN_NANOS = 5_000_000L, BUILD_NANOS = 14_000_000L;
    /** Ticks a chunk was near a player before its land counts as used: more than flying past. */
    private static final long USED_TICKS = 1_200;
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("medievalrpg_capital", Comparator.comparingLong(ChunkPos::toLong));

    /** The reach of a ticket that only lets a chunk get as far as its structure starts. */
    private static final int STARTS_ONLY = ChunkLevel.byStatus(FullChunkStatus.FULL) - ChunkLevel.byStatus(ChunkStatus.STRUCTURE_STARTS);

    private record Site(int x, int z, double score) {}

    private final MedievalVillagers villagers;
    private final Map<Long, Integer> heights = new HashMap<>();
    private final List<Site> sites = new ArrayList<>();
    private int ring = -1, firstRing, next;
    private Site site;
    private BlockPos origin;
    private List<ChunkPos> tickets = List.of();
    private CapitalLayout layout;
    private long started;
    /** Whether the search under way was asked for by command: it starts at its caller, on any land. */
    private boolean manual;
    /** Chunks of the chosen site where a village of the game could start, asked for up to that step; null if none is chosen. */
    private Map<ChunkPos, CompletableFuture<ChunkResult<ChunkAccess>>> starts;
    private static BlockPos forced;
    private static Consumer<Settlement> reply;
    /** Whether a new character is waiting to start in the capital. */
    private static boolean wanted;

    public Capital(MedievalVillagers villagers) {
        this.villagers = villagers;
    }

    /** Builds the capital as near {@code near} as the terrain allows, if the world has none yet. */
    public static void request(BlockPos near, Consumer<Settlement> whenDone) {
        forced = near.immutable();
        reply = whenDone;
    }

    /** Someone chose to start in the capital: it is not left for later. */
    public static void want() {
        wanted = true;
    }

    /** Whether the capital this world lacks is still going to be built. */
    public static boolean pending(ServerLevel level) {
        var settlements = Settlements.get(level);
        return settlements.capital().isEmpty() && !settlements.capitalFailed()
                && !(level.getChunkSource().getGenerator() instanceof FlatLevelSource);
    }

    public void onTick(ServerTickEvent.Post event) {
        var level = event.getServer().overworld();
        if (event.getServer() instanceof net.minecraft.gametest.framework.GameTestServer) return;
        var settlements = Settlements.get(level);
        if (settlements.capital().isPresent()) {
            wanted = false;
            answer(settlements.capital().get());
            return;
        }
        if (forced != null && !manual && layout == null && settlements.capitalSite() == null) {
            // A command takes over from the search of the world's own capital, which has settled on nothing yet.
            release(level);
            forgetStarts(level);
            sites.clear();
            origin = null;
        }
        if (layout != null) {
            // With nobody in the world yet there is no game to slow down.
            if (layout.work(level.players().isEmpty() ? BUILD_NANOS * 3 : BUILD_NANOS)) finish(level);
            return;
        }
        if (!tickets.isEmpty()) {
            for (var pos : tickets) if (level.getChunkSource().getChunkNow(pos.x, pos.z) == null) return;
            begin(level, settlements);
            return;
        }
        if (settlements.capitalSite() != null) {
            // Cut short by a stop: the same city again, over what was left of it.
            load(level, settlements.capitalSite().getX(), settlements.capitalSite().getZ());
            return;
        }
        if (origin == null) {
            if (forced == null && (settlements.capitalFailed() || !wanted && (level.players().isEmpty() || level.getGameTime() < 400) || preparing(settlements)
                    || level.getChunkSource().getGenerator() instanceof FlatLevelSource)) return;
            manual = forced != null;
            origin = manual ? forced : level.getSharedSpawnPos();
            ring = manual ? 0 : NEAREST / STEP;
            firstRing = ring;
            next = 0;
        }
        search(level, settlements);
    }

    private static boolean preparing(Settlements settlements) {
        return Culture.all().keySet().stream().anyMatch(race -> settlements.starterState(race).orElse(null) == Settlements.StarterState.PREPARING);
    }

    private static void answer(Settlement capital) {
        if (reply != null) reply.accept(capital);
        reply = null;
        forced = null;
    }

    // ---- the site

    /** Rings of sites, nearest first; the best of a ring is taken if it is good enough, and worse ones farther out. */
    private void search(ServerLevel level, Settlements settlements) {
        long until = System.nanoTime() + (manual || level.players().isEmpty() ? PLAN_NANOS * 5 : PLAN_NANOS);
        while (System.nanoTime() < until) {
            if (starts != null) {
                if (!starts.values().stream().allMatch(CompletableFuture::isDone)) return;
                boolean village = starts.values().stream().anyMatch(chunk -> villageStarts(level, chunk.join().orElse(null)));
                forgetStarts(level);
                if (village) continue;
                LogUtils.getLogger().info("Looking at {}, {} for the capital (score {})", site.x(), site.z(), (int) site.score());
                load(level, site.x(), site.z());
                return;
            }
            int side = Math.max(1, ring * 2);
            if (next < (ring == 0 ? 1 : side * 4)) {
                int edge = next / side, k = next % side - ring;
                int dx = edge == 0 ? k : edge == 1 ? ring : edge == 2 ? -k : -ring;
                int dz = edge == 0 ? -ring : edge == 1 ? k : edge == 2 ? ring : -k;
                next++;
                int x = Math.floorDiv(origin.getX() + dx * STEP, GRID) * GRID, z = Math.floorDiv(origin.getZ() + dz * STEP, GRID) * GRID;
                if (!inRange(x - origin.getX(), z - origin.getZ(), manual)) continue;
                var judged = judge(level, settlements, x, z);
                if (judged != null) sites.add(judged);
                continue;
            }
            sites.sort(Comparator.comparingDouble(Site::score));
            boolean last = ring * STEP >= FARTHEST;
            if (!sites.isEmpty() && (last || sites.getFirst().score() <= 12 + 3 * (ring - firstRing))) {
                site = sites.removeFirst();
                askStarts(level, site);
                return;
            }
            if (last) {
                LogUtils.getLogger().warn("No land for the capital within {} blocks of {}", FARTHEST, origin);
                settlements.capitalFailed(true);
                origin = null;
                manual = false;
                heights.clear();
                if (reply != null) reply.accept(null);
                reply = null;
                forced = null;
                return;
            }
            ring++;
            next = 0;
        }
    }

    /**
     * Whether a site this far from the origin of its search will do. Rings are square and sites are moved to the grid,
     * so the ring alone does not tell; a command has no nearest distance.
     */
    static boolean inRange(int dx, int dz, boolean manual) {
        double distance = Math.hypot(dx, dz);
        return distance <= FARTHEST && (manual || distance >= NEAREST);
    }

    private int height(ServerLevel level, int x, int z) {
        var chunks = level.getChunkSource();
        return heights.computeIfAbsent(ChunkPos.asLong(x, z), ignored -> chunks.getGenerator()
                .getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, chunks.randomState()));
    }

    /** How much the ground at a site rises and falls, and how much of it lies under water; null if it will not do. */
    private Site judge(ServerLevel level, Settlements settlements, int x, int z) {
        if (settlements.all().stream().anyMatch(other -> Math.hypot(other.center.getX() - x, other.center.getZ() - z) < GAP)) return null;
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(x - WINDOW, 0, z - WINDOW))
                || !level.getWorldBorder().isWithinBounds(new BlockPos(x + WINDOW, 0, z + WINDOW))) return null;
        if (StrongholdStructure.near(level, x, z, STRONGHOLD_GAP)) return null;
        int sea = level.getSeaLevel(), wet = 0, count = 0;
        var found = new ArrayList<Integer>();
        for (int dx = -WINDOW; dx <= WINDOW; dx += GRID) for (int dz = -WINDOW; dz <= WINDOW; dz += GRID) {
            if (dx * dx + dz * dz > WINDOW * WINDOW) continue;
            int h = height(level, x + dx, z + dz);
            count++;
            if (h < sea) wet++;
            found.add(Math.max(h, sea));
            // Most sites are ruled out by their first few columns.
            if (wet > 18) return null;
        }
        found.sort(null);
        int low = found.get(count / 20), high = found.get(count - 1 - count / 20);
        if (low > sea + 90) return null;
        return new Site(x, z, high - low + wet * 1.2);
    }

    private void load(ServerLevel level, int x, int z) {
        started = System.nanoTime();
        int reach = CapitalLayout.REACH + 4;
        tickets = ChunkPos.rangeClosed(new ChunkPos((x - reach) >> 4, (z - reach) >> 4), new ChunkPos((x + reach) >> 4, (z + reach) >> 4)).toList();
        tickets.forEach(pos -> level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos));
    }

    private void release(ServerLevel level) {
        tickets.forEach(pos -> level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos));
        tickets = List.of();
    }

    // ---- building it

    private void begin(ServerLevel level, Settlements settlements) {
        var saved = settlements.capitalSite();
        if (saved == null) {
            if (used(level)) {
                release(level);
                return;
            }
            int y = CapitalLayout.groundLevel(level, site.x(), site.z());
            if (y == GroundMap.WET) {
                release(level);
                return;
            }
            saved = new BlockPos(site.x(), y, site.z());
            settlements.capitalSite(saved);
        }
        LogUtils.getLogger().info("Raising the capital at {}", saved);
        heights.clear();
        sites.clear();
        layout = new CapitalLayout(level, saved.getX(), saved.getZ(), saved.getY());
    }

    /**
     * Asks for the chunks where a village of the game could start on the land of a site, before loading all of it. The
     * first village the game works out takes it half a second, so the server does not wait for them.
     */
    private void askStarts(ServerLevel level, Site site) {
        starts = new HashMap<>();
        var chunks = level.getChunkSource();
        var state = chunks.getGeneratorState();
        // No village generates any more, but a world made before may still hold some.
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).stream()
                .filter(set -> set.structures().stream().anyMatch(entry -> entry.structure().is(StructureTags.VILLAGE))).toList();
        int reach = (CapitalLayout.LEVEL >> 4) + 2, x = site.x() >> 4, z = site.z() >> 4;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            int cx = x + dx, cz = z + dz;
            if (sets.stream().noneMatch(set -> set.placement().isStructureChunk(state, cx, cz))) continue;
            var pos = new ChunkPos(cx, cz);
            chunks.addRegionTicket(TICKET, pos, STARTS_ONLY, pos);
            // Asked from the server's own thread, it would wait for the answer.
            starts.put(pos, CompletableFuture.supplyAsync(() -> chunks.getChunkFuture(cx, cz, ChunkStatus.STRUCTURE_STARTS, true),
                    Util.backgroundExecutor()).thenCompose(Function.identity()));
        }
    }

    private void forgetStarts(ServerLevel level) {
        if (starts != null) starts.keySet().forEach(pos -> level.getChunkSource().removeRegionTicket(TICKET, pos, STARTS_ONLY, pos));
        starts = null;
    }

    /** Whether a village starts in {@code chunk}; without an answer the site is left alone. */
    private static boolean villageStarts(ServerLevel level, ChunkAccess chunk) {
        if (chunk == null) return true;
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        return chunk.getAllStarts().entrySet().stream()
                .anyMatch(entry -> entry.getValue().isValid() && structures.wrapAsHolder(entry.getKey()).is(StructureTags.VILLAGE));
    }

    /** Whether players have lived on the land of the site. */
    private boolean used(ServerLevel level) {
        for (var pos : tickets) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) return true;
            // A capital asked for by command goes where its caller stands.
            if (!manual && chunk.getInhabitedTime() > USED_TICKS) return true;
        }
        return false;
    }

    private void finish(ServerLevel level) {
        var built = layout;
        layout = null;
        var settlement = ProceduralSettlement.registerCapital(level, built, villagers);
        ProceduralSettlement.relight(level, settlement.center, CapitalLayout.REACH);
        // The land stays loaded until its light is worked out, or it would be saved dark.
        var held = tickets;
        tickets = List.of();
        ProceduralSettlement.whenLit(level, held, () -> held.forEach(pos -> level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos)));
        if (DevViews.ENABLED) views(level, settlement);
        LogUtils.getLogger().info("The capital stands at {}: {} buildings, {} residents, {} ms since its land began to load", settlement.center,
                built.lots.size(), settlement.inhabitants, (System.nanoTime() - started) / 1_000_000);
        var c = settlement.center;
        String name = VillageWelcome.name(level, settlement.nameKey());
        level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("capital.medievalrpg.built", name, c.getX(), c.getZ())
                .withStyle(ChatFormatting.GOLD), false);
        answer(settlement);
    }

    private static void views(ServerLevel level, Settlement settlement) {
        DevViews.reset();
        DevViews.capitalAt = settlement.center;
        DevViews.capital = true;
        var c = settlement.center;
        DevViews.look(c.offset(2, -2, 108), c.above(35));
        DevViews.look(c.offset(5, 6, 44), c.offset(0, 12, 0));
        DevViews.look(c.offset(0, 5, 27), c.offset(0, 6, 0));
        DevViews.look(c.offset(0, 6, 12), c.offset(0, 5, -8));
        DevViews.look(c.offset(-40, 40, 40), c.above(20));
        DevViews.look(c.offset(60, 90, 0), c.offset(0, 95, 0));
        for (int k = 0; k < 8; k++) {
            double angle = (k + 0.5) * Math.PI / 4;
            int x = (int) (Math.cos(angle) * 86), z = (int) (Math.sin(angle) * 86);
            DevViews.look(c.offset((int) (Math.cos(angle) * 58), 14, (int) (Math.sin(angle) * 58)), c.offset(x, -4, z));
            DevViews.look(c.offset(x - (int) (Math.sin(angle) * 10), -1, z + (int) (Math.cos(angle) * 10)), c.offset(x, -2, z));
        }
        DevViews.look(c.offset(12, 17, 118), c.offset(40, 4, 60));
        DevViews.look(c.offset(-85, 13, 85), c.offset(-60, 0, 0));
        DevViews.look(c.offset(-100, 90, 100), c.above(20));
        DevViews.look(c.offset(25, 40, 160), c.above(45));
        DevViews.look(c.offset(-60, 14, 190), c.above(40));
        DevViews.look(c.offset(-190, 110, -150), c.above(20));
        DevViews.ready = true;
    }

    public void onStopping(ServerStoppingEvent event) {
        release(event.getServer().overworld());
        forgetStarts(event.getServer().overworld());
        layout = null;
        manual = false;
        origin = null;
        site = null;
        sites.clear();
        heights.clear();
        forced = null;
        reply = null;
        wanted = false;
    }

    public int left() {
        return layout == null ? 0 : layout.left();
    }
}
