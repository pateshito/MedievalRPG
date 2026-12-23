package rpg.medievalrpg.gadget;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.mixin.FlyingTicksAccess;

/**
 * A hook at the end of a cable. Once it bites a block, the client of whoever shot it pulls them to it ({@code
 * GadgetClient}), as with the jetpack; here is decided when it lets go.
 */
public final class CableHook extends ThrowableProjectile {
    static final float SPEED = 2;
    /** Length of the cable, and how much farther it stretches before it lets go. */
    public static final double REACH = 24;
    private static final double SLACK = 6;
    /** Ticks somebody can hang from it. */
    private static final int HOLD = 200;
    private static final EntityDataAccessor<Boolean> ANCHORED = SynchedEntityData.defineId(CableHook.class, EntityDataSerializers.BOOLEAN);
    private int held;

    public CableHook(EntityType<? extends CableHook> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    CableHook(Level level, LivingEntity shooter) {
        super(Gadgets.HOOK.get(), shooter, level);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ANCHORED, false);
    }

    public boolean anchored() {
        return entityData.get(ANCHORED);
    }

    /** The hook of {@code player}, if there is one out. */
    @Nullable
    public static CableHook of(Player player) {
        var hooks = player.level().getEntitiesOfClass(CableHook.class, player.getBoundingBox().inflate(REACH + SLACK + 2),
                hook -> hook.isAlive() && hook.getOwner() == player);
        return hooks.isEmpty() ? null : hooks.getFirst();
    }

    /** Whether there was a cable to let go of. */
    static boolean letGo(ServerPlayer player) {
        var hook = of(player);
        if (hook == null) return false;
        hook.release();
        return true;
    }

    private void release() {
        playSound(SoundEvents.CHAIN_BREAK, 0.6F, 1.4F);
        discard();
    }

    /** What to pull {@code player} to, a little below the hook so that it is in reach of the hands. */
    public Vec3 pull(Player player) {
        return position().subtract(player.position().add(0, player.getBbHeight() * 0.8, 0));
    }

    @Override
    public void tick() {
        if (anchored()) baseTick();
        else super.tick();
        if (level().isClientSide() || isRemoved()) return;
        if (!(getOwner() instanceof ServerPlayer player) || !holds(player)) {
            release();
            return;
        }
        if (!anchored()) return;
        if (++held > HOLD || level().getBlockState(net.minecraft.core.BlockPos.containing(position().add(getViewVector(1).scale(0.1)))).isAir()) {
            release();
            return;
        }
        // A fall is only forgotten once it has been stopped.
        if (player.getKnownMovement().y > -0.4) player.resetFallDistance();
        ((FlyingTicksAccess) player.connection).medievalrpg$setAboveGroundTicks(0);
    }

    private boolean holds(ServerPlayer player) {
        double reach = REACH + (anchored() ? SLACK : 0);
        return player.isAlive() && player.level() == level() && !player.isPassenger() && !player.isSpectator() && !player.isShiftKeyDown()
                && player.getEyePosition().distanceToSqr(position()) < reach * reach
                && (player.getItemInHand(InteractionHand.MAIN_HAND).getItem() instanceof CableHookItem
                || player.getItemInHand(InteractionHand.OFF_HAND).getItem() instanceof CableHookItem);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return false;
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (!(getOwner() instanceof ServerPlayer player)) return;
        // Turned to the block, which is how it finds it afterwards.
        var into = Vec3.atLowerCornerOf(hit.getDirection().getOpposite().getNormal());
        setDeltaMovement(Vec3.ZERO);
        setPos(hit.getLocation());
        setYRot((float) Math.toDegrees(Math.atan2(-into.x, into.z)));
        setXRot((float) -Math.toDegrees(Math.asin(into.y)));
        entityData.set(ANCHORED, true);
        hasImpulse = true;
        playSound(SoundEvents.CHAIN_PLACE, 1, 0.8F);
        playSound(SoundEvents.ANVIL_LAND, 0.25F, 1.8F);
        for (var hand : InteractionHand.values()) {
            var gun = player.getItemInHand(hand);
            if (!(gun.getItem() instanceof CableHookItem)) continue;
            gun.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            break;
        }
    }
}
