package rpg.medievalrpg.hold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Tells whether there is a room around a block, however it was built: a floor to walk on, a roof over it and a door. */
final class Rooms {
    /** The largest room, the highest ceiling, and how many steps of its edge may have neither wall nor door: an archway. */
    private static final int MOST = 1_500, CEILING = 16, ARCH = 3;
    /** The fewest steps somebody can live or work in. */
    static final int LEAST = 5;

    /**
     * {@code cells} are where one can stand, {@code things} what is of use or of beauty within reach of them,
     * {@code open} how many steps lead out from under the roof and {@code door} the way in, or null.
     */
    record Room(Set<BlockPos> cells, Map<BlockPos, BlockState> things, int open, BlockPos door, int height) {
        /** What it is short of to be a room: the key, or empty if it is one. */
        String lacks() {
            if (cells.isEmpty() || open > 0 && cells.size() <= open) return "roof";
            if (open > ARCH || cells.size() >= MOST) return "walls";
            if (door == null) return "door";
            return cells.size() < LEAST ? "space" : "";
        }

        long count(java.util.function.Predicate<BlockState> what) {
            return things.values().stream().filter(what).count();
        }

        int[] area() {
            int[] area = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (var cell : cells) {
                area[0] = Math.min(area[0], cell.getX() - 1);
                area[1] = Math.min(area[1], cell.getZ() - 1);
                area[2] = Math.max(area[2], cell.getX() + 1);
                area[3] = Math.max(area[3], cell.getZ() + 1);
            }
            return area;
        }
    }

    private Rooms() {}

    /** The room {@code from}, a block somebody uses, is in. */
    static Room around(Level level, BlockPos from) {
        var room = around(level, from, false);
        if (!room.lacks().equals("walls") && !room.lacks().equals("roof")) return room;
        // It may be that it has a doorway with no door in it.
        var closed = around(level, from, true);
        return closed.lacks().isEmpty() ? closed : room;
    }

    /** Whether {@code pos} is in a doorway: a gap up to three steps wide between walls taller than anybody, lower than what is before or behind it. */
    private static boolean doorway(Level level, BlockPos pos) {
        int high = roof(level, pos);
        if (high == 0 || high > 6) return false;
        for (var side : new Direction[]{Direction.NORTH, Direction.EAST}) {
            var left = side.getClockWise();
            int width = 1;
            for (var way : new Direction[]{left, left.getOpposite()}) {
                var at = pos.relative(way);
                while (width < 4 && !wall(level, at)) {
                    if (!free(level, at) || !free(level, at.above())) width = 4;
                    width++;
                    at = at.relative(way);
                }
            }
            if (width <= 3 && (higher(level, pos.relative(side), high) || higher(level, pos.relative(side.getOpposite()), high))) return true;
        }
        return false;
    }

    private static boolean higher(Level level, BlockPos pos, int high) {
        if (!free(level, pos) || !free(level, pos.above())) return false;
        int there = roof(level, pos);
        return there == 0 || there > high;
    }

    private static boolean wall(Level level, BlockPos pos) {
        return !free(level, pos) && !free(level, pos.above());
    }

    private static Room around(Level level, BlockPos from, boolean doorways) {
        var cells = new HashSet<BlockPos>();
        var out = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        BlockPos door = null;
        for (int dy = 1; dy >= -1 && queue.isEmpty(); dy--) for (var side : Direction.Plane.HORIZONTAL) {
            var start = from.relative(side).above(dy);
            if (stands(level, start) && roof(level, start) > 0 && cells.add(start)) queue.add(start);
        }
        long high = 0;
        while (!queue.isEmpty() && cells.size() < MOST) {
            var cell = queue.poll();
            high += roof(level, cell);
            for (var side : Direction.Plane.HORIZONTAL) for (int dy = -1; dy <= 1; dy++) {
                var next = cell.relative(side).above(dy);
                if (cells.contains(next) || out.contains(next)) continue;
                if (dy == 0 && way(level.getBlockState(next))) {
                    if (door == null || level.getBlockState(next).getBlock() instanceof DoorBlock) door = next;
                    continue;
                }
                if (!stands(level, next)) continue;
                if (doorways && doorway(level, next)) {
                    if (door == null) door = next;
                    continue;
                }
                if (roof(level, next) == 0) out.add(next);
                else {
                    cells.add(next);
                    queue.add(next);
                }
            }
            for (int dy = -1; dy <= 1; dy += 2) {
                var next = cell.above(dy);
                boolean ladder = level.getBlockState(next).is(BlockTags.CLIMBABLE) || level.getBlockState(cell).is(BlockTags.CLIMBABLE);
                if (ladder && free(level, next) && roof(level, next) > 0 && cells.add(next)) queue.add(next);
            }
        }
        if (door == null && !out.isEmpty()) door = out.iterator().next();
        return new Room(cells, things(level, cells), out.size(), door, cells.isEmpty() ? 0 : (int) (high / cells.size()));
    }

    private static Map<BlockPos, BlockState> things(Level level, Set<BlockPos> cells) {
        var things = new HashMap<BlockPos, BlockState>();
        var queue = new ArrayDeque<BlockPos>();
        for (var cell : cells) for (int up = 0; up < 3; up++) {
            look(level, cell.above(up), things, queue);
            for (var side : Direction.values()) look(level, cell.above(up).relative(side), things, queue);
        }
        // What is piled up on or behind something else is there too.
        while (!queue.isEmpty() && things.size() < 600) {
            var pos = queue.poll();
            for (var side : Direction.values()) look(level, pos.relative(side), things, queue);
        }
        return things;
    }

    private static void look(Level level, BlockPos pos, Map<BlockPos, BlockState> things, ArrayDeque<BlockPos> queue) {
        if (things.containsKey(pos)) return;
        var state = level.getBlockState(pos);
        if (!Survey.counts(state)) return;
        things.put(pos, state);
        queue.add(pos);
    }

    private static boolean way(BlockState state) {
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof FenceGateBlock;
    }

    /** Whether nothing at {@code pos} is in the way of who walks there. */
    private static boolean free(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.isAir() || state.is(BlockTags.CLIMBABLE)) return true;
        if (way(state)) return false;
        var shape = state.getCollisionShape(level, pos);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.5;
    }

    /** Whether somebody can be at {@code pos}: with room for them and something under their feet that is no fence. */
    private static boolean stands(Level level, BlockPos pos) {
        if (!free(level, pos) || !free(level, pos.above())) return false;
        if (level.getBlockState(pos).is(BlockTags.CLIMBABLE)) return true;
        var below = level.getBlockState(pos.below());
        var shape = below.getCollisionShape(level, pos.below());
        return !shape.isEmpty() && !way(below) && shape.max(Direction.Axis.Y) <= 1;
    }

    /** How high the ceiling is over who stands at {@code pos}; 0 under the open sky. */
    static int roof(Level level, BlockPos pos) {
        var at = pos.mutable();
        for (int up = 2; up <= CEILING; up++) {
            at.setWithOffset(pos, 0, up, 0);
            var state = level.getBlockState(at);
            if (!state.isAir() && !state.getCollisionShape(level, at).isEmpty() && !state.is(BlockTags.LEAVES)) return up;
        }
        return 0;
    }
}
