package rpg.medievalrpg.gadget;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.robot.RobotArms;

import java.util.function.Predicate;

/** Bursts of steam: they scald whoever is around, but break no blocks. */
public final class Steam {
    private Steam() {}

    /** What a machine that works by itself takes for an enemy of {@code owner}: it must not start fights with those who are calm. */
    public static boolean threatens(ServerPlayer owner, LivingEntity target) {
        return RobotArms.isEnemy(owner, target) && !(target instanceof NeutralMob && ((Mob) target).getTarget() == null);
    }

    /**
     * Bursts at {@code at}: the closer, the more {@code damage}. The kills are of {@code owner}; without one it only makes
     * noise. {@code from} is where walls are looked for, just outside the block it hit.
     */
    public static void burst(ServerLevel level, @org.jetbrains.annotations.Nullable ServerPlayer owner, Entity direct, Vec3 at, Vec3 from,
                      double radius, double damage, double knockback, Predicate<LivingEntity> hurts) {
        if (owner != null) {
            for (var target : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius + 1), hurts)) {
                var centre = target.getBoundingBox().getCenter();
                double away = centre.distanceTo(at);
                if (away > radius + target.getBbWidth() / 2 || level.clip(new ClipContext(from, centre, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, direct)).getType() == HitResult.Type.BLOCK) continue;
                RobotArms.strike(owner, direct, target, damage * (1 - 0.5 * Math.min(1, away / radius)), knockback);
                target.igniteForSeconds(3);
            }
        }
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.3, at.z, 60, radius / 3, 0.5, radius / 3, 0.08);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, 1, 0, 0, 0, 0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.2F, 0.6F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.5F, 1.6F);
    }
}
