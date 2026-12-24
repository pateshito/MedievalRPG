package rpg.medievalrpg.npc;

import com.google.common.collect.MapMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.village.Settlements;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Takes a guard, on foot or on a robot, where it has to go and notices when it does not get there. A guard that stands
 * still or comes no nearer goes round another way; one on a robot that does not fit gets off when it is urgent; and one
 * with no way out at all appears elsewhere in the village, but only while no player sees it leave or arrive.
 *
 * <p>While it marches its brain has no say in where it walks, only in the doors it opens on the way.
 */
final class GuardMarch {
    enum Step {
        WALKING, THERE,
        /** It tried and there is no way; the next call starts again. */
        BLOCKED,
        /** Not worth going: the way ends on a roof or in a cellar of where it should. Only when it is not urgent. */
        ASTRAY
    }

    /** Ticks without leaving the spot, and without coming nearer, after which a guard is stuck. */
    private static final int STILL = 60, NO_NEARER = 240;
    private static final int DETOUR = 80, REPATH = 40, TRIES = 3;
    /** Legs in a row that ended where they began, after which it is no use to try others. */
    private static final int LOST_LEGS = 3;
    /** Blocks searched for a path: the same for a villager, who starts with 768, and for a robot, with 256. */
    private static final int NODES = 3_072;

    /** By the guard itself and not by its number, which another one in another world may have. */
    private static final Map<Villager, GuardMarch> MARCHES = new MapMaker().weakKeys().makeMap();

    private BlockPos goal;
    private Vec3 anchor;
    private Vec3 start;
    private long since, gained, last = Long.MIN_VALUE / 2;
    private double nearest;
    private int tries, lost;
    private BlockPos detour;
    private long detourUntil;
    private BlockPos routed;
    private long routedAt;
    private boolean reachable, marching;
    /** Its last search found no step it could take. */
    private boolean boxed;

    /** The round: where the guard is going, how many stops it has made and until when it rests at this one. */
    BlockPos stop;
    int leg = -1;
    long restUntil;
    /** A noise worth a look, and until when. */
    private BlockPos noise;
    private long noiseUntil;

    private GuardMarch() {}

    static GuardMarch of(Villager guard) {
        return MARCHES.computeIfAbsent(guard, key -> new GuardMarch());
    }

    /** Has the guard go and look at {@code pos} for a while, unless something worse comes up. */
    static void hear(ServerLevel level, Villager guard, BlockPos pos) {
        var march = of(guard);
        march.noise = pos.immutable();
        march.noiseUntil = level.getGameTime() + 200;
    }

    /** Where the last noise came from while it is worth a look, or null. */
    BlockPos noise(ServerLevel level) {
        if (noise != null && level.getGameTime() > noiseUntil) noise = null;
        return noise;
    }

    /** One more step towards {@code to}, to call every ten ticks; {@code urgent} if it has to be there and not just about. */
    Step go(ServerLevel level, Villager guard, BlockPos to, double near, double speed, boolean urgent) {
        long now = level.getGameTime();
        claim(level, guard);
        var body = body(guard);
        if (body.isInLava() && nudge(level, body, 4)) goal = null;
        double distance = Math.sqrt(to.distToCenterSqr(body.position()));
        if (goal == null || now - last > 40) {
            begin(body, to, distance, now);
            tries = 0;
        } else if (to.distSqr(goal) > 8 * 8) {
            // Whoever it chases moved on: being farther than before is no failure.
            goal = to.immutable();
            nearest = distance;
            gained = now;
        }
        last = now;
        marching = true;
        // Right over or under a stop that is not at the height of the street is as good as there.
        boolean arrived = !urgent && reachable && to.equals(routed) && guard.getNavigation().isDone()
                && Vec3.atCenterOf(to).subtract(body.position()).horizontalDistance() <= near + 1;
        if (distance <= near || arrived) {
            halt(guard);
            goal = null;
            lost = 0;
            return Step.THERE;
        }
        if (body.position().distanceToSqr(anchor) > 1.5 * 1.5) {
            anchor = body.position();
            since = now;
        }
        if (distance < nearest - 1) {
            if (distance < nearest - 3) tries = 0;
            nearest = distance;
            gained = now;
        }
        if (detour != null) {
            if (now < detourUntil && now - since < STILL && !detour.closerToCenterThan(body.position(), 2)) {
                steer(level, guard, detour, 1, speed);
                return Step.WALKING;
            }
            detour = null;
            guard.getNavigation().stop();
            begin(body, to, distance, now);
        }
        if (now - since < STILL && now - gained < NO_NEARER) {
            steer(level, guard, to, urgent ? 1 : Math.max(1, (int) near), speed);
            var path = guard.getNavigation().getPath();
            if (urgent || boxed || reachable || path == null || path.getEndNode() == null || Math.abs(path.getEndNode().y - to.getY()) <= 3) return Step.WALKING;
            halt(guard);
            goal = null;
            return Step.ASTRAY;
        }
        return escape(level, guard, body, to, distance, urgent);
    }

    /** The guard stays where it is of its own will: it is not stuck. */
    void hold(ServerLevel level, Villager guard) {
        claim(level, guard);
        halt(guard);
        goal = null;
        marching = true;
        last = level.getGameTime();
    }

    /** It does what it came for from where it is, though it comes no nearer: it is not stuck either. */
    void busy(ServerLevel level) {
        since = gained = level.getGameTime();
    }

    /** At the end of every turn of the guard: with no march in it, its brain is free to walk again. */
    void settle(ServerLevel level, Villager guard) {
        if (!marching || last == level.getGameTime()) return;
        marching = false;
        halt(guard);
        goal = null;
    }

    /** Whether the guard went as near as its way takes it and that is not where it was going. */
    boolean atDeadEnd(Villager guard) {
        return goal != null && detour == null && !reachable && guard.getNavigation().isDone();
    }

    private void begin(LivingEntity body, BlockPos to, double distance, long now) {
        goal = to.immutable();
        anchor = start = body.position();
        since = gained = now;
        nearest = distance;
        detour = null;
        routed = null;
    }

    private static LivingEntity body(Villager guard) {
        var robot = GuardRobots.ridden(guard);
        return robot == null ? guard : robot;
    }

    /** Takes the legs from the brain, which would stop or turn the guard halfway. */
    private static void claim(ServerLevel level, Villager guard) {
        if (guard.isSleeping()) guard.stopSleeping();
        var brain = guard.getBrain();
        brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        for (var behavior : brain.getRunningBehaviors()) {
            if (behavior instanceof MoveToTargetSink) behavior.doStop(level, guard, level.getGameTime());
        }
    }

    private static void halt(Villager guard) {
        guard.getNavigation().stop();
        guard.getBrain().eraseMemory(MemoryModuleType.PATH);
    }

    private void steer(ServerLevel level, Villager guard, BlockPos to, int near, double speed) {
        var navigation = guard.getNavigation();
        long now = level.getGameTime();
        // The farther it is, the less it matters that it moved a little.
        double slack = Math.max(1, Math.sqrt(to.distToCenterSqr(guard.position())) / 6);
        boolean same = routed != null && routed.closerThan(to, slack);
        if (same && !navigation.isDone()) {
            navigation.setSpeedModifier(speed);
        } else if (!same || reachable || now - routedAt >= REPATH) {
            var robot = GuardRobots.ridden(guard);
            navigation.setMaxVisitedNodesMultiplier(NODES / (robot == null ? 768F : 256F));
            var path = navigation.createPath(to, near);
            navigation.resetMaxVisitedNodesMultiplier();
            // In the air there is no path to be had; the one it follows is still good.
            if (path != null) {
                Mob body = robot == null ? guard : robot;
                boolean safe = safe(body, path);
                reachable = safe && path.canReach();
                boxed = !safe || !reachable && path.getNodeCount() == 1;
                // From where there is no way at all, such as the edge of a drop, a step aside to where there may be one.
                var aside = boxed ? spot(level, body, 2) : null;
                navigation.moveTo(aside != null ? new Path(List.of(new Node(aside.getX(), aside.getY(), aside.getZ())), aside, true)
                        : safe ? path : null, speed);
                routed = aside != null ? null : to.immutable();
                routedAt = now;
            }
        }
        // With the path in its memory the guard opens the doors on it, and the brain does not start a walk of its own.
        if (navigation.isDone()) guard.getBrain().eraseMemory(MemoryModuleType.PATH);
        else guard.getBrain().setMemory(MemoryModuleType.PATH, navigation.getPath());
    }

    /**
     * Whether the way keeps to where {@code body} may walk. From a spot where it should not be, such as up against a fence,
     * the game also takes it through what is forbidden, and that may be the lava next to it.
     */
    private static boolean safe(Mob body, Path path) {
        for (int i = 1; i < path.getNodeCount(); i++) {
            if (body.getPathfindingMalus(path.getNode(i).type) < 0) return false;
        }
        // The first step is to the middle of the spot it stands on. On the edge of a drop that is over it.
        var first = path.getNode(0).type;
        if (path.getNextNodeIndex() == 0 && (first == PathType.OPEN || body.getPathfindingMalus(first) < 0)) {
            if (path.getNodeCount() == 1) return false;
            path.setNextNodeIndex(1);
        }
        return true;
    }

    private Step escape(ServerLevel level, Villager guard, LivingEntity body, BlockPos to, double distance, boolean urgent) {
        long now = level.getGameTime();
        boolean stayed = body.position().distanceToSqr(start) < 3 * 3;
        boolean end = !reachable;
        halt(guard);
        if (urgent && guard != body && dismount(level, guard, body, to)) {
            // Where the robot does not fit, the guard does.
            begin(guard, to, distance, now);
            tries = 0;
            return Step.WALKING;
        }
        // Closed in on all sides: once more from a step away, and then it is no use to walk.
        if (boxed && ++tries < TRIES && nudge(level, body, 2)) {
            begin(body, to, distance, now);
            return Step.WALKING;
        }
        // Caught on something it does not see: walking elsewhere did not free it either.
        if (!boxed && tries > 0 && body.position().distanceToSqr(start) < 1 && nudge(level, body, 2)) {
            begin(body, to, distance, now);
            tries++;
            return Step.WALKING;
        }
        // On a round, the end of the way is as good as the stop.
        if (!boxed && ++tries <= TRIES && (urgent || !end || stayed)) {
            var aside = tries == 1 ? LandRandomPos.getPosTowards(guard, 8, 4, Vec3.atBottomCenterOf(to)) : LandRandomPos.getPos(guard, 10, 5);
            if (aside != null) {
                begin(body, to, distance, now);
                detour = BlockPos.containing(aside);
                detourUntil = now + DETOUR;
                return Step.WALKING;
            }
            if (nudge(level, body, 2)) {
                begin(body, to, distance, now);
                return Step.WALKING;
            }
        }
        tries = 0;
        lost = stayed ? lost + 1 : 0;
        if ((urgent || boxed || lost >= LOST_LEGS) && relocate(level, guard, body, to, urgent ? distance : Double.MAX_VALUE)) lost = 0;
        goal = null;
        return Step.BLOCKED;
    }

    /** Gets off the robot on firm ground, on the side of {@code to}; false if there is none next to it. */
    private static boolean dismount(ServerLevel level, Villager guard, LivingEntity robot, BlockPos to) {
        BlockPos best = null;
        for (var pos : BlockPos.withinManhattan(robot.blockPosition(), 2, 1, 2)) {
            if ((best == null || pos.distSqr(to) < best.distSqr(to)) && fits(level, guard, pos, false) && open(level, robot, guard, pos)) best = pos.immutable();
        }
        if (best == null) return false;
        guard.stopRiding();
        guard.teleportTo(best.getX() + 0.5, best.getY(), best.getZ() + 0.5);
        return true;
    }

    /** Out of a corner it does not get out of by itself: a step to the side, never through a wall. */
    private static boolean nudge(ServerLevel level, LivingEntity body, int reach) {
        var pos = spot(level, body, reach);
        if (pos == null) return false;
        var at = stand(body, pos);
        body.teleportTo(at.x, at.y, at.z);
        return true;
    }

    /** Where {@code body} is when it stands at {@code pos} on its way: one wider than a block takes two. */
    private static Vec3 stand(LivingEntity body, BlockPos pos) {
        double half = (int) (body.getBbWidth() + 1) / 2.0;
        return new Vec3(pos.getX() + half, pos.getY(), pos.getZ() + half);
    }

    /** The nearest place where {@code body} would stand well, with no wall in between; null if there is none. */
    private static BlockPos spot(ServerLevel level, LivingEntity body, int reach) {
        BlockPos fair = null;
        for (var pos : BlockPos.withinManhattan(body.blockPosition(), reach, reach / 2, reach)) {
            if (stand(body, pos).distanceToSqr(body.position()) < 0.4 * 0.4) continue;
            boolean good = fits(level, body, pos, false);
            if (!good && (fair != null || !fits(level, body, pos, true)) || !open(level, body, body, pos)) continue;
            if (good) return pos.immutable();
            fair = pos.immutable();
        }
        return fair;
    }

    /** To the street or the post nearest to {@code to}, and nearer than {@code distance}, if nobody sees it. */
    private static boolean relocate(ServerLevel level, Villager guard, LivingEntity body, BlockPos to, double distance) {
        if (seen(level, body.getBoundingBox().getCenter())) return false;
        var before = body.position();
        int looked = 0;
        boolean urgent = distance < Double.MAX_VALUE;
        var goals = new HashSet<BlockPos>();
        if (urgent) goals.add(to);
        var places = new ArrayList<BlockPos>();
        var resident = NpcPopulation.get(level).residents.get(guard.getUUID());
        if (resident != null && resident.present()) {
            if (resident.work != null) places.add(resident.work);
            Settlements.get(level).at(resident.village).ifPresent(village -> {
                places.addAll(village.patrol());
                if (urgent && !village.great()) village.landmarks().forEach(landmark -> places.add(landmark.pos()));
            });
            if (!urgent) goals.addAll(places);
        }
        places.sort(Comparator.comparingDouble(place -> place.distSqr(to)));
        for (var place : places) {
            if (place.distToCenterSqr(Vec3.atCenterOf(to)) >= distance * distance) break;
            if (place.closerToCenterThan(body.position(), 3) || !level.isPositionEntityTicking(place)) continue;
            for (var pos : BlockPos.withinManhattan(place, 3, 1, 3)) {
                if (!fits(level, body, pos, false) || seen(level, Vec3.atCenterOf(pos.above()))) continue;
                var at = stand(body, pos);
                body.teleportTo(at.x, at.y, at.z);
                // Not from one hole to another.
                var path = guard.getNavigation().createPath(goals, 1);
                if (path != null && path.canReach()) return true;
                break;
            }
            if (++looked >= 6) break;
        }
        body.teleportTo(before.x, before.y, before.z);
        return false;
    }

    /** Whether {@code body} may stand at {@code pos}, with firm ground under all of it and, unless {@code risky}, neither lava nor fire beside. */
    private static boolean fits(ServerLevel level, LivingEntity body, BlockPos pos, boolean risky) {
        var box = body.getDimensions(Pose.STANDING).makeBoundingBox(stand(body, pos));
        if (!(body instanceof Mob mob) || !level.noCollision(body, box)) return false;
        for (var foot : BlockPos.betweenClosed(BlockPos.containing(box.minX, pos.getY(), box.minZ), BlockPos.containing(box.maxX, pos.getY(), box.maxZ))) {
            var type = WalkNodeEvaluator.getPathTypeStatic(mob, foot.immutable());
            if (type != PathType.WALKABLE && !(risky && type == PathType.DANGER_FIRE)) return false;
        }
        return true;
    }

    /** Whether no wall is between {@code from} and {@code body} once it stands at {@code pos}. */
    private static boolean open(ServerLevel level, LivingEntity from, LivingEntity body, BlockPos pos) {
        return level.clip(new ClipContext(from.getBoundingBox().getCenter(), stand(body, pos).add(0, body.getBbHeight() / 2, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, from)).getType() == HitResult.Type.MISS;
    }

    private static boolean seen(ServerLevel level, Vec3 at) {
        for (var player : level.players()) {
            if (player.isSpectator()) continue;
            double distance = player.getEyePosition().distanceTo(at);
            if (distance < 6) return true;
            if (distance < 64 && level.clip(new ClipContext(player.getEyePosition(), at, ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    /** The stops of the round of a village: its patrol points and, past them, the doors of its buildings. */
    static List<BlockPos> round(ServerLevel level, BlockPos centre) {
        var village = Settlements.get(level).at(centre).orElse(null);
        if (village == null) return List.of();
        var stops = new ArrayList<>(village.patrol());
        if (!village.great()) {
            village.landmarks().stream().map(landmark -> landmark.pos()).filter(pos -> !pos.equals(centre))
                    .sorted(Comparator.comparingDouble(pos -> Math.atan2(pos.getZ() - centre.getZ(), pos.getX() - centre.getX())))
                    .forEach(stops::add);
        }
        return stops;
    }
}
