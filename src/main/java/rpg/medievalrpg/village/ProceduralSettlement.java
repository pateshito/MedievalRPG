package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.npc.NpcRoles;
import rpg.medievalrpg.stronghold.StrongholdStructure;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import static rpg.medievalrpg.village.ProceduralRooms.Building;
import static rpg.medievalrpg.village.StarterVillagePlan.Role;

/**
 * Villages the mod builds without templates, for every culture but the humans: finding terrain that suits the culture,
 * building it ({@link SurfaceLayout} or {@link CavernLayout}), peopling it with residents of its race and
 * recording it in {@link Settlements}.
 */
public final class ProceduralSettlement {
    /** Land left between the middle of a village and the edge of the strongholds of the evil peoples. */
    static final int STRONGHOLD_GAP = 130;
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("medievalrpg_settlement", Comparator.comparingLong(ChunkPos::toLong));

    /** How far under its gate the floor of a hold lies. */
    private static final int HOLD_DEPTH = 22;

    private ProceduralSettlement() {}

    /** What a layout built: the centre, where players appear, the way in, the district and the buildings. */
    record Layout(BlockPos center, BlockPos spawn, BlockPos gate, int radius, int below, int above,
                  List<Building> buildings, List<BlockPos> patrol) {}

    /** How big a village is: a starting village has every trade and many homes, one met in the world the basics. */
    public enum Size {
        STARTER, WORLD;

        List<Role> roles(Culture.Habitat habitat) {
            boolean giants = habitat == Culture.Habitat.PEAK;
            var roles = new ArrayList<Role>();
            if (this == STARTER) {
                roles.addAll(List.of(Role.TOWN_HALL, Role.MARKET, Role.SMITHY, Role.INN, Role.BARRACKS, Role.GUILD,
                        Role.STOREHOUSE, Role.FARM));
                if (!giants) roles.add(Role.FARM);
                for (int i = 0; i < (giants ? 8 : 28); i++) roles.add(Role.HOME);
            } else {
                roles.addAll(List.of(Role.MARKET, Role.SMITHY, Role.INN, Role.GUILD, Role.BARRACKS, Role.FARM));
                for (int i = 0; i < (giants ? 4 : 9); i++) roles.add(Role.HOME);
            }
            return roles;
        }

        /** Blocks around a candidate that must be loaded to build there. */
        int loadRadius(Culture.Habitat habitat) {
            if (habitat == Culture.Habitat.TOWNS) return OrganicVillagePlan.RADIUS + 2;
            // A cavern may grow by a third to fit its village; a tunnel to the surface also needs room.
            if (habitat.underground()) {
                return (int) (CavernLayout.radius(this) * 1.4) + switch (habitat) {
                    case WARREN -> 34;
                    case WORKSHOP -> 46;
                    default -> 10;
                };
            }
            int base = this == STARTER ? 96 : 64;
            return habitat == Culture.Habitat.PEAK ? base + 40 : base;
        }
    }

    /** A place that looked right from the terrain noise; {@code inward} is the way into the mountain for a hold. */
    record Candidate(int x, int z, Direction inward, int score, int distance) {}

    /**
     * Looks for a place for a village of {@code culture} around {@code origin}, nearest first, over several ticks, and
     * builds it there. Terrain is first judged from the generator's noise, cheaply; only the best candidates are
     * loaded and tried.
     */
    public static final class Search {
        private static final int SPACING = 64;
        /** Blocks between the steps up a mountain. */
        private static final int CLIMB = 16;
        /** No village is looked for this near the centre of another. */
        static final int CLEAR = 240;
        /** How many places that are not ideal are kept, and how far they may be in the wrong biome. */
        private static final int SPARES = 12, SPARE_RANGE = 1_536;

        private record Judged(Candidate candidate, boolean ideal) {}

        private final BlockPos origin;
        private final Culture culture;
        private final Size size;
        private final int range;
        /** Whether a village has to come out of it: with no ideal place in range, the best of the others will do. */
        private final boolean insist;
        private final List<Candidate> candidates = new ArrayList<>();
        private final Map<Long, Integer> heights = new ConcurrentHashMap<>();
        private List<ChunkPos> tickets = List.of();
        private int ring;
        /** The sites of the next ring, being judged on other threads: they only read the terrain noise. */
        private CompletableFuture<List<Judged>> judging;
        /** The best places seen that are not ideal; null once they have been handed over. */
        private List<Candidate> spare = new ArrayList<>();
        private int attempted;
        /** The village being built, at the candidate that fitted. */
        private Works<Settlement> works;
        /** The plan of a human town, worked out on another thread. */
        private CompletableFuture<StarterSettlement.BuildSite> town;
        private Settlement result;

        public Search(BlockPos origin, Culture culture, Size size, int range, boolean insist) {
            this.origin = origin;
            this.culture = culture;
            this.size = size;
            this.range = range;
            this.insist = insist;
        }

        public Culture culture() {
            return culture;
        }

        public Settlement result() {
            return result;
        }

        /** Works a little; true once finished, with {@link #result()} the village or null if none could be built. */
        public boolean advance(ServerLevel level, MedievalVillagers villagers) {
            if (works != null) {
                if (!works.advance()) return false;
                result = works.result();
                works = null;
                settleLight(level);
                return true;
            }
            if (attempted < candidates.size()) return attempt(level, villagers);
            if (judging == null) {
                if (ring * SPACING > range) {
                    if (insist && spare != null && !spare.isEmpty()) {
                        LogUtils.getLogger().info("No ideal place for a {} village within {} blocks: trying the best of the others", culture.race(), range);
                        candidates.addAll(spare);
                        spare = null;
                        return false;
                    }
                    release(level);
                    return true;
                }
                judging = askRing(level);
            }
            if (!judging.isDone()) return false;
            var judged = judging.join();
            judging = null;
            ring++;
            judged.stream().filter(Judged::ideal).map(Judged::candidate).filter(this::fresh)
                    .sorted(Comparator.comparingInt(Candidate::score)).limit(5).forEach(candidates::add);
            judged.stream().filter(one -> !one.ideal()).map(Judged::candidate).filter(this::fresh).forEach(spare::add);
            spare.sort(Comparator.comparingInt(Candidate::score));
            if (spare.size() > SPARES) spare.subList(SPARES, spare.size()).clear();
            return false;
        }

        /** Whether no candidate so far is the same place: several sites lead to the same peak. */
        private boolean fresh(Candidate candidate) {
            return java.util.stream.Stream.concat(candidates.stream(), spare.stream())
                    .noneMatch(other -> other.x() == candidate.x() && other.z() == candidate.z());
        }

        private CompletableFuture<List<Judged>> askRing(ServerLevel level) {
            var settlements = Settlements.get(level);
            var taken = settlements.all().stream().map(other -> other.center).toList();
            var sites = new ArrayList<int[]>();
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = origin.getX() + dx * SPACING, z = origin.getZ() + dz * SPACING;
                    if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z)) || settlements.nearCapital(x, z)
                            || taken.stream().anyMatch(other -> Math.hypot(other.getX() - x, other.getZ() - z) < CLEAR)) continue;
                    sites.add(new int[]{x, z});
                }
            }
            int at = ring;
            var parts = new ArrayList<CompletableFuture<List<Judged>>>();
            for (int from = 0; from < sites.size(); from += 8) {
                var part = sites.subList(from, Math.min(sites.size(), from + 8));
                parts.add(CompletableFuture.supplyAsync(() -> part.stream().filter(site -> !StrongholdStructure.near(level, site[0], site[1], STRONGHOLD_GAP))
                        .map(site -> judge(level, site[0], site[1], at))
                        .filter(java.util.Objects::nonNull).toList(), net.minecraft.Util.backgroundExecutor()));
            }
            return CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new))
                    .thenApply(done -> parts.stream().flatMap(part -> part.join().stream()).toList());
        }

        private boolean attempt(ServerLevel level, MedievalVillagers villagers) {
            var candidate = candidates.get(attempted);
            var chunks = level.getChunkSource();
            int radius = size.loadRadius(culture.habitat());
            if (tickets.isEmpty()) {
                // A hold lies behind its gate, not around it.
                int into = candidate.inward() == null ? 0 : CavernLayout.radius(size) + HOLD_DEPTH + 8;
                int x = candidate.x() + (into == 0 ? 0 : candidate.inward().getStepX() * into);
                int z = candidate.z() + (into == 0 ? 0 : candidate.inward().getStepZ() * into);
                tickets = ChunkPos.rangeClosed(new ChunkPos((x - radius) >> 4, (z - radius) >> 4),
                        new ChunkPos((x + radius) >> 4, (z + radius) >> 4)).toList();
                tickets.forEach(pos -> chunks.addRegionTicket(TICKET, pos, 0, pos));
                return false;
            }
            for (var pos : tickets) {
                if (chunks.getChunkNow(pos.x, pos.z) == null) return false;
            }
            if (culture.habitat() == Culture.Habitat.TOWNS) {
                if (town == null) town = StarterSettlement.surveyAside(level, candidate.x(), candidate.z(), size.roles(culture.habitat()));
                if (!town.isDone()) return false;
                var site = town.join();
                town = null;
                works = site == null ? null : buildTown(level, site, culture, villagers);
            } else {
                works = build(level, candidate, culture, size, villagers);
            }
            attempted++;
            if (works != null) return false;
            release(level);
            LogUtils.getLogger().debug("No {} village fits at {}, {}", culture.race(), candidate.x(), candidate.z());
            return false;
        }

        /** Lets go of the land of a new village once its light is worked out: a chunk unloaded before that is saved dark. */
        private void settleLight(ServerLevel level) {
            var held = tickets;
            tickets = List.of();
            whenLit(level, held, () -> held.forEach(pos -> level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos)));
        }

        /** Lets go of the land. A village half built is finished first: it could not be taken up again later. */
        public void release(ServerLevel level) {
            if (works != null) {
                result = works.finish();
                works = null;
            }
            town = null;
            judging = null;
            tickets.forEach(pos -> level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos));
            tickets = List.of();
        }

        private int height(ServerLevel level, int x, int z) {
            long key = ChunkPos.asLong(x, z);
            var known = heights.get(key);
            if (known != null) return known;
            var chunks = level.getChunkSource();
            int height = chunks.getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, chunks.randomState());
            heights.put(key, height);
            return height;
        }

        private static Holder<Biome> biome(ServerLevel level, int x, int z) {
            // High enough to be out of any cave: a biome costs far less to work out than a height.
            return level.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(200), QuartPos.fromBlock(z));
        }

        private boolean suits(Holder<Biome> biome) {
            return culture.biomes().isEmpty() || culture.suits(biome);
        }

        /**
         * A quick look at the noise: whether the culture could live here, and how well (lower is better). Places that are
         * not ideal are only judged by a search that insists, and far from home only in the right biome.
         */
        private Judged judge(ServerLevel level, int x, int z, int ring) {
            var biome = biome(level, x, z);
            boolean suited = suits(biome), any = insist && (suited || ring * SPACING <= SPARE_RANGE);
            if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH)) {
                return null;
            }
            int sea = level.getChunkSource().getGenerator().getSeaLevel();
            return switch (culture.habitat()) {
                case HOLD -> {
                    Judged best = null;
                    for (var inward : Direction.Plane.HORIZONTAL) {
                        int bx = x + inward.getStepX() * 26, bz = z + inward.getStepZ() * 26;
                        boolean home = suits(biome(level, bx, bz));
                        if (!home && !any) continue;
                        int h0 = height(level, x, z);
                        if (h0 < sea + 1) yield null;
                        int a = height(level, x + inward.getStepX() * 14, z + inward.getStepZ() * 14), b = height(level, bx, bz);
                        if (a < h0 + 5 || b < h0 + 9) continue;
                        boolean ideal = home && a >= h0 + 8 && b >= h0 + 14;
                        if (!ideal && !any) continue;
                        var judged = new Judged(new Candidate(x, z, inward, h0 - b + (home ? 0 : 6), ring), ideal);
                        if (best == null || ideal && !best.ideal() || ideal == best.ideal() && judged.candidate().score() < best.candidate().score()) best = judged;
                    }
                    yield best;
                }
                case PEAK -> {
                    if (!suited && !any) yield null;
                    // Up to the top of the slope the site lies on, by steps shared with the other sites.
                    int px = Math.floorDiv(x, CLIMB) * CLIMB, pz = Math.floorDiv(z, CLIMB) * CLIMB, top = height(level, px, pz);
                    if (top < sea + 1) yield null;
                    for (int step = 0; step < 12; step++) {
                        int nx = px, nz = pz;
                        for (int dx = -CLIMB; dx <= CLIMB; dx += CLIMB) for (int dz = -CLIMB; dz <= CLIMB; dz += CLIMB) {
                            int h = height(level, px + dx, pz + dz);
                            if (h > top) {
                                top = h;
                                nx = px + dx;
                                nz = pz + dz;
                            }
                        }
                        if (nx == px && nz == pz) break;
                        px = nx;
                        pz = nz;
                    }
                    // The village stands on the top once cut down a little: a broad one takes it, a sharp one does not.
                    int nearDrop = 0, farDrop = 0;
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dz == 0) continue;
                        nearDrop = Math.max(nearDrop, top - height(level, px + dx * 10, pz + dz * 10));
                        farDrop += top - height(level, px + dx * 32, pz + dz * 32);
                    }
                    boolean home = suits(biome(level, px, pz)), ideal = home && top >= Math.max(sea + 80, 150) && nearDrop <= 18;
                    // Among the rest, high ground comes first.
                    int score = nearDrop * 2 + farDrop / 8 + (ideal ? 0 : Math.max(0, 150 - top) + (home ? 0 : 20));
                    yield ideal || any ? new Judged(new Candidate(px, pz, null, score, ring), ideal) : null;
                }
                default -> {
                    if (!suited && !any) yield null;
                    int h0 = height(level, x, z);
                    if (h0 < sea + 1) yield null;
                    int limit = switch (culture.habitat()) {
                        case WARREN -> 8;
                        case CAVERN -> 24;
                        default -> 14;
                    };
                    int low = h0, high = h0, wet = 0, most = any ? limit + 8 : limit;
                    int reach = culture.habitat() == Culture.Habitat.WARREN ? 24 : 40;
                    for (int dx = -reach; dx <= reach; dx += reach / 2) {
                        for (int dz = -reach; dz <= reach; dz += reach / 2) {
                            int h = height(level, x + dx, z + dz);
                            if (h < sea) wet++;
                            low = Math.min(low, h);
                            high = Math.max(high, h);
                            if (wet > 4 || high - low > most) yield null;
                        }
                    }
                    boolean ideal = suited && wet <= 2 && high - low <= limit;
                    yield ideal || any ? new Judged(new Candidate(x, z, null, high - low + wet * 4 + (suited ? 0 : 20), ring), ideal) : null;
                }
            };
        }
    }

    private static Works<Settlement> buildTown(ServerLevel level, StarterSettlement.BuildSite site, Culture culture, MedievalVillagers villagers) {
        return StarterSettlement.buildTowns(level, site, culture.race(), villagers, town -> {
            relight(level, town.center, town.radius);
            if (!DevViews.ENABLED) return;
            DevViews.look(town.center.offset(-45, 38, -45), town.center);
            DevViews.look(town.center.offset(30, 14, 26), town.center);
            DevViews.look(town.center.offset(0, 3, 0), town.center.offset(20, 3, 6));
            DevViews.ready = true;
        });
    }

    /** Plans a village of {@code culture}, not a town, at {@code candidate}, whose chunks are loaded; null if it does not fit. */
    static Works<Settlement> build(ServerLevel level, Candidate candidate, Culture culture, Size size, MedievalVillagers villagers) {
        var ground = new GroundMap(level);
        var random = RandomSource.create(level.getSeed() ^ ChunkPos.asLong(candidate.x(), candidate.z()));
        var roles = size.roles(culture.habitat());
        Works<Layout> works = switch (culture.habitat()) {
            case HOLD -> {
                var inward = candidate.inward();
                // At the foot of the slope: the lowest of the three columns across the doorway, with open ground in front.
                var side = inward.getClockWise();
                int gy = Integer.MAX_VALUE;
                for (int offset = -1; offset <= 1; offset++) {
                    int g = ground.at(candidate.x() + side.getStepX() * offset, candidate.z() + side.getStepZ() * offset);
                    if (g == GroundMap.WET) yield null;
                    gy = Math.min(gy, g);
                }
                int outside = ground.at(candidate.x() - inward.getStepX() * 2, candidate.z() - inward.getStepZ() * 2);
                if (outside == GroundMap.WET || outside > gy + 1) yield null;
                // The gate opens in the mountain side; a great stair goes down from it into the rock.
                var gate = new BlockPos(candidate.x(), gy, candidate.z());
                yield new CavernLayout(level, culture.habitat(), ground, random).build(gate.getX(), gate.getZ(),
                        Math.max(gy - HOLD_DEPTH, level.getMinBuildHeight() + 12), CavernLayout.radius(size), inward.getOpposite(), gate, roles);
            }
            case WARREN, CAVERN, WORKSHOP -> {
                int g0 = ground.at(candidate.x(), candidate.z());
                if (g0 == GroundMap.WET) yield null;
                int depth = switch (culture.habitat()) {
                    case CAVERN -> 52 + random.nextInt(10);
                    case WORKSHOP -> 34;
                    default -> 28;
                };
                yield new CavernLayout(level, culture.habitat(), ground, random).build(candidate.x(), candidate.z(),
                        Math.max(level.getMinBuildHeight() + 12, g0 - depth), CavernLayout.radius(size), null, null, roles);
            }
            default -> {
                int x = candidate.x(), z = candidate.z();
                if (culture.habitat() == Culture.Habitat.PEAK) {
                    int best = ground.at(x, z);
                    for (int dx = -16; dx <= 16; dx += 2) {
                        for (int dz = -16; dz <= 16; dz += 2) {
                            int g = ground.at(candidate.x() + dx, candidate.z() + dz);
                            if (g != GroundMap.WET && g > best) {
                                best = g;
                                x = candidate.x() + dx;
                                z = candidate.z() + dz;
                            }
                        }
                    }
                }
                yield new SurfaceLayout(level, culture.habitat(), ground, random).build(x, z, roles);
            }
        };
        return works == null ? null : works.then(layout -> {
            if (DevViews.ENABLED) {
                if (!culture.habitat().underground()) DevViews.surface(level, layout);
                DevViews.ready = true;
            }
            relight(level, layout.center(), layout.radius());
            return register(level, layout, culture, size, villagers);
        });
    }

    static void whenLit(ServerLevel level, List<ChunkPos> chunks, Runnable then) {
        var light = level.getChunkSource().getLightEngine();
        CompletableFuture.allOf(chunks.stream().map(pos -> light.waitForPendingTasks(pos.x, pos.z))
                .toArray(CompletableFuture[]::new)).thenRunAsync(then, level.getServer());
    }

    /**
     * Sends the light of a new village to those who already have its chunks: light worked out while a chunk is loaded
     * but not yet ticking is never sent on its own, and parts of the village stayed dark until the player came back.
     */
    static void relight(ServerLevel level, BlockPos center, int radius) {
        var light = level.getChunkSource().getLightEngine();
        ChunkPos.rangeClosed(new ChunkPos(center), (radius >> 4) + 1).forEach(pos -> light.waitForPendingTasks(pos.x, pos.z)
                .thenRunAsync(() -> {
                    var players = level.getChunkSource().chunkMap.getPlayers(pos, false);
                    if (players.isEmpty() || level.getChunkSource().getChunkNow(pos.x, pos.z) == null) return;
                    var packet = new net.minecraft.network.protocol.game.ClientboundLightUpdatePacket(pos, light, null, null);
                    players.forEach(player -> player.connection.send(packet));
                }, level.getServer()));
    }

    private static Settlement register(ServerLevel level, Layout layout, Culture culture, Size size,
                                       MedievalVillagers villagers) {
        var settlement = new Settlement(layout.center(), culture.race(), culture.habitat(), size == Size.STARTER, false);
        settlement.radius = layout.radius();
        settlement.below = layout.below();
        settlement.above = layout.above();
        settlement.spawn = layout.spawn();
        settlement.gate = layout.gate();
        settlement.patrol = List.copyOf(layout.patrol());
        var landmarks = new ArrayList<VillageLandmark>();
        landmarks.add(new VillageLandmark("plaza", layout.center()));
        for (var building : layout.buildings()) {
            landmarks.add(new VillageLandmark(building.role().name(), building.room().door()));
            if (!building.crops().isEmpty()) settlement.farms.put(building.station(), building.crops());
        }
        settlement.landmarks = landmarks.stream().limit(VillageLandmark.LIMIT).toList();
        // Registered before the residents arrive, so that they already belong to a village of their race.
        Settlements.get(level).add(settlement);
        settlement.inhabitants = populate(level, layout, culture, villagers);
        Settlements.get(level).setDirty();
        LogUtils.getLogger().info("Medieval RPG {} {} village built at {} with {} buildings and {} residents",
                size.name().toLowerCase(Locale.ROOT), culture.race(), layout.center(), layout.buildings().size(),
                settlement.inhabitants);
        rpg.medievalrpg.networking.MapPackets.broadcast(level.getServer());
        return settlement;
    }

    private static int populate(ServerLevel level, Layout layout, Culture culture, MedievalVillagers villagers) {
        int count = 0;
        for (var building : layout.buildings()) count += inhabit(level, building, layout.center(), culture.race(), villagers);
        return count;
    }

    /** The capital: its buildings, each with people of its race, and the guards that never leave their posts. */
    static Settlement registerCapital(ServerLevel level, CapitalLayout layout, MedievalVillagers villagers) {
        var settlement = new Settlement(layout.center(), Culture.HUMAN, Culture.Habitat.TOWNS, false, false);
        settlement.capital = true;
        settlement.radius = CapitalLayout.LEVEL;
        settlement.below = 24;
        settlement.above = CapitalLayout.TOWER_TOP;
        settlement.spawn = layout.spawn();
        settlement.gate = layout.gate();
        var patrol = new ArrayList<BlockPos>();
        for (int k = 0; k < 8; k++) {
            double angle = k * Math.PI / 4;
            patrol.add(new BlockPos(layout.center().getX() + (int) (Math.cos(angle) * 56), layout.y0, layout.center().getZ() + (int) (Math.sin(angle) * 56)));
        }
        settlement.patrol = List.copyOf(patrol);
        // The useful buildings first: the list is cut at the limit.
        var landmarks = new ArrayList<VillageLandmark>();
        landmarks.add(new VillageLandmark("plaza", layout.center().offset(0, 0, 24)));
        layout.lots.stream().map(CapitalLayout.Lot::building).sorted(Comparator.comparing(building -> building.role() == Role.HOME))
                .forEach(building -> landmarks.add(new VillageLandmark(building.role().name(), building.room().door())));
        settlement.landmarks = landmarks.stream().limit(VillageLandmark.LIMIT).toList();
        for (var lot : layout.lots) {
            if (!lot.building().crops().isEmpty()) settlement.farms.put(lot.building().station(), lot.building().crops());
        }
        settlement.sentries = layout.sentries.stream().map(CapitalLayout.Sentry::post).collect(java.util.stream.Collectors.toUnmodifiableSet());
        Settlements.get(level).add(settlement);
        int count = 0;
        for (var lot : layout.lots) if (lot.race() != null) count += inhabit(level, lot.building(), layout.center(), lot.race(), villagers);
        for (var sentry : layout.sentries) {
            var position = stand(level, sentry.post());
            if (position != null && villagers.spawnResident(level, position, layout.center(), sentry.post(), "barracks", null, 0,
                    NpcRoles.profession("barracks"), null, null, sentry.race())) count++;
        }
        settlement.inhabitants = count;
        Settlements.get(level).setDirty();
        rpg.medievalrpg.networking.MapPackets.broadcast(level.getServer());
        return settlement;
    }

    private static int inhabit(ServerLevel level, Building building, BlockPos center, net.minecraft.resources.ResourceLocation race,
                               MedievalVillagers villagers) {
        int count = 0;
        {
            var room = building.room();
            var role = building.role();
            int residents = role == Role.HOME || role == Role.GUILD ? 2 : 1;
            int[] workArea = role == Role.HOME ? null : workArea(building);
            for (int i = 0; i < residents; i++) {
                var position = stand(level, room.door().relative(room.front(), 2 + i));
                if (position == null) position = stand(level, room.door().relative(room.front().getOpposite(), 2));
                if (position == null) continue;
                boolean instructor = role == Role.GUILD && i == 1;
                String name = instructor ? NpcRoles.INSTRUCTOR : role.name().toLowerCase(Locale.ROOT);
                BlockPos assignment = role == Role.HOME ? building.beds().get(Math.min(i, building.beds().size() - 1))
                        : building.station();
                BlockPos household = role == Role.HOME ? new BlockPos(room.x0(), 0, room.z0()) : null;
                BlockPos bed = role == Role.HOME || instructor || building.beds().isEmpty() ? null : building.beds().getFirst();
                if (villagers.spawnResident(level, position, center, assignment, name, household, i,
                        NpcRoles.profession(name), workArea, bed, race)) {
                    count++;
                }
            }
            if (role == Role.GUILD) {
                StarterSettlement.placeGuildBoard(level, room.door(), room.front());
            }
        }
        return count;
    }

    /** A farmer keeps to its shed and its field. */
    private static int[] workArea(Building building) {
        var room = building.room();
        int x0 = room.x0(), z0 = room.z0(), x1 = room.x1(), z1 = room.z1();
        for (var crop : building.crops()) {
            x0 = Math.min(x0, crop.getX() - 1);
            z0 = Math.min(z0, crop.getZ() - 1);
            x1 = Math.max(x1, crop.getX() + 1);
            z1 = Math.max(z1, crop.getZ() + 1);
        }
        return new int[]{x0, z0, x1, z1};
    }

    /** The nearest spot at or within two blocks above or below {@code pos} with room to stand. */
    private static BlockPos stand(ServerLevel level, BlockPos pos) {
        for (int dy : new int[]{0, 1, -1, 2, -2}) {
            var at = pos.above(dy);
            if (level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir()
                    && level.getBlockState(at.below()).getCollisionShape(level, at.below()).max(Direction.Axis.Y) >= 0.85
                    && level.getFluidState(at).isEmpty()) {
                return at.immutable();
            }
        }
        return null;
    }
}
