package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.SteamRobot;
import rpg.medievalrpg.village.StarterSettlement;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * The guards of the gnomes ride steam robots. Theirs belong to the village: no player can take one. A guard whose robot
 * is broken goes back to the wreck once it is quiet and mends it; if it is gone, another is built in a while.
 */
final class GuardRobots {
    private static final String ROBOT = "medievalrpg:guard_robot";
    private static final String AT = "medievalrpg:guard_robot_at";
    private static final String NEXT = "medievalrpg:guard_robot_next";
    private static final String LOST = "medievalrpg:guard_robot_lost";
    private static final int BUILD_TICKS = 6_000, RETRY_TICKS = 400;
    /** Looks at an unreachable robot before giving it up; a look every ten ticks. */
    private static final int PATIENCE = 120;

    private GuardRobots() {}

    static boolean rider(Villager guard) {
        return MedievalVillagers.identity(guard).filter(identity -> identity.race().equals(Gnomes.RACE)).isPresent();
    }

    static SteamRobot ridden(Villager guard) {
        return guard.getVehicle() instanceof SteamRobot robot && robot.guarded() ? robot : null;
    }

    /** Every ten ticks while it is quiet; true if the guard is busy with the robot and does not patrol. */
    static boolean tend(ServerLevel level, Villager guard, NpcPopulation.Resident resident) {
        var tag = guard.getPersistentData();
        var ridden = ridden(guard);
        if (ridden != null) {
            tag.putUUID(ROBOT, ridden.getUUID());
            tag.putLong(AT, ridden.blockPosition().asLong());
            if (guard.tickCount % 40 == 0 && ridden.getHealth() < ridden.getMaxHealth()) ridden.repair(1);
            return false;
        }
        if (guard.isPassenger() || guard.isSleeping() || NpcSocial.talking(guard)) return false;
        if (!tag.hasUUID(ROBOT)) {
            if (level.getGameTime() >= tag.getLong(NEXT)) build(level, guard, resident, tag);
            return false;
        }
        if (!(level.getEntity(tag.getUUID(ROBOT)) instanceof SteamRobot robot) || !robot.isAlive()) {
            // Only when its chunk is there and it is not, is it gone.
            if (level.areEntitiesLoaded(ChunkPos.asLong(BlockPos.of(tag.getLong(AT))))) forget(level, tag, BUILD_TICKS);
            return false;
        }
        tag.putLong(AT, robot.blockPosition().asLong());
        if (robot.getFirstPassenger() != null) {
            forget(level, tag, 0);
            return false;
        }
        if (guard.distanceToSqr(robot) > 3 * 3) {
            GuardMarch.of(guard).go(level, guard, robot.blockPosition(), 0, 0.6, true);
            int lost = tag.getInt(LOST) + 1;
            tag.putInt(LOST, lost);
            if (lost > PATIENCE) {
                robot.discard();
                forget(level, tag, 0);
            }
            return true;
        }
        tag.remove(LOST);
        GuardMarch.of(guard).hold(level, guard);
        guard.getLookControl().setLookAt(robot);
        if (robot.wrecked()) {
            if (guard.tickCount % 20 == 0) {
                robot.repair(1);
                guard.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, robot.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.3F, 1.5F);
            }
        } else {
            guard.startRiding(robot, true);
        }
        return true;
    }

    private static void forget(ServerLevel level, CompoundTag tag, int wait) {
        tag.remove(ROBOT);
        tag.remove(LOST);
        tag.putLong(NEXT, level.getGameTime() + wait);
    }

    /** Leaves a new robot in the open, on the round of the guard, who walks to it. */
    private static void build(ServerLevel level, Villager guard, NpcPopulation.Resident resident, CompoundTag tag) {
        tag.putLong(NEXT, level.getGameTime() + RETRY_TICKS);
        var places = new ArrayList<>(StarterSettlement.patrolPoints(level, resident.village));
        if (places.isEmpty()) places.add(resident.work);
        places.sort(Comparator.comparingDouble(place -> place.distSqr(guard.blockPosition())));
        for (var place : places) {
            if (!level.isPositionEntityTicking(place)) continue;
            for (var at : BlockPos.withinManhattan(place, 4, 2, 4)) {
                if (!level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP) || !level.getFluidState(at).isEmpty()) continue;
                var robot = SteamRobot.forGuard(level, Vec3.atBottomCenterOf(at), level.random.nextInt(4) * 90);
                if (robot == null) continue;
                tag.putUUID(ROBOT, robot.getUUID());
                tag.putLong(AT, at.asLong());
                tag.remove(LOST);
                return;
            }
        }
    }

    /** The robot of a guard who is no more goes with them. */
    static void abandon(ServerLevel level, Villager guard) {
        var tag = guard.getPersistentData();
        if (tag.hasUUID(ROBOT) && level.getEntity(tag.getUUID(ROBOT)) instanceof SteamRobot robot && robot.guarded()) robot.discard();
    }
}
