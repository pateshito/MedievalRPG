package rpg.medievalrpg.story;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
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
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;

/**
 * Somebody of the main story, to talk to. They are never saved nor hurt: they come when somebody's story asks for them
 * ({@link Story#wants}) and are gone, in a puff of ink, once nobody near needs them any more.
 */
public final class Figure extends PathfinderMob {
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(Figure.class, EntityDataSerializers.BYTE);
    private static final int ALONE = 100;
    static final double SIGHT = 56;
    private int alone;
    private WeakReference<ServerPlayer> listener = new WeakReference<>(null);

    public Figure(EntityType<? extends Figure> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.STEP_HEIGHT, 1).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, (byte) 0);
    }

    public FigureKind kind() {
        return FigureKind.byId(entityData.get(KIND));
    }

    void become(FigureKind kind) {
        entityData.set(KIND, (byte) kind.ordinal());
        getAttribute(Attributes.SCALE).setBaseValue(kind.scale);
        refreshDimensions();
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("story.medievalrpg.figure." + kind().id());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.8, 0.004F) {
            @Override
            public boolean canUse() {
                return kind() == FigureKind.CHRONICLER && listener() == null && level().dimension() == Level.OVERWORLD && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return listener() == null && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 14, 1));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    /** Who they are talking to, or null. */
    @Nullable
    private ServerPlayer listener() {
        var player = listener.get();
        return player != null && player.isAlive() && player.level() == level() && player.distanceToSqr(this) < 9 * 9 && Story.listening(player, this) ? player : null;
    }

    void talkTo(ServerPlayer player) {
        listener = new WeakReference<>(player);
        getNavigation().stop();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        var level = (ServerLevel) level();
        var player = listener();
        if (player != null) {
            getNavigation().stop();
            getLookControl().setLookAt(player, 30, 30);
        }
        if (kind() == FigureKind.CORRECTOR && tickCount % 12 == 0) level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 0.1, getZ(), 1, 0.3, 0, 0.3, 0);
        if (tickCount % 20 != 0) return;
        boolean needed = level.players().stream().anyMatch(other -> other.distanceToSqr(this) < SIGHT * SIGHT && Story.wants(other, kind()));
        alone = needed ? 0 : alone + 20;
        if (alone >= ALONE) vanish();
    }

    /** They were never there. */
    void vanish() {
        if (level() instanceof ServerLevel level) puff(level, this);
        discard();
    }

    static void puff(ServerLevel level, Entity at) {
        level.sendParticles(ParticleTypes.SQUID_INK, at.getX(), at.getY() + 1, at.getZ(), 30, 0.3, 0.6, 0.3, 0.02);
        level.playSound(null, at.blockPosition(), SoundEvents.BOOK_PAGE_TURN, at.getSoundSource(), 1.4F, 0.7F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server) Story.talk(server, this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        // Nobody can hurt somebody made of ink: it splashes, and that is all.
        if (level() instanceof ServerLevel level && source.getEntity() != null) level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY(0.6), getZ(), 6, 0.2, 0.3, 0.2, 0.01);
        return false;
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
    public boolean shouldBeSaved() {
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
