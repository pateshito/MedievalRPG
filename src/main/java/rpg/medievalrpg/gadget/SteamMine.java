package rpg.medievalrpg.gadget;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.util.Mth;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.Specialty;

import java.util.UUID;

/**
 * Waits on the ground for an enemy of its gnome and bursts under them. While the gnome is away it does nothing. That of the
 * inventors has legs and goes for the enemies it sees.
 */
public final class SteamMine extends Entity {
    private static final double RADIUS = 3;
    private static final double DAMAGE = 9;
    /** Ticks before it is ready, to step back. */
    private static final int ARMED = 20;
    private static final double SIGHT = 10, PACE = 0.2;
    private static final EntityDataAccessor<Boolean> WALKS = SynchedEntityData.defineId(SteamMine.class, EntityDataSerializers.BOOLEAN);
    @Nullable
    private LivingEntity quarry;
    @Nullable
    private UUID owner;

    public SteamMine(EntityType<? extends SteamMine> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    void setOwner(UUID owner) {
        this.owner = owner;
    }

    void giveLegs() {
        entityData.set(WALKS, true);
    }

    public boolean walks() {
        return entityData.get(WALKS);
    }

    private ItemStack item() {
        return new ItemStack(walks() ? Gadgets.WALKING_MINE.get() : Gadgets.STEAM_MINE.get());
    }

    /** One with legs climbs what somebody on foot can. */
    @Override
    public float maxUpStep() {
        return walks() ? 1.05F : super.maxUpStep();
    }

    /** Goes straight for the nearest enemy it sees. */
    private void chase(ServerLevel level, ServerPlayer gnome) {
        if (tickCount % 10 == 0) {
            quarry = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SIGHT, 4, SIGHT), target -> Steam.threatens(gnome, target)
                    && level.clip(new ClipContext(position().add(0, 0.3, 0), target.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS)
                    .stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        }
        if (quarry == null || !quarry.isAlive()) return;
        var way = quarry.position().subtract(position()).multiply(1, 0, 1);
        if (way.lengthSqr() < 0.01) return;
        way = way.normalize();
        setDeltaMovement(way.x * PACE, getDeltaMovement().y, way.z * PACE);
        setYRot((float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90);
        if (tickCount % 6 == 0) playSound(SoundEvents.CHAIN_STEP, 0.4F, 1.8F);
    }

    @Nullable
    public UUID getOwnerUUID() {
        return owner;
    }

    @Override
    public void tick() {
        super.tick();
        applyGravity();
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().multiply(0.5, 0.98, 0.5));
        if (!(level() instanceof ServerLevel level) || tickCount < ARMED) return;
        if (tickCount % 30 == 0) level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 1, 0.02, 0, 0.02, 0.01);
        var gnome = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (gnome == null || gnome.level() != level) return;
        if (walks() && Specialty.INVENTION.rank(gnome) >= 1) chase(level, gnome);
        if (tickCount % 2 != 0) return;
        if (level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.35, 0.4, 0.35), target -> Steam.threatens(gnome, target)).isEmpty()) return;
        var at = position().add(0, 0.2, 0);
        discard();
        Steam.burst(level, gnome, this, at, at, RADIUS, Gnomes.craft(gnome, DAMAGE), 0.6, target -> Steam.threatens(gnome, target));
    }

    /** Its gnome takes it back with either button. */
    private boolean takenBy(Player player) {
        if (!(player instanceof ServerPlayer user) || isRemoved()) return false;
        if (owner != null && !owner.equals(user.getUUID()) && !user.isCreative()) {
            user.displayClientMessage(net.minecraft.network.chat.Component.translatable("gadget.medievalrpg.not_yours"), true);
            return false;
        }
        discard();
        playSound(SoundEvents.IRON_TRAPDOOR_OPEN, 0.7F, 1.5F);
        if (!user.hasInfiniteMaterials()) user.getInventory().placeItemBackInInventory(item());
        return true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        return takenBy(player) ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.getDirectEntity() instanceof Player player && takenBy(player);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public ItemStack getPickResult() {
        return item();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.04;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(WALKS, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        entityData.set(WALKS, tag.getBoolean("Walks"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (owner != null) tag.putUUID("Owner", owner);
        if (walks()) tag.putBoolean("Walks", true);
    }
}
