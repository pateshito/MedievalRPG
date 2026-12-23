package rpg.medievalrpg.gadget;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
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

import java.util.UUID;

/** Waits on the ground for an enemy of its gnome and bursts under them. While the gnome is away it does nothing. */
public final class SteamMine extends Entity {
    private static final double RADIUS = 3;
    private static final double DAMAGE = 9;
    /** Ticks before it is ready, to step back. */
    private static final int ARMED = 20;
    @Nullable
    private UUID owner;

    public SteamMine(EntityType<? extends SteamMine> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    void setOwner(UUID owner) {
        this.owner = owner;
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
        if (!(level() instanceof ServerLevel level) || tickCount < ARMED || tickCount % 2 != 0) return;
        if (tickCount % 30 == 0) level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 1, 0.02, 0, 0.02, 0.01);
        var gnome = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (gnome == null || gnome.level() != level) return;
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
        if (!user.hasInfiniteMaterials()) user.getInventory().placeItemBackInInventory(new ItemStack(Gadgets.STEAM_MINE.get()));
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
        return new ItemStack(Gadgets.STEAM_MINE.get());
    }

    @Override
    protected double getDefaultGravity() {
        return 0.04;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (owner != null) tag.putUUID("Owner", owner);
    }
}
