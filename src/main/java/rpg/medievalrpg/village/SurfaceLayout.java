package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.function.IntPredicate;

import static rpg.medievalrpg.village.ProceduralRooms.Building;
import static rpg.medievalrpg.village.ProceduralRooms.Room;
import static rpg.medievalrpg.village.ProceduralRooms.set;
import static rpg.medievalrpg.village.StarterVillagePlan.Role;

/**
 * A village in the open: the elves' grove, the gnomes' workshops, the orcs' palisaded camp, the beastfolk lodges and, on a mountain top cut
 * flat, the giants' halls. A few winding streets leave a round plaza; houses line them, facing them, with places of the
 * culture in between. The ground is planned with the same map of heights as a cavern ({@link CavernPlan}): around the
 * plaza, the streets and the houses it is graded so that it never steps more than a block. Nothing is touched until the
 * whole village fits.
 */
final class SurfaceLayout {
    private final ServerLevel level;
    private final Culture.Habitat habitat;
    private final VillageStyle style;
    private final CavernLook look;
    private final GroundMap ground;
    private final RandomSource random;
    private final int s;
    private final List<Plot> plots = new ArrayList<>();
    private final List<Place> places = new ArrayList<>();
    /** Where each street meets the country, and the way it leaves. */
    private final List<BlockPos> ends = new ArrayList<>();
    private CavernPlan plan;
    private int plazaRadius;
    private int streetHalf;
    private int plazaCells;
    private int reach;

    private record Plot(Role role, Room room, RaceHouses.Design design, int[] field, int lowest) {}

    private record Place(BlockPos centre, int radius, int kind, Direction road) {}

    SurfaceLayout(ServerLevel level, Culture.Habitat habitat, GroundMap ground, RandomSource random) {
        this.level = level;
        this.habitat = habitat;
        this.style = VillageStyle.of(habitat);
        this.look = CavernLook.of(habitat, random);
        this.ground = ground;
        this.random = random;
        this.s = style.scale();
    }

    /** Plans a village around {@code x, z}; null, with nothing changed, when it does not fit there. */
    Works<ProceduralSettlement.Layout> build(int x, int z, List<Role> roles) {
        boolean big = roles.size() > 20 || s > 1 && roles.size() > 14;
        int radius = s > 1 ? big ? 84 : 60 : big ? 66 : 46;
        plazaRadius = s > 1 ? 9 + random.nextInt(4) : 7 + random.nextInt(3);
        streetHalf = s > 1 ? 2 : 1;
        var summit = habitat == Culture.Habitat.PEAK ? planSummit(x, z) : List.<int[]>of();
        if (summit == null) return reject(x, z, "no summit");
        int y0 = ground.at(x, z);
        if (y0 == GroundMap.WET) return reject(x, z, "wet centre");
        plan = new CavernPlan(x, z, y0, radius + 10, 0, ground::at, random);
        for (int i = 0; i < plan.open.length; i++) {
            plan.open[i] = plan.rock(i) != GroundMap.WET && Math.hypot(plan.x(i) - x, plan.z(i) - z) < radius + 9;
        }
        plan.keepConnected();
        plan.measureWalls();
        String reason = plan(radius, roles);
        if (reason != null) return reject(x, z, reason);

        measure();
        var jobs = new ArrayList<Runnable>(List.of(() -> cutSummit(summit), this::fell, this::prune, this::grade, this::streets, this::plaza));
        var buildings = new ArrayList<Building>();
        for (var plot : plots) jobs.add(() -> buildings.add(raise(plot)));
        for (var place : places) {
            jobs.add(() -> SurfacePlaces.decorate(level, look, habitat, place.kind, place.centre, place.radius, place.road, random));
        }
        jobs.add(this::details);
        if (habitat == Culture.Habitat.CAMP) jobs.add(this::palisade);
        for (var end : ends) jobs.add(() -> arch(end));
        return new Works<>(level, jobs, () -> built(x, y0, z, buildings));
    }

    private ProceduralSettlement.Layout built(int x, int y0, int z, List<Building> buildings) {
        var centre = new BlockPos(x, y0, z);
        var patrol = new ArrayList<BlockPos>();
        for (var direction : Direction.Plane.HORIZONTAL) patrol.add(centre.relative(direction, plazaRadius - 1));
        LogUtils.getLogger().debug("{} village raised: {} buildings, {} places, {} streets", habitat.getSerializedName(),
                buildings.size(), places.size(), ends.size());
        if (DevViews.ENABLED) for (var place : places) DevViews.around(level, place.centre.above(2), 12, 6);
        return new ProceduralSettlement.Layout(centre, centre.relative(Direction.SOUTH, plazaRadius - 2),
                ends.isEmpty() ? centre : ends.getFirst(), reach + 6, 14, 24 + 12 * s, List.copyOf(buildings), patrol);
    }

    // ---- the plan

    private String plan(int radius, List<Role> roles) {
        var disc = disc(plan.cx, plan.cz, plazaRadius + 1);
        plazaCells = (plazaRadius + 1) * (plazaRadius + 1) + plazaRadius + 1;
        if (disc == null) return "no room for the plaza";
        int fill = habitat == Culture.Habitat.PEAK ? 14 : 5;
        for (int i : disc) {
            if (!plan.open[i]) return "wet plaza";
            if (plan.rock(i) - plan.base > 5 || plan.base - plan.rock(i) > fill) return "uneven plaza";
        }
        plan.pin(disc, plan.base);
        disc.forEach(i -> plan.busy[i] = true);
        if (!planStreets(radius)) return "no streets";
        int homes = (int) roles.stream().filter(role -> role == Role.HOME).count();
        int raised = planPlots(roles);
        if (raised < 0) return "only " + plots.size() + " of " + roles.size() + " buildings fit";
        if (raised < Math.max(2, homes / 2)) return "only " + raised + " of " + homes + " homes fit";
        planPlaces(roles.size() > 20 ? 5 : s > 1 ? 3 : 4);
        return null;
    }

    private List<Integer> disc(int x, int z, int radius) {
        var cells = new ArrayList<Integer>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius + radius) continue;
                int i = plan.at(x + dx, z + dz);
                if (i < 0) return null;
                cells.add(i);
            }
        }
        return cells;
    }

    private boolean square(int i) {
        int dx = plan.x(i) - plan.cx, dz = plan.z(i) - plan.cz;
        return dx * dx + dz * dz <= plazaCells;
    }

    /** How steep the natural ground is at a column. */
    private int slope(int i) {
        int most = 0;
        for (int next : plan.around(i)) {
            if (next < 0 || plan.rock(next) == GroundMap.WET) most = Math.max(most, 4);
            else most = Math.max(most, Math.abs(plan.rock(next) - plan.rock(i)));
        }
        return most;
    }

    private double cost(int i) {
        if (plan.road[i]) return 0.35;
        if (!plan.open[i] || plan.busy[i] && !square(i)) return -1;
        int steep = slope(i), off = Math.max(plan.lowest(i) - plan.rock(i), plan.rock(i) - plan.highest(i));
        if (steep > 5 * s) return -1;
        // Winding on purpose: patches of ground that are dearer to cross.
        return 1 + steep * 1.5 + Math.max(0, off) * 0.8 + 1.8 * Math.abs(plan.patch(plan.x(i), plan.z(i), 13));
    }

    /** Streets from the edge to the plaza, each joining those before it, in one of a few arrangements. */
    private boolean planStreets(int radius) {
        double turn = random.nextDouble() * Math.PI * 2;
        int count = 3 + random.nextInt(3);
        // A long village on one road, or a rounder one with more streets.
        boolean longways = random.nextInt(3) == 0;
        for (int k = 0; k < count; k++) {
            double angle = longways ? turn + (k % 2) * Math.PI + (k / 2) * 1.1 : turn + k * Math.PI * 2 / count + (random.nextDouble() - 0.5) * 0.5;
            for (double r = radius; r > plazaRadius + 16; r -= 5) {
                int end = plan.at((int) Math.round(plan.cx + Math.cos(angle) * r), (int) Math.round(plan.cz + Math.sin(angle) * r));
                if (end < 0 || !plan.open[end] || slope(end) > 2) continue;
                boolean near = false;
                for (var other : ends) near |= Math.hypot(other.getX() - plan.x(end), other.getZ() - plan.z(end)) < 22;
                if (near) break;
                var way = plan.way(end, i -> square(i) || plan.road[i], this::cost);
                if (way == null) continue;
                if (!lay(way.reversed(), streetHalf)) continue;
                ends.add(new BlockPos(plan.x(end), plan.lowest(end), plan.z(end)));
                break;
            }
        }
        return ends.size() >= 2;
    }

    /** Fixes the heights along a way, from its settled end outwards, and paves it. */
    private boolean lay(List<Integer> way, int half) {
        for (int i : way) {
            if (!plan.isPinned(i)) plan.pin(List.of(i), Math.clamp(plan.rock(i), plan.lowest(i), plan.highest(i)));
        }
        for (int i : way) {
            for (int dx = -half; dx <= half; dx++) {
                for (int dz = -half; dz <= half; dz++) {
                    if (half > 0 && dx * dx + dz * dz > half * half + 1) continue;
                    int near = plan.at(plan.x(i) + dx, plan.z(i) + dz);
                    if (near >= 0 && plan.open[near] && !plan.busy[near]) plan.road[near] = true;
                }
            }
        }
        return true;
    }

    /** Homes placed, or -1 if a workshop found no place. */
    private int planPlots(List<Role> roles) {
        var away = new int[plan.open.length];
        java.util.Arrays.fill(away, 99);
        var queue = new ArrayDeque<Integer>();
        for (int i = 0; i < away.length; i++) {
            if (!plan.road[i] && !square(i)) continue;
            away[i] = 0;
            queue.add(i);
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            if (away[i] >= 14) continue;
            for (int next : plan.around(i)) {
                if (next < 0 || away[next] <= away[i] + 1) continue;
                away[next] = away[i] + 1;
                queue.add(next);
            }
        }
        var order = new ArrayList<>(roles);
        // Fields keep to the outskirts by themselves, but need the most level ground: the homes would leave them none.
        order.sort(Comparator.comparingInt(role -> role == Role.HOME ? 2 : role == Role.FARM ? 1 : 0));
        int homes = 0;
        for (var role : order) {
            boolean placed = false;
            // A second try with another size and design.
            for (int t = 0; t < 5 && !placed; t++) placed = planPlot(role, away, t >= 2);
            if (!placed && role != Role.HOME) return -1;
            if (placed && role == Role.HOME) homes++;
        }
        return homes;
    }

    private boolean planPlot(Role role, int[] away, boolean small) {
        int width = role == Role.HOME ? (random.nextInt(3) == 0 ? 9 : 7) : role == Role.FARM ? 7
                : role == Role.TOWN_HALL || role == Role.GUILD || role == Role.INN ? (random.nextBoolean() ? 11 : 9) : 9;
        if (style.stature() == VillageStyle.Stature.TALL && width < 9) width += 2;
        if (s > 1) width = role == Role.HOME || role == Role.FARM ? 13 : 15 + random.nextInt(2) * 2;
        if (small) width = s > 1 ? 13 : Math.min(width, 9);
        var design = RaceHouses.pick(habitat, random);
        int depth = Math.max(7, width + (small ? 0 : random.nextInt(5) - 2));
        if (design.round() || design.shape() == RaceHouses.Roof.SPIRE) {
            if (s == 1) width = Math.min(width, 9);
            depth = width;
        }
        double pull = role == Role.HOME ? 0.5 : role == Role.FARM ? -0.3 : 1;
        var doors = new ArrayList<double[]>();
        for (int i = 0; i < away.length; i++) {
            if (!plan.open[i] || plan.busy[i] || away[i] < 2 || away[i] > 9) continue;
            double score = Math.hypot(plan.x(i) - plan.cx, plan.z(i) - plan.cz) * pull + away[i] * 1.5 + slope(i) * 3 + random.nextDouble() * 14;
            doors.add(new double[]{score, i});
        }
        doors.sort(Comparator.comparingDouble(door -> door[0]));
        for (var door : doors) {
            int i = (int) door[1];
            for (var front : Direction.Plane.HORIZONTAL) {
                int ahead = plan.at(plan.x(i) + front.getStepX() * 2, plan.z(i) + front.getStepZ() * 2);
                if (ahead < 0 || !plan.open[ahead] || away[ahead] >= away[i]) continue;
                if (tryPlot(role, design, Room.facing(new BlockPos(plan.x(i), 0, plan.z(i)), front, width, depth))) return true;
            }
        }
        return false;
    }

    private boolean tryPlot(Role role, RaceHouses.Design design, Room room) {
        var cells = new ArrayList<Integer>();
        var heights = new ArrayList<Integer>();
        // Three blocks between houses at least, for their eaves.
        for (int x = room.x0() - 2; x <= room.x1() + 2; x++) {
            for (int z = room.z0() - 2; z <= room.z1() + 2; z++) {
                int i = plan.at(x, z);
                if (i < 0 || !plan.open[i] || plan.busy[i] || plan.road[i]) return false;
                if (x < room.x0() - 1 || x > room.x1() + 1 || z < room.z0() - 1 || z > room.z1() + 1) continue;
                cells.add(i);
                heights.add(plan.rock(i));
            }
        }
        int[] field = null;
        if (role == Role.FARM) {
            for (var side : random.nextBoolean() ? List.of(room.front().getClockWise(), room.front().getCounterClockWise())
                    : List.of(room.front().getCounterClockWise(), room.front().getClockWise())) {
                field = field(room, side);
                var more = new ArrayList<Integer>();
                for (int x = field[0] - 1; x <= field[2] + 1 && field != null; x++) {
                    for (int z = field[1] - 1; z <= field[3] + 1; z++) {
                        int i = plan.at(x, z);
                        if (i < 0 || !plan.open[i] || plan.busy[i] || plan.road[i]) {
                            field = null;
                            break;
                        }
                        more.add(i);
                    }
                    if (field == null) break;
                }
                if (field == null) continue;
                cells.addAll(more);
                more.forEach(i -> heights.add(plan.rock(i)));
                break;
            }
            if (field == null) return false;
        }
        var side = room.front().getClockWise();
        for (int ahead = 1; ahead <= 2; ahead++) {
            for (int k = -streetHalf; k <= streetHalf; k++) {
                var pos = room.door().relative(room.front(), ahead).relative(side, k);
                int i = plan.at(pos.getX(), pos.getZ());
                if (i < 0 || !plan.open[i] || plan.busy[i]) return false;
                if (ahead > 1) cells.add(i);
            }
        }
        int low = cells.stream().mapToInt(plan::lowest).max().orElse(0), high = cells.stream().mapToInt(plan::highest).min().orElse(0);
        if (low > high) return false;
        heights.sort(null);
        int floor = Math.clamp(heights.get(heights.size() / 2), low, high);
        int most = s > 1 ? 14 : 5;
        if (heights.getLast() - floor > most || floor - heights.getFirst() > most) return false;
        cells.forEach(i -> plan.busy[i] = true);
        var start = room.door().relative(room.front(), 2);
        int from = plan.at(start.getX(), start.getZ());
        IntPredicate there = i -> plan.road[i] || square(i);
        var way = plan.way(from, there, this::cost);
        if (way == null || way.size() > 24 * s) {
            cells.forEach(i -> plan.busy[i] = false);
            return false;
        }
        plan.pin(cells, floor);
        lay(way.subList(1, way.size()).reversed(), s > 1 ? 1 : 0);
        for (int ahead = 1; ahead <= 2; ahead++) {
            for (int k = -style.doorWidth() / 2; k <= style.doorWidth() / 2; k++) {
                var pos = room.door().relative(room.front(), ahead).relative(side, k);
                plan.road[plan.at(pos.getX(), pos.getZ())] = true;
            }
        }
        plots.add(new Plot(role, new Room(room.x0(), room.z0(), room.x1(), room.z1(), floor, room.front(), room.door().atY(floor)), design, field,
                Math.min(floor, heights.getFirst())));
        return true;
    }

    static int[] field(Room room, Direction side) {
        int length = 8, across = 6;
        return switch (side) {
            case EAST -> new int[]{room.x1() + 4, room.z0(), room.x1() + 4 + length, room.z0() + across};
            case WEST -> new int[]{room.x0() - 4 - length, room.z0(), room.x0() - 4, room.z0() + across};
            case SOUTH -> new int[]{room.x0(), room.z1() + 4, room.x0() + across, room.z1() + 4 + length};
            default -> new int[]{room.x0(), room.z0() - 4 - length, room.x0() + across, room.z0() - 4};
        };
    }

    private void planPlaces(int count) {
        var kinds = new ArrayList<Integer>();
        for (int kind = 0; kind < SurfacePlaces.KINDS; kind++) kinds.add(kind);
        java.util.Collections.shuffle(kinds, new java.util.Random(random.nextLong()));
        int furthest = plots.stream().mapToInt(plot -> (int) Math.sqrt(plot.room.door().atY(0).distSqr(new BlockPos(plan.cx, 0, plan.cz)))).max().orElse(40);
        int radius = s > 1 ? 7 : 5;
        for (int tries = 0; tries < 4000 && places.size() < count && !kinds.isEmpty(); tries++) {
            int middle = random.nextInt(plan.open.length);
            if (!plan.open[middle] || Math.hypot(plan.x(middle) - plan.cx, plan.z(middle) - plan.cz) > furthest + 4 || slope(middle) > 2) continue;
            var cells = disc(plan.x(middle), plan.z(middle), radius + 1);
            if (cells == null || cells.stream().anyMatch(i -> !plan.open[i] || plan.busy[i] || plan.road[i])) continue;
            int low = cells.stream().mapToInt(plan::lowest).max().orElse(0), high = cells.stream().mapToInt(plan::highest).min().orElse(0);
            if (low > high) continue;
            int floor = Math.clamp(plan.rock(middle), low, high);
            if (cells.stream().anyMatch(i -> Math.abs(plan.rock(i) - floor) > 4 * s)) continue;
            var way = plan.way(middle, i -> plan.road[i] || square(i), this::cost);
            if (way == null || way.size() > 30 * s) continue;
            plan.pin(cells, floor);
            lay(way.stream().filter(i -> !cells.contains(i)).toList().reversed(), 0);
            cells.forEach(i -> plan.busy[i] = true);
            var joins = way.getLast();
            places.add(new Place(new BlockPos(plan.x(middle), floor, plan.z(middle)), radius, kinds.removeFirst(),
                    CavernPlan.towards(plan.x(joins) - plan.x(middle), plan.z(joins) - plan.z(middle))));
        }
    }

    // ---- building it

    private int[] near;

    /** The final heights, the size of the village and how far every column is from what is built. */
    private void measure() {
        near = new int[plan.open.length];
        java.util.Arrays.fill(near, 99);
        double far = 0;
        for (var plot : plots) {
            for (int x : new int[]{plot.room.x0(), plot.room.x1()}) for (int z : new int[]{plot.room.z0(), plot.room.z1()}) {
                far = Math.max(far, Math.hypot(x - plan.cx, z - plan.cz));
            }
            if (plot.field != null) for (int k = 0; k < 4; k += 2) for (int m = 1; m < 4; m += 2) {
                far = Math.max(far, Math.hypot(plot.field[k] - plan.cx, plot.field[m] - plan.cz));
            }
        }
        for (var place : places) far = Math.max(far, Math.hypot(place.centre.getX() - plan.cx, place.centre.getZ() - plan.cz) + place.radius);
        reach = (int) far + 4;
        // Streets end where the village does.
        var queue = new ArrayDeque<Integer>();
        for (int i = 0; i < near.length; i++) {
            if (plan.road[i] && Math.hypot(plan.x(i) - plan.cx, plan.z(i) - plan.cz) > reach + 7) plan.road[i] = false;
            plan.floor[i] = plan.isPinned(i) ? plan.lowest(i) : plan.rock(i) == GroundMap.WET ? GroundMap.WET
                    : Math.max(plan.lowest(i), Math.min(plan.highest(i), plan.rock(i)));
            if (plan.road[i] || plan.busy[i]) {
                near[i] = 0;
                queue.add(i);
            }
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            for (int next : plan.around(i)) {
                if (next < 0 || near[next] <= near[i] + 1) continue;
                near[next] = near[i] + 1;
                queue.add(next);
            }
        }
    }

    /** Whole trees come down where the village goes; the elves keep those that only stand close. */
    private void fell() {
        int clear = habitat == Culture.Habitat.GROVE ? 2 : habitat == Culture.Habitat.LODGE ? 3 : 4;
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < near.length; i++) {
            if (near[i] > clear || !plan.open[i]) continue;
            int x = plan.x(i), z = plan.z(i), g = plan.rock(i);
            for (int y = g; y < g + 34; y++) {
                var state = level.getBlockState(pos.set(x, y, z));
                if (state.isAir()) continue;
                if (state.is(BlockTags.LOGS)) fell(pos.immutable());
                else if (state.is(BlockTags.LEAVES) || state.is(Blocks.VINE) || state.is(Blocks.COCOA) || state.is(Blocks.BEE_NEST)) {
                    set(level, x, y, z, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    private void fell(BlockPos log) {
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var logs = new ArrayList<BlockPos>();
        queue.add(log);
        seen.add(log);
        while (!queue.isEmpty() && logs.size() < 4000) {
            var at = queue.poll();
            logs.add(at);
            for (var next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (!level.getBlockState(next).is(BlockTags.LOGS) || !seen.add(next.immutable())) continue;
                queue.add(next.immutable());
            }
        }
        for (var at : logs) set(level, at, Blocks.AIR.defaultBlockState());
    }

    /** Leaves no trunk holds any more, and the vines that hung from them, go with the trees that were felled. */
    private void prune() {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int i = 0; i < near.length; i++) {
            if (near[i] > 14 || plan.rock(i) == GroundMap.WET) continue;
            low = Math.min(low, plan.rock(i));
            high = Math.max(high, plan.rock(i) + 45);
        }
        var held = new HashSet<BlockPos>();
        var loose = new ArrayList<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        var steps = new java.util.HashMap<BlockPos, Integer>();
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < near.length; i++) {
            if (near[i] > 22) continue;
            int from = plan.rock(i) == GroundMap.WET ? low : plan.rock(i);
            for (int y = from; y < Math.min(high, from + 45); y++) {
                var state = level.getBlockState(pos.set(plan.x(i), y, plan.z(i)));
                if (state.is(BlockTags.LOGS)) {
                    var at = pos.immutable();
                    queue.add(at);
                    steps.put(at, 0);
                } else if (near[i] <= 14 && (state.is(Blocks.VINE) || state.is(BlockTags.LEAVES) && !state.getValue(LeavesBlock.PERSISTENT))) {
                    loose.add(pos.immutable());
                }
            }
        }
        while (!queue.isEmpty()) {
            var at = queue.poll();
            int step = steps.get(at);
            if (step >= 6) continue;
            for (var d : Direction.values()) {
                var next = at.relative(d);
                if (steps.containsKey(next) || !level.getBlockState(next).is(BlockTags.LEAVES)) continue;
                steps.put(next, step + 1);
                held.add(next);
                queue.add(next);
            }
        }
        for (var at : loose) {
            if (!held.contains(at) && !level.getBlockState(at).is(Blocks.VINE)) set(level, at, Blocks.AIR.defaultBlockState());
        }
        // From the top down: a vine needs a block beside it or a vine over it.
        loose.sort(Comparator.comparingInt(at -> -at.getY()));
        for (var at : loose) {
            var state = level.getBlockState(at);
            if (state.is(Blocks.VINE) && !state.canSurvive(level, at)) set(level, at, Blocks.AIR.defaultBlockState());
        }
        // The snow that lay on those trees.
        for (int i = 0; i < near.length; i++) {
            if (near[i] > 14 || plan.rock(i) == GroundMap.WET) continue;
            for (int y = plan.rock(i) + 1; y < plan.rock(i) + 45; y++) {
                if (level.getBlockState(pos.set(plan.x(i), y, plan.z(i))).is(Blocks.SNOW) && level.getBlockState(pos.below()).isAir()) {
                    set(level, pos.immutable(), Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    /** Raises or lowers the ground to the plan, keeping the soil that was on top. */
    private void grade() {
        for (int i = 0; i < near.length; i++) {
            int g = plan.rock(i), y = plan.floor[i];
            if (!plan.open[i] || near[i] > 12) continue;
            int x = plan.x(i), z = plan.z(i);
            if (near[i] == 0) {
                for (int up = y; up < Math.max(g, y) + 3; up++) {
                    if (!level.getBlockState(new BlockPos(x, up, z)).isAir()) set(level, x, up, z, Blocks.AIR.defaultBlockState());
                }
            }
            if (g == y) continue;
            var top = level.getBlockState(new BlockPos(x, g - 1, z));
            if (g > y) {
                for (int up = y; up <= g; up++) set(level, x, up, z, Blocks.AIR.defaultBlockState());
                // Whatever stood on it: two-block plants and snow.
                var over = level.getBlockState(new BlockPos(x, g + 1, z));
                if (!over.isAir() && over.canBeReplaced()) set(level, x, g + 1, z, Blocks.AIR.defaultBlockState());
                set(level, x, y - 1, z, top);
            } else {
                var below = top.is(BlockTags.DIRT) ? Blocks.DIRT.defaultBlockState() : top;
                var over = level.getBlockState(new BlockPos(x, g, z));
                if (!over.isAir()) {
                    set(level, x, g, z, Blocks.AIR.defaultBlockState());
                    if (level.getBlockState(new BlockPos(x, g + 1, z)).canBeReplaced()) set(level, x, g + 1, z, Blocks.AIR.defaultBlockState());
                }
                set(level, x, g - 1, z, below);
                for (int up = g; up < y - 1; up++) set(level, x, up, z, below);
                set(level, x, y - 1, z, top);
            }
        }
    }

    private Block paving(int x, int z) {
        double v = plan.patch(x, z, 9) + (random.nextDouble() - 0.5) * 0.9;
        var road = look.road();
        return road[Math.clamp((int) ((v + 1) / 2 * road.length), 0, road.length - 1)];
    }

    private void streets() {
        var stairs = roadStairs();
        for (int i = 0; i < plan.open.length; i++) {
            if (!plan.road[i]) continue;
            int x = plan.x(i), z = plan.z(i), y = plan.floor[i];
            boolean edge = false;
            int joined = 0;
            Direction up = null;
            for (var d : Direction.Plane.HORIZONTAL) {
                int next = plan.at(x + d.getStepX(), z + d.getStepZ());
                if (next < 0) continue;
                boolean way = plan.road[next] || square(next);
                edge |= !way && !plan.busy[next];
                if (way) joined++;
                if (way && plan.floor[next] == y + 1) up = d;
            }
            // Worn edges, not a ruler's line.
            if (edge && up == null && joined >= 3 && random.nextInt(4) == 0) continue;
            set(level, x, y - 1, z, paving(x, z).defaultBlockState());
            if (!level.getBlockState(new BlockPos(x, y - 2, z)).isSolid()) set(level, x, y - 2, z, style.foundation());
            if (up != null) set(level, x, y, z, stairs.defaultBlockState().setValue(StairBlock.FACING, up));
        }
    }

    private Block roadStairs() {
        return switch (habitat) {
            case GROVE -> look.road()[0] == Blocks.MOSSY_COBBLESTONE ? Blocks.MOSSY_COBBLESTONE_STAIRS : Blocks.POLISHED_DIORITE_STAIRS;
            case CAMP -> Blocks.SPRUCE_STAIRS;
            case LODGE -> Blocks.JUNGLE_STAIRS;
            case WORKSHOP -> look.road()[0] == Blocks.TUFF_BRICKS ? Blocks.TUFF_BRICK_STAIRS : Blocks.BRICK_STAIRS;
            default -> Blocks.COBBLESTONE_STAIRS;
        };
    }

    private void plaza() {
        int pattern = random.nextInt(4), r2 = plazaRadius * plazaRadius + plazaRadius;
        for (int dx = -plazaRadius; dx <= plazaRadius; dx++) {
            for (int dz = -plazaRadius; dz <= plazaRadius; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > r2) continue;
                double d = Math.sqrt(d2);
                boolean mark = switch (pattern) {
                    case 0 -> Math.abs(dx) == Math.abs(dz) || dx == 0 || dz == 0;
                    case 1 -> ((int) Math.round(d)) % 3 == 1;
                    case 2 -> Math.floorMod((int) Math.round(Math.atan2(dz, dx) / Math.PI * 8 + d * 0.7), 4) == 0;
                    default -> Math.floorMod(dx + dz, 4) == 0 && Math.floorMod(dx - dz, 4) == 0;
                };
                var block = d > plazaRadius - 0.6 ? look.plazaRing() : mark ? look.plazaMark() : look.plaza();
                set(level, plan.cx + dx, plan.base - 2, plan.cz + dz, style.foundation());
                set(level, plan.cx + dx, plan.base - 1, plan.cz + dz, block.defaultBlockState());
            }
        }
        var centre = new BlockPos(plan.cx, plan.base, plan.cz);
        SurfacePlaces.centrepiece(level, look, habitat, centre, random);
        lampKind = random.nextInt(3);
        int posts = 6 + random.nextInt(3) * 2;
        for (int k = 0; k < posts; k++) {
            double angle = (k + 0.5) * Math.PI * 2 / posts;
            var at = centre.offset((int) Math.round(Math.cos(angle) * (plazaRadius + 0.2)), 0, (int) Math.round(Math.sin(angle) * (plazaRadius + 0.2)));
            boolean way = false;
            for (int next : plan.around(plan.at(at.getX(), at.getZ()))) way |= next >= 0 && plan.road[next];
            if (!way) SurfacePlaces.lamp(level, look, habitat, at, CavernPlan.towards(-Math.cos(angle), -Math.sin(angle)), lampKind);
        }
    }

    private int lampKind;

    private Building raise(Plot plot) {
        var room = plot.room;
        RaceHouses.house(level, style, plot.design, room, plot.lowest, true, random);
        ProceduralRooms.doorway(level, style, room, true);
        var building = ProceduralRooms.furnish(level, style, plot.role, room, false);
        RaceHouses.decorate(level, habitat, plot.role, room, random);
        if (plot.field == null) return building;
        var crops = ProceduralRooms.field(level, style, look, plot.field, room.y(), random);
        return new Building(plot.role, room, building.station(), building.beds(), crops);
    }

    /** Lamps along the streets, props by the houses, and flowers, shrubs and young trees in what is left. */
    private void details() {
        var lit = new ArrayList<int[]>();
        for (int i = 0; i < near.length; i++) {
            if (!plan.open[i] || near[i] != 1) continue;
            int x = plan.x(i), z = plan.z(i);
            Direction road = null;
            for (var d : Direction.Plane.HORIZONTAL) {
                int next = plan.at(x + d.getStepX(), z + d.getStepZ());
                if (next >= 0 && plan.road[next] && plan.floor[next] == plan.floor[i]) road = d;
            }
            if (road == null || lit.stream().anyMatch(other -> Math.hypot(other[0] - x, other[1] - z) < 11)) continue;
            var pos = new BlockPos(x, plan.floor[i], z);
            if (!free(pos, 5)) continue;
            SurfacePlaces.lamp(level, look, habitat, pos, road, lampKind);
            lit.add(new int[]{x, z});
        }
        for (int i = 0; i < near.length; i++) {
            if (!plan.open[i] || near[i] == 0 || near[i] > 14 || Math.hypot(plan.x(i) - plan.cx, plan.z(i) - plan.cz) > reach) continue;
            var pos = new BlockPos(plan.x(i), plan.floor[i], plan.z(i));
            if (near[i] <= 3 && random.nextInt(26) == 0 && free(pos, 3)) SurfacePlaces.prop(level, habitat, pos, random);
            else if (near[i] >= 5 && random.nextInt(habitat == Culture.Habitat.CAMP ? 260 : 110) == 0 && free(pos, 10)) {
                SurfacePlaces.tree(level, pos, habitat, 5 + random.nextInt(4), false, random);
            } else if (random.nextInt(7) == 0 && plan.patch(pos.getX(), pos.getZ() + 700, 10) > 0.15 && free(pos, 1)) {
                var plant = plant();
                if (plant.canSurvive(level, pos)) set(level, pos, plant);
            }
        }
    }

    private BlockState plant() {
        Block[] plants = switch (habitat) {
            case GROVE -> new Block[]{Blocks.ALLIUM, Blocks.LILY_OF_THE_VALLEY, Blocks.PINK_PETALS, Blocks.WHITE_TULIP, Blocks.CORNFLOWER, Blocks.FERN};
            case CAMP -> new Block[]{Blocks.DEAD_BUSH, Blocks.SHORT_GRASS, Blocks.FERN};
            case LODGE -> new Block[]{Blocks.FERN, Blocks.ORANGE_TULIP, Blocks.MOSS_CARPET, Blocks.DANDELION, Blocks.POPPY};
            case WORKSHOP -> new Block[]{Blocks.SHORT_GRASS, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.SHORT_GRASS, Blocks.OXEYE_DAISY};
            default -> new Block[]{Blocks.FERN, Blocks.SHORT_GRASS, Blocks.AZURE_BLUET};
        };
        return plants[random.nextInt(plants.length)].defaultBlockState();
    }

    private boolean free(BlockPos pos, int high) {
        if (!level.getBlockState(pos.below()).isSolid()) return false;
        for (int h = 0; h < high; h++) {
            var state = level.getBlockState(pos.above(h));
            if (!state.isAir() && (!state.canBeReplaced() || !state.getFluidState().isEmpty())) return false;
        }
        return true;
    }

    /** Where a street crosses the edge of the village. */
    private void arch(BlockPos end) {
        double angle = Math.atan2(end.getZ() - plan.cz, end.getX() - plan.cx);
        int best = -1;
        double nearest = 9e9;
        double ring = reach + 3;
        for (int i = 0; i < plan.open.length; i++) {
            if (!plan.road[i] || !plan.isPinned(i)) continue;
            double r = Math.hypot(plan.x(i) - plan.cx, plan.z(i) - plan.cz);
            if (Math.abs(r - ring) > 1.5) continue;
            double off = Math.abs(net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(plan.z(i) - plan.cz, plan.x(i) - plan.cx) - angle)));
            if (off < nearest) {
                nearest = off;
                best = i;
            }
        }
        if (best < 0) return;
        var at = new BlockPos(plan.x(best), plan.floor[best], plan.z(best));
        SurfacePlaces.arch(level, look, habitat, at, CavernPlan.towards(at.getX() - plan.cx, at.getZ() - plan.cz), streetHalf + 1, random);
    }

    /** The orcs' stakes around the camp, uneven and sharpened, open where the streets leave. */
    private void palisade() {
        double ring = reach + 3;
        for (int i = 0; i < plan.open.length; i++) {
            int x = plan.x(i), z = plan.z(i);
            double r = Math.hypot(x - plan.cx, z - plan.cz) + plan.patch(x, z, 30) * 2;
            if (r < ring - 0.7 || r > ring + 0.7 || plan.rock(i) == GroundMap.WET || near[i] <= 1) continue;
            int y = plan.floor[i], high = 4 + Math.floorMod(x * 31 + z * 17, 3) / 2;
            for (int h = -1; h < high; h++) set(level, x, y + h, z, (h == 1 ? Blocks.SPRUCE_LOG : Blocks.STRIPPED_SPRUCE_LOG).defaultBlockState());
            set(level, x, y + high, z, (random.nextInt(40) == 0 ? Blocks.SKELETON_SKULL : Blocks.SPRUCE_FENCE).defaultBlockState());
        }
        reach = (int) ring + 2;
    }

    // ---- the giants' summit

    /**
     * Plans a level top below the summit's highest point. Only the ground map learns the new heights; the rock is cut
     * once the whole village fits, so a rejected site stays untouched. Returns the columns to cut as {x, z, from, to},
     * or null when there is no summit.
     */
    private List<int[]> planSummit(int x, int z) {
        int top = ground.at(x, z);
        if (top == GroundMap.WET) return null;
        int target = top - 7, radius = 34;
        var cuts = new ArrayList<int[]>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > radius) continue;
                // Terraces towards the rim instead of a cliff.
                int here = target + (d > radius - 10 ? (int) (d - radius + 10) / 3 : 0);
                int g = ground.at(x + dx, z + dz);
                if (g == GroundMap.WET || g <= here) continue;
                cuts.add(new int[]{x + dx, z + dz, here, g + 3});
            }
        }
        for (var cut : cuts) ground.assume(cut[0], cut[1], cut[2]);
        return cuts;
    }

    private void cutSummit(List<int[]> cuts) {
        for (var cut : cuts) {
            var top = level.getBlockState(new BlockPos(cut[0], cut[3] - 4, cut[1]));
            for (int y = cut[2]; y < cut[3]; y++) set(level, cut[0], y, cut[1], Blocks.AIR.defaultBlockState());
            set(level, cut[0], cut[2] - 1, cut[1], top.isSolid() ? top : Blocks.STONE.defaultBlockState());
        }
    }

    private Works<ProceduralSettlement.Layout> reject(int x, int z, String reason) {
        LogUtils.getLogger().debug("{} village rejected at {}, {}: {}", habitat.getSerializedName(), x, z, reason);
        return null;
    }
}
