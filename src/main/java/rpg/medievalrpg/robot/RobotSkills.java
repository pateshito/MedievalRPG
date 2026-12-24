package rpg.medievalrpg.robot;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The skills of the engineer: they act on their robot, whether they ride it or stand by it. */
public final class RobotSkills {
    /** How near its engineer has to be to a robot to work on it. */
    private static final double REACH = 8;

    private RobotSkills() {}

    /** The robot {@code player} rides, or the nearest of theirs close enough; null if none. */
    public static SteamRobot robot(ServerPlayer player) {
        if (player.getVehicle() instanceof SteamRobot robot) return robot;
        return player.level().getEntitiesOfClass(SteamRobot.class, player.getBoundingBox().inflate(REACH), robot -> robot.isAlive() && robot.mayUse(player))
                .stream().min(Comparator.comparingDouble(robot -> robot.distanceToSqr(player))).orElse(null);
    }

    /** {@code power} is the damage or the repair already worked out from the attributes. */
    public static boolean perform(ServerPlayer player, SkillCatalog.Effect effect, double power) {
        if (effect.type().equals("robot_call")) return RobotCalls.call(player);
        var robot = robot(player);
        if (robot == null) return refuse(player, "skill_no_robot");
        if (!robot.complete()) return refuse(player, "skill_incomplete");
        boolean mends = effect.type().equals("robot_repair");
        if (robot.wrecked() && !mends) return refuse(player, "skill_wreck");
        var level = player.serverLevel();
        switch (effect.type()) {
            case "robot_repair" -> {
                if (!robot.wrecked() && robot.getHealth() >= robot.getMaxHealth() && effect.value("always") <= 0) return refuse(player, "skill_whole");
                double share = robot.getMaxHealth() * effect.value("share");
                robot.repair((power + share) * (1 + SkillService.bonus(player, "robot_repair")));
                robot.playSound(SoundEvents.ANVIL_USE, 0.7F, 1.2F);
                level.sendParticles(ParticleTypes.CRIT, robot.getX(), robot.getY() + 1.2, robot.getZ(), 24, 0.6, 0.6, 0.6, 0.15);
            }
            case "robot_pressure" -> {
                if (robot.pressure() >= robot.capacity() && effect.value("always") <= 0) return refuse(player, "skill_full");
                robot.addPressure(effect.value("amount"));
                robot.playSound(SoundEvents.FIRECHARGE_USE, 0.8F, 0.7F);
                level.sendParticles(ParticleTypes.FLAME, robot.getX(), robot.getY() + 1.2, robot.getZ(), 20, 0.4, 0.4, 0.4, 0.03);
            }
            case "robot_boost" -> {
                robot.boost(SteamRobot.Boost.valueOf(effect.target().orElseThrow().toUpperCase(Locale.ROOT)), effect.value("amount"),
                        (int) Math.round(effect.value("seconds") * 20));
                robot.playSound(SoundEvents.PISTON_EXTEND, 1, 0.5F);
                level.sendParticles(ParticleTypes.CLOUD, robot.getX(), robot.getY() + 1.4, robot.getZ(), 20, 0.6, 0.6, 0.6, 0.08);
            }
            case "robot_burst" -> {
                double radius = effect.value("radius");
                var targets = enemies(player, robot, radius);
                if (targets.isEmpty() && effect.value("always") <= 0) return refuse(player, "skill_nobody");
                for (var target : targets) {
                    RobotArms.strike(player, robot, target, power * strength(player, robot), effect.value("knockback"));
                    if (effect.value("fire_seconds") > 0) target.igniteForSeconds((float) effect.value("fire_seconds"));
                }
                level.sendParticles(ParticleTypes.CLOUD, robot.getX(), robot.getY() + 0.8, robot.getZ(), 90, radius / 2.5, 0.5, radius / 2.5, 0.12);
                robot.playSound(SoundEvents.FIRE_EXTINGUISH, 1.2F, 0.6F);
            }
            case "robot_charge" -> {
                if (player.getVehicle() != robot) return refuse(player, "skill_ride");
                charge(player, robot, effect, power);
            }
            case "robot_volley" -> {
                if (player.getVehicle() != robot) return refuse(player, "skill_ride");
                RobotArms.volley(level, robot, player, (int) Math.max(1, effect.value("shots")), power * strength(player, robot));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static double strength(ServerPlayer player, SteamRobot robot) {
        return (1 + SkillService.bonus(player, "robot_damage")) * (1 + robot.boost(SteamRobot.Boost.DAMAGE)) * robot.craftedFor();
    }

    /** Runs the machine forward through whatever is in the way, as far as walls and drops allow. */
    private static void charge(ServerPlayer player, SteamRobot robot, SkillCatalog.Effect effect, double power) {
        var forward = Vec3.directionFromRotation(0, robot.getYRot());
        var start = robot.position();
        var best = start;
        for (double step = 0.5; step <= effect.value("distance"); step += 0.5) {
            var at = start.add(forward.scale(step)).add(0, best.y - start.y, 0);
            if (!player.level().noCollision(robot, robot.getBoundingBox().move(at.subtract(start)))) {
                at = at.add(0, 1, 0);
                if (!player.level().noCollision(robot, robot.getBoundingBox().move(at.subtract(start)))) break;
            }
            best = at;
        }
        var path = robot.getBoundingBox().expandTowards(best.subtract(start)).inflate(0.8, 0.3, 0.8);
        for (var target : player.level().getEntitiesOfClass(LivingEntity.class, path, target -> enemy(player, target))) {
            RobotArms.strike(player, robot, target, power * strength(player, robot), effect.value("knockback"));
        }
        for (double step = 0; step < best.distanceTo(start); step += 0.7) {
            var at = start.add(forward.scale(step));
            player.serverLevel().sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.4, at.z, 4, 0.4, 0.2, 0.4, 0.02);
        }
        robot.teleportTo(best.x, best.y, best.z);
        // The rider's client moves the machine: it has to be told.
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket(robot));
        robot.resetFallDistance();
        robot.playSound(SoundEvents.RAVAGER_STEP, 1.2F, 0.7F);
    }

    private static boolean enemy(ServerPlayer player, LivingEntity target) {
        return RobotArms.mayHurt(player, target) && !(target instanceof Player)
                && (target instanceof Enemy || target instanceof Mob mob && mob.getTarget() == player);
    }

    private static List<LivingEntity> enemies(ServerPlayer player, SteamRobot robot, double radius) {
        return player.level().getEntitiesOfClass(LivingEntity.class, robot.getBoundingBox().inflate(radius),
                target -> enemy(player, target) && target.distanceToSqr(robot) <= radius * radius);
    }

    private static boolean refuse(ServerPlayer player, String why) {
        player.displayClientMessage(Component.translatable("robot.medievalrpg." + why), true);
        return false;
    }
}
