package rpg.medievalrpg.caravan;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.mount.MountKind;

/** What pulls the cart: the animal of the race of the village, in its harness. Only {@link Convoy} tells it where to go. */
public final class CaravanBeast extends PathfinderMob {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(CaravanBeast.class, EntityDataSerializers.INT);
    @Nullable BlockPos village;

    public CaravanBeast(EntityType<? extends CaravanBeast> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.WATER, 6);
        setPathfindingMalus(PathType.WATER_BORDER, 2);
        getNavigation().setMaxVisitedNodesMultiplier(2.5F);
    }

    static AttributeSupplier.Builder attributes() {
        // It goes some two blocks a second, as fast as the caravans nobody sees.
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.22).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.FOLLOW_RANGE, 44).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, 0);
    }

    void kind(MountKind kind) {
        entityData.set(KIND, kind.ordinal());
    }

    public MountKind kind() {
        var all = MountKind.values();
        return all[Math.floorMod(entityData.get(KIND), all.length)];
    }

    @Override
    protected Component getTypeName() {
        return kind().title();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return kind().call();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 400;
    }

    @Override
    public float getVoicePitch() {
        return kind().voice();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return Convoy.ask(this, village, player, hand);
    }

    /** It never falls on the crops: it steps down onto them. */
    @Override
    protected void checkFallDamage(double y, boolean ground, BlockState state, BlockPos pos) {
        resetFallDistance();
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
