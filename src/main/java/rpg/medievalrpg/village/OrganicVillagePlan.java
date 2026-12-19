package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Rotation;
import rpg.medievalrpg.village.StarterVillagePlan.Plot;
import rpg.medievalrpg.village.StarterVillagePlan.Role;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

final class OrganicVillagePlan {
    static final int RADIUS = 104;
    static final int MAX_CENTER_SHIFT = 48;
    static final int DISTRICT_RADIUS = RADIUS + MAX_CENTER_SHIFT;
    private static final int SIZE = RADIUS * 2 + 2;
    private static final int MAX_EXTENSIONS = 16;
    /** Extra cost per block of climb, so streets wind along slopes instead of going straight up them. */
    private static final int CLIMB_COST = 30;
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    record Terrain(int[][] ground, int[][] surface, boolean[][] wet) {}
    record Layout(StarterVillagePlan plan, BlockPos gate, Map<Plot, Integer> floors,
                  Map<BlockPos, Integer> roads, List<BlockPos> patrol, List<Decoration> decorations) {}
    /**
     * A small vanilla CTOV piece. {@code pos} is the north-west corner of its rotated footprint at walking height;
     * the template's {@code sink} bottom layers go below ground (the well shaft).
     */
    record Decoration(ResourceLocation template, BlockPos pos, Rotation rotation,
                      int width, int depth, int sink) {
        int footprintX() {
            return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90 ? depth : width;
        }

        int footprintZ() {
            return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90 ? width : depth;
        }
    }

    private enum Piece {
        LAMP_1("lamp_1", 1, 2, 0), LAMP_2("lamp_2", 2, 2, 0), LAMP_3("lamp_3", 2, 2, 0), LAMP_4("lamp_4", 3, 2, 0),
        LAMP_5("lamp_5", 3, 3, 0), WELL("well", 4, 4, 3), FOUNTAIN("fountain", 5, 5, 0), BENCH("bench", 4, 2, 0),
        FLOWERBED("flowerbed", 4, 5, 0), CAMPFIRE("campfire_2", 4, 3, 0);

        static final Piece[] LAMPS = {LAMP_1, LAMP_2, LAMP_3, LAMP_4, LAMP_5};
        static final Piece[] GARDEN = {FLOWERBED, FLOWERBED, BENCH, CAMPFIRE};
        final String name;
        final int width, depth, sink;

        Piece(String name, int width, int depth, int sink) {
            this.name = name;
            this.width = width;
            this.depth = depth;
            this.sink = sink;
        }
    }

    private record Garden(int x, int z, int width, int depth) {}
    private record Node(int x, int z, int cost) {}
    private record Frontage(int x, int z, Direction outward, double distance, double noise) {}

    private final int west;
    private final int north;
    private final Terrain terrain;
    private final long seed;
    private final int centerX;
    private final int centerZ;
    private final RandomSource random;
    private final boolean[][] occupied = new boolean[SIZE][SIZE];
    private final int[][] plotFloor = new int[SIZE][SIZE];
    {
        for (int[] row : plotFloor) Arrays.fill(row, Integer.MIN_VALUE);
    }
    private final boolean[][] paved = new boolean[SIZE][SIZE];
    private final boolean[][] lane = new boolean[SIZE][SIZE];
    private final int[][] roadHeight = new int[SIZE][SIZE];
    private final int[][] cost = new int[SIZE][SIZE];
    private final Node[][] from = new Node[SIZE][SIZE];
    private final Map<Plot, Integer> floors = new HashMap<>();
    private final List<Plot> plots = new ArrayList<>();
    private final Map<BlockPos, Integer> roads = new HashMap<>();
    private final List<Decoration> decorations = new ArrayList<>();
    private final List<Garden> gardens = new ArrayList<>();

    /** The buildings to place besides the plaza; a starting village has them all, one met in the world fewer. */
    private List<Role> roles = StarterVillagePlan.outlyingRoles();

    OrganicVillagePlan withRoles(List<Role> roles) {
        this.roles = List.copyOf(roles);
        return this;
    }

    OrganicVillagePlan(int x, int z, Terrain terrain, long seed, int shiftX, int shiftZ) {
        west = x - RADIUS - 1;
        north = z - RADIUS - 1;
        this.terrain = terrain;
        this.seed = seed;
        centerX = RADIUS + 1 + shiftX;
        centerZ = RADIUS + 1 + shiftZ;
        random = RandomSource.create(seed ^ Mth.getSeed(x + shiftX, 0, z + shiftZ));
    }

    Layout place() {
        var plaza = new Plot(Role.PLAZA, west + centerX - 7, north + centerZ - 7, 15, 15,
                Rotation.NONE, VillageTemplate.organic(Role.PLAZA, 0));
        int plazaFloor = floor(plaza);
        if (plazaFloor == Integer.MIN_VALUE) return null;
        reserve(plaza, plazaFloor);
        List<Node> starts = new ArrayList<>();
        var patrol = new ArrayList<BlockPos>();
        for (var direction : HORIZONTAL) {
            int x = centerX + direction.getStepX() * 9, z = centerZ + direction.getStepZ() * 9;
            if (!canRoute(x, z) || Math.abs(roadHeight[x][z] - plazaFloor) > 1) continue;
            starts.add(new Node(x, z, 0));
            paveLane(x, z);
            patrol.add(point(x, 0, z));
        }
        if (starts.isEmpty()) return null;
        routeFrom(starts);
        List<Node> ends = new ArrayList<>();
        var trunk = new ArrayList<Node>();
        // A few winding main streets leave the plaza in irregular directions, bending through offset waypoints.
        int mains = 3 + random.nextInt(2);
        double startAngle = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < mains; i++) {
            double angle = startAngle + i * Math.PI * 2 / mains + (random.nextDouble() - 0.5) * 0.7;
            int length = 58 + random.nextInt(26);
            Node last = null;
            for (int leg = 1; leg <= 3; leg++) {
                double reach = length * leg / 3.0;
                double bend = (random.nextDouble() - 0.5) * (leg < 3 ? 24 : 10);
                var end = routeTo(centerX + Math.cos(angle) * reach - Math.sin(angle) * bend,
                        centerZ + Math.sin(angle) * reach + Math.cos(angle) * bend, trunk);
                if (end == null) break;
                last = end;
            }
            if (last != null) ends.add(last);
        }
        if (ends.isEmpty()) return null;
        // Side lanes branch off the main streets away from the plaza.
        int lanes = 4 + random.nextInt(4);
        for (int attempt = 0; attempt < lanes * 4 && lanes > 0 && !trunk.isEmpty(); attempt++) {
            var root = trunk.get(random.nextInt(trunk.size()));
            if (Math.hypot(root.x - centerX, root.z - centerZ) < 18) continue;
            double heading = Math.atan2(root.z - centerZ, root.x - centerX)
                    + (random.nextBoolean() ? 1 : -1) * (0.9 + random.nextDouble() * 0.7);
            int length = 18 + random.nextInt(18);
            if (routeTo(root.x + Math.cos(heading) * length, root.z + Math.sin(heading) * length, trunk) != null) lanes--;
        }

        var frontage = new ArrayList<Frontage>();
        for (int x = 2; x < SIZE - 2; x++) {
            for (int z = 2; z < SIZE - 2; z++) {
                if (lane[x][z]) addFrontage(x, z, frontage);
            }
        }
        int extensions = 0;
        for (var role : roles) {
            // When every street front is taken, grow a new street from the network into open ground and retry.
            while (!placeNearStreet(role, frontage)) {
                if (++extensions > MAX_EXTENSIONS || !extendStreets(frontage)) return null;
            }
        }

        smoothRoads();
        decorate();
        var end = ends.stream().max(Comparator.comparingDouble(n -> Math.hypot(n.x - centerX, n.z - centerZ))).orElseThrow();
        var gate = point(end.x, roads.get(point(end.x, 0, end.z)), end.z);
        return new Layout(new StarterVillagePlan(point(centerX, plazaFloor, centerZ), plots),
                gate, floors, roads, patrol.stream().map(pos -> pos.atY(roads.get(pos.atY(0)))).toList(), decorations);
    }

    private void addFrontage(int x, int z, List<Frontage> frontage) {
        for (var outward : HORIZONTAL) {
            if (lane[x + outward.getStepX()][z + outward.getStepZ()]) continue;
            double distance = Math.hypot(x - centerX, z - centerZ);
            frontage.add(new Frontage(x, z, outward, distance, random.nextDouble()));
        }
    }

    private boolean extendStreets(List<Frontage> frontage) {
        // Cached heights of cells off the lanes predate the plots; evaluate them again so new streets keep clear of buildings.
        var starts = new ArrayList<Node>();
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                if (lane[x][z]) starts.add(new Node(x, z, 0));
                else roadHeight[x][z] = 0;
            }
        }
        routeFrom(starts);
        Node best = null;
        int bestScore = 0;
        // Grow towards the reachable point with the most open dry ground around it.
        for (int x = 6; x < SIZE - 6; x += 4) {
            for (int z = 6; z < SIZE - 6; z += 4) {
                if (cost[x][z] == Integer.MAX_VALUE) continue;
                var end = new Node(x, z, cost[x][z]);
                if (newLaneLength(end) < 12) continue;
                int score = openGround(x, z);
                if (score > bestScore) {
                    bestScore = score;
                    best = end;
                }
            }
        }
        if (best == null) return false;
        var added = new ArrayList<Node>();
        for (var node = best; node != null && !lane[node.x][node.z]; node = from[node.x][node.z]) {
            paveLane(node.x, node.z);
            added.add(node);
        }
        for (var node : added) {
            addFrontage(node.x, node.z, frontage);
        }
        return true;
    }

    private int newLaneLength(Node end) {
        int length = 0;
        for (var node = end; node != null && !lane[node.x][node.z]; node = from[node.x][node.z]) length++;
        return length;
    }

    private int openGround(int middleX, int middleZ) {
        int open = 0;
        for (int x = Math.max(0, middleX - 16); x < Math.min(SIZE, middleX + 17); x += 2) {
            for (int z = Math.max(0, middleZ - 16); z < Math.min(SIZE, middleZ + 17); z += 2) {
                if (!terrain.wet[x][z] && !occupied[x][z] && !paved[x][z]) open++;
            }
        }
        return open;
    }

    private void routeFrom(List<Node> starts) {
        for (var row : cost) Arrays.fill(row, Integer.MAX_VALUE);
        var queue = new PriorityQueue<Node>(Comparator.comparingInt(Node::cost).thenComparingInt(Node::x).thenComparingInt(Node::z));
        for (var start : starts) {
            cost[start.x][start.z] = 0;
            queue.add(start);
        }
        while (!queue.isEmpty()) {
            var current = queue.remove();
            if (cost[current.x][current.z] != current.cost) continue;
            // Eight directions, so streets curve smoothly instead of stepping in right angles.
            for (int[] step : STEPS) {
                int x = current.x + step[0], z = current.z + step[1];
                if (!canRoute(x, z)) continue;
                int rise = Math.abs(roadHeight[x][z] - roadHeight[current.x][current.z]);
                if (rise > 1) continue;
                int jitter = Math.floorMod(Mth.getSeed(west + x, 0, north + z) ^ seed, 11);
                int next = current.cost + (step[0] != 0 && step[1] != 0 ? 14 : 10) + rise * CLIMB_COST + jitter;
                if (next >= cost[x][z]) continue;
                cost[x][z] = next;
                from[x][z] = current;
                queue.add(new Node(x, z, next));
            }
        }
    }

    /** Routes from the whole street network to the reachable cell nearest the target and paves the way there. */
    private Node routeTo(double idealX, double idealZ, List<Node> trunk) {
        var starts = new ArrayList<Node>();
        for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) if (lane[x][z]) starts.add(new Node(x, z, 0));
        routeFrom(starts);
        var end = closestReachable(Math.clamp((int) Math.round(idealX), 6, SIZE - 7),
                Math.clamp((int) Math.round(idealZ), 6, SIZE - 7));
        if (end == null || lane[end.x][end.z]) return null;
        for (var node = end; node != null && !lane[node.x][node.z]; node = from[node.x][node.z]) {
            paveLane(node.x, node.z);
            trunk.add(node);
        }
        return end;
    }

    private Node closestReachable(int idealX, int idealZ) {
        Node best = null;
        int bestScore = Integer.MAX_VALUE;
        for (int x = Math.max(2, idealX - 24); x < Math.min(SIZE - 2, idealX + 25); x++) {
            for (int z = Math.max(2, idealZ - 24); z < Math.min(SIZE - 2, idealZ + 25); z++) {
                if (cost[x][z] == Integer.MAX_VALUE) continue;
                int score = (x - idealX) * (x - idealX) + (z - idealZ) * (z - idealZ);
                if (score < bestScore) {
                    bestScore = score;
                    best = new Node(x, z, cost[x][z]);
                }
            }
        }
        return best;
    }

    private boolean canRoute(int x, int z) {
        if (x < 2 || z < 2 || x >= SIZE - 2 || z >= SIZE - 2) return false;
        if (roadHeight[x][z] != 0) return roadHeight[x][z] != Integer.MIN_VALUE;
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, sum = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int nx = x + dx, nz = z + dz;
            if (terrain.wet[nx][nz] || occupied[nx][nz]) {
                roadHeight[x][z] = Integer.MIN_VALUE;
                return false;
            }
            min = Math.min(min, terrain.ground[nx][nz]);
            max = Math.max(max, terrain.surface[nx][nz]);
            sum += terrain.surface[nx][nz];
        }
        // Sit the road on the mean of its neighbourhood, not on the highest cell: that raised embankments.
        roadHeight[x][z] = max - min <= 4 ? Math.round(sum / 9.0F) : Integer.MIN_VALUE;
        return roadHeight[x][z] != Integer.MIN_VALUE;
    }

    private void paveLane(int x, int z) {
        lane[x][z] = true;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            reserveRoad(x + dx, z + dz, roadHeight[x][z]);
        }
    }

    private void reserveRoad(int x, int z, int height) {
        paved[x][z] = true;
        roads.merge(point(x, 0, z), height, Math::max);
    }

    private boolean placeNearStreet(Role role, List<Frontage> frontage) {
        var preferred = VillageTemplate.organic(role, random.nextInt(VillageTemplate.organicOptions(role).size()));
        if (place(role, preferred, frontage)) return true;
        // Where the chosen building does not fit, the smallest of its kind may.
        var compact = VillageTemplate.compact(role);
        return !compact.equals(preferred) && place(role, compact, frontage);
    }

    /**
     * Street fronts in the order a role prefers them: public buildings around the plaza, the smithy and barracks a
     * little further out, farms on the outskirts and homes clustered towards the centre with some scatter.
     */
    private List<Frontage> preferred(Role role, List<Frontage> frontage) {
        java.util.function.ToDoubleFunction<Frontage> score = switch (role) {
            case TOWN_HALL, INN, MARKET, GUILD, STOREHOUSE -> front -> front.distance + front.noise * 12;
            case SMITHY, BARRACKS -> front -> Math.abs(front.distance - 32) + front.noise * 20;
            case FARM -> front -> -front.distance + front.noise * 30;
            default -> front -> front.distance + front.noise * 40;
        };
        var ordered = new ArrayList<>(frontage);
        ordered.sort(Comparator.comparingDouble(score).thenComparingInt(Frontage::x).thenComparingInt(Frontage::z));
        return ordered;
    }

    private boolean place(Role role, VillageTemplate template, List<Frontage> frontage) {
        for (var front : preferred(role, frontage)) {
            var outward = front.outward;
            var facing = outward.getOpposite();
            Rotation rotation = Arrays.stream(Rotation.values()).filter(r -> r.rotate(template.front()) == facing)
                    .findFirst().orElseThrow();
            var entrance = template.entrance().rotate(rotation);
            var far = new BlockPos(template.width() - 1, 0, template.depth() - 1).rotate(rotation);
            int firstSetback = 4 + Math.floorMod(Mth.getSeed(front.x, 0, front.z) ^ seed, 5);
            for (int setback = firstSetback; setback < 13; setback += 2) {
                int doorX = front.x + outward.getStepX() * setback;
                int doorZ = front.z + outward.getStepZ() * setback;
                int x = west + doorX - entrance.getX() + Math.min(0, far.getX()) - 1;
                int z = north + doorZ - entrance.getZ() + Math.min(0, far.getZ()) - 1;
                var plot = new Plot(role, x, z, Math.abs(far.getX()) + 3, Math.abs(far.getZ()) + 3, rotation, template);
                int y = floor(plot);
                if (y == Integer.MIN_VALUE) continue;
                var approach = approach(front, plot, setback, y);
                if (approach == null) continue;
                reserve(plot, y);
                if (role == Role.HOME && random.nextInt(5) < 3) garden(plot, rotation.rotate(template.front()));
                approach.forEach((pos, height) -> reserveRoad(pos.getX() - west, pos.getZ() - north, height));
                return true;
            }
        }
        return false;
    }

    private Map<BlockPos, Integer> approach(Frontage front, Plot plot, int setback, int floor) {
        var outward = front.outward;
        var side = outward.getOpposite().getClockWise();
        int width = plot.template().pathWidth();
        var path = new HashMap<BlockPos, Integer>();
        int adjacent = roadHeight[front.x][front.z];
        for (int step = 0; step <= setback; step++) {
            int x = front.x + outward.getStepX() * step, z = front.z + outward.getStepZ() * step;
            int rise = Math.min(step, Math.abs(floor - adjacent));
            int y = adjacent + Integer.signum(floor - adjacent) * rise;
            for (int offset = 2 - width; offset <= 1; offset++) {
                int nx = x + side.getStepX() * offset, nz = z + side.getStepZ() * offset;
                if (plot.contains(west + nx, north + nz)) continue;
                if (nx < 1 || nz < 1 || nx >= SIZE - 1 || nz >= SIZE - 1
                        || occupied[nx][nz] || terrain.wet[nx][nz]
                        || terrain.surface[nx][nz] > floor + Math.max(0, setback - step)
                        || y - terrain.ground[nx][nz] > 5) return null;
                path.put(point(nx, 0, nz), Math.max(y, terrain.surface[nx][nz]));
            }
        }
        return path;
    }

    private int floor(Plot plot) {
        int x = plot.west() - west, z = plot.north() - north;
        if (x < 2 || z < 2 || x + plot.width() >= SIZE - 2 || z + plot.depth() >= SIZE - 2) return Integer.MIN_VALUE;
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        long sum = 0;
        for (int dx = x; dx < x + plot.width(); dx++) for (int dz = z; dz < z + plot.depth(); dz++) {
            if (occupied[dx][dz] || terrain.wet[dx][dz] || paved[dx][dz]) return Integer.MIN_VALUE;
            min = Math.min(min, terrain.ground[dx][dz]);
            max = Math.max(max, terrain.surface[dx][dz]);
            sum += terrain.surface[dx][dz];
        }
        if (max - min > 6) return Integer.MIN_VALUE;
        // The mean height balances cut and fill; the highest point raised the whole plot on an embankment.
        int floor = Math.round((float) sum / (plot.width() * plot.depth()));
        return blends(x, z, plot.width(), plot.depth(), floor) ? floor : Integer.MIN_VALUE;
    }

    /** How far around a plot its floor must be reachable by 1:1 slopes from the roads and plots already there. */
    private static final int BLEND_REACH = 6;

    /**
     * Whether a plot at {@code floor} can be joined to the roads and plots around it by slopes of one block per block:
     * otherwise the ground between them would be left as a wall.
     */
    private boolean blends(int x, int z, int width, int depth, int floor) {
        for (int dx = x - BLEND_REACH; dx < x + width + BLEND_REACH; dx++) {
            for (int dz = z - BLEND_REACH; dz < z + depth + BLEND_REACH; dz++) {
                if (dx < 0 || dz < 0 || dx >= SIZE || dz >= SIZE) continue;
                int distance = Math.max(Math.max(x - dx, dx - (x + width - 1)), Math.max(z - dz, dz - (z + depth - 1)));
                if (distance <= 0) continue;
                Integer height = paved[dx][dz] ? roads.get(point(dx, 0, dz))
                        : plotFloor[dx][dz] != Integer.MIN_VALUE ? Integer.valueOf(plotFloor[dx][dz]) : null;
                if (height != null && Math.abs(height - floor) > distance) return false;
            }
        }
        return true;
    }

    /** Keeps a strip beside a house free for a garden, so homes are not packed wall to wall. */
    private void garden(Plot plot, Direction front) {
        var side = random.nextBoolean() ? front.getClockWise() : front.getCounterClockWise();
        int x0 = plot.west() - west, z0 = plot.north() - north;
        int spanX = side.getAxis() == Direction.Axis.X ? 5 : plot.width();
        int spanZ = side.getAxis() == Direction.Axis.Z ? 5 : plot.depth();
        int x = side == Direction.EAST ? x0 + plot.width() : side == Direction.WEST ? x0 - spanX : x0;
        int z = side == Direction.SOUTH ? z0 + plot.depth() : side == Direction.NORTH ? z0 - spanZ : z0;
        if (!free(x, z, spanX, spanZ)) return;
        for (int dx = x; dx < x + spanX; dx++) for (int dz = z; dz < z + spanZ; dz++) occupied[dx][dz] = true;
        gardens.add(new Garden(x, z, spanX, spanZ));
    }

    private boolean free(int x, int z, int spanX, int spanZ) {
        if (x < 2 || z < 2 || x + spanX >= SIZE - 2 || z + spanZ >= SIZE - 2) return false;
        for (int dx = x; dx < x + spanX; dx++) for (int dz = z; dz < z + spanZ; dz++) {
            if (occupied[dx][dz] || paved[dx][dz] || terrain.wet[dx][dz]) return false;
        }
        return true;
    }

    /** Walking height of a footprint, or MIN_VALUE when it is too uneven for a small piece. */
    private int level(int x, int z, int spanX, int spanZ) {
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int dx = x; dx < x + spanX; dx++) for (int dz = z; dz < z + spanZ; dz++) {
            min = Math.min(min, terrain.ground[dx][dz]);
            max = Math.max(max, terrain.surface[dx][dz]);
        }
        return max - min <= 1 ? max : Integer.MIN_VALUE;
    }

    private boolean addPiece(Piece piece, int x, int z, Rotation rotation, boolean inGarden) {
        var decoration = new Decoration(ResourceLocation.fromNamespaceAndPath("ctov", "village/taiga/deco/" + piece.name),
                BlockPos.ZERO, rotation, piece.width, piece.depth, piece.sink);
        int spanX = decoration.footprintX(), spanZ = decoration.footprintZ();
        if (!inGarden && !free(x, z, spanX, spanZ)) return false;
        if (inGarden && (x < 2 || z < 2 || x + spanX >= SIZE - 2 || z + spanZ >= SIZE - 2)) return false;
        int y = level(x, z, spanX, spanZ);
        if (y == Integer.MIN_VALUE) return false;
        for (int dx = x; dx < x + spanX; dx++) for (int dz = z; dz < z + spanZ; dz++) occupied[dx][dz] = true;
        decorations.add(new Decoration(decoration.template(), point(x, y, z), rotation, piece.width, piece.depth, piece.sink));
        return true;
    }

    private Rotation anyRotation() {
        return Rotation.values()[random.nextInt(4)];
    }

    /** Lamps along the streets, a well or fountain by the plaza and something in each garden. */
    private void decorate() {
        boolean square = false;
        for (int ring = 10; ring <= 26 && !square; ring += 2) {
            for (int attempt = 0; attempt < 24 && !square; attempt++) {
                double angle = random.nextDouble() * Math.PI * 2;
                int x = centerX + (int) Math.round(Math.cos(angle) * ring), z = centerZ + (int) Math.round(Math.sin(angle) * ring);
                square = addPiece(random.nextBoolean() ? Piece.WELL : Piece.FOUNTAIN, x, z, anyRotation(), false);
            }
        }
        var lamps = new ArrayList<BlockPos>();
        for (int x = 2; x < SIZE - 2; x++) {
            for (int z = 2; z < SIZE - 2; z++) {
                if (!lane[x][z] || Math.hypot(x - centerX, z - centerZ) < 10) continue;
                int cx = x, cz = z;
                if (lamps.stream().anyMatch(lamp -> Math.abs(lamp.getX() - cx) < 13 && Math.abs(lamp.getZ() - cz) < 13)) continue;
                boolean northSouth = lane[x][z - 1] || lane[x][z + 1];
                int sign = random.nextBoolean() ? 1 : -1;
                var piece = Piece.LAMPS[random.nextInt(Piece.LAMPS.length)];
                for (int flip = 0; flip < 2; flip++, sign = -sign) {
                    int lx = northSouth ? x + sign * 2 + (sign < 0 ? -2 : 0) : x;
                    int lz = northSouth ? z : z + sign * 2 + (sign < 0 ? -2 : 0);
                    if (addPiece(piece, lx, lz, anyRotation(), false)) {
                        lamps.add(new BlockPos(x, 0, z));
                        break;
                    }
                }
            }
        }
        for (var garden : gardens) {
            var piece = Piece.GARDEN[random.nextInt(Piece.GARDEN.length)];
            var rotation = anyRotation();
            var probe = new Decoration(null, BlockPos.ZERO, rotation, piece.width, piece.depth, 0);
            int slackX = garden.width - probe.footprintX(), slackZ = garden.depth - probe.footprintZ();
            if (slackX < 0 || slackZ < 0) {
                rotation = rotation.getRotated(Rotation.CLOCKWISE_90);
                probe = new Decoration(null, BlockPos.ZERO, rotation, piece.width, piece.depth, 0);
                slackX = garden.width - probe.footprintX();
                slackZ = garden.depth - probe.footprintZ();
            }
            if (slackX < 0 || slackZ < 0) continue;
            addPiece(piece, garden.x + random.nextInt(slackX + 1), garden.z + random.nextInt(slackZ + 1), rotation, true);
        }
    }

    private void reserve(Plot plot, int floor) {
        plots.add(plot);
        floors.put(plot, floor);
        int x = plot.west() - west, z = plot.north() - north;
        for (int dx = x; dx < x + plot.width(); dx++) for (int dz = z; dz < z + plot.depth(); dz++) {
            occupied[dx][dz] = true;
            plotFloor[dx][dz] = floor;
        }
    }

    private void smoothRoads() {
        var pending = new PriorityQueue<Map.Entry<BlockPos, Integer>>(Map.Entry.<BlockPos, Integer>comparingByValue().reversed());
        roads.forEach((pos, y) -> pending.add(Map.entry(pos, y)));
        while (!pending.isEmpty()) {
            var item = pending.remove();
            if (!roads.get(item.getKey()).equals(item.getValue())) continue;
            for (var direction : HORIZONTAL) {
                var next = item.getKey().relative(direction);
                var prior = roads.get(next);
                int y = item.getValue() - 1;
                if (prior != null && prior < y) {
                    roads.put(next, y);
                    pending.add(Map.entry(next, y));
                }
            }
        }
    }

    private BlockPos point(int x, int y, int z) {
        return new BlockPos(west + x, y, north + z);
    }
}
