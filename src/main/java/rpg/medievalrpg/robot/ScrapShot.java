package rpg.medievalrpg.robot;

import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.gadget.Steam;

/** A lump of scrap fired by the steam cannon or by a rivet gun, or the shell of a mortar. */
public final class ScrapShot extends ThrowableItemProjectile {
    private static final int LIFE = 80;
    private static final double BLAST = 3.5;
    private float damage;

    /** The share of its damage that reaches the enemies around the one it hits. */
    float splash;

    public ScrapShot(EntityType<? extends ScrapShot> type, Level level) {
        super(type, level);
    }

    public ScrapShot(Level level, LivingEntity shooter, float damage) {
        super(Robots.SHOT.get(), shooter, level);
        this.damage = damage;
    }

    @Override
    protected Item getDefaultItem() {
        return Robots.SCRAP.get();
    }

    @Override
    protected double getDefaultGravity() {
        return shell() ? 0.05 : 0.02;
    }

    /** Makes it the shell of a mortar. */
    void load() {
        setItem(new ItemStack(Gadgets.STEAM_BOMB.get()));
    }

    /** Told by what it looks like, which the client knows too. */
    private boolean shell() {
        return !getItem().is(Robots.SCRAP.get());
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) level().addParticle(ParticleTypes.CLOUD, getX(), getY(), getZ(), 0, 0, 0);
        else if (tickCount > LIFE) discard();
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        var shooter = getOwner();
        if (target instanceof ScrapShot || shooter != null && (target == shooter || target == shooter.getVehicle()) || rpg.medievalrpg.npc.NpcGuards.spares(this, target)) return false;
        return target.canBeHitByProjectile();
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (shell()) return;
        if (level() instanceof ServerLevel && hit.getEntity() instanceof LivingEntity target
                && getOwner() instanceof net.minecraft.server.level.ServerPlayer shooter && RobotArms.mayHurt(shooter, target)) {
            RobotArms.strike(shooter, this, target, damage, 0.6);
            if (splash <= 0) return;
            for (var other : level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(Specialty.SPLASH_REACH), near -> near != target && RobotArms.isEnemy(shooter, near))) {
                RobotArms.strike(shooter, this, other, damage * splash, 0.3);
            }
        } else if (level() instanceof ServerLevel && hit.getEntity() instanceof LivingEntity target
                && getOwner() instanceof net.minecraft.world.entity.npc.Villager guard) {
            target.hurt(damageSources().mobProjectile(this, guard), damage);
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel level) {
            if (shell()) {
                // Hitting somebody only tells who: the place would be their feet.
                var at = hit instanceof EntityHitResult struck ? struck.getEntity().getBoundingBox().getCenter() : hit.getLocation();
                var from = at.subtract(getDeltaMovement().normalize().scale(0.2));
                var shooter = getOwner() instanceof net.minecraft.server.level.ServerPlayer player ? player : null;
                Steam.burst(level, shooter, this, at, from, BLAST, damage, 0.8, target -> RobotArms.isEnemy(shooter, target)
                        || hit instanceof EntityHitResult direct && direct.getEntity() == target && RobotArms.mayHurt(shooter, target));
                discard();
                return;
            }
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, getItem()), getX(), getY(), getZ(), 10, 0.1, 0.1, 0.1, 0.12);
            level.playSound(null, blockPosition(), SoundEvents.CHAIN_BREAK, getSoundSource(), 0.8F, 0.8F);
            discard();
        }
    }
}
