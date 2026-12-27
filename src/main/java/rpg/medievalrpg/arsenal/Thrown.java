package rpg.medievalrpg.arsenal;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** A knife or an axe in the air, and then in the ground until somebody picks it up. */
public final class Thrown extends AbstractArrow {
    private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(Thrown.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> RETURNING = SynchedEntityData.defineId(Thrown.class, EntityDataSerializers.BOOLEAN);
    /** Ticks in the ground before one with a name goes back, and the longest it stays away. */
    private static final int LIES = 6, AWAY = 60, WAITS = 6_000;
    /** It has hit somebody: it falls and hurts no more. */
    private boolean spent;
    /** One more of a fan, that is only there to hurt. */
    private boolean shadow;

    public Thrown(EntityType<? extends Thrown> type, Level level) {
        super(type, level);
    }

    Thrown(ServerLevel level, LivingEntity owner, ItemStack stack) {
        super(Arsenal.THROWN.get(), owner, level, stack, null);
        entityData.set(ITEM, stack.copy());
    }

    void shadow() {
        shadow = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ITEM, ItemStack.EMPTY);
        builder.define(RETURNING, false);
    }

    /** What is seen flying. */
    public ItemStack shown() {
        return entityData.get(ITEM);
    }

    public boolean still() {
        return inGround;
    }

    @Nullable
    private Relic relic() {
        return Armed.relic(getPickupItemStackOrigin());
    }

    private boolean returning() {
        return entityData.get(RETURNING);
    }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel) {
            if (shadow && (spent || inGroundTime > 20 || tickCount > 100)) {
                discard();
                return;
            }
            if (!shadow && relic() != null && !returning() && (spent || inGroundTime > LIES || tickCount > AWAY)) goBack();
            if (returning() && !bringBack()) return;
        }
        super.tick();
    }

    private void goBack() {
        if (!(getOwner() instanceof ServerPlayer owner) || !owner.isAlive() || owner.isSpectator() || owner.level() != level()) return;
        entityData.set(RETURNING, true);
        inGround = false;
        setNoPhysics(true);
        playSound(SoundEvents.TRIDENT_RETURN, 0.6F, 1.4F);
    }

    /** Straight to the hand that threw it; false once it is there or there is nobody to go to. */
    private boolean bringBack() {
        if (!(getOwner() instanceof ServerPlayer owner) || !owner.isAlive() || owner.isSpectator() || owner.level() != level()) {
            if (pickup == Pickup.ALLOWED) spawnAtLocation(getPickupItem(), 0.1F);
            discard();
            return false;
        }
        var way = owner.getEyePosition().subtract(0, 0.4, 0).subtract(position());
        if (way.lengthSqr() < 2.5) {
            if (pickup == Pickup.ALLOWED) {
                var back = getPickupItem();
                if (owner.getMainHandItem().isEmpty()) owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, back);
                else if (!owner.getInventory().add(back)) owner.drop(back, false);
                owner.playNotifySound(SoundEvents.ITEM_PICKUP, owner.getSoundSource(), 0.4F, 1.5F);
            }
            discard();
            return false;
        }
        setDeltaMovement(way.normalize().scale(Math.min(way.length(), 1.6)));
        hasImpulse = true;
        return true;
    }

    /** Nothing thrown is lost in the void if it knows the way home. */
    @Override
    protected void onBelowWorld() {
        if (!shadow && relic() != null && getOwner() instanceof ServerPlayer owner && owner.isAlive()) {
            if (pickup == Pickup.ALLOWED && !owner.getInventory().add(getPickupItem())) owner.drop(getPickupItem(), false);
        }
        super.onBelowWorld();
    }

    @Override
    protected double getDefaultGravity() {
        return returning() ? 0 : 0.05;
    }

    @Override
    @Nullable
    protected EntityHitResult findHitEntity(Vec3 from, Vec3 to) {
        return spent || returning() ? null : super.findHitEntity(from, to);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        var target = hit.getEntity();
        var stack = getPickupItemStackOrigin();
        var owner = getOwner();
        spent = true;
        var source = damageSources().thrown(this, owner == null ? this : owner);
        float damage = stack.getItem() instanceof ThrowingWeapon weapon ? weapon.damage() * (shadow ? 0.7F : 1) : 1;
        if (level() instanceof ServerLevel level) {
            damage = EnchantmentHelper.modifyDamage(level, stack, target, source, damage);
            // The knives of a fan arrive at once, and each has to be felt.
            if (relic() == Relic.STAR_KNIVES) target.invulnerableTime = 0;
        }
        if (target.hurt(source, damage) && target instanceof LivingEntity living) {
            if (level() instanceof ServerLevel level) EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, source, stack);
            doKnockback(living, source);
            if (owner instanceof ServerPlayer player && relic() != null) RelicPowers.thrownAt(player, relic(), living, this);
        }
        if (owner instanceof LivingEntity thrower) thrower.setLastHurtMob(target);
        setDeltaMovement(getDeltaMovement().multiply(-0.05, -0.1, -0.05));
        playSound(SoundEvents.TRIDENT_HIT, 0.7F, 1.5F);
    }

    @Override
    public ItemStack getWeaponItem() {
        return getPickupItemStackOrigin();
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(Items.STICK);
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.TRIDENT_HIT_GROUND;
    }

    /** One with a name is only for whoever threw it. */
    @Override
    public void playerTouch(Player player) {
        if (relic() == null || ownedBy(player) || getOwner() == null) super.playerTouch(player);
    }

    /** What can be picked up waits as long as anything else on the ground, and what there is only one of for ever. */
    @Override
    protected void tickDespawn() {
        if (pickup != Pickup.ALLOWED) super.tickDespawn();
        else if (relic() == null && inGroundTime > WAITS) discard();
    }

    @Override
    protected float getWaterInertia() {
        return relic() == Relic.HARPOON ? 0.99F : 0.7F;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("spent", spent);
        tag.putBoolean("shadow", shadow);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        spent = tag.getBoolean("spent");
        shadow = tag.getBoolean("shadow");
        entityData.set(ITEM, getPickupItemStackOrigin().copy());
    }

    @Override
    public boolean shouldRender(double x, double y, double z) {
        return true;
    }
}
