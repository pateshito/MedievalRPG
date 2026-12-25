package rpg.medievalrpg.sea;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.party.Parties;

/** What the cannons fire. It breaks ships and hurts people, and leaves the world as it is. */
public final class Cannonball extends Projectile implements ItemSupplier {
    /** How fast it leaves and how much it falls each tick. */
    static final double SPEED = 2.4, FALLS = 0.045;
    private float harm = 8;
    /** The ship that fired it: it does not hit it. */
    private int from = -1;

    public Cannonball(EntityType<? extends Cannonball> type, Level level) {
        super(type, level);
    }

    static void fire(ServerLevel level, Ship ship, Entity by, Vec3 at, Vec3 way, float harm) {
        var ball = SeaThings.BALL.get().create(level);
        if (ball == null) return;
        ball.setPos(at);
        ball.setOwner(by);
        ball.from = ship.getId();
        ball.harm = harm;
        ball.setDeltaMovement(way);
        ball.hasImpulse = true;
        level.addFreshEntity(ball);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void tick() {
        super.tick();
        var way = getDeltaMovement();
        Vec3 now = position(), next = now.add(way);
        if (level() instanceof ServerLevel level) {
            if (tickCount > 120) {
                discard();
                return;
            }
            Vec3 end = next;
            var wall = level.clip(new ClipContext(now, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            boolean stopped = wall.getType() != HitResult.Type.MISS;
            if (stopped) end = wall.getLocation();
            Ship struck = null;
            for (var ship : Ships.all(level)) {
                if (ship.getId() == from || !ship.solid() || !ship.near(now, way.length() + 2)) continue;
                var hit = ship.shape().hit(ship.toLocal(now), ship.toLocal(end), false);
                if (hit == null) continue;
                end = ship.toWorld(hit.getLocation());
                struck = ship;
            }
            var body = ProjectileUtil.getEntityHitResult(level, this, now, end, new AABB(now, end).inflate(1), this::canHitEntity, 0.4F);
            if (body != null) end = body.getLocation();
            if (body != null || struck != null || stopped) {
                strike(level, end, body == null ? struck : null);
                return;
            }
            if (level.getFluidState(blockPosition()).is(FluidTags.WATER)) {
                level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.8, getZ(), 40, 0.3, 0.6, 0.3, 0.3);
                level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1, getZ(), 8, 0.2, 0.8, 0.2, 0.02);
                level.playSound(null, blockPosition(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.5F, 0.6F);
                discard();
                return;
            }
        } else level().addParticle(ParticleTypes.SMOKE, true, getX(), getY() + 0.2, getZ(), 0, 0, 0);
        setPos(next);
        setDeltaMovement(way.add(0, -FALLS, 0));
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && target instanceof LivingEntity && !friends(target);
    }

    private boolean friends(Entity target) {
        var owner = getOwner();
        if (owner == target) return true;
        if (owner instanceof ServerPlayer player) return target instanceof ServerPlayer other && (Parties.together(player, other) || !player.server.isPvpAllowed());
        // The pirates do not shoot each other.
        return owner instanceof Pirate && target instanceof Pirate;
    }

    private void strike(ServerLevel level, Vec3 at, Ship ship) {
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 10, 0.4, 0.4, 0.4, 0.03);
        if (ship != null) level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState()), at.x, at.y, at.z, 30, 0.4, 0.4, 0.4, 0.2);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.6F, 1.2F);
        var source = damageSources().explosion(this, getOwner());
        for (var near : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(2.2), near -> near.isAlive() && !friends(near))) near.hurt(source, near.position().distanceToSqr(at) < 2 ? 10 : 6);
        if (ship != null && mayHarm(ship)) ship.harm(harm, getOwner());
        discard();
    }

    /** The ships of others are safe where players cannot hurt each other. */
    private boolean mayHarm(Ship ship) {
        if (!(getOwner() instanceof ServerPlayer player) || ship.hull() == null || ship.hull().owner == null) return true;
        var owner = player.server.getPlayerList().getPlayer(ship.hull().owner);
        return player.server.isPvpAllowed() && owner != null && owner != player && !Parties.together(player, owner);
    }

    @Override
    public ItemStack getItem() {
        return SeaThings.CANNONBALL.toStack();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128 * 128;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
