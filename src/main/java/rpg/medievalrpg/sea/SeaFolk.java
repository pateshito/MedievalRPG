package rpg.medievalrpg.sea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;

/** Those who live in the harbours: sailors with something to tell, and the shipwright, who builds and mends the ships. */
public final class SeaFolk extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> BUILDS = SynchedEntityData.defineId(SeaFolk.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> KIN = SynchedEntityData.defineId(SeaFolk.class, EntityDataSerializers.INT);
    /** The peoples who go to sea, one more time those who do it most. */
    private static final String[] PEOPLES = {"human", "human", "beastfolk", "elf", "dwarf", "gnome"};
    /** How far each goes from their place, and how many things the sailors have to say. */
    private static final int ROAMS = 9, STAYS = 3, TALES = 12;
    @Nullable private BlockPos home;
    private Direction sea = Direction.SOUTH;
    private int away, told;

    public SeaFolk(EntityType<? extends SeaFolk> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.STEP_HEIGHT, 1).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    /** Somebody new at {@code at}, who has the water towards {@code sea}. */
    @Nullable
    public static SeaFolk settle(ServerLevelAccessor level, BlockPos at, boolean builds, Direction sea) {
        var one = SeaThings.FOLK.get().create(level.getLevel());
        if (one == null) return null;
        RandomSource random = level.getRandom();
        one.entityData.set(BUILDS, builds);
        one.entityData.set(KIN, random.nextInt(PEOPLES.length) << 1 | random.nextInt(2));
        one.sea = sea;
        one.told = random.nextInt(TALES);
        one.dwell(at);
        one.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, sea.toYRot(), 0);
        one.setYHeadRot(one.getYRot());
        one.setYBodyRot(one.getYRot());
        return level.addFreshEntity(one) ? one : null;
    }

    private void dwell(BlockPos at) {
        home = at.immutable();
        restrictTo(home, builds() ? STAYS : ROAMS);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BUILDS, false).define(KIN, 0);
    }

    public boolean builds() {
        return entityData.get(BUILDS);
    }

    public ResourceLocation race() {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, PEOPLES[Math.floorMod(entityData.get(KIN) >> 1, PEOPLES.length)]);
    }

    public boolean female() {
        return (entityData.get(KIN) & 1) == 1;
    }

    /** Which way the water is. */
    public Direction sea() {
        return sea;
    }

    /** Where the ships that are asked for come alongside. */
    Vec3 waters() {
        return Vec3.atBottomCenterOf(home == null ? blockPosition() : home).add(Vec3.atLowerCornerOf(sea.getNormal()).scale(22));
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("entity.medievalrpg.sea_folk" + (builds() ? ".shipwright" : ""));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MoveTowardsRestrictionGoal(this, 0.9));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 5, 0.6F));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 0.7, 0.02F));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 20 != 0 || home == null) return;
        // Whoever has fallen into the water, or been taken away, is back at their post after a while.
        away = isInWater() || !home.closerThan(blockPosition(), ROAMS + 8) ? away + 1 : 0;
        if (away < 8 || !level().isLoaded(home)) return;
        away = 0;
        getNavigation().stop();
        stopRiding();
        teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server) {
            getNavigation().stop();
            getLookControl().setLookAt(player, 60, 30);
            playSound(female() ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_AMBIENT, 0.8F, female() ? 1.25F : 0.85F);
            if (builds()) Shipyard.open(server, this);
            else {
                server.displayClientMessage(Component.translatable("ship.medievalrpg.folk.says", getDisplayName(), Component.translatable("ship.medievalrpg.folk." + told)), false);
                told = (told + 1) % TALES;
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("builds", builds());
        tag.putInt("kin", entityData.get(KIN));
        tag.putInt("sea", sea.get2DDataValue());
        tag.putInt("told", told);
        if (home != null) tag.putLong("home", home.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(BUILDS, tag.getBoolean("builds"));
        entityData.set(KIN, tag.getInt("kin"));
        sea = Direction.from2DDataValue(tag.getInt("sea"));
        told = Math.floorMod(tag.getInt("told"), TALES);
        if (tag.contains("home")) dwell(BlockPos.of(tag.getLong("home")));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurt(source, amount);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity other) {}

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }
}
