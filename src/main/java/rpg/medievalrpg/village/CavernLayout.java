package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static rpg.medievalrpg.village.ProceduralRooms.Building;
import static rpg.medievalrpg.village.ProceduralRooms.Room;
import static rpg.medievalrpg.village.ProceduralRooms.set;
import static rpg.medievalrpg.village.StarterVillagePlan.Role;

/**
 * A village in a cavern of its own: a wide natural-looking cave with a round plaza, roads that wind between rock
 * pillars, a river of water or lava with bridges, houses standing on the cave floor, others dug into its walls behind
 * tall fronts, and places worth finding. No two are alike: the outline (one great cave, a chain of them, a rift...),
 * the river, the roads, the stone, the houses and the special places are all drawn at random.
 *
 * <p>Everything is planned on a {@link CavernPlan} first, so a site that does not fit is given up with nothing changed.
 * The way in depends on the culture: a gate and a great stair in a mountain side for dwarves, a tunnel from a mound for
 * goblins, a mine head for gnomes, and for dark elves a stair winding down a shaft and around a pillar into the open cave.
 */
final class CavernLayout {
    private final ServerLevel level;
    private final Culture.Habitat habitat;
    private final VillageStyle style;
    private final GroundMap ground;
    private final RandomSource random;
    private final CavernLook look;
    private CavernPlan plan;
    private List<Plot> plots;
    private List<Place> places;
    private List<int[]> tunnel;
    private Direction outward;
    private BlockPos mouth;
    private BlockPos shaft;
    private int tunnelHalf;
    private int plazaRadius;
    private int entry;
    private boolean lava;
    private int[] walls;

    /** A building to be: {@code dug} into the rock or standing free; {@code field} is a farm's {x0, z0, x1, z1}. */
    private record Plot(Role role, Room room, RaceHouses.Design design, boolean dug, int[] field) {}

    private record Place(BlockPos centre, int radius, int kind, Direction road) {}

    CavernLayout(ServerLevel level, Culture.Habitat habitat, GroundMap ground, RandomSource random) {
        this.level = level;
        this.habitat = habitat;
        this.style = VillageStyle.of(habitat);
        this.ground = ground;
        this.random = random;
        this.look = CavernLook.of(habitat, random);
    }

    /** Radius of the cavern of a village of this size before it grows to fit its buildings. */
    static int radius(ProceduralSettlement.Size size) {
        return size == ProceduralSettlement.Size.STARTER ? 58 : 42;
    }

    /** How much a cavern may grow over {@link #radius} when its village does not fit. */
    private static final double[] GROWTH = {1, 1.1, 1.22, 1.34};

    /**
     * Plans a village whose plaza is around {@code x, z} with its floor at {@code base}. For a hold {@code gate} is where
     * the way in leaves the mountain and {@code out} the way it looks; others look for their own. Null, with nothing
     * changed, if the rock, the way in or the buildings do not fit.
     */
    Works<ProceduralSettlement.Layout> build(int x, int z, int base, int radius, Direction out, BlockPos gate, List<Role> roles) {
        String reason = "";
        boolean planned = false;
        for (double growth : GROWTH) {
            double r = radius * growth;
            int cx = x, cz = z;
            if (gate != null) {
                // The bigger the cavern, the deeper into the mountain.
                int inward = (int) (r * 0.92) + gate.getY() - base + 4;
                cx = gate.getX() - out.getStepX() * inward;
                cz = gate.getZ() - out.getStepZ() * inward;
            }
            reason = plan(cx, cz, base, r, out, gate, roles);
            if (reason == null) {
                planned = true;
                break;
            }
        }
        if (!planned) {
            LogUtils.getLogger().debug("{} village rejected at {}, {}: {}", habitat.getSerializedName(), x, z, reason);
            return null;
        }
        var jobs = new ArrayList<Runnable>(List.of(plan::settle, this::terrain, this::river, this::roads, this::plaza, this::nature));
        var buildings = new ArrayList<Building>();
        for (var plot : plots) jobs.add(() -> buildings.add(raise(plot)));
        for (var place : places) {
            jobs.add(() -> CavernPlaces.decorate(level, style, look, habitat, place.kind, place.centre, place.radius,
                    headroom(place.centre), place.road, random));
        }
        jobs.add(this::lamps);
        jobs.add(shaft != null ? this::spiral : switch (habitat) {
            case HOLD -> this::gatehouse;
            case WORKSHOP -> this::mineHead;
            default -> this::mound;
        });
        return new Works<>(level, jobs, () -> built(base, buildings));
    }

    private ProceduralSettlement.Layout built(int base, List<Building> buildings) {
        var centre = new BlockPos(plan.cx, base, plan.cz);
        int reach = 0;
        for (int i = 0; i < plan.open.length; i++) {
            if (plan.open[i]) reach = Math.max(reach, Math.max(Math.abs(plan.x(i) - plan.cx), Math.abs(plan.z(i) - plan.cz)));
        }
        for (var plot : plots) {
            reach = Math.max(reach, Math.max(Math.abs(plot.room.x0() - plan.cx), Math.abs(plot.room.z0() - plan.cz)));
            reach = Math.max(reach, Math.max(Math.abs(plot.room.x1() - plan.cx), Math.abs(plot.room.z1() - plan.cz)));
        }
        var patrol = new ArrayList<BlockPos>();
        for (var direction : Direction.Plane.HORIZONTAL) patrol.add(centre.relative(direction, plazaRadius - 1));
        var opening = shaft != null ? shaft.relative(Direction.NORTH, 4) : mouth;
        views(centre, opening);
        LogUtils.getLogger().debug("{} village carved: {} open columns, {} lobes, {} dug houses, {} places, {}",
                habitat.getSerializedName(), plan.openCells(), plan.lobes.size(),
                plots.stream().filter(Plot::dug).count(), places.size(), lava ? "lava" : "water");
        return new ProceduralSettlement.Layout(centre, centre.relative(Direction.SOUTH, plazaRadius - 2), opening, reach + 6, 10,
                Math.max(34, opening.getY() - base + 14), List.copyOf(buildings), patrol);
    }

    // ---- the plan

    /** Plans a whole village; null if it fits, else why it does not. */
    private String plan(int cx, int cz, int base, double r, Direction out, BlockPos gate, List<Role> roles) {
        int tallest = switch (habitat) {
            case HOLD -> 21 + random.nextInt(7);
            case WARREN -> 13 + random.nextInt(5);
            case WORKSHOP -> 18 + random.nextInt(7);
            default -> 24 + random.nextInt(8);
        };
        int climb = habitat == Culture.Habitat.CAVERN ? 6 : habitat == Culture.Habitat.WORKSHOP ? 54 : 44;
        plan = new CavernPlan(cx, cz, base, (int) (r * 1.25) + climb, tallest, ground::bed, random);
        plots = new ArrayList<>();
        places = new ArrayList<>();
        tunnel = new ArrayList<>();
        shaft = null;
        mouth = null;
        plan.carve(lobes(cx, cz, r));
        plazaRadius = 6 + random.nextInt(3);
        var disc = disc(cx, cz, plazaRadius + 1);
        if (disc == null || disc.stream().anyMatch(i -> !plan.open[i] || plan.wall[i] < 2)) return "no rock over the plaza";
        plan.pin(disc, base);
        disc.forEach(i -> plan.busy[i] = true);
        if (habitat == Culture.Habitat.CAVERN) {
            if (!planShaft()) return "no place for the shaft";
        } else if (!planTunnel(out, gate)) {
            return "no way in";
        }
        plan.measureWalls();
        planRiver(r);
        if (!planRoads()) return "the way in does not reach the plaza";
        if (!planPlots(roles)) return "only " + plots.size() + " of " + roles.size() + " buildings fit";
        planPlaces(roles.size() > 20 ? 6 : 4);
        return null;
    }

    /** The outline: one of a few arrangements of overlapping lobes. */
    private List<double[]> lobes(int cx, int cz, double r) {
        var lobes = new ArrayList<double[]>();
        double turn = random.nextDouble() * Math.PI * 2;
        switch (random.nextInt(4)) {
            case 0 -> {
                // One great cave with bays.
                lobes.add(new double[]{cx, cz, r * 0.86});
                int bays = 3 + random.nextInt(3);
                for (int i = 0; i < bays; i++) lobe(lobes, cx, cz, turn + i * Math.PI * 2 / bays, r * 0.78, r * (0.3 + random.nextDouble() * 0.14));
            }
            case 1 -> {
                // Two or three caves side by side.
                lobes.add(new double[]{cx, cz, r * 0.68});
                int others = 2 + random.nextInt(2);
                for (int i = 0; i < others; i++) lobe(lobes, cx, cz, turn + i * Math.PI * 2 / others + random.nextDouble() * 0.5, r * 0.74, r * (0.44 + random.nextDouble() * 0.1));
            }
            case 2 -> {
                // A long rift.
                lobes.add(new double[]{cx, cz, r * 0.58});
                for (int sign : new int[]{-1, 1}) {
                    double angle = sign > 0 ? turn : turn + Math.PI, x = cx, z = cz;
                    for (int i = 0; i < 3; i++) {
                        angle += (random.nextDouble() - 0.5) * 0.8;
                        x += Math.cos(angle) * r * 0.36;
                        z += Math.sin(angle) * r * 0.36;
                        lobes.add(new double[]{x, z, r * (0.42 + random.nextDouble() * 0.08)});
                    }
                }
            }
            default -> {
                // Small caves around a middle one.
                lobes.add(new double[]{cx, cz, r * 0.6});
                int petals = 5 + random.nextInt(2);
                for (int i = 0; i < petals; i++) lobe(lobes, cx, cz, turn + i * Math.PI * 2 / petals, r * (0.66 + random.nextDouble() * 0.1), r * (0.33 + random.nextDouble() * 0.1));
            }
        }
        return lobes;
    }

    private static void lobe(List<double[]> lobes, int cx, int cz, double angle, double distance, double radius) {
        lobes.add(new double[]{cx + Math.cos(angle) * distance, cz + Math.sin(angle) * distance, radius});
    }

    /** The columns within {@code radius}, or null if some are off the map. */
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

    /**
     * A tunnel from the edge of the cavern outwards, climbing a block per block until it comes out of the ground (or, for a
     * hold, to the height of its gate and then level). Other cultures try every side.
     */
    private boolean planTunnel(Direction out, BlockPos gate) {
        // Wide enough for the robots of the gnomes.
        tunnelHalf = habitat == Culture.Habitat.HOLD || habitat == Culture.Habitat.WORKSHOP ? 2 : 1;
        var sides = new ArrayList<Direction>();
        if (out != null) sides.add(out);
        else Direction.Plane.HORIZONTAL.forEach(sides::add);
        java.util.Collections.shuffle(sides, new java.util.Random(random.nextLong()));
        for (var side : sides) {
            for (int shift : gate != null ? new int[]{0} : new int[]{0, 9, -9}) {
                var rows = tunnelRows(side, shift, gate);
                if (rows == null) continue;
                outward = side;
                tunnel = rows;
                var across = side.getClockWise();
                var last = rows.getLast();
                mouth = new BlockPos(last[0], last[2], last[1]);
                for (var row : rows) {
                    var cells = new ArrayList<Integer>();
                    for (int s = -tunnelHalf - 2; s <= tunnelHalf + 2; s++) {
                        int i = plan.at(row[0] + across.getStepX() * s, row[1] + across.getStepZ() * s);
                        if (i < 0) continue;
                        if (Math.abs(s) > tunnelHalf) {
                            // Rock on both sides while it climbs, so nobody falls out of it.
                            if (row[2] > plan.base + 1) plan.open[i] = false;
                            continue;
                        }
                        cells.add(i);
                        plan.open[i] = true;
                        plan.busy[i] = true;
                        plan.road[i] = true;
                        plan.wanted[i] = row[2] + (tunnelHalf > 1 ? 8 : 5);
                    }
                    plan.pin(cells, row[2]);
                }
                plan.keepConnected();
                entry = plan.at(rows.getFirst()[0], rows.getFirst()[1]);
                return plan.open[entry] && plan.open[plan.at(last[0], last[1])];
            }
        }
        return false;
    }

    /** Rows of a tunnel, from inside the cavern to the open: {x, z, height}; null if it never comes out well. */
    private List<int[]> tunnelRows(Direction side, int shift, BlockPos gate) {
        int sx = plan.cx + side.getClockWise().getStepX() * shift, sz = plan.cz + side.getClockWise().getStepZ() * shift;
        int edge = 0;
        for (int t = 0; plan.at(sx + side.getStepX() * t, sz + side.getStepZ() * t) >= 0; t++) {
            if (plan.isOpen(sx + side.getStepX() * t, sz + side.getStepZ() * t)) edge = t;
        }
        if (edge < plazaRadius + 6) return null;
        var rows = new ArrayList<int[]>();
        int highest = gate == null ? Integer.MAX_VALUE : gate.getY();
        for (int t = edge - 3; ; t++) {
            int x = sx + side.getStepX() * t, z = sz + side.getStepZ() * t;
            if (plan.at(x + side.getStepX() * 3, z + side.getStepZ() * 3) < 0) return null;
            int y = Math.min(highest, plan.base + Math.max(0, t - edge));
            int surface = plan.rock(plan.at(x, z));
            if (surface == GroundMap.WET) return null;
            rows.add(new int[]{x, z, Math.max(plan.base, y)});
            if (surface <= y) {
                // Out in the open: not under water, and not at the bottom of a hole.
                if (ground.at(x, z) == GroundMap.WET) return null;
                int ahead = ground.at(x + side.getStepX() * 4, z + side.getStepZ() * 4);
                if (ahead == GroundMap.WET || ahead > y + 2 || t - edge < 8) return null;
                return rows;
            }
        }
    }

    /** The dark elves' stair: a round shaft from the surface into the cavern, near the plaza. */
    private boolean planShaft() {
        var spots = new ArrayList<Integer>();
        for (int i = 0; i < plan.open.length; i++) {
            if (!plan.open[i] || plan.wall[i] < 7) continue;
            double away = Math.hypot(plan.x(i) - plan.cx, plan.z(i) - plan.cz);
            if (away > plazaRadius + 7 && away < plazaRadius + 20) spots.add(i);
        }
        java.util.Collections.shuffle(spots, new java.util.Random(random.nextLong()));
        for (int spot : spots) {
            int x = plan.x(spot), z = plan.z(spot);
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    int g = ground.at(x + dx, z + dz);
                    if (g == GroundMap.WET) high = Integer.MAX_VALUE;
                    else {
                        low = Math.min(low, g);
                        high = Math.max(high, g);
                    }
                }
            }
            if (high == Integer.MAX_VALUE || high - low > 4) continue;
            var cells = new ArrayList<Integer>();
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) cells.add(plan.at(x + dx, z + dz));
            if (cells.stream().anyMatch(i -> !plan.open[i] || plan.busy[i])) continue;
            plan.pin(cells, plan.base);
            cells.forEach(i -> plan.busy[i] = true);
            shaft = new BlockPos(x, (low + high + 1) / 2, z);
            entry = plan.at(x + 5, z);
            cells.forEach(i -> plan.road[i] = Math.max(Math.abs(plan.x(i) - x), Math.abs(plan.z(i) - z)) >= 4);
            return true;
        }
        return false;
    }

    /** A river across the cavern beside the plaza, and maybe a pond in one of the lobes. */
    private void planRiver(double r) {
        // The gnomes settle where there is lava to heat their boilers.
        boolean furnace = habitat == Culture.Habitat.WORKSHOP;
        lava = furnace || habitat == Culture.Habitat.HOLD && random.nextInt(5) < 3;
        double angle = random.nextDouble() * Math.PI, nx = Math.cos(angle), nz = Math.sin(angle);
        double offset = (plazaRadius + 7 + random.nextInt(6)) * (random.nextBoolean() ? 1 : -1);
        double breadth = 1.8 + random.nextDouble() * 1.6;
        boolean river = furnace || random.nextInt(6) > 0;
        var ponds = new ArrayList<double[]>();
        for (var lobe : plan.lobes) {
            if (ponds.size() < 2 && Math.hypot(lobe[0] - plan.cx, lobe[1] - plan.cz) > plazaRadius + 12 && random.nextInt(furnace ? 2 : 4) == 0) {
                ponds.add(new double[]{lobe[0], lobe[1], 4 + random.nextDouble() * 3});
            }
        }
        var wet = new ArrayList<Integer>();
        var depth = new int[plan.open.length];
        for (int i = 0; i < plan.open.length; i++) {
            if (!plan.open[i]) continue;
            int x = plan.x(i), z = plan.z(i);
            double bend = plan.patch(x, z, 26) * 6;
            double inside = river ? breadth - Math.abs((x - plan.cx) * nx + (z - plan.cz) * nz - offset + bend) : -1;
            for (var pond : ponds) {
                inside = Math.max(inside, pond[2] * (1 + 0.25 * plan.patch(x, z, 7)) - Math.hypot(x - pond[0], z - pond[1]));
            }
            if (inside <= 0) continue;
            boolean clear = true;
            for (int dx = -2; dx <= 2 && clear; dx++) {
                for (int dz = -2; dz <= 2 && clear; dz++) {
                    int near = plan.at(x + dx, z + dz);
                    clear = near >= 0 && !plan.busy[near] && plan.allows(near, plan.base);
                }
            }
            if (!clear) continue;
            wet.add(i);
            depth[i] = inside > 1.6 ? 3 : inside > 0.8 ? 2 : 1;
        }
        var shore = new ArrayList<Integer>();
        for (int i : wet) {
            plan.fluid[i] = depth[i];
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) shore.add(plan.at(plan.x(i) + dx, plan.z(i) + dz));
        }
        plan.pin(shore, plan.base);
    }

    /** Roads from the way in, every lobe and a few far corners to the plaza, each joining those before it. */
    private boolean planRoads() {
        // The whole disc reserved for the plaza, rim included.
        int plaza = (plazaRadius + 1) * (plazaRadius + 1) + plazaRadius + 1;
        java.util.function.IntPredicate there = i -> {
            int dx = plan.x(i) - plan.cx, dz = plan.z(i) - plan.cz;
            return dx * dx + dz * dz <= plaza;
        };
        java.util.function.IntToDoubleFunction cost = i -> !plan.open[i] || plan.busy[i] && !plan.road[i] && !there.test(i) ? -1
                : plan.road[i] ? 0.4 : plan.fluid[i] > 0 ? 7 : plan.roughness(i);
        var first = plan.way(entry, there, cost);
        if (first == null) return false;
        pave(first, 1);
        var ends = new ArrayList<Integer>();
        for (var lobe : plan.lobes) ends.add(plan.at((int) lobe[0], (int) lobe[1]));
        for (int tries = 0; tries < 400 && ends.size() < plan.lobes.size() + 5; tries++) {
            int i = random.nextInt(plan.open.length);
            if (plan.open[i] && plan.wall[i] >= 6 && ends.stream().noneMatch(e -> e >= 0
                    && Math.hypot(plan.x(e) - plan.x(i), plan.z(e) - plan.z(i)) < 14)) ends.add(i);
        }
        for (int end : ends) {
            if (end < 0 || !plan.open[end] || plan.fluid[end] > 0 || plan.busy[end]) continue;
            var way = plan.way(end, i -> plan.road[i] && i != end || there.test(i), cost);
            if (way != null && way.size() > 3) pave(way, 1);
        }
        return true;
    }

    private void pave(List<Integer> way, int half) {
        for (int i : way) {
            for (int dx = -half; dx <= half; dx++) {
                for (int dz = -half; dz <= half; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > half + (half > 0 ? 1 : 0)) continue;
                    int near = plan.at(plan.x(i) + dx, plan.z(i) + dz);
                    if (near >= 0 && plan.open[near] && !plan.busy[near]) plan.road[near] = true;
                }
            }
        }
    }

    private boolean planPlots(List<Role> roles) {
        // How far every column is from a road, so that houses line them.
        var away = new int[plan.open.length];
        java.util.Arrays.fill(away, 99);
        var queue = new java.util.ArrayDeque<Integer>();
        for (int i = 0; i < away.length; i++) {
            int dx = plan.x(i) - plan.cx, dz = plan.z(i) - plan.cz;
            if (plan.road[i] || dx * dx + dz * dz <= plazaRadius * plazaRadius) {
                away[i] = 0;
                queue.add(i);
            }
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            if (away[i] >= 12) continue;
            for (int next : plan.around(i)) {
                if (next < 0 || away[next] <= away[i] + 1) continue;
                away[next] = away[i] + 1;
                queue.add(next);
            }
        }
        var order = new ArrayList<>(roles);
        // The big ones first, near the plaza; then farms, which need the most level ground; homes fill the rest.
        order.sort(Comparator.comparingInt(role -> role == Role.HOME ? 2 : role == Role.FARM ? 1 : 0));
        int digging = switch (habitat) {
            case HOLD -> 45;
            case WARREN, WORKSHOP -> 30;
            default -> 18;
        };
        long civic = roles.stream().filter(role -> role != Role.HOME).count(), homes = roles.size() - civic;
        int raised = 0;
        for (var role : order) {
            boolean dug = role != Role.FARM && random.nextInt(100) < digging;
            if (!planPlot(role, dug, away) && (role == Role.FARM || !planPlot(role, !dug, away))) {
                if (role != Role.HOME) return false;
                continue;
            }
            if (role == Role.HOME) raised++;
        }
        return plots.size() - raised == civic && raised >= Math.max(3, homes * 2 / 3);
    }

    private boolean planPlot(Role role, boolean dug, int[] away) {
        int width = role == Role.HOME ? (random.nextInt(4) == 0 ? 9 : 7) : role == Role.FARM ? 7
                : role == Role.TOWN_HALL || role == Role.GUILD || role == Role.INN ? (random.nextBoolean() ? 11 : 9) : 9;
        int depth = Math.max(7, width + random.nextInt(3) - 1);
        var design = RaceHouses.pick(habitat, random);
        if (design.round() || design.shape() == RaceHouses.Roof.SPIRE) {
            width = Math.min(width, 9);
            depth = width;
        }
        double pull = role == Role.HOME ? 0.35 : 1;
        var doors = new ArrayList<double[]>();
        for (int i = 0; i < away.length; i++) {
            boolean fits = dug ? !plan.open[i] && !plan.busy[i] && away[i] <= 11 : plan.open[i] && !plan.busy[i] && away[i] >= 2 && away[i] <= 8;
            if (!fits) continue;
            double score = Math.hypot(plan.x(i) - plan.cx, plan.z(i) - plan.cz) * pull + away[i] * 1.5 + random.nextDouble() * 14;
            doors.add(new double[]{score, i});
        }
        doors.sort(Comparator.comparingDouble(door -> door[0]));
        for (var door : doors) {
            int i = (int) door[1];
            for (var front : Direction.Plane.HORIZONTAL) {
                int ahead = plan.at(plan.x(i) + front.getStepX() * 2, plan.z(i) + front.getStepZ() * 2);
                if (ahead < 0 || !plan.open[ahead] || away[ahead] >= away[i] && !dug) continue;
                if (tryPlot(role, dug, design, Room.facing(new BlockPos(plan.x(i), 0, plan.z(i)), front, width, depth))) return true;
            }
        }
        return false;
    }

    /** How high a dug house's front stands over its ceiling. */
    private static final int RISE = 5;

    private boolean tryPlot(Role role, boolean dug, RaceHouses.Design design, Room room) {
        int tall = dug ? style.height() + RISE : RaceHouses.tall(style, design, RaceHouses.width(room), RaceHouses.depth(room));
        int[] field = null;
        var cells = new ArrayList<Integer>();
        int bottom = plan.base + 8;
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
            for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                int i = plan.at(x, z);
                if (i < 0 || plan.busy[i] || plan.road[i] || plan.fluid[i] > 0) return false;
                // Lava sets fire to the wood near it.
                if (habitat == Culture.Habitat.WORKSHOP && nearFluid(x, z, 3)) return false;
                boolean before = switch (room.front()) {
                    case NORTH -> z < room.z0();
                    case SOUTH -> z > room.z1();
                    case WEST -> x < room.x0();
                    default -> x > room.x1();
                };
                if (dug && before) continue;
                if (plan.open[i] == dug) return false;
                if (plan.rock(i) < bottom + (dug ? style.height() : 6) + CavernPlan.COVER) return false;
                cells.add(i);
            }
        }
        if (role == Role.FARM) {
            field = field(room);
            if (field == null) return false;
            for (int x = field[0] - 1; x <= field[2] + 1; x++) {
                for (int z = field[1] - 1; z <= field[3] + 1; z++) {
                    int i = plan.at(x, z);
                    if (i < 0 || !plan.open[i] || plan.busy[i] || plan.road[i] || plan.fluid[i] > 0) return false;
                    cells.add(i);
                }
            }
        }
        // Level ground before the door: for a dug house, along its whole front, opened if need be.
        var yard = new ArrayList<Integer>();
        var side = room.front().getClockWise();
        int half = dug ? RaceHouses.width(room) / 2 : 1;
        for (int ahead = 1; ahead <= 3; ahead++) {
            for (int s = -half; s <= half; s++) {
                var pos = room.door().relative(room.front(), ahead).relative(side, s);
                int i = plan.at(pos.getX(), pos.getZ());
                if (i < 0 || plan.busy[i] || plan.fluid[i] > 0) return false;
                if (!plan.open[i] && (!dug || plan.rock(i) < bottom + tall + CavernPlan.COVER)) {
                    if (dug && ahead == 3) continue;
                    return false;
                }
                yard.add(i);
            }
        }
        int low = Integer.MIN_VALUE, high = Integer.MAX_VALUE;
        for (var group : List.of(cells, yard)) {
            for (int i : group) {
                low = Math.max(low, plan.lowest(i));
                high = Math.min(high, plan.highest(i));
            }
        }
        if (low > high) return false;
        int door = plan.at(room.door().getX(), room.door().getZ());
        int floor = Math.max(low, Math.min(high, plan.desired(door)));
        if (floor < plan.base || floor > bottom) return false;
        if (!dug) for (int i : cells) if (plan.rock(i) < floor + tall + 2 + CavernPlan.COVER) return false;
        // A way from the door to a road that does not cross the plot.
        var opened = new ArrayList<Integer>();
        for (int i : yard) {
            if (!plan.open[i]) {
                plan.open[i] = true;
                opened.add(i);
            }
        }
        cells.forEach(i -> plan.busy[i] = true);
        var start = room.door().relative(room.front(), 2);
        int from = plan.at(start.getX(), start.getZ());
        // The whole disc reserved for the plaza, rim included.
        int plaza = (plazaRadius + 1) * (plazaRadius + 1) + plazaRadius + 1;
        var way = plan.way(from, i -> {
            int dx = plan.x(i) - plan.cx, dz = plan.z(i) - plan.cz;
            return plan.road[i] || dx * dx + dz * dz <= plaza;
        }, i -> {
            int dx = plan.x(i) - plan.cx, dz = plan.z(i) - plan.cz;
            boolean square = dx * dx + dz * dz <= plaza;
            return !plan.open[i] || plan.busy[i] && !plan.road[i] && !square || plan.fluid[i] > 0 ? -1 : 1;
        });
        if (way == null || way.size() > 26) {
            opened.forEach(i -> plan.open[i] = false);
            cells.forEach(i -> plan.busy[i] = false);
            return false;
        }
        var level = new ArrayList<>(cells);
        level.addAll(yard);
        plan.pin(level, floor);
        pave(way, 0);
        for (int ahead = 1; ahead <= 2; ahead++) {
            for (int s = -style.doorWidth() / 2; s <= style.doorWidth() / 2; s++) {
                var pos = room.door().relative(room.front(), ahead).relative(side, s);
                plan.road[plan.at(pos.getX(), pos.getZ())] = true;
            }
        }
        if (dug) yard.forEach(i -> plan.wanted[i] = Math.max(plan.wanted[i], floor + tall + 1));
        else cells.forEach(i -> plan.wanted[i] = floor + tall + 2);
        // Nothing grows in the yard.
        yard.forEach(i -> plan.busy[i] |= !plan.road[i]);
        plots.add(new Plot(role, new Room(room.x0(), room.z0(), room.x1(), room.z1(), floor, room.front(), room.door().atY(floor)),
                design, dug, field));
        return true;
    }

    /** A field beside a farm, on whichever side is free; null if neither is on the map. */
    private int[] field(Room room) {
        var side = random.nextBoolean() ? room.front().getClockWise() : room.front().getCounterClockWise();
        int gap = RaceHouses.width(room) + 3;
        var a = new BlockPos(room.x0(), 0, room.z0()).relative(side, gap);
        int longer = 8;
        return side.getAxis() == Direction.Axis.X
                ? side == Direction.EAST ? new int[]{room.x1() + 3, room.z0(), room.x1() + 3 + longer, room.z0() + 6}
                : new int[]{room.x0() - 3 - longer, room.z0(), room.x0() - 3, room.z0() + 6}
                : side == Direction.SOUTH ? new int[]{room.x0(), room.z1() + 3, room.x0() + 6, room.z1() + 3 + longer}
                : new int[]{room.x0(), a.getZ() >= 0 ? room.z0() - 3 - longer : room.z0() - 3 - longer, room.x0() + 6, room.z0() - 3};
    }

    /** Special places in what level ground is left, each of another kind, with a path to a road. */
    private void planPlaces(int count) {
        var kinds = new ArrayList<Integer>();
        for (int kind = 0; kind < CavernPlaces.KINDS; kind++) kinds.add(kind);
        java.util.Collections.shuffle(kinds, new java.util.Random(random.nextLong()));
        for (int tries = 0; tries < 3000 && places.size() < count && !kinds.isEmpty(); tries++) {
            int radius = tries < 1500 ? 5 : 4;
            int middle = random.nextInt(plan.open.length);
            if (!plan.open[middle] || plan.wall[middle] < radius + 1) continue;
            var cells = disc(plan.x(middle), plan.z(middle), radius);
            if (cells == null || cells.stream().anyMatch(i -> !plan.open[i] || plan.busy[i] || plan.road[i] || plan.fluid[i] > 0)) continue;
            int low = cells.stream().mapToInt(plan::lowest).max().orElse(0), high = cells.stream().mapToInt(plan::highest).min().orElse(0);
            int floor = Math.max(low, Math.min(high, plan.desired(middle)));
            if (low > high || floor < plan.base) continue;
            var way = plan.way(middle, i -> plan.road[i], i -> !plan.open[i] || plan.busy[i] && !plan.road[i] || plan.fluid[i] > 0 ? -1 : 1);
            if (way == null || way.size() > 30) continue;
            plan.pin(cells, floor);
            pave(way.stream().filter(i -> !cells.contains(i)).toList(), 0);
            cells.forEach(i -> plan.busy[i] = true);
            var joins = way.getLast();
            places.add(new Place(new BlockPos(plan.x(middle), floor, plan.z(middle)), radius, kinds.removeFirst(),
                    CavernPlan.towards(plan.x(joins) - plan.x(middle), plan.z(joins) - plan.z(middle))));
        }
    }

    // ---- building it

    /** How far from the middle the noise has to be for a vein: the higher, the fewer. */
    private static final double VEIN = 0.72;

    private Block rockAt(int x, int y, int z) {
        if (habitat == Culture.Habitat.WORKSHOP) {
            // Whole veins, not loose stones: they are the reason to live here.
            double vein = plan.patch(x + y * 2 + 700, z - y * 2, 7);
            if (Math.abs(vein) > VEIN && random.nextInt(4) > 0) {
                if (vein > 0) return y < 0 ? Blocks.DEEPSLATE_COAL_ORE : Blocks.COAL_ORE;
                return y < 0 ? Blocks.DEEPSLATE_COPPER_ORE : Blocks.COPPER_ORE;
            }
        }
        if (random.nextInt(60) == 0) return look.speck()[random.nextInt(look.speck().length)];
        double v = plan.patch(x + y * 3, z - y * 2, 11) + (random.nextDouble() - 0.5) * 0.35;
        return pick(look.rock(), v);
    }

    private static Block pick(Block[] blocks, double noise) {
        return blocks[Math.clamp((int) ((noise + 1) / 2 * blocks.length), 0, blocks.length - 1)];
    }

    private boolean bare(int i) {
        return i >= 0 && plan.open[i] && !plan.busy[i] && !plan.road[i] && plan.fluid[i] == 0;
    }

    /** Lines and hollows the cavern: a shell of rock everywhere, so caves, water and lava outside stay outside. */
    private void terrain() {
        int n = plan.open.length;
        walls = new int[n * 2];
        for (int i = 0; i < n; i++) {
            walls[i * 2] = Integer.MAX_VALUE;
            walls[i * 2 + 1] = Integer.MIN_VALUE;
        }
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            if (!plan.open[i]) continue;
            int x = plan.x(i), z = plan.z(i), floor = plan.floor[i], ceiling = plan.ceiling[i];
            int bed = floor - 1 - plan.fluid[i], deep = bed, high = ceiling;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int near = plan.at(x + dx, z + dz);
                    if (near < 0) continue;
                    if (plan.open[near]) {
                        deep = Math.min(deep, plan.floor[near] - 1 - plan.fluid[near]);
                        high = Math.max(high, plan.ceiling[near]);
                    } else {
                        walls[near * 2] = Math.min(walls[near * 2], bed - 1);
                        walls[near * 2 + 1] = Math.max(walls[near * 2 + 1], ceiling + 1);
                    }
                }
            }
            for (int y = deep - 1; y < bed; y++) set(level, x, y, z, rockAt(x, y, z).defaultBlockState());
            double patch = plan.patch(x, z, 15) + (random.nextDouble() - 0.5) * 0.3;
            var soil = plan.wall[i] <= 1 ? rockAt(x, bed, z) : pick(look.soil(), patch);
            if (plan.fluid[i] > 0) soil = lava ? Blocks.MAGMA_BLOCK : random.nextInt(3) == 0 ? Blocks.CLAY : Blocks.GRAVEL;
            set(level, x, bed, z, soil.defaultBlockState());
            for (int y = floor; y < ceiling; y++) {
                if (!level.getBlockState(pos.set(x, y, z)).isAir()) set(level, x, y, z, Blocks.AIR.defaultBlockState());
            }
            for (int y = ceiling; y <= high; y++) set(level, x, y, z, rockAt(x, y, z).defaultBlockState());
        }
        for (int i = 0; i < n; i++) {
            for (int y = walls[i * 2]; y <= walls[i * 2 + 1]; y++) {
                set(level, plan.x(i), y, plan.z(i), rockAt(plan.x(i), y, plan.z(i)).defaultBlockState());
            }
        }
    }

    private void river() {
        var fluid = (lava ? Blocks.LAVA : Blocks.WATER).defaultBlockState();
        int falls = 0;
        for (int i = 0; i < plan.open.length; i++) {
            if (plan.fluid[i] == 0) continue;
            int x = plan.x(i), z = plan.z(i), y = plan.floor[i];
            for (int d = 1; d <= plan.fluid[i]; d++) set(level, x, y - d, z, fluid);
            if (plan.wall[i] == 1 && !plan.road[i] && falls < 7 && random.nextInt(falls > 0 ? 2 : 4) == 0) {
                // It pours in from a crack in the ceiling, by the wall. The spring is closed in, so it only falls.
                int top = plan.ceiling[i];
                for (var d : Direction.Plane.HORIZONTAL) {
                    if (level.getBlockState(new BlockPos(x, top, z).relative(d)).isAir()) {
                        set(level, new BlockPos(x, top, z).relative(d), rockAt(x, top, z).defaultBlockState());
                    }
                }
                set(level, x, top + 1, z, rockAt(x, top, z).defaultBlockState());
                set(level, x, top, z, fluid);
                for (int down = y; down < top; down++) set(level, x, down, z, fluid.setValue(LiquidBlock.LEVEL, 8));
                falls++;
            } else if (!lava && !plan.road[i] && plan.wall[i] > 1 && random.nextInt(9) == 0) {
                if (random.nextBoolean()) set(level, x, y, z, Blocks.LILY_PAD.defaultBlockState());
            }
        }
    }

    private Block roadStairs() {
        var first = look.road()[0];
        if (first == Blocks.POLISHED_TUFF) return Blocks.TUFF_BRICK_STAIRS;
        if (first == Blocks.DEEPSLATE_BRICKS) return Blocks.DEEPSLATE_BRICK_STAIRS;
        if (first == Blocks.STONE_BRICKS) return Blocks.STONE_BRICK_STAIRS;
        if (first == Blocks.BRICKS) return Blocks.BRICK_STAIRS;
        if (first == Blocks.TUFF_BRICKS) return Blocks.TUFF_BRICK_STAIRS;
        if (first == Blocks.DIRT_PATH || first == Blocks.OAK_PLANKS) return Blocks.OAK_STAIRS;
        if (first == Blocks.MUD_BRICKS) return Blocks.MUD_BRICK_STAIRS;
        if (first == Blocks.DEEPSLATE_TILES) return Blocks.DEEPSLATE_TILE_STAIRS;
        return Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS;
    }

    /** Paving, a step wherever a road climbs, and bridges with rails over the river. */
    private void roads() {
        for (int i = 0; i < plan.open.length; i++) {
            if (!plan.open[i]) continue;
            int x = plan.x(i), z = plan.z(i), y = plan.floor[i];
            boolean beside = false, higher = false;
            Direction up = null;
            for (var d : Direction.Plane.HORIZONTAL) {
                int near = plan.at(x + d.getStepX(), z + d.getStepZ());
                if (near < 0 || !plan.open[near] || !plan.road[near]) continue;
                beside = true;
                if (plan.floor[near] == y + 1 && !higher) {
                    higher = true;
                    up = d;
                }
            }
            if (plan.road[i]) {
                if (plan.fluid[i] > 0) {
                    set(level, x, y - 1, z, look.deck().defaultBlockState());
                    // Piers under the deck.
                    if (Math.floorMod(x + z, 5) == 0) for (int d = 2; d <= plan.fluid[i]; d++) set(level, x, y - d, z, look.deck().defaultBlockState());
                    continue;
                }
                set(level, x, y - 1, z, look.road()[random.nextInt(look.road().length)].defaultBlockState());
                if (up != null) set(level, x, y, z, roadStairs().defaultBlockState().setValue(StairBlock.FACING, up));
            } else if (plan.fluid[i] > 0 && beside) {
                set(level, x, y - 1, z, look.deck().defaultBlockState());
                set(level, x, y, z, look.rail().defaultBlockState());
                if (Math.floorMod(x * 3 + z, 4) == 0) set(level, x, y + 1, z, look.lantern().defaultBlockState());
            } else if (lava && plan.fluid[i] == 0 && !plan.busy[i] && nearFluid(x, z, 1)) {
                // A curb, so nobody walks into the lava.
                set(level, x, y, z, look.rail().defaultBlockState());
            }
        }
    }

    private boolean nearFluid(int x, int z, int reach) {
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                int near = plan.at(x + dx, z + dz);
                if (near >= 0 && plan.open[near] && plan.fluid[near] > 0) return true;
            }
        }
        return false;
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
                set(level, plan.cx + dx, plan.base - 1, plan.cz + dz, block.defaultBlockState());
            }
        }
        var centre = new BlockPos(plan.cx, plan.base, plan.cz);
        CavernPlaces.centrepiece(level, look, habitat, centre, headroom(centre), random);
        // Lamp posts around it.
        int posts = 6 + random.nextInt(3) * 2;
        for (int i = 0; i < posts; i++) {
            double angle = (i + 0.5) * Math.PI * 2 / posts;
            var at = centre.offset((int) Math.round(Math.cos(angle) * (plazaRadius + 0.2)), 0, (int) Math.round(Math.sin(angle) * (plazaRadius + 0.2)));
            int cell = plan.at(at.getX(), at.getZ());
            boolean way = false;
            for (int next : plan.around(cell)) way |= next >= 0 && plan.road[next];
            if (!way) lampPost(at);
        }
    }

    private void lampPost(BlockPos at) {
        if (!level.getBlockState(at).isAir() || !level.getBlockState(at.below()).isSolid()) return;
        set(level, at, look.post().defaultBlockState());
        set(level, at.above(), look.rail().defaultBlockState());
        set(level, at.above(2), look.rail().defaultBlockState());
        set(level, at.above(3), (dim() ? look.glow() : look.lantern()).defaultBlockState());
    }

    /** Soul lanterns light half as far, so where they are used every other lamp is a glowing stone. */
    private boolean dim() {
        return look.lantern() == Blocks.SOUL_LANTERN && random.nextInt(5) < 3;
    }

    private int headroom(BlockPos at) {
        int i = plan.at(at.getX(), at.getZ());
        return plan.ceiling[i] - at.getY();
    }

    /** Pillars, stalactites, stalagmites and what grows on the bare ground and the ceiling. */
    private void nature() {
        int n = plan.open.length;
        // Pillars from floor to ceiling, natural ones or, in a hold, squared by masons.
        int pillars = 3 + random.nextInt(4), made = 0;
        for (int tries = 0; tries < 900 && made < pillars; tries++) {
            int i = random.nextInt(n);
            int r = 2 + random.nextInt(2);
            if (!plan.open[i] || plan.wall[i] < 6) continue;
            var cells = disc(plan.x(i), plan.z(i), r);
            if (cells == null || !cells.stream().allMatch(this::bare)) continue;
            pillar(i, r, cells);
            made++;
        }
        for (int i = 0; i < n; i++) {
            if (!plan.open[i]) continue;
            int x = plan.x(i), z = plan.z(i), y = plan.floor[i], top = plan.ceiling[i];
            if (plan.wanted[i] == 0 && !inShaft(x, z)) {
                if (random.nextInt(75) == 0 && top - y > 8) stalactite(x, z, top, Math.min(8, (top - y) / 2));
                else if (random.nextInt(14) == 0) hanging(x, z, y, top);
            }
            if (!bare(i) || !level.getBlockState(new BlockPos(x, y, z)).isAir()) continue;
            if (random.nextInt(110) == 0 && plan.wall[i] <= 6) stalagmite(x, z);
            else growth(i, x, y, z);
        }
        // Lamps on long chains, spread over the whole ceiling.
        for (int gx = -plan.half + 4; gx < plan.half; gx += 8) {
            for (int gz = -plan.half + 4; gz < plan.half; gz += 8) {
                int x = plan.cx + gx + random.nextInt(5) - 2, z = plan.cz + gz + random.nextInt(5) - 2, i = plan.at(x, z);
                if (i < 0 || !plan.open[i] || plan.wanted[i] > 0 || inShaft(x, z)) continue;
                int top = plan.ceiling[i], y = plan.floor[i] + 5 + random.nextInt(4);
                if (top - plan.floor[i] < 8 || y >= top - 1) continue;
                boolean free = true;
                for (int up = y; up < top; up++) free &= level.getBlockState(new BlockPos(x, up, z)).isAir();
                if (!free) continue;
                for (int up = y + 1; up < top; up++) set(level, x, up, z, Blocks.CHAIN.defaultBlockState());
                set(level, x, y, z, dim() ? look.glow().defaultBlockState() : RaceHouses.hangingLantern(look.lantern()));
            }
        }
    }

    private boolean inShaft(int x, int z) {
        return shaft != null && Math.max(Math.abs(x - shaft.getX()), Math.abs(z - shaft.getZ())) <= 7;
    }

    private void pillar(int middle, int r, List<Integer> cells) {
        int x = plan.x(middle), z = plan.z(middle), y0 = plan.floor[middle], y1 = plan.ceiling[middle];
        boolean masonry = habitat == Culture.Habitat.HOLD && random.nextInt(3) > 0;
        for (int i : cells) {
            int dx = plan.x(i) - x, dz = plan.z(i) - z;
            int across = Math.max(Math.abs(dx), Math.abs(dz));
            for (int y = plan.floor[i]; y < plan.ceiling[i]; y++) {
                if (masonry) {
                    boolean foot = y < y0 + 2, head = y >= y1 - 2;
                    if (across > (foot || head ? 2 : 1)) continue;
                    boolean band = (y - y0) % 5 == 4;
                    set(level, plan.x(i), y, plan.z(i), (foot || head ? look.plazaRing() : band && across == 1 && Math.abs(dx) + Math.abs(dz) == 1
                            ? look.glow() : look.post()).defaultBlockState());
                } else {
                    double t = Math.abs((y - y0) / (double) Math.max(1, y1 - y0) - 0.5) * 2;
                    if (Math.hypot(dx, dz) <= r * (0.45 + 0.6 * t * t) + random.nextDouble() * 0.3) {
                        set(level, plan.x(i), y, plan.z(i), rockAt(plan.x(i), y, plan.z(i)).defaultBlockState());
                    }
                }
            }
            plan.busy[i] = true;
        }
    }

    private void stalactite(int x, int z, int top, int length) {
        length = 3 + random.nextInt(Math.max(1, length - 2));
        double wide = 0.7 + length * 0.28;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int i = plan.at(x + dx, z + dz);
                if (i < 0 || !plan.open[i] || plan.wanted[i] > 0) continue;
                double d = Math.hypot(dx, dz);
                int reach = (int) Math.round(length * (1 - d / wide) + random.nextDouble() * 0.7);
                if (reach <= 0) continue;
                int y = plan.ceiling[i] - 1, low = Math.max(top - reach, plan.floor[i] + 5);
                for (; y >= low; y--) set(level, x + dx, y, z + dz, rockAt(x + dx, y, z + dz).defaultBlockState());
                if (random.nextBoolean() && level.getBlockState(new BlockPos(x + dx, y, z + dz)).isAir()
                        && level.getBlockState(new BlockPos(x + dx, y + 1, z + dz)).isSolid()) {
                    set(level, x + dx, y, z + dz, Blocks.POINTED_DRIPSTONE.defaultBlockState()
                            .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN));
                }
            }
        }
    }

    private void stalagmite(int x, int z) {
        int height = 2 + random.nextInt(4);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int i = plan.at(x + dx, z + dz);
                if (!bare(i)) continue;
                int up = (int) Math.round(height * (1 - Math.hypot(dx, dz) / (0.8 + height * 0.35)));
                int y = plan.floor[i];
                for (int k = 0; k < up && y + k < plan.ceiling[i]; k++) set(level, x + dx, y + k, z + dz, rockAt(x + dx, y + k, z + dz).defaultBlockState());
            }
        }
    }

    /** Something small hanging from the ceiling at {@code top}. */
    private void hanging(int x, int z, int y, int top) {
        var pos = new BlockPos(x, top - 1, z);
        if (!level.getBlockState(pos).isAir() || top - y < 6) return;
        switch (habitat) {
            case WARREN -> {
                int kind = random.nextInt(5);
                if (kind == 0) {
                    set(level, pos.above(), look.glow().defaultBlockState());
                } else if (kind <= 2) {
                    set(level, pos.above(), Blocks.ROOTED_DIRT.defaultBlockState());
                    set(level, pos, Blocks.HANGING_ROOTS.defaultBlockState());
                } else {
                    set(level, pos.above(), Blocks.MOSS_BLOCK.defaultBlockState());
                    int length = 1 + random.nextInt(Math.max(1, Math.min(6, top - y - 5)));
                    for (int k = 0; k < length; k++) {
                        set(level, pos.below(k), (k == length - 1 ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState()
                                .setValue(net.minecraft.world.level.block.CaveVines.BERRIES, random.nextInt(3) == 0));
                    }
                }
            }
            case CAVERN -> {
                int kind = random.nextInt(5);
                if (kind <= 1) {
                    set(level, pos.above(), Blocks.AMETHYST_BLOCK.defaultBlockState());
                    set(level, pos, Blocks.AMETHYST_CLUSTER.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.AmethystClusterBlock.FACING, Direction.DOWN));
                } else if (kind == 2) {
                    set(level, pos.above(), look.glow().defaultBlockState());
                } else {
                    set(level, pos, Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN));
                }
            }
            default -> {
                if (random.nextInt(5) == 0) set(level, pos.above(), look.glow().defaultBlockState());
                else set(level, pos, Blocks.POINTED_DRIPSTONE.defaultBlockState().setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN));
            }
        }
    }

    /** What grows or lies on the bare ground, thicker in some patches than in others. */
    private void growth(int i, int x, int y, int z) {
        var pos = new BlockPos(x, y, z);
        double lush = plan.patch(x + 900, z, 12);
        boolean big = plan.wall[i] >= 3 && plan.wanted[i] == 0 && random.nextInt(lush > 0.1 ? 40 : 170) == 0 && !nearRoad(x, z);
        switch (habitat) {
            case WARREN -> {
                if (big) {
                    CavernPlaces.mushroom(level, pos, Math.min(headroom(pos) - 2, 3 + random.nextInt(5)), random);
                } else if (random.nextInt(lush > 0 ? 4 : 11) == 0) {
                    Block[] plants = {Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM, Blocks.FERN, Blocks.MOSS_CARPET, Blocks.BROWN_MUSHROOM, Blocks.AZALEA};
                    set(level, pos, plants[random.nextInt(plants.length)].defaultBlockState());
                }
            }
            case CAVERN -> {
                boolean warped = look.soil()[0] != Blocks.CRIMSON_NYLIUM;
                if (big) {
                    CavernPlaces.fungus(level, pos, Math.min(headroom(pos) - 2, 4 + random.nextInt(7)), warped, random);
                } else if (random.nextInt(lush > 0 ? 5 : 13) == 0) {
                    int kind = random.nextInt(6);
                    if (kind == 0) {
                        set(level, pos, Blocks.AMETHYST_CLUSTER.defaultBlockState());
                    } else {
                        set(level, pos.below(), (warped ? Blocks.WARPED_NYLIUM : Blocks.CRIMSON_NYLIUM).defaultBlockState());
                        set(level, pos, (kind <= 2 ? warped ? Blocks.WARPED_ROOTS : Blocks.CRIMSON_ROOTS
                                : kind == 3 ? warped ? Blocks.WARPED_FUNGUS : Blocks.CRIMSON_FUNGUS : Blocks.NETHER_SPROUTS).defaultBlockState());
                    }
                }
            }
            default -> {
                if (big && habitat == Culture.Habitat.WORKSHOP && random.nextInt(3) == 0) CavernPlaces.vent(level, pos, random);
                else if (big) CavernPlaces.outcrop(level, look, pos, random);
                else if (random.nextInt(lush > 0 ? 9 : 24) == 0) {
                    int kind = random.nextInt(5);
                    if (kind == 0) set(level, pos, look.rock()[random.nextInt(look.rock().length)].defaultBlockState());
                    else if (kind <= 2) set(level, pos, Blocks.POINTED_DRIPSTONE.defaultBlockState());
                    else set(level, pos, (kind == 3 ? Blocks.BROWN_MUSHROOM : Blocks.COBBLESTONE_SLAB).defaultBlockState());
                }
            }
        }
    }

    /** Big things keep off the roads and the yards. */
    private boolean nearRoad(int x, int z) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int near = plan.at(x + dx, z + dz);
                if (near >= 0 && (plan.road[near] || plan.busy[near])) return true;
            }
        }
        return false;
    }

    private Building raise(Plot plot) {
        var room = plot.room;
        if (plot.dug) RaceHouses.facade(level, style, plot.design, room, RISE, random);
        else RaceHouses.house(level, style, plot.design, room, room.y() - 2, false, random);
        ProceduralRooms.doorway(level, style, room, true);
        var building = ProceduralRooms.furnish(level, style, plot.role, room, true);
        RaceHouses.decorate(level, habitat, plot.role, room, random);
        if (plot.field == null) return building;
        var crops = ProceduralRooms.field(level, style, look, plot.field, room.y(), random);
        return new Building(plot.role, room, building.station(), building.beds(), crops);
    }

    /** Lamp posts beside the roads. */
    private void lamps() {
        var lit = new ArrayList<int[]>();
        for (int i = 0; i < plan.open.length; i++) {
            if (!bare(i) || plan.wall[i] < 2) continue;
            int x = plan.x(i), z = plan.z(i);
            boolean beside = false;
            for (int next : plan.around(i)) beside |= next >= 0 && plan.road[next] && plan.floor[next] == plan.floor[i];
            if (!beside || lit.stream().anyMatch(other -> Math.hypot(other[0] - x, other[1] - z) < 8)) continue;
            var pos = new BlockPos(x, plan.floor[i], z);
            var there = level.getBlockState(pos);
            if (there.canBeReplaced()) set(level, pos, Blocks.AIR.defaultBlockState());
            if (!level.getBlockState(pos).isAir()) continue;
            lampPost(pos);
            lit.add(new int[]{x, z});
        }
        // Lights set into the foot of the walls, so the far ends of the cavern are not lost in the dark.
        for (int i = 0; i < plan.open.length; i++) {
            if (!plan.open[i] || plan.wall[i] != 1 || plan.floor[i] > plan.base + 9) continue;
            int x = plan.x(i), z = plan.z(i);
            if (lit.stream().anyMatch(other -> Math.hypot(other[0] - x, other[1] - z) < 7)) continue;
            for (int next : plan.around(i)) {
                if (next < 0 || plan.open[next] || plan.busy[next]) continue;
                var at = new BlockPos(plan.x(next), plan.floor[i] + 1 + random.nextInt(3), plan.z(next));
                set(level, at, look.glow().defaultBlockState());
                if (random.nextBoolean()) set(level, at.above(), look.glow().defaultBlockState());
                lit.add(new int[]{x, z});
                break;
            }
        }
    }

    // ---- the ways in

    private BlockPos fromMouth(int out, int across) {
        return mouth.relative(outward, out).relative(outward.getClockWise(), across);
    }

    /** Clears the ground before the mouth and leads down from it to the land around. */
    private void forecourt(int half, int length) {
        for (int out = 0; out <= length + 10; out++) {
            int drop = Math.max(0, out - length);
            boolean landed = true;
            for (int s = -half; s <= half; s++) {
                var at = fromMouth(out, s).below(drop);
                int g = ground.at(at.getX(), at.getZ());
                if (g == GroundMap.WET) continue;
                if (g < at.getY()) landed = false;
                for (int y = Math.min(g, at.getY() - 1); y < at.getY(); y++) set(level, at.atY(y), look.rock()[0].defaultBlockState());
                RaceHouses.clearColumn(level, at.getX(), at.getZ(), at.getY());
                for (int up = 0; up < 9; up++) {
                    if (!level.getBlockState(at.above(up)).isAir()) set(level, at.above(up), Blocks.AIR.defaultBlockState());
                }
                set(level, at.below(), look.road()[random.nextInt(look.road().length)].defaultBlockState());
                if (drop > 0) set(level, at, roadStairs().defaultBlockState().setValue(StairBlock.FACING, outward.getOpposite()));
            }
            if (out >= length && landed) break;
        }
    }

    /** The dwarves' gate: a tall stepped front of dressed stone in the mountain, two guardians and fires before it. */
    private void gatehouse() {
        forecourt(4, 6);
        var post = look.post().defaultBlockState();
        var wall = look.road()[0].defaultBlockState();
        int half = 8, tall = 13;
        // Solid from the front back into the slope, around the tunnel.
        for (int back = 0; back <= 9; back++) {
            for (int s = -half; s <= half; s++) {
                int top = tall - Math.max(0, Math.abs(s) - 3);
                var at = fromMouth(-back, s);
                int g = ground.bed(at.getX(), at.getZ());
                for (int up = -3; up < top; up++) {
                    boolean way = Math.abs(s) <= tunnelHalf && up >= 0 && up < 7;
                    if (way && back > 0) continue;
                    var pos = at.above(up);
                    if (back > 0 && pos.getY() < g && !level.getBlockState(pos).canBeReplaced()) continue;
                    // The arch of the doorway.
                    boolean open = way && !(up == 6 && Math.abs(s) >= 1) && !(up == 5 && Math.abs(s) == 2);
                    if (open) {
                        set(level, pos, Blocks.AIR.defaultBlockState());
                        continue;
                    }
                    boolean rib = Math.abs(s) == 3 || Math.abs(s) == 6 || up == top - 1;
                    set(level, pos, rib ? post : (random.nextInt(4) == 0 ? look.road()[random.nextInt(look.road().length)] : wall.getBlock()).defaultBlockState());
                }
            }
        }
        // Pilasters, a cornice, a crown of light and banners on the front.
        for (int s = -half; s <= half; s++) {
            int top = tall - Math.max(0, Math.abs(s) - 3);
            if (Math.abs(s) == 3 || Math.abs(s) == 6) for (int up = 0; up < top - 1; up++) set(level, fromMouth(1, s).above(up), post);
            set(level, fromMouth(1, s).above(top - 1), roadStairs().defaultBlockState().setValue(StairBlock.FACING, outward.getOpposite())
                    .setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
        }
        for (int s = -1; s <= 1; s++) set(level, fromMouth(0, s).above(9), look.glow().defaultBlockState());
        set(level, fromMouth(0, 0).above(10), look.glow().defaultBlockState());
        set(level, fromMouth(0, 0).above(8), look.plazaMark().defaultBlockState());
        for (int s : new int[]{-5, -4, 4, 5}) {
            set(level, fromMouth(1, s).above(6), RaceHouses.banner(habitat, random)
                    .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, outward));
        }
        for (int sign : new int[]{-1, 1}) {
            CavernPlaces.guardian(level, look, stand(fromMouth(5, sign * 6)), outward);
            var fire = fromMouth(3, sign * 4);
            set(level, fire, post);
            set(level, fire.above(), post);
            set(level, fire.above(2), Blocks.CAMPFIRE.defaultBlockState());
        }
        hallOfTheStair();
    }

    /** The ground at the column of {@code pos}, or its own height over water. */
    private BlockPos stand(BlockPos pos) {
        int g = ground.at(pos.getX(), pos.getZ());
        return g == GroundMap.WET || g > pos.getY() ? pos : pos.atY(g);
    }

    /** Lamps and ribs along the tunnel, or props of wood in a warren. */
    private void hallOfTheStair() {
        var across = outward.getClockWise();
        for (int k = 4; k < tunnel.size() - 2; k++) {
            if (k % 5 != 0) continue;
            var row = tunnel.get(k);
            int height = level(row);
            for (int s = -tunnelHalf; s <= tunnelHalf; s++) {
                var at = new BlockPos(row[0], row[2], row[1]).relative(across, s);
                var top = at.above(height - 1);
                if (tunnelHalf > 1) {
                    if (Math.abs(s) == tunnelHalf) {
                        for (int up = 0; up < height; up++) set(level, at.relative(across, s > 0 ? 1 : -1).above(up), look.post().defaultBlockState());
                        set(level, at.relative(across, s > 0 ? 1 : -1).above(3), look.glow().defaultBlockState());
                    }
                    if (s == 0 && level.getBlockState(top).isAir()) {
                        set(level, top, Blocks.CHAIN.defaultBlockState());
                        set(level, top.below(), RaceHouses.hangingLantern(look.lantern()));
                    }
                } else {
                    if (s != 0) for (int up = 0; up < height - 1; up++) set(level, at.relative(across, s).above(up), look.post().defaultBlockState());
                    set(level, top, Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, across.getAxis()));
                    if (s == 0) set(level, top.below(), RaceHouses.hangingLantern(look.lantern()));
                }
            }
        }
    }

    /** Free height of a tunnel row. */
    private int level(int[] row) {
        int i = plan.at(row[0], row[1]);
        return plan.ceiling[i] - plan.floor[i];
    }

    /** A mound {@code tall} blocks high over the end of the tunnel; {@code skin} covers it, told whether the tunnel runs below. */
    private void hump(double tall, double breadth, Block fill, java.util.function.BiFunction<BlockPos, Boolean, Block> skin, Block... plants) {
        var middle = fromMouth(-5, 0);
        for (int dx = -11; dx <= 11; dx++) {
            for (int dz = -11; dz <= 11; dz++) {
                int ahead = dx * outward.getStepX() + dz * outward.getStepZ();
                if (ahead > 5) continue;
                double d = Math.hypot(dx, dz);
                int top = mouth.getY() + (int) Math.round(tall - d * d / breadth + plan.patch(dx, dz, 5) * 0.7);
                int x = middle.getX() + dx, z = middle.getZ() + dz, g = ground.bed(x, z), cell = plan.at(x, z);
                if (g == GroundMap.WET) continue;
                boolean way = cell >= 0 && plan.open[cell];
                var cover = skin.apply(new BlockPos(x, g - 1, z), way);
                RaceHouses.clearColumn(level, x, z, Math.max(g, mouth.getY()));
                for (int y = g; y < top; y++) {
                    if (way && y < plan.ceiling[cell]) continue;
                    set(level, x, y, z, (y == top - 1 ? cover : fill).defaultBlockState());
                }
                if (plants.length > 0 && top > g && random.nextInt(6) == 0 && level.getBlockState(new BlockPos(x, top, z)).isAir()) {
                    set(level, x, top, z, plants[random.nextInt(plants.length)].defaultBlockState());
                }
            }
        }
    }

    /**
     * The gnomes' door: a mine. A brick portal in a rise of the ground, wide enough for a robot, with the winding tower on
     * top, rails coming out and the waste of the diggings beside them. Over the town, the chimneys of its boilers.
     */
    private void mineHead() {
        forecourt(3, 5);
        hump(9.5, 13, look.rock()[0], (at, way) -> {
            // The same ground as around it, but sand would fall into the tunnel.
            var block = level.getBlockState(at).getBlock();
            if (way && block == Blocks.RED_SAND) return Blocks.RED_SANDSTONE;
            if (way && block == Blocks.SAND) return Blocks.SANDSTONE;
            return level.getBlockState(at).isSolid() && !(way && block instanceof net.minecraft.world.level.block.FallingBlock) ? block : look.rock()[0];
        });
        int half = tunnelHalf + 3;
        for (int back = 0; back <= 1; back++) {
            for (int s = -half; s <= half; s++) {
                int top = 8 - Math.max(0, Math.abs(s) - 3);
                for (int up = -2; up < top; up++) {
                    var pos = fromMouth(-back, s).above(up);
                    if (Math.abs(s) <= tunnelHalf && up >= 0 && up < 5) {
                        set(level, pos, Blocks.AIR.defaultBlockState());
                        continue;
                    }
                    boolean frame = Math.abs(s) == tunnelHalf + 1 && up < 6 || up == 5 && Math.abs(s) <= tunnelHalf;
                    var state = (frame ? Blocks.STRIPPED_DARK_OAK_LOG : up == top - 1 ? look.plazaRing() : Blocks.BRICKS).defaultBlockState();
                    if (frame && up == 5) state = state.setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, outward.getClockWise().getAxis());
                    set(level, pos, state);
                }
            }
        }
        for (int s : new int[]{-2, 2}) set(level, fromMouth(1, s).above(4), RaceHouses.hangingLantern(look.lantern()));
        for (int s : new int[]{-2, 2}) set(level, fromMouth(1, s).above(5), Blocks.DARK_OAK_SLAB.defaultBlockState());
        for (int s : new int[]{-4, 4}) {
            set(level, fromMouth(1, s).above(4), RaceHouses.banner(habitat, random)
                    .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, outward));
        }
        windingTower(fromMouth(-4, 0));
        for (int out = 1; out <= 5; out++) {
            set(level, fromMouth(out, 0), Blocks.RAIL.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.RAIL_SHAPE,
                    outward.getAxis() == Direction.Axis.X ? net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST
                            : net.minecraft.world.level.block.state.properties.RailShape.NORTH_SOUTH));
        }
        // What came out of the ground.
        var heap = stand(fromMouth(5, 8));
        Block[] waste = {Blocks.GRAVEL, look.rock()[0], Blocks.COBBLED_DEEPSLATE, look.rock()[1]};
        CavernPlaces.ring(level, heap, 0, 3.2, pos -> {
            var foot = stand(pos);
            int high = Math.max(1, (int) Math.round(3.4 - Math.sqrt(pos.distSqr(heap)) + random.nextDouble() * 0.7));
            for (int up = 0; up < high; up++) set(level, foot.above(up), waste[random.nextInt(waste.length)].defaultBlockState());
        });
        CavernPlaces.barrel(level, stand(fromMouth(4, -6)), habitat, "store", random);
        chimneys();
        hallOfTheStair();
    }

    /** Four legs leaning in over the portal and the wheel that hauls the cage. */
    private void windingTower(BlockPos middle) {
        int foot = mouth.getY() + 7, high = 7;
        var side = outward.getClockWise();
        for (int up = 0; up <= high; up++) {
            int spread = up < 3 ? 2 : 1;
            for (int a : new int[]{-spread, spread}) for (int b : new int[]{-spread, spread}) {
                set(level, middle.relative(outward, a).relative(side, b).atY(foot + up), Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
            }
            if (up != 3 && up != high) continue;
            CavernPlaces.ring(level, middle.atY(foot + up), 0.5, 1.1, pos -> set(level, pos, Blocks.DARK_OAK_PLANKS.defaultBlockState()));
        }
        var hub = middle.atY(foot + high + 3);
        for (int a = -2; a <= 2; a++) for (int up = -2; up <= 2; up++) {
            double d = Math.hypot(a, up);
            if (d > 2.4 || d > 0.5 && d < 1.7 && a != 0 && up != 0) continue;
            set(level, hub.relative(outward, a).above(up), (d > 1.7 ? Blocks.POLISHED_DEEPSLATE : d < 0.5 ? look.glow() : Blocks.DARK_OAK_FENCE).defaultBlockState());
        }
        for (int up = 1; up < high; up++) {
            var pos = middle.atY(foot + up);
            if (level.getBlockState(pos).isAir()) set(level, pos, Blocks.CHAIN.defaultBlockState());
        }
    }

    /** Smoking stacks on the ground above the cavern: with the mine head, all that shows of the town from outside. */
    private void chimneys() {
        var built = new ArrayList<BlockPos>();
        for (int tries = 0; tries < 400 && built.size() < 6; tries++) {
            int i = random.nextInt(plan.open.length);
            if (!plan.open[i] || plan.wall[i] < 4) continue;
            int x = plan.x(i), z = plan.z(i), g = ground.at(x, z);
            if (g == GroundMap.WET || g != ground.bed(x, z) || g < plan.ceiling[i] + 2) continue;
            var foot = new BlockPos(x, g, z);
            if (foot.closerThan(mouth.atY(g), 20) || built.stream().anyMatch(other -> other.atY(g).closerThan(foot, 16))) continue;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                RaceHouses.clearColumn(level, x + dx, z + dz, g);
                for (int y = g - 2; y < g + 2; y++) {
                    set(level, x + dx, y, z + dz, (y == g + 1 && dx != 0 && dz != 0 ? look.rail() : look.plazaRing()).defaultBlockState());
                }
            }
            RaceHouses.stack(level, foot, plan.ceiling[i], g + 6 + random.nextInt(4));
            built.add(foot);
        }
    }

    /** The goblins' door: a grassy mound with a round doorway, a crooked chimney and toadstools. */
    private void mound() {
        forecourt(1, 3);
        var middle = fromMouth(-5, 0);
        hump(8.5, 13, Blocks.DIRT, (at, way) -> Blocks.GRASS_BLOCK, Blocks.SHORT_GRASS, Blocks.RED_MUSHROOM, Blocks.FERN, Blocks.DANDELION, Blocks.POPPY);
        // A round frame of logs set in a stone face.
        for (int s = -4; s <= 4; s++) {
            for (int up = -1; up <= 7; up++) {
                double d = Math.hypot(s, up - 1.7);
                if (d > 4.6 || s == 0 && up < 0) continue;
                var pos = fromMouth(0, s).above(up);
                boolean hole = Math.abs(s) <= 1 && up >= 0 && up <= 3 || s == 0 && up == 4;
                if (hole) set(level, pos, Blocks.AIR.defaultBlockState());
                else if (Math.abs(s) <= 2 && up >= -1 && up <= 5) {
                    var axis = up >= 4 || up < 0 ? outward.getClockWise().getAxis() : Direction.Axis.Y;
                    set(level, pos, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, axis));
                } else set(level, pos, (random.nextInt(3) == 0 ? Blocks.COBBLESTONE : Blocks.MOSSY_COBBLESTONE).defaultBlockState());
            }
        }
        for (int s : new int[]{-3, 3}) {
            var at = stand(fromMouth(2, s));
            set(level, at, Blocks.OAK_FENCE.defaultBlockState());
            set(level, at.above(), Blocks.OAK_FENCE.defaultBlockState());
            set(level, at.above(2), Blocks.LANTERN.defaultBlockState());
        }
        // Smoke from the kitchens below.
        var chimney = middle.relative(outward.getClockWise(), 3).above(6);
        for (int up = 0; up < 5; up++) set(level, chimney.above(up).relative(outward, up > 2 ? 1 : 0), Blocks.MUD_BRICKS.defaultBlockState());
        set(level, chimney.above(5).relative(outward), Blocks.CAMPFIRE.defaultBlockState());
        CavernPlaces.mushroom(level, stand(fromMouth(3, 6)), 4, random);
        hallOfTheStair();
    }

    /**
     * A stair two wide winding down around a pillar, a turn every sixteen blocks: between walls through the rock, then in
     * the open with a rail, down to the cavern floor. A ring of old columns stands around its mouth.
     */
    private void spiral() {
        int top = shaft.getY(), base = plan.base, x0 = shaft.getX(), z0 = shaft.getZ();
        var stair = roadStairs().defaultBlockState();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int ring = Math.max(Math.abs(dx), Math.abs(dz)), x = x0 + dx, z = z0 + dz;
                int ceiling = plan.ceiling[plan.at(x, z)];
                if (ring <= 1) {
                    for (int y = base; y < top + 3; y++) {
                        boolean band = Math.floorMod(y, 6) == 0 && dx * dz == 0 && ring == 1;
                        set(level, x, y, z, (band ? look.glow() : look.post()).defaultBlockState());
                    }
                    continue;
                }
                if (ring == 4) {
                    for (int y = ceiling; y < top; y++) set(level, x, y, z, rockAt(x, y, z).defaultBlockState());
                } else {
                    for (int y = ceiling; y < top + 5; y++) set(level, x, y, z, Blocks.AIR.defaultBlockState());
                }
                // Which of the sixteen steps of a turn this column belongs to.
                int step = step(dx, dz, ring);
                var up = climb(dx, dz, ring);
                for (int y = top - 1 - step; y >= base; y -= 16) {
                    if (ring < 4) {
                        set(level, x, y, z, stair.setValue(StairBlock.FACING, up));
                        if (y - 1 >= base) set(level, x, y - 1, z, stair.setValue(StairBlock.FACING, up.getOpposite())
                                .setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
                    } else if (y < ceiling - 1 && y > base) {
                        set(level, x, y, z, look.deck().defaultBlockState());
                        set(level, x, y + 1, z, look.rail().defaultBlockState());
                        if (step % 4 == 0) set(level, x, y + 2, z, look.lantern().defaultBlockState());
                    }
                }
            }
        }
        for (int y = base + 20; y < top - 4; y += 7) {
            var d = Direction.from2DDataValue(y / 7);
            if (y > plan.ceiling[plan.at(x0 + d.getStepX() * 4, z0 + d.getStepZ() * 4)]) set(level, shaft.relative(d, 4).atY(y), look.glow().defaultBlockState());
        }
        // The ring on the surface.
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 8.3 || Math.max(Math.abs(dx), Math.abs(dz)) < 4) continue;
                int x = x0 + dx, z = z0 + dz, g = ground.at(x, z);
                if (g == GroundMap.WET) continue;
                RaceHouses.clearColumn(level, x, z, top);
                for (int y = top; y < Math.max(g, top) + 4; y++) set(level, x, y, z, Blocks.AIR.defaultBlockState());
                for (int y = Math.min(g, top - 1); y < top; y++) set(level, x, y, z, look.rock()[0].defaultBlockState());
                boolean gap = dz < 0 && Math.abs(dx) <= 1;
                if (random.nextInt(6) > 0) set(level, x, top - 1, z, (d > 7.3 ? look.plazaRing() : look.road()[random.nextInt(look.road().length)]).defaultBlockState());
                if (Math.max(Math.abs(dx), Math.abs(dz)) == 4 && !gap) set(level, x, top, z, look.rail().defaultBlockState());
            }
        }
        for (int i = 0; i < 8; i++) {
            double angle = (i + 0.5) * Math.PI / 4;
            var at = new BlockPos(x0 + (int) Math.round(Math.cos(angle) * 7), top, z0 + (int) Math.round(Math.sin(angle) * 7));
            int height = 3 + random.nextInt(4);
            for (int up = 0; up < height; up++) set(level, at.above(up), look.post().defaultBlockState());
            set(level, at.above(height), height > 4 ? look.lantern().defaultBlockState() : Blocks.AMETHYST_CLUSTER.defaultBlockState());
            if (height <= 4) set(level, at.above(height - 1), Blocks.AMETHYST_BLOCK.defaultBlockState());
        }
        set(level, shaft.above(3), Blocks.AMETHYST_BLOCK.defaultBlockState());
        set(level, shaft.above(4), Blocks.AMETHYST_CLUSTER.defaultBlockState());
    }

    /** Position of a column of a square ring along its perimeter, clockwise from the north, in sixteenths. */
    private static int step(int dx, int dz, int ring) {
        double along;
        if (dz == -ring && dx < ring) along = dx + ring;
        else if (dx == ring && dz < ring) along = ring * 2 + dz + ring;
        else if (dz == ring && dx > -ring) along = ring * 4 + ring - dx;
        else along = ring * 6 + ring - dz;
        // The first step is in the middle of the north side, where the surface ring is open.
        return Math.floorMod((int) Math.floor((along - ring) / (ring * 8.0) * 16 + 0.001), 16);
    }

    /** The way up along a square ring walked clockwise downwards. */
    private static Direction climb(int dx, int dz, int ring) {
        if (dz == -ring && dx > -ring) return Direction.WEST;
        if (dx == ring) return Direction.NORTH;
        if (dz == ring) return Direction.EAST;
        return Direction.SOUTH;
    }

    private void views(BlockPos centre, BlockPos opening) {
        if (!DevViews.ENABLED) return;
        var eyes = new ArrayList<Integer>();
        for (int i = 0; i < plan.open.length; i++) {
            if (plan.open[i] && plan.wall[i] >= 3 && plan.ceiling[i] - plan.floor[i] > 8 && plan.wanted[i] == 0) eyes.add(i);
        }
        for (int k = 0; k < 4; k++) {
            double angle = k * Math.PI / 2 + 0.6;
            var options = eyes.stream().filter(i -> Math.hypot(plan.x(i) - plan.cx, plan.z(i) - plan.cz) > plazaRadius + 6
                            && ((plan.x(i) - plan.cx) * Math.cos(angle) + (plan.z(i) - plan.cz) * Math.sin(angle))
                            > 0.7 * Math.hypot(plan.x(i) - plan.cx, plan.z(i) - plan.cz))
                    .map(i -> new BlockPos(plan.x(i), Math.min(plan.ceiling[i] - 3, plan.base + 14), plan.z(i))).toList();
            DevViews.best(level, options, centre.above(2));
        }
        DevViews.look(centre.offset(plazaRadius - 1, 3, plazaRadius - 2), centre.above(3));
        var away = shaft != null ? opening.offset(-14, 9, -14)
                : opening.relative(outward, 19).relative(outward.getClockWise(), 9).above(8);
        if (habitat == Culture.Habitat.WORKSHOP) {
            // Hot lands have trees too: from wherever the mine head is best seen.
            var spots = new ArrayList<BlockPos>();
            for (int out = 14; out <= 26; out += 4) for (int s = -14; s <= 14; s += 7) for (int up = 6; up <= 22; up += 4) spots.add(fromMouth(out, s).above(up));
            DevViews.best(level, spots, opening.above(6));
            spots.clear();
            for (int out = 20; out <= 40; out += 5) for (int s = -20; s <= 20; s += 10) spots.add(fromMouth(out, s).above(38));
            DevViews.best(level, spots, new BlockPos((centre.getX() + opening.getX()) / 2, opening.getY(), (centre.getZ() + opening.getZ()) / 2));
        } else DevViews.look(away, opening.above(3));
        for (int k = 0; k < plots.size(); k += Math.max(1, plots.size() / 5)) {
            var room = plots.get(k).room;
            DevViews.front(level, room);
        }
        for (var place : places) DevViews.around(level, place.centre.above(1), 9, 5);
        for (int k : new int[]{0, plots.size() - 1}) {
            var room = plots.get(k).room;
            var back = room.front().getOpposite();
            DevViews.look(room.door().relative(back).above(2), room.door().relative(back, 5).above(1));
        }
    }
}
