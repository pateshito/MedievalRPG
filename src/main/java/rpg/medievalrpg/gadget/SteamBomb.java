package rpg.medievalrpg.gadget;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.RobotArms;

/** A canister of steam in the air: it bursts on whatever it touches and scalds those around, but breaks no blocks. */
public final class SteamBomb extends ThrowableItemProjectile {
    private static final double RADIUS = 3.5;
    private static final double DAMAGE = 6;

    public SteamBomb(EntityType<? extends SteamBomb> type, Level level) {
        super(type, level);
    }

    SteamBomb(Level level, LivingEntity thrower) {
        super(Gadgets.BOMB.get(), thrower, level);
    }

    @Override
    protected Item getDefaultItem() {
        return Gadgets.STEAM_BOMB.get();
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) return;
        // Hitting somebody only tells who: the place would be their feet.
        var at = hit instanceof EntityHitResult struck ? struck.getEntity().getBoundingBox().getCenter() : hit.getLocation();
        if (getOwner() instanceof ServerPlayer thrower) {
            double damage = Gnomes.craft(thrower, DAMAGE);
            for (var target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(RADIUS), target -> RobotArms.mayHurt(thrower, target))) {
                double away = target.getBoundingBox().getCenter().distanceTo(at);
                if (away > RADIUS + target.getBbWidth() / 2 || walled(level, at, target)) continue;
                RobotArms.strike(thrower, this, target, damage * (1 - 0.5 * Math.min(1, away / RADIUS)), 0.5);
                target.igniteForSeconds(3);
            }
        }
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.3, at.z, 60, RADIUS / 3, 0.5, RADIUS / 3, 0.08);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, 1, 0, 0, 0, 0);
        playSound(SoundEvents.FIRE_EXTINGUISH, 1.2F, 0.6F);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.5F, 1.6F);
        discard();
    }

    private boolean walled(ServerLevel level, Vec3 from, LivingEntity target) {
        // From just before the wall it hit, not from inside it.
        var start = from.subtract(getDeltaMovement().normalize().scale(0.2));
        return level.clip(new ClipContext(start, target.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() == HitResult.Type.BLOCK;
    }
}
