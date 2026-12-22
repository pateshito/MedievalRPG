package rpg.medievalrpg.village;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.IntBinaryOperator;
import java.util.function.IntPredicate;

/**
 * The shape of a cavern as a map of columns, planned before a block is touched: which columns are open, the height
 * people stand at and the ceiling of each, water or lava, roads and what is taken by buildings.
 *
 * <p>The floor never steps more than one block between neighbouring columns, so every part of a cavern can be walked
 * to. That holds by construction: some columns are pinned to a height (the plaza, the shores, the building plots, the
 * way in), {@link #lo} and {@link #hi} keep the heights each other column may still take, and a plot is only accepted
 * at a height inside those limits.
 */
final class CavernPlan {
    static final int NONE = Integer.MIN_VALUE;
    /** Rock left over the ceiling. */
    static final int COVER = 4;
    static final int LOW = 5;
    final int cx, cz, base, half, size;
    final boolean[] open;
    /** Reserved: buildings and their margins, the plaza, special places. */
    final boolean[] busy;
    final boolean[] road;
    /** Depth of water or lava, whose surface is level with the ground at {@link #base}. */
    final int[] fluid;
    /** Final heights: where people stand, and the first block of the ceiling. */
    final int[] floor;
    final int[] ceiling;
    /** Ceilings asked for by what stands under them; 0 where nobody minds. */
    final int[] wanted;
    final int[] wall;
    private final int[] lo;
    private final int[] hi;
    private final int[] pinned;
    private final int[] rock;
    private final SimplexNoise shape, hills, roof;
    private final RandomSource random;
    private final int tallest;

    CavernPlan(int cx, int cz, int base, int half, int tallest, IntBinaryOperator rockAt, RandomSource random) {
        this.cx = cx;
        this.cz = cz;
        this.base = base;
        this.half = half;
        this.tallest = tallest;
        this.random = random;
        size = half * 2 + 1;
        int n = size * size;
        open = new boolean[n];
        busy = new boolean[n];
        road = new boolean[n];
        fluid = new int[n];
        floor = new int[n];
        ceiling = new int[n];
        wanted = new int[n];
        wall = new int[n];
        lo = new int[n];
        hi = new int[n];
        pinned = new int[n];
        rock = new int[n];
        Arrays.fill(lo, Integer.MIN_VALUE / 2);
        Arrays.fill(hi, Integer.MAX_VALUE / 2);
        Arrays.fill(pinned, NONE);
        for (int i = 0; i < n; i++) rock[i] = rockAt.applyAsInt(x(i), z(i));
        shape = new SimplexNoise(random);
        hills = new SimplexNoise(random);
        roof = new SimplexNoise(random);
    }

    int x(int i) {
        return i % size + cx - half;
    }

    int z(int i) {
        return i / size + cz - half;
    }

    /** Index of the column, or -1 outside the map. */
    int at(int x, int z) {
        int dx = x - cx + half, dz = z - cz + half;
        return dx < 0 || dz < 0 || dx >= size || dz >= size ? -1 : dz * size + dx;
    }

    boolean isOpen(int x, int z) {
        int i = at(x, z);
        return i >= 0 && open[i];
    }

    int rock(int i) {
        return rock[i];
    }

    double patch(int x, int z, double scale) {
        return shape.getValue(x / scale + 400, z / scale - 300);
    }

    // ---- the outline

    /** Lobes {x, z, radius} the last {@link #carve} joined together. */
    List<double[]> lobes = List.of();

    /** Opens the columns within the lobes, their edges bent by noise, wherever there is rock enough over them. */
    void carve(List<double[]> lobes) {
        this.lobes = lobes;
        for (int i = 0; i < open.length; i++) {
            if (rock[i] < base + LOW + 3 + COVER) continue;
            int x = x(i), z = z(i), dx = x - cx, dz = z - cz;
            if (Math.max(Math.abs(dx), Math.abs(dz)) > half - 3) continue;
            double best = 0;
            for (var lobe : lobes) {
                double bend = 1 + 0.16 * shape.getValue(x / 17.0, z / 17.0) + 0.06 * shape.getValue(x / 6.0, z / 6.0);
                best = Math.max(best, 1 - Math.hypot(x - lobe[0], z - lobe[1]) / (lobe[2] * bend));
            }
            open[i] = best > 0;
        }
        for (int pass = 0; pass < 2; pass++) smooth();
        keepConnected();
        measureWalls();
    }

    private void smooth() {
        var next = open.clone();
        for (int i = 0; i < open.length; i++) {
            int around = 0;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (isOpen(x(i) + dx, z(i) + dz)) around++;
            next[i] = open[i] ? around >= 5 : around >= 7 && rock[i] >= base + LOW + 3 + COVER;
        }
        System.arraycopy(next, 0, open, 0, next.length);
    }

    void keepConnected() {
        int start = at(cx, cz);
        var seen = new boolean[open.length];
        if (open[start]) flood(start, seen, i -> open[i]);
        for (int i = 0; i < open.length; i++) open[i] &= seen[i];
    }

    private void flood(int start, boolean[] seen, IntPredicate through) {
        var queue = new ArrayDeque<Integer>();
        queue.add(start);
        seen[start] = true;
        while (!queue.isEmpty()) {
            int i = queue.poll();
            for (int next : around(i)) {
                if (next < 0 || seen[next] || !through.test(next)) continue;
                seen[next] = true;
                queue.add(next);
            }
        }
    }

    int[] around(int i) {
        int x = i % size, z = i / size;
        return new int[]{x > 0 ? i - 1 : -1, x < size - 1 ? i + 1 : -1, z > 0 ? i - size : -1, z < size - 1 ? i + size : -1};
    }

    /** Distance of every open column to the nearest rock. */
    void measureWalls() {
        var queue = new ArrayDeque<Integer>();
        for (int i = 0; i < open.length; i++) {
            wall[i] = open[i] ? Integer.MAX_VALUE : 0;
            if (!open[i]) queue.add(i);
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            for (int next : around(i)) {
                if (next < 0 || wall[next] <= wall[i] + 1) continue;
                wall[next] = wall[i] + 1;
                queue.add(next);
            }
        }
    }

    int openCells() {
        int count = 0;
        for (boolean cell : open) if (cell) count++;
        return count;
    }

    // ---- heights

    /** The height the terrain would like at a column: gentle rises away from the middle, up to seven blocks. */
    int desired(int i) {
        int x = x(i), z = z(i);
        double away = Mth.clamp((Math.hypot(x - cx, z - cz) - 10) / 24, 0, 1);
        double rise = (hills.getValue(x / 34.0, z / 34.0) + 0.45) * 5.5 * away;
        return base + Mth.clamp((int) Math.round(rise), 0, 7);
    }

    boolean allows(int i, int height) {
        return height >= lo[i] && height <= hi[i];
    }

    int lowest(int i) {
        return lo[i];
    }

    int highest(int i) {
        return hi[i];
    }

    /** Fixes columns at a height; the limits of all others follow. */
    void pin(List<Integer> cells, int height) {
        var queue = new ArrayDeque<Integer>();
        for (int i : cells) {
            pinned[i] = height;
            lo[i] = height;
            hi[i] = height;
            queue.add(i);
        }
        while (!queue.isEmpty()) {
            int i = queue.poll();
            for (int next : around(i)) {
                if (next < 0 || pinned[next] != NONE) continue;
                boolean closer = false;
                if (lo[next] < lo[i] - 1) {
                    lo[next] = lo[i] - 1;
                    closer = true;
                }
                if (hi[next] > hi[i] + 1) {
                    hi[next] = hi[i] + 1;
                    closer = true;
                }
                if (closer) queue.add(next);
            }
        }
    }

    boolean isPinned(int i) {
        return pinned[i] != NONE;
    }

    /** Settles every open column's floor and ceiling once all plots are chosen. */
    void settle() {
        measureWalls();
        // The wish itself is made to step a block at most, then squeezed between the limits, which do too.
        var wish = new int[open.length];
        for (int i = 0; i < wish.length; i++) wish[i] = desired(i);
        for (int pass = 0; pass < 8; pass++) {
            for (int i = 0; i < wish.length; i++) for (int next : around(i)) if (next >= 0) wish[i] = Math.min(wish[i], wish[next] + 1);
            for (int i = wish.length - 1; i >= 0; i--) for (int next : around(i)) if (next >= 0) wish[i] = Math.min(wish[i], wish[next] + 1);
        }
        for (int i = 0; i < open.length; i++) {
            floor[i] = pinned[i] != NONE ? pinned[i] : Math.max(lo[i], Math.min(hi[i], wish[i]));
        }
        for (int i = 0; i < open.length; i++) {
            if (!open[i]) continue;
            double dome = 4.5 + tallest * (1 - Math.exp(-wall[i] / 7.0)) + roof.getValue(x(i) / 13.0, z(i) / 13.0) * Math.min(3, wall[i] * 0.5)
                    + roof.getValue(x(i) / 5.0, z(i) / 5.0) * 0.8;
            int top = Math.max(base + (int) Math.round(dome), floor[i] + LOW);
            top = Math.max(top, wanted[i]);
            if (rock[i] != NONE) top = Math.min(top, Math.max(rock[i] - COVER, floor[i] + LOW));
            ceiling[i] = top;
        }
    }

    // ---- ways

    /**
     * The cheapest way from {@code from} to a column {@code goal} accepts, through columns {@code cost} gives a positive
     * price; null if there is none.
     */
    List<Integer> way(int from, IntPredicate goal, java.util.function.IntToDoubleFunction cost) {
        var price = new double[open.length];
        var back = new int[open.length];
        Arrays.fill(price, Double.MAX_VALUE);
        Arrays.fill(back, -1);
        var queue = new PriorityQueue<double[]>(java.util.Comparator.comparingDouble(entry -> entry[0]));
        price[from] = 0;
        queue.add(new double[]{0, from});
        while (!queue.isEmpty()) {
            var head = queue.poll();
            int i = (int) head[1];
            if (head[0] > price[i]) continue;
            if (goal.test(i)) {
                var way = new ArrayList<Integer>();
                for (int step = i; step != -1; step = back[step]) way.addFirst(step);
                return way;
            }
            for (int next : around(i)) {
                if (next < 0) continue;
                double step = cost.applyAsDouble(next);
                if (step <= 0 || price[i] + step >= price[next]) continue;
                price[next] = price[i] + step;
                back[next] = i;
                queue.add(new double[]{price[next], next});
            }
        }
        return null;
    }

    double roughness(int i) {
        return 1 + 1.6 * Math.abs(hills.getValue(x(i) / 9.0 + 90, z(i) / 9.0)) + (wall[i] < 4 ? 3 : 0);
    }

    static Direction towards(double dx, double dz) {
        return Math.abs(dx) >= Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    RandomSource random() {
        return random;
    }
}
