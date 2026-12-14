package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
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
    private static final int BRANCHES = 12;
    private static final int MAX_EXTENSIONS = 16;
    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    record Terrain(int[][] ground, int[][] surface, boolean[][] wet) {}
    record Layout(StarterVillagePlan plan, BlockPos gate, Map<Plot, Integer> floors,
                  Map<BlockPos, Integer> roads, List<BlockPos> patrol) {}
    private record Node(int x, int z, int cost) {}
    private record Frontage(int x, int z, Direction outward, double priority) {}

    private final int west;
    private final int north;
    private final Terrain terrain;
    private final long seed;
    private final int centerX;
    private final int centerZ;
    private final RandomSource random;
    private final boolean[][] occupied = new boolean[SIZE][SIZE];
    private final boolean[][] paved = new boolean[SIZE][SIZE];
    private final boolean[][] lane = new boolean[SIZE][SIZE];
    private final int[][] roadHeight = new int[SIZE][SIZE];
    private final int[][] cost = new int[SIZE][SIZE];
    private final Node[][] from = new Node[SIZE][SIZE];
    private final Map<Plot, Integer> floors = new HashMap<>();
    private final List<Plot> plots = new ArrayList<>();
    private final Map<BlockPos, Integer> roads = new HashMap<>();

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
                Rotation.NONE, VillageTemplate.choose(Role.PLAZA, 0));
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
        double startAngle = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < BRANCHES; i++) {
            double angle = startAngle + i * Math.PI * 2 / BRANCHES;
            int distance = 78 + random.nextInt(20);
            int x = Math.clamp(centerX + (int) (Math.cos(angle) * distance), 6, SIZE - 7);
            int z = Math.clamp(centerZ + (int) (Math.sin(angle) * distance), 6, SIZE - 7);
            var end = closestReachable(x, z);
            if (end == null) continue;
            ends.add(end);
            for (var node = end; node != null && !lane[node.x][node.z]; node = from[node.x][node.z]) {
                paveLane(node.x, node.z);
            }
        }
        if (ends.isEmpty()) return null;

        var frontage = new ArrayList<Frontage>();
        for (int x = 2; x < SIZE - 2; x++) {
            for (int z = 2; z < SIZE - 2; z++) {
                if (lane[x][z]) addFrontage(x, z, frontage);
            }
        }
        frontage.sort(Comparator.comparingDouble(Frontage::priority));
        int extensions = 0;
        for (var role : StarterVillagePlan.outlyingRoles()) {
            // When every street front is taken, grow a new street from the network into open ground and retry.
            while (!placeNearStreet(role, frontage)) {
                if (++extensions > MAX_EXTENSIONS || !extendStreets(frontage)) return null;
            }
        }

        smoothRoads();
        var end = ends.stream().max(Comparator.comparingDouble(n -> Math.hypot(n.x - centerX, n.z - centerZ))).orElseThrow();
        var gate = point(end.x, roads.get(point(end.x, 0, end.z)), end.z);
        return new Layout(new StarterVillagePlan(point(centerX, plazaFloor, centerZ), plots),
                gate, floors, roads, patrol.stream().map(pos -> pos.atY(roads.get(pos.atY(0)))).toList());
    }

    private void addFrontage(int x, int z, List<Frontage> frontage) {
        for (var outward : HORIZONTAL) {
            if (lane[x + outward.getStepX()][z + outward.getStepZ()]) continue;
            double distance = Math.hypot(x - centerX, z - centerZ);
            frontage.add(new Frontage(x, z, outward, distance + random.nextInt(45)));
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
        frontage.sort(Comparator.comparingDouble(Frontage::priority));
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
            for (var direction : HORIZONTAL) {
                int x = current.x + direction.getStepX(), z = current.z + direction.getStepZ();
                if (!canRoute(x, z)) continue;
                int rise = Math.abs(roadHeight[x][z] - roadHeight[current.x][current.z]);
                if (rise > 1) continue;
                int jitter = Math.floorMod(Mth.getSeed(west + x, 0, north + z) ^ seed, 11);
                int next = current.cost + 10 + rise * 6 + jitter;
                if (next >= cost[x][z]) continue;
                cost[x][z] = next;
                from[x][z] = current;
                queue.add(new Node(x, z, next));
            }
        }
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
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int nx = x + dx, nz = z + dz;
            if (terrain.wet[nx][nz] || occupied[nx][nz]) {
                roadHeight[x][z] = Integer.MIN_VALUE;
                return false;
            }
            min = Math.min(min, terrain.ground[nx][nz]);
            max = Math.max(max, terrain.surface[nx][nz]);
        }
        roadHeight[x][z] = max - min <= 4 ? max : Integer.MIN_VALUE;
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

    private static final int MAX_MANORS = 3;
    private int manors;

    private boolean placeNearStreet(Role role, List<Frontage> frontage) {
        int variant = random.nextInt(3);
        var compact = VillageTemplate.choose(role, variant);
        var preferred = manors < MAX_MANORS ? VillageTemplate.organic(role, variant) : compact;
        // The manor is large: few per village, and where it does not fit the plainer house of the same variant does.
        if (!preferred.equals(compact) && place(role, preferred, frontage)) {
            manors++;
            return true;
        }
        return place(role, compact, frontage);
    }

    private boolean place(Role role, VillageTemplate template, List<Frontage> frontage) {
        for (var front : frontage) {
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
        for (int dx = x; dx < x + plot.width(); dx++) for (int dz = z; dz < z + plot.depth(); dz++) {
            if (occupied[dx][dz] || terrain.wet[dx][dz] || paved[dx][dz]) return Integer.MIN_VALUE;
            min = Math.min(min, terrain.ground[dx][dz]);
            max = Math.max(max, terrain.surface[dx][dz]);
        }
        return max - min <= 6 ? max : Integer.MIN_VALUE;
    }

    private void reserve(Plot plot, int floor) {
        plots.add(plot);
        floors.put(plot, floor);
        int x = plot.west() - west, z = plot.north() - north;
        for (int dx = x; dx < x + plot.width(); dx++) for (int dz = z; dz < z + plot.depth(); dz++) {
            occupied[dx][dz] = true;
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
