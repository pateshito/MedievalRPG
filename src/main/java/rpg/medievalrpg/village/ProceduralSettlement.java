package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.npc.NpcRoles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static rpg.medievalrpg.village.ProceduralRooms.Building;
import static rpg.medievalrpg.village.StarterVillagePlan.Role;

/**
 * Villages the mod builds without templates, for every culture but the humans: finding terrain that suits the culture,
 * building it ({@link SurfaceLayout} or {@link UndergroundLayout}), peopling it with residents of its race and
 * recording it in {@link Settlements}.
 */
public final class ProceduralSettlement {
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("medievalrpg_settlement", Comparator.comparingLong(ChunkPos::toLong));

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

        /** Length of an underground gallery. */
        int gallery() {
            return this == STARTER ? 80 : 40;
        }

        /** Blocks around a candidate that must be loaded to build there. */
        int loadRadius(Culture.Habitat habitat) {
            if (habitat == Culture.Habitat.TOWNS) return OrganicVillagePlan.RADIUS + 2;
            int base = habitat.underground() ? gallery() + 30 : this == STARTER ? 96 : 64;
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
        private final BlockPos origin;
        private final Culture culture;
        private final Size size;
        private final int range;
        private final List<Candidate> candidates = new ArrayList<>();
        private final Map<Long, Integer> heights = new HashMap<>();
        private List<ChunkPos> tickets = List.of();
        private int ring;
        private int attempted;
        private Settlement result;

        public Search(BlockPos origin, Culture culture, Size size, int range) {
            this.origin = origin;
            this.culture = culture;
            this.size = size;
            this.range = range;
        }

        public Culture culture() {
            return culture;
        }

        public Settlement result() {
            return result;
        }

        /** Works a little; true once finished, with {@link #result()} the village or null if none could be built. */
        public boolean advance(ServerLevel level, MedievalVillagers villagers) {
            if (attempted < candidates.size()) return attempt(level, villagers);
            long deadline = System.nanoTime() + 6_000_000L;
            while (System.nanoTime() < deadline) {
                if (ring * SPACING > range) {
                    release(level);
                    return true;
                }
                scanRing(level, ring++);
                if (attempted < candidates.size()) return false;
            }
            return false;
        }

        private void scanRing(ServerLevel level, int r) {
            var found = new ArrayList<Candidate>();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    var candidate = judge(level, origin.getX() + dx * SPACING, origin.getZ() + dz * SPACING, r);
                    if (candidate != null) found.add(candidate);
                }
            }
            found.sort(Comparator.comparingInt(Candidate::score));
            candidates.addAll(found.stream().limit(5).toList());
        }

        private boolean attempt(ServerLevel level, MedievalVillagers villagers) {
            var candidate = candidates.get(attempted);
            var chunks = level.getChunkSource();
            int radius = size.loadRadius(culture.habitat());
            if (tickets.isEmpty()) {
                tickets = ChunkPos.rangeClosed(new ChunkPos((candidate.x() - radius) >> 4, (candidate.z() - radius) >> 4),
                        new ChunkPos((candidate.x() + radius) >> 4, (candidate.z() + radius) >> 4)).toList();
                tickets.forEach(pos -> chunks.addRegionTicket(TICKET, pos, 0, pos));
                return false;
            }
            for (var pos : tickets) {
                if (chunks.getChunkNow(pos.x, pos.z) == null) return false;
            }
            result = build(level, candidate, culture, size, villagers);
            release(level);
            attempted++;
            if (result != null) return true;
            LogUtils.getLogger().debug("No {} village fits at {}, {}", culture.race(), candidate.x(), candidate.z());
            return false;
        }

        public void release(ServerLevel level) {
            tickets.forEach(pos -> level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos));
            tickets = List.of();
        }

        private int height(ServerLevel level, int x, int z) {
            var chunks = level.getChunkSource();
            return heights.computeIfAbsent(ChunkPos.asLong(x, z), ignored -> chunks.getGenerator()
                    .getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, chunks.randomState()));
        }

        private boolean biome(ServerLevel level, int x, int y, int z) {
            if (culture.biomes().isEmpty()) return true;
            return culture.suits(level.getUncachedNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z)));
        }

        /** A quick look at the noise: whether the culture could live here, and how well (lower is better). */
        private Candidate judge(ServerLevel level, int x, int z, int ring) {
            if (!level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z))) return null;
            int sea = level.getChunkSource().getGenerator().getSeaLevel();
            int h0 = height(level, x, z);
            return switch (culture.habitat()) {
                case HOLD -> {
                    if (h0 < sea + 1) yield null;
                    Candidate best = null;
                    for (var inward : Direction.Plane.HORIZONTAL) {
                        int a = height(level, x + inward.getStepX() * 14, z + inward.getStepZ() * 14);
                        int b = height(level, x + inward.getStepX() * 26, z + inward.getStepZ() * 26);
                        if (a < h0 + 8 || b < h0 + 14) continue;
                        if (!biome(level, x + inward.getStepX() * 26, b, z + inward.getStepZ() * 26)) continue;
                        var candidate = new Candidate(x, z, inward, -(b - h0), ring);
                        if (best == null || candidate.score() < best.score()) best = candidate;
                    }
                    yield best;
                }
                case PEAK -> {
                    if (h0 < Math.max(sea + 80, 150) || !biome(level, x, h0, z)) yield null;
                    int highest = h0;
                    for (int dx = -24; dx <= 24; dx += 12) {
                        for (int dz = -24; dz <= 24; dz += 12) highest = Math.max(highest, height(level, x + dx, z + dz));
                    }
                    yield highest > h0 + 4 ? null : new Candidate(x, z, null, -h0, ring);
                }
                default -> {
                    if (h0 < sea + 1 || !biome(level, x, h0, z)) yield null;
                    int low = h0, high = h0, wet = 0;
                    int reach = culture.habitat() == Culture.Habitat.WARREN ? 24 : 40;
                    for (int dx = -reach; dx <= reach; dx += reach / 2) {
                        for (int dz = -reach; dz <= reach; dz += reach / 2) {
                            int h = height(level, x + dx, z + dz);
                            if (h < sea) wet++;
                            low = Math.min(low, h);
                            high = Math.max(high, h);
                        }
                    }
                    int limit = switch (culture.habitat()) {
                        case WARREN -> 8;
                        case CAVERN -> 24;
                        default -> 14;
                    };
                    yield wet > 2 || high - low > limit ? null : new Candidate(x, z, null, high - low + wet * 4, ring);
                }
            };
        }
    }

    /** Builds a village of {@code culture} at {@code candidate}, whose chunks are loaded; null if it does not fit. */
    static Settlement build(ServerLevel level, Candidate candidate, Culture culture, Size size, MedievalVillagers villagers) {
        var ground = new GroundMap(level);
        var random = RandomSource.create(level.getSeed() ^ ChunkPos.asLong(candidate.x(), candidate.z()));
        var roles = size.roles(culture.habitat());
        if (culture.habitat() == Culture.Habitat.TOWNS) {
            return StarterSettlement.buildTowns(level, candidate.x(), candidate.z(), culture.race(), roles, villagers);
        }
        Layout layout = switch (culture.habitat()) {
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
                // The gate opens in the mountain side; the tunnel goes down into the rock under it.
                var gate = new BlockPos(candidate.x(), gy, candidate.z());
                var hall = gate.relative(inward, 6 + 1 + 18).below(10);
                yield new UndergroundLayout(level, culture.habitat(), ground, random).build(hall, inward.getOpposite(), gate, roles,
                        size.gallery());
            }
            case WARREN, CAVERN -> {
                int g0 = ground.at(candidate.x(), candidate.z());
                if (g0 == GroundMap.WET) yield null;
                boolean cavern = culture.habitat() == Culture.Habitat.CAVERN;
                int hallY = cavern ? Math.max(level.getMinBuildHeight() + 12, g0 - 56) : g0 - 16;
                var hall = new BlockPos(candidate.x(), hallY, candidate.z());
                Layout built = null;
                for (var outward : Direction.Plane.HORIZONTAL) {
                    int distance = cavern ? 9 + 6 : 6 + 20;
                    var mouth = hall.relative(outward, distance);
                    int gy = level(ground, mouth.getX(), mouth.getZ());
                    if (gy == GroundMap.WET || (!cavern && gy - hallY > distance - 6 - 1) || gy < hallY + 12) continue;
                    built = new UndergroundLayout(level, culture.habitat(), ground, random).build(hall, outward, mouth.atY(gy), roles,
                            size.gallery());
                    if (built != null) break;
                }
                yield built;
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
        if (layout == null) return null;
        return register(level, layout, culture, size, villagers);
    }

    /**
     * The ground of a doorway: the middle height of the 5 by 5 around {@code x, z}, or {@link GroundMap#WET} if water
     * is there or the spot is not level within two blocks.
     */
    private static int level(GroundMap ground, int x, int z) {
        var heights = new ArrayList<Integer>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int g = ground.at(x + dx, z + dz);
                if (g == GroundMap.WET) return GroundMap.WET;
                heights.add(g);
            }
        }
        heights.sort(null);
        int middle = heights.get(heights.size() / 2);
        return heights.getLast() - heights.getFirst() > 4 || Math.abs(ground.at(x, z) - middle) > 2 ? GroundMap.WET : middle;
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
        var center = layout.center();
        for (var building : layout.buildings()) {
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
                        NpcRoles.profession(name), workArea, bed, culture.race())) {
                    count++;
                }
            }
            if (role == Role.GUILD) {
                var front = culture.habitat().underground() ? room.front().getOpposite() : room.front();
                var entrance = culture.habitat().underground() ? room.door().relative(room.front().getOpposite()) : room.door();
                StarterSettlement.placeGuildBoard(level, entrance, front);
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
                    && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                    && level.getFluidState(at).isEmpty()) {
                return at.immutable();
            }
        }
        return null;
    }
}
