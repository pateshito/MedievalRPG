package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.npc.NpcRoles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.Optional;

public final class StarterSettlement {
    private static final int RADIUS = OrganicVillagePlan.RADIUS;
    private static final int LEGACY_RADIUS = StarterVillagePlan.FOOTPRINT / 2;
    private static final int MAX_GRADING = 4;
    private static final int BUILD_HEIGHT = 12;
    private static final int MAX_SURVEYS = 12;
    private static final int STRUCTURE_CLEARANCE = 21;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final TicketType<ChunkPos> SURVEY_TICKET =
            TicketType.create("medievalrpg_starter_survey", Comparator.comparingLong(ChunkPos::toLong));
    private final MedievalVillagers villagers;
    /** How far from the world spawn the starting village of a race is looked for. */
    private static final int STARTER_RANGE = 4096;
    private SiteSearch search;
    private ProceduralSettlement.Search procedural;
    /** Villages asked for with {@code /rpg settlements build}, built one at a time. */
    private static final java.util.ArrayDeque<Request> REQUESTS = new java.util.ArrayDeque<>();
    private Request request;
    private ProceduralSettlement.Search requested;

    /** An administrator's request for a village of {@code race} near {@code origin}; {@code reply} gets the outcome. */
    public record Request(BlockPos origin, ResourceLocation race, ProceduralSettlement.Size size,
                          java.util.function.Consumer<Settlement> reply) {}

    public static void request(Request request) {
        REQUESTS.add(request);
    }

    public StarterSettlement(MedievalVillagers villagers) {
        this.villagers = villagers;
    }

    /**
     * Starting villages of a race that were being prepared or had failed are tried again. None is built until a
     * character chooses to start in it.
     */
    public void onServerStarted(ServerStartedEvent event) {
        var server = event.getServer();
        if (server instanceof net.minecraft.gametest.framework.GameTestServer) {
            return;
        }
        ServerLevel level = server.overworld();
        var settlements = Settlements.get(level);
        for (var race : Culture.all().keySet()) {
            if (settlements.starter(race).isEmpty() && settlements.starterState(race).isPresent()) {
                settlements.setStarterState(race, Settlements.StarterState.PREPARING);
            }
        }
    }

    /** Asks for the starting village of {@code race}; it is built over the next ticks if it does not exist yet. */
    public static void requestStarter(ServerLevel level, ResourceLocation race) {
        var settlements = Settlements.get(level);
        if (settlements.starter(race).isEmpty()
                && settlements.starterState(race).orElse(null) != Settlements.StarterState.PREPARING) {
            settlements.setStarterState(race, Settlements.StarterState.PREPARING);
        }
    }

    public void onTick(ServerTickEvent.Post event) {
        var level = event.getServer().overworld();
        if (requested == null && !REQUESTS.isEmpty()) {
            request = REQUESTS.poll();
            requested = new ProceduralSettlement.Search(request.origin(), Culture.of(request.race()), request.size(), 2048, true);
        }
        if (requested != null && requested.advance(level, villagers)) {
            request.reply().accept(requested.result());
            requested = null;
            request = null;
        }
        if (search == null && procedural == null) {
            var settlements = Settlements.get(level);
            for (var race : Culture.all().keySet()) {
                if (settlements.starterState(race).orElse(null) == Settlements.StarterState.PREPARING) {
                    if (settlements.starter(race).isPresent()) {
                        settlements.setStarterState(race, null);
                        continue;
                    }
                    var culture = Culture.of(race);
                    if (culture.habitat() == Culture.Habitat.TOWNS) {
                        search = new SiteSearch(level.getSharedSpawnPos(), race);
                    } else {
                        procedural = new ProceduralSettlement.Search(level.getSharedSpawnPos(), culture,
                                ProceduralSettlement.Size.STARTER, STARTER_RANGE, true);
                    }
                    break;
                }
            }
            if (search == null && procedural == null) return;
        }
        if (procedural != null) {
            var race = procedural.culture().race();
            if (procedural.advance(level, villagers)) {
                if (procedural.result() == null) {
                    LogUtils.getLogger().error("No suitable terrain for the {} starting village within {} blocks of the spawn",
                            race, STARTER_RANGE);
                    Settlements.get(level).setStarterState(race, Settlements.StarterState.FAILED);
                }
                procedural = null;
            }
            return;
        }
        if (Settlements.get(level).starter(search.race).isPresent() || search.advance(level)) {
            search.release(level);
            search = null;
        }
    }

    public void onStopping(ServerStoppingEvent event) {
        if (requested != null) {
            requested.release(event.getServer().overworld());
            requested = null;
        }
        REQUESTS.clear();
        if (procedural != null) {
            procedural.release(event.getServer().overworld());
            procedural = null;
        }
        if (search != null) {
            search.release(event.getServer().overworld());
            search = null;
        }
    }

    public static boolean preparing(ServerLevel level, ResourceLocation race) {
        return Settlements.get(level).starterState(race).orElse(null) == Settlements.StarterState.PREPARING;
    }

    public static BlockPos legacyHousehold(ServerLevel level, BlockPos village, BlockPos bed) {
        int radius = StarterVillageData.get(level).radius();
        int parcel = radius * 2 / StarterVillagePlan.GRID;
        return new BlockPos(Math.floorDiv(bed.getX() - village.getX() + radius, parcel), 0,
                Math.floorDiv(bed.getZ() - village.getZ() + radius, parcel));
    }

    public static boolean unavailable(ServerLevel level, ResourceLocation race) {
        return Settlements.get(level).starterState(race).orElse(null) == Settlements.StarterState.FAILED;
    }

    public void protectPlaza(MobSpawnEvent.PositionCheck event) {
        if (event.getSpawnType() != MobSpawnType.NATURAL || !(event.getEntity() instanceof Enemy)
                || !(event.getLevel() instanceof ServerLevel level) || level != level.getServer().overworld()) {
            return;
        }
        // The garrison of the dark capital is always at its posts.
        if (Settlements.get(level).containing(event.getEntity().blockPosition()).filter(village -> !village.owned() || rpg.medievalrpg.hold.Holds.guarded(level, village.center)).filter(village -> !village.dark() || !(event.getEntity() instanceof rpg.medievalrpg.stronghold.Renegade)).isPresent()) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }

    public static boolean isWithinDistrict(BlockPos center, BlockPos point) {
        return isWithinDistrict(center, point, LEGACY_RADIUS);
    }

    public static boolean isWithinDistrict(ServerLevel level, BlockPos center, BlockPos point) {
        var settlement = Settlements.get(level).at(center);
        if (settlement.isPresent()) return settlement.get().contains(point);
        return isWithinDistrict(center, point, StarterVillageData.get(level).radius());
    }

    private static boolean isWithinDistrict(BlockPos center, BlockPos point, int radius) {
        int dx = point.getX() - center.getX();
        int dy = point.getY() - center.getY();
        int dz = point.getZ() - center.getZ();
        return dx >= -radius && dx < radius && dz >= -radius && dz < radius && dy >= -BUILD_HEIGHT && dy < BUILD_HEIGHT * 2;
    }

    /** A free spot in the starting village of {@code race} where a new character can appear. */
    public static Optional<BlockPos> spawn(ServerPlayer player, ResourceLocation race, double scale) {
        if (player.serverLevel() != player.getServer().overworld()) {
            return Optional.empty();
        }
        return Settlements.get(player.serverLevel()).starter(race).flatMap(village -> spawn(player, village, scale));
    }

    /** A free spot on the avenue of the capital of a side where a new character can appear. */
    public static Optional<BlockPos> spawnInCapital(ServerPlayer player, rpg.medievalrpg.player.character.Side side, double scale) {
        if (player.serverLevel() != player.getServer().overworld()) {
            return Optional.empty();
        }
        return Settlements.get(player.serverLevel()).capital(side).flatMap(capital -> spawn(player, capital, scale));
    }

    private static Optional<BlockPos> spawn(ServerPlayer player, Settlement village, double scale) {
        var center = village.spawn();
        for (var candidate : BlockPos.withinManhattan(center, 8, 2, 8)) {
            var floor = candidate.below();
            if (player.serverLevel().getBlockState(floor).isFaceSturdy(player.serverLevel(), floor, Direction.UP)
                    && player.serverLevel().getBlockState(candidate).isAir()
                    && player.serverLevel().noCollision(player, EntityDimensions.scalable((float) (0.6 * scale + 0.15), (float) (1.8 * scale + 0.45))
                            .makeBoundingBox(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5))) {
                return Optional.of(candidate.immutable());
            }
        }
        // Never keep a player out of the world: they appear at the world spawn instead.
        LogUtils.getLogger().warn("No safe first appearance position remains in the {} village at {}", village.race, center);
        return Optional.empty();
    }

    /** Builds at once, in loaded chunks, the starting village of {@code race} near {@code origin}. */
    public boolean build(ServerLevel level, BlockPos origin, ResourceLocation race) {
        if (Settlements.get(level).starter(race).isPresent() || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
            return false;
        }
        var nearby = new SiteSearch(origin, race);
        nearby.tried.add(ChunkPos.asLong(origin.getX(), origin.getZ()));
        var site = survey(level, origin.getX(), origin.getZ());
        if (site != null) return build(level, site, race, true);
        while (nearby.expand(level)) {
            nearby.scan(level, Long.MAX_VALUE);
            for (var candidate : nearby.candidates.stream().limit(nearby.limit()).toList()) {
                nearby.tried.add(ChunkPos.asLong(candidate.x(), candidate.z()));
                site = survey(level, candidate.x(), candidate.z());
                if (site != null) return build(level, site, race, true);
            }
        }
        return false;
    }

    private boolean build(ServerLevel level, BuildSite site, ResourceLocation race, boolean starter) {
        var works = build(level, site, race, starter, villagers);
        return works != null && works.finish() != null;
    }

    /**
     * A human village met in the world, with the trades of {@code roles}, around {@code cx, cz}, whose chunks are
     * loaded; null if the terrain does not take it.
     */
    static Works<Settlement> buildTowns(ServerLevel level, BuildSite site, ResourceLocation race, MedievalVillagers villagers,
                                        java.util.function.Consumer<Settlement> then) {
        var works = build(level, site, race, false, villagers);
        return works == null ? null : works.then(town -> {
            then.accept(town);
            return town;
        });
    }

    private static Works<Settlement> build(ServerLevel level, BuildSite site, ResourceLocation race, boolean starter,
                                    MedievalVillagers villagers) {
        var plan = site.plan();
        var templates = new HashMap<ResourceLocation, StructureTemplate>();
        for (var plot : plan.plots()) {
            var definition = plot.template();
            if (!templates.containsKey(definition.id())) {
                var template = level.getStructureManager().get(definition.id());
                if (template.isEmpty() || template.get().getSize().getX() != definition.width()
                        || template.get().getSize().getZ() != definition.depth()) {
                    LogUtils.getLogger().error("Missing or invalid village structure {}", definition.id());
                    return null;
                }
                templates.put(definition.id(), template.get());
            }
        }
        var jobs = new ArrayList<Runnable>();
        jobs.add(() -> site.roads().forEach((pos, y) -> grade(level, site, pos.getX(), pos.getZ(), y, roadMaterial(site.plan().center(), pos.getX(), pos.getZ()))));
        var slopes = new java.util.concurrent.atomic.AtomicReference<Map<BlockPos, Integer>>();
        jobs.add(() -> slopes.set(shapeRoadsides(level, site)));
        jobs.add(() -> site.roads().forEach((pos, y) -> halfStep(level, site, pos, y)));
        for (var plot : plan.plots()) {
            int y = site.floors().get(plot);
            jobs.add(() -> {
                for (int dx = 0; dx < plot.width(); dx++) {
                    for (int dz = 0; dz < plot.depth(); dz++) {
                        grade(level, site, plot.west() + dx, plot.north() + dz, y, Blocks.GRASS_BLOCK);
                    }
                }
            });
            jobs.add(() -> placeTemplate(level, site, plot, y, templates.get(plot.template().id())));
        }
        jobs.add(() -> retainingWalls(level, site, slopes.get()));
        for (var decoration : site.decorations()) jobs.add(() -> placeDecoration(level, site, decoration));
        return new Works<>(level, jobs, () -> settled(level, site, race, starter, villagers, templates));
    }

    private static Settlement settled(ServerLevel level, BuildSite site, ResourceLocation race, boolean starter,
                                      MedievalVillagers villagers, Map<ResourceLocation, StructureTemplate> templates) {
        var plan = site.plan();
        var farms = new HashMap<BlockPos, List<BlockPos>>();
        for (var plot : plan.plots()) {
            if (plot.role() != StarterVillagePlan.Role.FARM) continue;
            var placement = TemplatePlacement.at(plot, site.floors().get(plot));
            farms.put(placement.at(plot.template().assignment()), cropPositions(templates.get(plot.template().id()), placement));
        }
        int inhabitants = populate(level, site, race, villagers);
        var settlement = new Settlement(plan.center(), race, Culture.Habitat.TOWNS, starter, false);
        settlement.radius = OrganicVillagePlan.DISTRICT_RADIUS;
        settlement.below = BUILD_HEIGHT;
        settlement.above = BUILD_HEIGHT * 2;
        settlement.gate = site.gate();
        settlement.inhabitants = inhabitants;
        settlement.farms.putAll(farms);
        settlement.patrol = List.copyOf(site.patrol());
        settlement.landmarks = landmarks(site).stream().limit(VillageLandmark.LIMIT).toList();
        Settlements.get(level).add(settlement);
        rpg.medievalrpg.networking.MapPackets.broadcast(level.getServer());
        LogUtils.getLogger().info("Medieval RPG {} {} village built at {}, with {} plots and {} residents",
                starter ? "starter" : "world", race, plan.center(), plan.plots().size(), inhabitants);
        return settlement;
    }

    // Compare ungenerated terrain first. Request FULL chunks only for one shortlisted site at a time.
    private final class SiteSearch {
        private static final int RANGE = 8;
        private final Set<Long> tried = new HashSet<>();
        private final Map<Long, Integer> baseHeights = new HashMap<>();
        private final long start = System.nanoTime();
        private final BlockPos origin;
        private final ResourceLocation race;
        private final List<TerrainCandidate> candidates = new ArrayList<>();
        private List<ChunkPos> tickets = List.of();
        private int scanned;
        private int attempted;
        private int band;
        private int range;
        /** The village being built on the site found, and when it was found. */
        private Works<Settlement> works;
        private long found;
        private CompletableFuture<BuildSite> planning;

        private int side() {
            return range * 2 + 1;
        }

        private int limit() {
            return switch (band) {
                case 0 -> 1;
                case 1 -> 2;
                case 2 -> 3;
                default -> MAX_SURVEYS;
            };
        }

        SiteSearch(BlockPos origin, ResourceLocation race) {
            this.origin = origin;
            this.race = race;
            candidates.add(new TerrainCandidate(origin.getX(), origin.getZ(), 0, 0));
            scanned = 1;
        }

        boolean advance(ServerLevel level) {
            if (scanned < side() * side()) {
                scan(level, System.nanoTime() + 8_000_000L);
                return false;
            }
            if (attempted >= Math.min(limit(), candidates.size())) {
                if (expand(level)) return false;
                LogUtils.getLogger().error("No suitable terrain for the {} starting village in the bounded search around {}",
                        race, origin);
                Settlements.get(level).setStarterState(race, Settlements.StarterState.FAILED);
                return true;
            }
            if (works != null) {
                if (!works.advance()) return false;
                works = null;
                LogUtils.getLogger().info("Starter settlement timing: {} ms locating and loading {} site(s), {} ms building",
                        (found - start) / 1_000_000, tried.size(), (System.nanoTime() - found) / 1_000_000);
                return true;
            }
            var candidate = candidates.get(attempted);
            if (planning == null && tickets.isEmpty() && beside(level, candidate.x(), candidate.z())) {
                attempted++;
                return false;
            }
            var chunks = level.getChunkSource();
            if (tickets.isEmpty()) {
                int x = candidate.x(), z = candidate.z();
                tickets = ChunkPos.rangeClosed(new ChunkPos((x - RADIUS - 1) >> 4, (z - RADIUS - 1) >> 4),
                        new ChunkPos((x + RADIUS) >> 4, (z + RADIUS) >> 4)).toList();
                tickets.forEach(pos -> chunks.addRegionTicket(SURVEY_TICKET, pos, 0, pos));
                return false;
            }
            for (var pos : tickets) {
                if (chunks.getChunkNow(pos.x, pos.z) == null) return false;
            }
            tried.add(ChunkPos.asLong(candidate.x(), candidate.z()));
            if (planning == null) planning = surveyAside(level, candidate.x(), candidate.z(), StarterVillagePlan.outlyingRoles());
            if (!planning.isDone()) return false;
            var site = planning.join();
            planning = null;
            if (site != null) {
                found = System.nanoTime();
                works = StarterSettlement.build(level, site, race, true, villagers);
                if (works != null) return false;
                Settlements.get(level).setStarterState(race, Settlements.StarterState.FAILED);
                return true;
            }
            release(level);
            attempted++;
            return false;
        }

        private boolean expand(ServerLevel level) {
            if (band == 4 || level.getChunkSource().getGenerator() instanceof FlatLevelSource) return false;
            band++;
            range = switch (band) {
                case 1, 2 -> 2;
                default -> RANGE;
            };
            scanned = 0;
            attempted = 0;
            candidates.clear();
            return true;
        }

        private void scan(ServerLevel level, long deadline) {
            do {
                score(level, scanned % side() - range, scanned / side() - range);
                scanned++;
            } while (scanned < side() * side() && System.nanoTime() < deadline);
            if (scanned == side() * side()) {
                candidates.sort(Comparator.comparingInt(TerrainCandidate::relief)
                        .thenComparingInt(TerrainCandidate::distance));
            }
        }

        /** Lets go of the land; a village half built is finished first. */
        void release(ServerLevel level) {
            if (works != null) works.finish();
            works = null;
            planning = null;
            tickets.forEach(pos -> level.getChunkSource().removeRegionTicket(SURVEY_TICKET, pos, 0, pos));
            tickets = List.of();
        }

        /** Whether the village of another race already stands there. */
        private static boolean beside(ServerLevel level, int x, int z) {
            return Settlements.get(level).all().stream().anyMatch(other ->
                    Math.hypot(other.center.getX() - x, other.center.getZ() - z) < ProceduralSettlement.Search.CLEAR);
        }

        private void score(ServerLevel level, int dx, int dz) {
            int spacing = switch (band) {
                case 1 -> 48;
                case 4 -> RADIUS * 8;
                default -> RADIUS * 2;
            };
            if (band == 4 && Math.max(Math.abs(dx), Math.abs(dz)) <= 2) return;
            int x = origin.getX() + dx * spacing, z = origin.getZ() + dz * spacing;
            if (tried.contains(ChunkPos.asLong(x, z)) || beside(level, x, z)) return;
            var generator = level.getChunkSource().getGenerator();
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            int submerged = 0;
            for (int ox = -2; ox <= 2; ox++) {
                for (int oz = -2; oz <= 2; oz++) {
                    int sx = x + ox * RADIUS / 2, sz = z + oz * RADIUS / 2;
                    int y = baseHeight(level, sx, sz);
                    if (y < generator.getSeaLevel() && ++submerged > 15) return;
                    low = Math.min(y, low);
                    high = Math.max(y, high);
                }
            }
            candidates.add(new TerrainCandidate(x, z, high - low + submerged * 5, dx * dx + dz * dz));
        }

        private int baseHeight(ServerLevel level, int x, int z) {
            var chunks = level.getChunkSource();
            return baseHeights.computeIfAbsent(ChunkPos.asLong(x, z), ignored -> chunks.getGenerator()
                    .getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, chunks.randomState()));
        }
    }

    private record TerrainCandidate(int x, int z, int relief, int distance) {}

    private static BuildSite survey(ServerLevel level, int cx, int cz) {
        return survey(level, cx, cz, StarterVillagePlan.outlyingRoles());
    }

    private static BuildSite survey(ServerLevel level, int cx, int cz, List<StarterVillagePlan.Role> roles) {
        return reading(level, cx, cz, roles).get();
    }

    /** As {@link #survey}, planning on another thread: a plan takes up to a second and only needs the heights read here. */
    static CompletableFuture<BuildSite> surveyAside(ServerLevel level, int cx, int cz, List<StarterVillagePlan.Role> roles) {
        var templates = level.getStructureManager();
        return CompletableFuture.supplyAsync(reading(level, cx, cz, roles), net.minecraft.Util.backgroundExecutor()).thenApply(site -> {
            // The buildings are read from disk here too; the manager keeps them and serves any thread, as it does in worldgen.
            if (site != null) {
                site.plan().plots().forEach(plot -> templates.get(plot.template().id()));
                site.decorations().forEach(decoration -> templates.get(decoration.template()));
            }
            return site;
        });
    }

    /** Reads the ground of a site, whose chunks are loaded; the plan it gives touches no world. */
    private static Supplier<BuildSite> reading(ServerLevel level, int cx, int cz, List<StarterVillagePlan.Role> roles) {
        int west = cx - RADIUS - 1, north = cz - RADIUS - 1;
        int size = RADIUS * 2 + 2;
        if (!level.getWorldBorder().isWithinBounds(new BlockPos(west, 0, north))
                || !level.getWorldBorder().isWithinBounds(new BlockPos(west + size - 1, 0, north + size - 1))) {
            return () -> reject(cx, cz, "outside world border");
        }
        int[][] ground = new int[size][size];
        int[][] surface = new int[size][size];
        boolean[][] wet = new boolean[size][size];
        var pos = new BlockPos.MutableBlockPos();
        int minHeight = level.getMinBuildHeight();
        for (int dx = 0; dx < size; dx++) {
            for (int dz = 0; dz < size; dz++) {
                int x = west + dx, z = north + dz;
                var chunk = level.getChunk(x >> 4, z >> 4);
                pos.set(x, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
                int snow = minHeight;
                while (pos.getY() >= minHeight) {
                    var state = chunk.getBlockState(pos);
                    if (!state.getFluidState().isEmpty()) {
                        wet[dx][dz] = true;
                        break;
                    }
                    if (state.is(Blocks.SNOW) || state.is(Blocks.POWDER_SNOW)) {
                        snow = Math.max(snow, pos.getY() + 1);
                    } else if (!state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)
                            && state.isFaceSturdy(level, pos, Direction.UP)) {
                        break;
                    } else {
                        snow = minHeight;
                    }
                    pos.move(Direction.DOWN);
                }
                ground[dx][dz] = pos.getY() + 1;
                surface[dx][dz] = Math.max(ground[dx][dz], snow);
                wet[dx][dz] |= pos.getY() < minHeight || surface[dx][dz] + STRUCTURE_CLEARANCE >= level.getMaxBuildHeight();
            }
        }
        var terrain = new OrganicVillagePlan.Terrain(ground, surface, wet);
        long seed = level.getSeed();
        return () -> plan(cx, cz, terrain, seed, roles);
    }

    private static BuildSite plan(int cx, int cz, OrganicVillagePlan.Terrain terrain, long seed, List<StarterVillagePlan.Role> roles) {
        var centers = new ArrayList<BlockPos>();
        centers.add(BlockPos.ZERO);
        for (int step = 24; step <= OrganicVillagePlan.MAX_CENTER_SHIFT; step += 24) {
            for (var direction : Direction.Plane.HORIZONTAL) {
                centers.add(BlockPos.ZERO.relative(direction, step));
                centers.add(BlockPos.ZERO.relative(direction, step).relative(direction.getClockWise(), step));
            }
        }
        // Retry locally using the same chunk rectangle before paying to generate any additional chunks.
        centers.subList(1, centers.size()).sort(Comparator.comparingInt(offset -> localCenterScore(terrain, offset)));
        int attempted = 0;
        for (var offset : centers) {
            if (localCenterScore(terrain, offset) == Integer.MAX_VALUE) continue;
            if (++attempted > 5) break;
            var layout = new OrganicVillagePlan(cx, cz, terrain, seed, offset.getX(), offset.getZ())
                    .withRoles(roles).place();
            if (layout != null) {
                return new BuildSite(layout.plan(), layout.gate(), layout.floors(), layout.roads(), terrain.ground(),
                        cx - RADIUS - 1, cz - RADIUS - 1, layout.patrol(), layout.decorations());
            }
        }
        return reject(cx, cz, "not enough connected dry ground");
    }

    private static int localCenterScore(OrganicVillagePlan.Terrain terrain, BlockPos offset) {
        int x = RADIUS + 1 + offset.getX(), z = RADIUS + 1 + offset.getZ();
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                if (terrain.wet()[x + dx][z + dz]) return Integer.MAX_VALUE;
                low = Math.min(low, terrain.ground()[x + dx][z + dz]);
                high = Math.max(high, terrain.surface()[x + dx][z + dz]);
            }
        }
        if (high - low > 6) return Integer.MAX_VALUE;
        int water = 0;
        for (int dx = -48; dx <= 48; dx += 8) {
            for (int dz = -48; dz <= 48; dz += 8) {
                if (terrain.wet()[x + dx][z + dz]) water++;
            }
        }
        return water * 4 + (high - low) * 8 + offset.distManhattan(BlockPos.ZERO);
    }

    private static BuildSite reject(int x, int z, String reason) {
        LogUtils.getLogger().debug("Rejected starter settlement at {}, {} ({})", x, z, reason);
        return null;
    }

    record BuildSite(StarterVillagePlan plan, BlockPos gate,
                             Map<StarterVillagePlan.Plot, Integer> floors, Map<BlockPos, Integer> roads, int[][] surfaces,
                             int west, int north, List<BlockPos> patrol,
                             List<OrganicVillagePlan.Decoration> decorations) {
        int surface(int x, int z) {
            return surfaces[x - west][z - north];
        }
    }

    private static final int PAVED_CORE = 38;
    private static final int COUNTRY_PATHS = 62;

    /**
     * Rustic cobbles in the village core and earthen paths on the outskirts, blending in between. The mix of each
     * surface is fixed per column, so rebuilding gives the same streets.
     */
    static Block roadMaterial(BlockPos center, int x, int z) {
        long seed = net.minecraft.util.Mth.getSeed(x, 0, z);
        double distance = Math.hypot(x - center.getX(), z - center.getZ());
        double countryside = Math.clamp((distance - PAVED_CORE) / (COUNTRY_PATHS - PAVED_CORE), 0.0, 1.0);
        boolean earthen = Math.floorMod(seed >> 8, 1000) < countryside * 1000;
        int roll = Math.floorMod(seed, 10);
        if (earthen) {
            return roll < 6 ? Blocks.DIRT_PATH : roll < 8 ? Blocks.COARSE_DIRT : roll < 9 ? Blocks.GRAVEL : Blocks.ROOTED_DIRT;
        }
        return roll < 5 ? Blocks.COBBLESTONE : roll < 7 ? Blocks.MOSSY_COBBLESTONE : roll < 9 ? Blocks.GRAVEL : Blocks.ANDESITE;
    }

    private static final int SHOULDER = 4;

    /**
     * Target walking heights for the ground beside the roads: within {@code SHOULDER} blocks the terrain may differ from
     * the road by at most its distance, so cuttings and embankments slope 1:1 instead of standing as walls.
     */
    static Map<BlockPos, Integer> roadsides(Map<BlockPos, Integer> roads, java.util.function.Predicate<BlockPos> keep,
                                           java.util.function.ToIntFunction<BlockPos> surface) {
        return slopes(roads, Map.of(), keep, surface);
    }

    /** How far the ground around a building plot is sloped towards the plot's floor. */
    private static final int PLOT_SHOULDER = 8;

    /**
     * Target walking heights for the natural ground around roads and building plots: the terrain may differ from the
     * nearest road by at most its distance within {@code SHOULDER} blocks, and from a plot's floor within
     * {@code PLOT_SHOULDER} blocks. A plot on a hillside then sits on a stepped embankment or in a stepped cutting
     * rather than on a square pillar of earth.
     */
    static Map<BlockPos, Integer> slopes(Map<BlockPos, Integer> roads, Map<BlockPos, Integer> plots,
                                         java.util.function.Predicate<BlockPos> keep,
                                         java.util.function.ToIntFunction<BlockPos> surface) {
        var low = new HashMap<BlockPos, Integer>();
        var high = new HashMap<BlockPos, Integer>();
        java.util.function.BiConsumer<Map<BlockPos, Integer>, Integer> spread = (sources, reach) -> sources.forEach((source, y) -> {
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    var column = source.offset(dx, 0, dz);
                    if (roads.containsKey(column) || plots.containsKey(column) || keep.test(column)) continue;
                    int distance = Math.max(Math.abs(dx), Math.abs(dz));
                    low.merge(column, y - distance, Math::max);
                    high.merge(column, y + distance, Math::min);
                }
            }
        });
        spread.accept(roads, SHOULDER);
        spread.accept(edges(plots), PLOT_SHOULDER);
        var targets = new HashMap<BlockPos, Integer>();
        low.forEach((column, floor) -> {
            int ceiling = high.get(column);
            int current = surface.applyAsInt(column);
            int target = Math.min(ceiling, Math.max(floor, current));
            if (target != current) targets.put(column, target);
        });
        return targets;
    }

    /** The cells of a footprint that touch the outside: enough to measure every distance to the plot. */
    private static Map<BlockPos, Integer> edges(Map<BlockPos, Integer> cells) {
        var edges = new HashMap<BlockPos, Integer>();
        cells.forEach((cell, y) -> {
            for (var direction : Direction.Plane.HORIZONTAL) {
                if (!cells.containsKey(cell.relative(direction))) {
                    edges.put(cell, y);
                    return;
                }
            }
        });
        return edges;
    }

    private static Map<BlockPos, Integer> shapeRoadsides(ServerLevel level, BuildSite site) {
        var built = new java.util.HashSet<BlockPos>();
        var floors = new HashMap<BlockPos, Integer>();
        for (var plot : site.plan().plots()) {
            int floor = site.floors().get(plot);
            for (int x = plot.west(); x < plot.west() + plot.width(); x++) {
                for (int z = plot.north(); z < plot.north() + plot.depth(); z++) floors.put(new BlockPos(x, 0, z), floor);
            }
        }
        for (var decoration : site.decorations()) {
            for (int dx = 0; dx < decoration.footprintX(); dx++) {
                for (int dz = 0; dz < decoration.footprintZ(); dz++) {
                    built.add(new BlockPos(decoration.pos().getX() + dx, 0, decoration.pos().getZ() + dz));
                }
            }
        }
        int size = RADIUS * 2 + 2;
        var targets = slopes(site.roads(), floors, column -> built.contains(column) || column.getX() < site.west()
                        || column.getZ() < site.north() || column.getX() >= site.west() + size || column.getZ() >= site.north() + size,
                column -> site.surface(column.getX(), column.getZ()));
        targets.forEach((column, target) -> reshape(level, site.surface(column.getX(), column.getZ()), column, target));
        return targets;
    }

    /**
     * Where a road, a plot or a reshaped slope still stands two blocks or more above its neighbour (two levels that no
     * slope could join), its exposed side is faced with stone, as a terrace's retaining wall, instead of bare earth.
     */
    private static void retainingWalls(ServerLevel level, BuildSite site, Map<BlockPos, Integer> slopes) {
        var floors = new HashMap<BlockPos, Integer>();
        for (var plot : site.plan().plots()) {
            int floor = site.floors().get(plot);
            for (int x = plot.west(); x < plot.west() + plot.width(); x++) {
                for (int z = plot.north(); z < plot.north() + plot.depth(); z++) floors.put(new BlockPos(x, 0, z), floor);
            }
        }
        java.util.function.ToIntFunction<BlockPos> height = column -> {
            var known = site.roads().get(column);
            if (known == null) known = floors.get(column);
            if (known == null) known = slopes.get(column);
            return known != null ? known : site.surface(column.getX(), column.getZ());
        };
        var shaped = new java.util.HashSet<BlockPos>(site.roads().keySet());
        shaped.addAll(floors.keySet());
        shaped.addAll(slopes.keySet());
        int size = RADIUS * 2 + 2;
        for (var column : shaped) {
            int own = height.applyAsInt(column);
            int lowest = own;
            for (var direction : Direction.Plane.HORIZONTAL) {
                var next = column.relative(direction);
                if (next.getX() < site.west() || next.getZ() < site.north() || next.getX() >= site.west() + size
                        || next.getZ() >= site.north() + size) continue;
                lowest = Math.min(lowest, height.applyAsInt(next));
            }
            for (int h = lowest; h <= own - 2; h++) {
                var pos = new BlockPos(column.getX(), h, column.getZ());
                if (!level.getBlockState(pos).isAir()) level.setBlock(pos, wallStone(pos).defaultBlockState(), FLAGS);
            }
        }
    }

    private static Block wallStone(BlockPos pos) {
        return switch (Math.floorMod(net.minecraft.util.Mth.getSeed(pos), 10)) {
            case 0, 1, 2, 3 -> Blocks.STONE_BRICKS;
            case 4, 5, 6 -> Blocks.MOSSY_STONE_BRICKS;
            case 7, 8 -> Blocks.COBBLESTONE;
            default -> Blocks.MOSSY_COBBLESTONE;
        };
    }

    /** Raises or lowers a natural column to a new walking height with a grass top. */
    private static void reshape(ServerLevel level, int surface, BlockPos column, int target) {
        int x = column.getX(), z = column.getZ();
        if (target > surface) {
            for (int h = surface; h < target - 1; h++) put(level, x, h, z, Blocks.DIRT);
        } else {
            for (int h = target; h <= surface + 1; h++) put(level, x, h, z, Blocks.AIR);
            // A tree whose foot was cut away would float: its trunk goes too (its leaves then decay).
            for (int h = surface + 2; h <= surface + 16; h++) {
                if (!level.getBlockState(new BlockPos(x, h, z)).is(net.minecraft.tags.BlockTags.LOGS)) break;
                put(level, x, h, z, Blocks.AIR);
            }
        }
        put(level, x, target - 1, z, Blocks.GRASS_BLOCK);
    }

    /** On paved stretches, a slab of the paving on a road cell next to one a block higher halves the step. */
    private static void halfStep(ServerLevel level, BuildSite site, BlockPos road, int y) {
        for (var direction : Direction.Plane.HORIZONTAL) {
            if (Integer.valueOf(y + 1).equals(site.roads().get(road.relative(direction)))) {
                var slab = slabFor(level.getBlockState(road.atY(y - 1)).getBlock());
                // Earth and gravel have no slab, and a stone slab on an earthen path looks out of place: the trail
                // simply rises a block there.
                if (slab != null && level.getBlockState(road.atY(y)).isAir()) {
                    level.setBlock(road.atY(y), slab.defaultBlockState(), FLAGS);
                }
                return;
            }
        }
    }

    /** The slab of a paving block (stone_bricks → stone_brick_slab, cobblestone → cobblestone_slab), if it has one. */
    static Block slabFor(Block block) {
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
        for (var name : List.of(id.getPath() + "_slab", id.getPath().replaceAll("s$", "") + "_slab",
                id.getPath().replace("_block", "") + "_slab")) {
            var candidate = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), name);
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(candidate)) {
                return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(candidate);
            }
        }
        return null;
    }

    private static void grade(ServerLevel level, BuildSite site, int x, int z, int y, Block ground) {
        int surface = site.surface(x, z);
        for (int h = surface; h < y - 1; h++) {
            put(level, x, h, z, h < y - MAX_GRADING ? Blocks.STONE : Blocks.DIRT);
        }
        put(level, x, y - 1, z, ground);
        int top = Math.min(y + STRUCTURE_CLEARANCE, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
        for (int h = y; h < top; h++) {
            var pos = new BlockPos(x, h, z);
            if (!level.getBlockState(pos).isAir()) {
                put(level, x, h, z, Blocks.AIR);
            }
        }
    }

    private record TemplatePlacement(BlockPos origin, Rotation rotation) {
        static TemplatePlacement at(StarterVillagePlan.Plot plot, int y) {
            var template = plot.template();
            var farCorner = new BlockPos(template.width() - 1, 0, template.depth() - 1).rotate(plot.rotation());
            return new TemplatePlacement(new BlockPos(plot.west() + 1 - Math.min(0, farCorner.getX()), y - template.entrance().getY() + entranceRise(template, plot.role()),
                    plot.north() + 1 - Math.min(0, farCorner.getZ())), plot.rotation());
        }

        BlockPos at(BlockPos relative) {
            return origin.offset(relative.rotate(rotation));
        }
    }

    public static List<BlockPos> farmCrops(ServerLevel level, BlockPos village, BlockPos station) {
        var settlement = Settlements.get(level).at(village).filter(found -> !found.legacy());
        if (settlement.isPresent()) return settlement.get().farms.getOrDefault(station, List.of());
        var data = StarterVillageData.get(level);
        if (data.radius() == OrganicVillagePlan.DISTRICT_RADIUS) return data.cropsAt(station);
        if (data.radius() != LEGACY_RADIUS) return List.of();
        var plan = StarterVillagePlan.at(village, level.getSeed());
        for (var plot : plan.plots()) {
            if (plot.role() != StarterVillagePlan.Role.FARM || !plot.contains(station.getX(), station.getZ())) continue;
            var definition = plot.template();
            var placement = TemplatePlacement.at(plot, station.getY() - definition.assignment().getY()
                    + definition.entrance().getY());
            if (!placement.at(definition.assignment()).equals(station)) continue;
            return level.getStructureManager().get(definition.id()).map(template -> cropPositions(template, placement))
                    .orElse(List.of());
        }
        return List.of();
    }

    private static List<BlockPos> cropPositions(StructureTemplate template, TemplatePlacement placement) {
        return template.filterBlocks(placement.origin(), new StructurePlaceSettings().setRotation(placement.rotation()), Blocks.WHEAT)
                .stream().map(StructureTemplate.StructureBlockInfo::pos).toList();
    }

    /** One landmark per building: its door for houses and shops, the centre for the plaza. */
    private static List<VillageLandmark> landmarks(BuildSite site) {
        var landmarks = new ArrayList<VillageLandmark>();
        for (var plot : site.plan().plots()) {
            var template = plot.template();
            var placement = TemplatePlacement.at(plot, site.floors().get(plot));
            var pos = plot.role() == StarterVillagePlan.Role.PLAZA
                    ? placement.at(new BlockPos(template.width() / 2, template.entrance().getY(), template.depth() / 2))
                    : placement.at(template.entrance());
            landmarks.add(new VillageLandmark(plot.role().name(), pos));
        }
        return landmarks;
    }

    /** Buildings of the finished starter village that have a use, in the overworld; plain houses are left out. */
    public static List<VillageLandmark> landmarks(ServerLevel overworld) {
        var campaign = rpg.medievalrpg.npc.War.campaign(overworld);
        return Settlements.get(overworld).everywhere().stream().flatMap(settlement -> {
                    // The square tells how the village stands in the war.
                    String square = campaign != null && campaign.village().equals(settlement.center) ? "attacked" : rpg.medievalrpg.npc.Conquest.held(overworld, settlement) ? "fallen" : null;
                    return square == null ? settlement.landmarks().stream() : settlement.landmarks().stream().map(mark -> mark.role().equals("plaza") ? new VillageLandmark(square, mark.pos()) : mark);
                })
                .filter(VillageLandmark::shownOnMap).limit(VillageLandmark.MAP_LIMIT).toList();
    }

    /** The guards' patrol round of the village centred at {@code village}. */
    public static List<BlockPos> patrolPoints(ServerLevel level, BlockPos village) {
        return Settlements.get(level).at(village).map(Settlement::patrol).orElse(List.of());
    }

    /** Chests and barrels of a template that hold nothing, or loot nobody defines, get what the trade of the house keeps. */
    private static void stock(ServerLevel level, StructureTemplate template, TemplatePlacement placement, StructurePlaceSettings settings,
                              StarterVillagePlan.Role role) {
        for (var block : new Block[]{Blocks.CHEST, Blocks.BARREL}) {
            for (var found : template.filterBlocks(placement.origin(), settings, block)) {
                if (!(level.getBlockEntity(found.pos()) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity container)) continue;
                var table = container.getLootTable();
                boolean defined = table != null && level.getServer().reloadableRegistries().getLootTable(table)
                        != net.minecraft.world.level.storage.loot.LootTable.EMPTY;
                if (defined || table == null && !container.isEmpty()) continue;
                ProceduralRooms.loot(level, found.pos(), Culture.Habitat.TOWNS, ProceduralRooms.lootKind(role), level.getRandom());
            }
        }
    }

    private static void placeTemplate(ServerLevel level, BuildSite site, StarterVillagePlan.Plot plot, int y,
                                      StructureTemplate template) {
        var placement = TemplatePlacement.at(plot, y);
        var settings = new StructurePlaceSettings().setRotation(placement.rotation()).setIgnoreEntities(true)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_AND_AIR)
                .addProcessor(JigsawReplacementProcessor.INSTANCE);
        var processors = plot.template().processors();
        if (processors != null) {
            level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.PROCESSOR_LIST)
                    .getOptional(processors).ifPresentOrElse(list -> list.list().forEach(settings::addProcessor),
                            () -> LogUtils.getLogger().warn("Missing processor list {}", processors));
        }
        template.placeInWorld(level, placement.origin(), placement.origin(), settings, level.getRandom(), FLAGS);
        TemplateFurnishing.replaceMissingBlocks(level, plot.template().id(), placement::at);
        // CTOV's spruce doors are saved facing inwards; Towns and Towers doors are already right.
        for (var doorBlock : plot.template().fromTownsAndTowers() ? new Block[0] : new Block[]{Blocks.SPRUCE_DOOR}) {
            for (var door : template.filterBlocks(placement.origin(), settings, doorBlock)) {
                var state = level.getBlockState(door.pos());
                if (state.is(doorBlock)) {
                    var hinge = state.getValue(DoorBlock.HINGE) == DoorHingeSide.LEFT
                            ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT;
                    level.setBlock(door.pos(), state.setValue(DoorBlock.FACING,
                            state.getValue(DoorBlock.FACING).getOpposite()).setValue(DoorBlock.HINGE, hinge), FLAGS);
                }
            }
        }
        stock(level, template, placement, settings, plot.role());
        var definition = plot.template();
        if (definition.extraStation() != null) {
            place(level, placement.at(definition.assignment()), net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(definition.extraStation()));
        }
        if (plot.role() == StarterVillagePlan.Role.PLAZA) {
            for (var direction : Direction.Plane.HORIZONTAL) {
                var edge = new BlockPos(definition.width() / 2, definition.entrance().getY(), definition.depth() / 2)
                        .relative(direction, definition.width() / 2 + 1);
                var front = placement.rotation().rotate(direction);
                connectEntrance(level, site, plot, placement.at(edge), front, y, 3);
            }
        } else {
            var front = placement.rotation().rotate(definition.front());
            connectEntrance(level, site, plot, placement.at(definition.entrance()), front, y, definition.pathWidth());
            ShopSigns.place(level, plot.role(), placement.at(definition.entrance()), front, definition.pathWidth(), y);
        }
    }

    /** Lamps, wells, benches and flowerbeds: graded like a plot, then placed with air kept (the well shaft is open). */
    private static void placeDecoration(ServerLevel level, BuildSite site, OrganicVillagePlan.Decoration decoration) {
        var template = level.getStructureManager().get(decoration.template());
        // The pieces of an optional mod: without it, or when its own are of another size, the mod builds others in their place.
        boolean theirs = template.isPresent() && template.get().getSize().getX() == decoration.width() && template.get().getSize().getZ() == decoration.depth();
        var corner = decoration.pos();
        for (int dx = 0; dx < decoration.footprintX(); dx++) {
            for (int dz = 0; dz < decoration.footprintZ(); dz++) {
                grade(level, site, corner.getX() + dx, corner.getZ() + dz, corner.getY(), Blocks.GRASS_BLOCK);
            }
        }
        var far = new BlockPos(decoration.width() - 1, 0, decoration.depth() - 1).rotate(decoration.rotation());
        var origin = new BlockPos(corner.getX() - Math.min(0, far.getX()), corner.getY() - decoration.sink(),
                corner.getZ() - Math.min(0, far.getZ()));
        if (!theirs) {
            var path = decoration.template().getPath();
            VillageDecor.place(level, path.substring(path.lastIndexOf('/') + 1), origin.above(decoration.sink()), decoration.rotation(), FLAGS);
            return;
        }
        var settings = new StructurePlaceSettings().setRotation(decoration.rotation()).setIgnoreEntities(true)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK)
                .addProcessor(JigsawReplacementProcessor.INSTANCE);
        template.get().placeInWorld(level, origin, origin, settings, level.getRandom(), FLAGS);
    }

    private static void connectEntrance(ServerLevel level, BuildSite site, StarterVillagePlan.Plot plot,
                                        BlockPos start, Direction front, int plotGround, int width) {
        var side = front.getClockWise();
        // The wide template has a second door counterclockwise from its approach.
        for (var center = start; ; center = center.relative(front)) {
            for (int offset = 2 - width; offset <= 1; offset++) {
                var pos = center.relative(side, offset);
                Integer ground = inside(plot, pos) ? Integer.valueOf(plotGround) : site.roads().get(pos.atY(0));
                if (ground != null) {
                    place(level, pos.atY(ground - 1), roadMaterial(site.plan().center(), pos.getX(), pos.getZ()));
                    if (entranceRise(plot.template(), plot.role()) > 0 && start.getY() == ground + 1) {
                        if (center.equals(start)) {
                            place(level, pos.atY(ground), Blocks.DEEPSLATE_BRICKS);
                        } else if (center.equals(start.relative(front))) {
                            place(level, pos.atY(ground), Blocks.DEEPSLATE_BRICK_SLAB);
                        }
                    }
                }
            }
            if (!inside(plot, center)) {
                return;
            }
        }
    }

    /**
     * CTOV joins a building to its street through a jigsaw block. Where that block is on the template's bottom layer
     * (houses, smithy, library, cartographer, shepherd) the bottom layer is a plinth that stands on the ground, with
     * stone steps in front of the door; where it is one layer up (farm, tavern, barracks, warehouse) the bottom layer
     * is a foundation sunk into the ground. Sinking a plinth buried those steps below the floor. Towns and Towers
     * templates always have the jigsaw one layer up.
     */
    static int entranceRise(VillageTemplate template, StarterVillagePlan.Role role) {
        if (template.fromTownsAndTowers()) return 0;
        return switch (role) {
            case HOME, MARKET, SMITHY, GUILD, TOWN_HALL -> 1;
            default -> 0;
        };
    }

    private static boolean inside(StarterVillagePlan.Plot plot, BlockPos pos) {
        return plot.contains(pos.getX(), pos.getZ());
    }

    private static void place(ServerLevel level, BlockPos position, Block block) {
        level.setBlock(position, block.defaultBlockState(), FLAGS);
    }

    private static int populate(ServerLevel level, BuildSite site, ResourceLocation race, MedievalVillagers villagers) {
        var plan = site.plan();
        int count = 0;
        var takenBeds = new java.util.HashSet<BlockPos>();
        int homeless = 0;
        for (var plot : plan.plots()) {
            if (plot.role() == StarterVillagePlan.Role.PLAZA) {
                continue;
            }
            int y = site.floors().get(plot);
            // Homes get a couple; the guild gets its master and the class instructor.
            int residents = plot.role() == StarterVillagePlan.Role.HOME || plot.role() == StarterVillagePlan.Role.GUILD ? 2 : 1;
            var layout = TemplatePlacement.at(plot, y);
            var template = plot.template();
            var front = layout.rotation().rotate(template.front());
            var approach = layout.at(template.entrance()).relative(front, 2);
            for (int i = 0; i < residents; i++) {
                var position = approach.relative(front, i);
                position = position.atY(site.roads().getOrDefault(position.atY(0), y));
                boolean instructor = plot.role() == StarterVillagePlan.Role.GUILD && i == 1;
                var role = instructor ? NpcRoles.INSTRUCTOR : plot.role().name().toLowerCase(java.util.Locale.ROOT);
                var assignment = i == 0 || instructor || template.secondBed() != null
                        ? layout.at(i == 0 || instructor ? template.assignment() : template.secondBed()) : null;
                if (plot.role() == StarterVillagePlan.Role.HOME) {
                    if (assignment == null) {
                        // A cottage with one bed: the second resident gets a new bed in a free corner.
                        assignment = TemplateFurnishing.workerBed(level, plot, layout.at(template.entrance()),
                                layout.at(template.assignment()), takenBeds);
                        if (assignment == null) assignment = layout.at(template.assignment());
                    }
                    takenBeds.add(assignment);
                }
                BlockPos household = plot.role() == StarterVillagePlan.Role.HOME
                        ? new BlockPos(plot.west(), 0, plot.north()) : null;
                int[] workArea = plot.role() == StarterVillagePlan.Role.HOME ? null : new int[]{plot.west(), plot.north(),
                        plot.west() + plot.width() - 1, plot.north() + plot.depth() - 1};
                BlockPos bed = null;
                if (workArea != null && plot.role() != StarterVillagePlan.Role.BARRACKS) {
                    bed = TemplateFurnishing.workerBed(level, plot, layout.at(template.entrance()), assignment, takenBeds);
                    if (bed != null) takenBeds.add(bed);
                    else homeless++;
                }
                if (villagers.spawnResident(level, position, plan.center(), assignment, role, household, i,
                        NpcRoles.profession(role), workArea, bed, race)) {
                    count++;
                }
            }
            if (plot.role() == StarterVillagePlan.Role.GUILD) {
                placeGuildBoard(level, layout.at(template.entrance()), front);
            }
        }
        // Workers whose shed or stall has no room for a bed (the farmer, the tailor) sleep at the inn: make sure it
        // has a free bed for each. NpcWork.lodgeWorkers assigns them.
        for (var plot : plan.plots()) {
            if (plot.role() != StarterVillagePlan.Role.INN || homeless == 0) continue;
            var layout = TemplatePlacement.at(plot, site.floors().get(plot));
            var template = plot.template();
            for (int spare = 0; spare < homeless; spare++) {
                var bed = TemplateFurnishing.workerBed(level, plot, layout.at(template.entrance()),
                        layout.at(template.assignment()), takenBeds);
                if (bed == null) break;
                takenBeds.add(bed);
            }
        }
        return count;
    }

    /**
     * Puts the guild's notice board, three blocks wide and two high, beside its door, facing the street, so it is seen from afar. It tries both
     * sides of the door, one to three blocks out from the front, at the door's height or up to two blocks above or
     * below. The board must not cover the doorway, its six cells must be free, and at least two of the three cells along
     * its bottom must stand on solid ground; the others get a spruce post down to the ground, at most three blocks.
     * Returns the bottom-left part, or null if no spot fits.
     */
    public static BlockPos placeGuildBoard(ServerLevel level, BlockPos entrance, Direction front) {
        var board = (rpg.medievalrpg.block.GuildBoardBlock) rpg.medievalrpg.registry.ModBlocks.GUILD_BOARD.get();
        var right = rpg.medievalrpg.block.GuildBoardBlock.right(front);
        for (int along : new int[]{2, -4, 3, -5}) {
            for (int out = 1; out <= 3; out++) {
                for (int dy : new int[]{0, 1, -1, 2, -2}) {
                    var origin = entrance.relative(front, out).relative(right, along).above(dy);
                    if (!rpg.medievalrpg.block.GuildBoardBlock.fits(level, origin, front,
                            pos -> level.getBlockState(pos).canBeReplaced())) {
                        continue;
                    }
                    var posts = new java.util.ArrayList<BlockPos>();
                    int grounded = 0;
                    boolean supported = true;
                    for (int column = 0; column < rpg.medievalrpg.block.GuildBoardBlock.WIDTH && supported; column++) {
                        var below = rpg.medievalrpg.block.GuildBoardBlock.part(origin, front, column, 0).below();
                        if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                            grounded++;
                            continue;
                        }
                        int depth = 1;
                        while (depth <= 3 && !level.getBlockState(below.below(depth))
                                .isFaceSturdy(level, below.below(depth), Direction.UP)) {
                            depth++;
                        }
                        if (depth > 3) supported = false;
                        for (int step = 0; step < depth; step++) posts.add(below.below(step));
                    }
                    if (!supported || grounded < 2) continue;
                    for (var post : posts) {
                        if (level.getBlockState(post).canBeReplaced()) {
                            level.setBlock(post, Blocks.SPRUCE_LOG.defaultBlockState(), FLAGS);
                        }
                    }
                    board.build(level, origin, front, null);
                    return origin;
                }
            }
        }
        return null;
    }

    private static void put(ServerLevel level, int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), FLAGS);
    }
}
