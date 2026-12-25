package rpg.medievalrpg.sea;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Where one can stand on a ship and how one gets from one place of it to another, all in its own measures. Those who look for
 * their way in the world see nothing there but water; a ship never changes, so each way is worked out only once.
 */
final class Footing {
    /** How wide and tall whoever walks is, how high they step and how far they let themselves drop. */
    private static final double HALF = 0.32, TALL = 1.9, STEP = 1.05, DROP = 3.2;
    private static final int[][] WAYS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final double[][] ASIDE = {{0, 0}, {0, -0.18}, {0, 0.18}, {0.18, 0}, {-0.18, 0}};
    private final List<Vec3> spots = new ArrayList<>();
    /** Those on top of a cannon: one climbs over it only if there is no other way. */
    private final List<Boolean> guns = new ArrayList<>();
    private final Long2ObjectOpenHashMap<List<Integer>> columns = new Long2ObjectOpenHashMap<>();
    /** From which places one gets to each. */
    private final int[][] into;
    /** For each place one may go to, where to step next from every other, or -1. */
    private final int[][] toward;

    Footing(ShipShape shape) {
        var plan = shape.plan;
        for (int x = -plan.beam() - 1; x <= plan.beam() + 1; x++) for (int z = -plan.length(); z <= plan.length(); z++) for (int y = plan.deck(); y < plan.top(); y++) {
            var at = new BlockPos(x, y, z);
            var state = shape.at(at);
            if (state == null || state.is(SeaThings.WHEEL.get()) || state.is(net.minecraft.tags.BlockTags.WOOL)) continue;
            // Nobody walks along the rail.
            if (y > plan.deck() && Math.abs(x) >= shape.side(z) - 0.6) continue;
            var solid = state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (solid.isEmpty() || solid.max(Direction.Axis.Y) > 1) continue;
            Vec3 spot = null;
            // A little to one side if there is a ladder or something else against a wall.
            for (var off : ASIDE) {
                var one = new Vec3(x + off[0], y + solid.max(Direction.Axis.Y), z + off[1]);
                if (shape.touches(new AABB(one.x - HALF, one.y + 0.02, one.z - HALF, one.x + HALF, one.y + TALL, one.z + HALF))) continue;
                spot = one;
                break;
            }
            if (spot == null) continue;
            columns.computeIfAbsent(BlockPos.asLong(x, 0, z), key -> new ArrayList<>()).add(spots.size());
            spots.add(spot);
            guns.add(state.is(SeaThings.CANNON.get()));
        }
        var into = new ArrayList<List<Integer>>();
        for (int k = 0; k < spots.size(); k++) into.add(new ArrayList<>());
        for (int k = 0; k < spots.size(); k++) {
            var from = spots.get(k);
            for (var way : WAYS) for (int next : column(cell(from.x) + way[0], cell(from.z) + way[1])) {
                double up = spots.get(next).y - from.y;
                if (up > STEP || up < -DROP) continue;
                // Around a corner only where both sides of it are free.
                if (way[0] != 0 && way[1] != 0 && !(level(from, way[0], 0) && level(from, 0, way[1]) && Math.abs(up) < 0.1)) continue;
                into.get(next).add(k);
            }
        }
        this.into = into.stream().map(list -> list.stream().mapToInt(Integer::intValue).toArray()).toArray(int[][]::new);
        toward = new int[spots.size()][];
    }

    private static int cell(double at) {
        return Mth.floor(at + 0.5);
    }

    private List<Integer> column(int x, int z) {
        return columns.getOrDefault(BlockPos.asLong(x, 0, z), List.of());
    }

    private boolean level(Vec3 from, int dx, int dz) {
        for (int one : column(cell(from.x) + dx, cell(from.z) + dz)) if (Math.abs(spots.get(one).y - from.y) < 0.1) return true;
        return false;
    }

    /** The place nearest to {@code local}, or -1 if there is none within {@code far}. */
    int nearest(Vec3 local, double far) {
        int best = -1;
        double least = far * far;
        for (int k = 0; k < spots.size(); k++) {
            var spot = spots.get(k);
            double dx = spot.x - local.x, dy = (spot.y - local.y) * 1.6, dz = spot.z - local.z, away = dx * dx + dy * dy + dz * dz;
            if (away < least) {
                least = away;
                best = k;
            }
        }
        return best;
    }

    Vec3 spot(int k) {
        return spots.get(k);
    }

    int size() {
        return spots.size();
    }

    /** Where to go next to get from one place to another, or null if there is no way. */
    @Nullable
    Vec3 next(Vec3 from, Vec3 to) {
        int here = nearest(from, 3), there = nearest(to, 4);
        if (here < 0 || there < 0) return null;
        if (here == there) return to;
        int next = way(there)[here];
        return next < 0 ? null : spots.get(next);
    }

    private int[] way(int goal) {
        if (toward[goal] != null) return toward[goal];
        var way = new int[spots.size()];
        Arrays.fill(way, -1);
        var cost = new int[spots.size()];
        Arrays.fill(cost, Integer.MAX_VALUE);
        var left = new PriorityQueue<int[]>(Comparator.comparingInt(one -> one[1]));
        left.add(new int[]{goal, 0});
        way[goal] = goal;
        cost[goal] = 0;
        while (!left.isEmpty()) {
            var at = left.poll();
            if (at[1] > cost[at[0]]) continue;
            for (int from : into[at[0]]) {
                int next = at[1] + (guns.get(at[0]) ? 6 : 1);
                if (next >= cost[from]) continue;
                cost[from] = next;
                way[from] = at[0];
                left.add(new int[]{from, next});
            }
        }
        return toward[goal] = way;
    }
}
