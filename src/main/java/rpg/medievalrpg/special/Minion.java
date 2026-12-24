package rpg.medievalrpg.special;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * A creature that fights for a player: an enemy raised from the dead, the beast of a beast master, one of its spirits
 * or one of the rats of a ratman.
 * It looks like the creature in its form, which only the client makes. It is never saved: the risen go with their master
 * and the beast lives in {@link Bond}.
 */
public final class Minion extends PathfinderMob implements OwnableEntity {
    public enum Kind { RISEN, BEAST, SPIRIT, RAT }

    private static final Map<ServerPlayer, List<Minion>> ALL = new WeakHashMap<>();
    private static final double SIGHT = 12, STRAY = 24;
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Minion.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Minion.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> FORM = SynchedEntityData.defineId(Minion.class, EntityDataSerializers.COMPOUND_TAG);
    /** Ticks left, or -1 for one that stays. */
    private int life = -1;
    private int hurtAt = -200, leapt;
    /** Level of a beast; 0 for the others. */
    int level;
    @Nullable
    Species species;

    public Minion(EntityType<? extends Minion> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = 0;
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.FOLLOW_RANGE, 28).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.ATTACK_KNOCKBACK, 0.2);
    }

    /** Before it is put in the world. {@code form} needs at least the id of the creature it looks like. */
    void become(ServerPlayer owner, Kind kind, CompoundTag form, double health, double damage, double speed, float scale, int life) {
        entityData.set(OWNER, Optional.of(owner.getUUID()));
        entityData.set(KIND, kind.ordinal());
        entityData.set(FORM, form);
        this.life = life;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health * (1 + SkillService.bonus(owner, "minion_health")));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(damage * (1 + SkillService.bonus(owner, "minion_damage")));
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);
        getAttribute(Attributes.SCALE).setBaseValue(scale);
        setHealth(getMaxHealth());
        refreshDimensions();
        var all = ALL.computeIfAbsent(owner, any -> new ArrayList<>());
        if (!all.contains(this)) all.add(this);
    }

    /** All that fight for {@code owner} in their world: beast, risen and spirits. */
    static List<Minion> of(ServerPlayer owner) {
        var all = ALL.get(owner);
        if (all == null) return List.of();
        all.removeIf(minion -> minion.isRemoved() || !minion.isAlive() || minion.level() != owner.level());
        return List.copyOf(all);
    }

    static void forget(ServerPlayer owner) {
        ALL.remove(owner);
    }

    public Kind kind() {
        return Kind.values()[Math.clamp(entityData.get(KIND), 0, Kind.values().length - 1)];
    }

    public CompoundTag form() {
        return entityData.get(FORM);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(KIND, 0);
        builder.define(FORM, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
        super.onSyncedDataUpdated(data);
        if (FORM.equals(data)) refreshDimensions();
    }

    /** The body of what it looks like. */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        var id = net.minecraft.resources.ResourceLocation.tryParse(form().getString("id"));
        var type = id == null || form().isEmpty() ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null) return super.getDefaultDimensions(pose);
        var size = type.getDimensions();
        return form().contains("Size") ? size.scale(form().getInt("Size") + 1) : size;
    }

    @Override
    @Nullable
    public UUID getOwnerUUID() {
        return entityData.get(OWNER).orElse(null);
    }

    /** Its master, while they are in the same world. */
    @Nullable
    ServerPlayer master() {
        if (!(level() instanceof ServerLevel level) || getOwnerUUID() == null) return null;
        var owner = level.getServer().getPlayerList().getPlayer(getOwnerUUID());
        return owner != null && owner.level() == level && !owner.isRemoved() ? owner : null;
    }

    // ---- what it does

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(3, new Follow());
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    /** Stays near its master when there is nobody to fight. */
    private final class Follow extends Goal {
        private int again;

        Follow() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            var master = master();
            return master != null && !master.isSpectator() && getTarget() == null && distanceToSqr(master) > 25;
        }

        @Override
        public boolean canContinueToUse() {
            var master = master();
            return master != null && getTarget() == null && distanceToSqr(master) > 9;
        }

        @Override
        public void start() {
            again = 0;
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            var master = master();
            if (master == null) return;
            getLookControl().setLookAt(master, 10, getMaxHeadXRot());
            if (--again > 0) return;
            again = 10;
            getNavigation().moveTo(master, distanceToSqr(master) > 100 ? 1.35 : 1.1);
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        var master = master();
        if (master == null || life == 0) {
            crumble();
            return;
        }
        if (life > 0) life--;
        if (tickCount % 10 == 0) {
            if (distanceToSqr(master) > STRAY * STRAY) {
                setTarget(null);
                come(master);
            }
            setTarget(choose(master));
        }
        if (kind() != Kind.BEAST) return;
        if (level >= Bond.TRICKS[0] && tickCount % 80 == 0) {
            for (var mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(8), near -> near.getTarget() == master && Blows.threatens(master, near))) mob.setTarget(this);
        }
        if (level >= Bond.TRICKS[2] && getTarget() != null && tickCount - leapt > 160 && onGround() && distanceToSqr(getTarget()) > 12 && distanceToSqr(getTarget()) < 80) leap(getTarget());
        int every = level >= Bond.TRICKS[3] ? 20 : 60;
        if (tickCount % every == 0 && tickCount - hurtAt > (level >= Bond.TRICKS[3] ? 40 : 120)) heal(1);
    }

    /** Whoever its master fights, whoever fights its master, or the enemy nearest to them. */
    @Nullable
    private LivingEntity choose(ServerPlayer master) {
        var now = getTarget();
        var struck = master.getLastHurtMob();
        if (struck != null && struck != now && master.tickCount - master.getLastHurtMobTimestamp() < 60 && good(master, struck)) return struck;
        if (now != null && good(master, now)) return now;
        var attacker = master.getLastHurtByMob();
        if (attacker != null && master.tickCount - master.getLastHurtByMobTimestamp() < 200 && good(master, attacker)) return attacker;
        if (getLastHurtByMob() != null && good(master, getLastHurtByMob())) return getLastHurtByMob();
        return level().getEntitiesOfClass(LivingEntity.class, master.getBoundingBox().inflate(SIGHT, 5, SIGHT), near -> Blows.threatens(master, near) && hasLineOfSight(near)).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    private boolean good(ServerPlayer master, LivingEntity target) {
        return target.level() == level() && target.isAlive() && SkillService.hostileTo(master, target) && !target.isAlliedTo((Entity) master) && target.distanceToSqr(master) < STRAY * STRAY;
    }

    /** To the side of {@code master}, if there is room. */
    void come(ServerPlayer master) {
        for (int i = 0; i < 12; i++) {
            double angle = random.nextDouble() * Math.PI * 2, away = 1.5 + random.nextDouble() * 1.5;
            var at = Fixture.floor(master.serverLevel(), master.position().add(Math.cos(angle) * away, 0.5, Math.sin(angle) * away));
            if (at == null || Math.abs(at.y - master.getY()) > 2.5 || !level().noCollision(this, getBoundingBox().move(at.subtract(position())))) continue;
            moveTo(at.x, at.y, at.z, getYRot(), getXRot());
            getNavigation().stop();
            return;
        }
        moveTo(master.getX(), master.getY(), master.getZ(), getYRot(), getXRot());
        getNavigation().stop();
    }

    void leap(LivingEntity target) {
        leapt = tickCount;
        var way = target.position().subtract(position());
        double far = Math.max(0.1, way.horizontalDistance());
        setDeltaMovement(way.x / far * Math.min(1.4, far * 0.2), 0.38 + Math.max(0, way.y * 0.08), way.z / far * Math.min(1.4, far * 0.2));
        hasImpulse = true;
        lookAt(target, 180, 90);
        setTarget(target);
        playSound(voice(), 1, 0.9F);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        var master = master();
        if (master == null || !(target instanceof LivingEntity victim)) return false;
        boolean hurt = Blows.strike(master, this, victim, getAttributeValue(Attributes.ATTACK_DAMAGE), false, getAttributeValue(Attributes.ATTACK_KNOCKBACK), position());
        // The kill is of its master, but the victim turns on who bites it.
        if (hurt) victim.setLastHurtByMob(this);
        if (hurt && kind() == Kind.BEAST) {
            if (level >= Bond.TRICKS[1]) victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), this);
        }
        if (hurt) setLastHurtMob(target);
        return hurt;
    }

    // ---- what is done to it

    @Override
    public boolean hurt(DamageSource source, float amount) {
        var master = master();
        var attacker = source.getEntity();
        if (master != null && attacker != null) {
            if (attacker == master || attacker.isAlliedTo((Entity) master) && attacker instanceof LivingEntity) return false;
            if (attacker instanceof Player other && !other.canHarmPlayer(master)) return false;
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt) hurtAt = tickCount;
        return hurt;
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        var master = master();
        return super.isAlliedTo(other) || master != null && (other == master || master.isAlliedTo(other) || other instanceof Minion minion && master.getUUID().equals(minion.getOwnerUUID()));
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        var master = master();
        if (master != null && kind() == Kind.BEAST) Beasts.fell(master, this);
    }

    /** Back to dust, or to wherever spirits go. */
    void crumble() {
        if (level() instanceof ServerLevel level) {
            level.sendParticles(kind() == Kind.SPIRIT ? ParticleTypes.SOUL : ParticleTypes.POOF, getX(), getY(0.5), getZ(), 16, getBbWidth() / 3, getBbHeight() / 4, getBbWidth() / 3, 0.03);
        }
        discard();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (kind() != Kind.BEAST || !player.getUUID().equals(getOwnerUUID())) return super.mobInteract(player, hand);
        if (player instanceof ServerPlayer master) Beasts.tend(master, this, player.getItemInHand(hand));
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {}

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    public ItemStack getPickResult() {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        // It leaps for a living.
        return super.causeFallDamage(distance, multiplier * 0.3F, source);
    }

    private SoundEvent voice() {
        return species != null ? species.voice.get() : kind() == Kind.RAT ? SoundEvents.SILVERFISH_AMBIENT : kind() == Kind.RISEN ? SoundEvents.SKELETON_AMBIENT : SoundEvents.WOLF_GROWL;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return voice();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return kind() == Kind.RAT ? SoundEvents.SILVERFISH_HURT : kind() == Kind.RISEN ? SoundEvents.SKELETON_HURT : SoundEvents.WOLF_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return kind() == Kind.RAT ? SoundEvents.SILVERFISH_DEATH : kind() == Kind.RISEN ? SoundEvents.SKELETON_DEATH : SoundEvents.WOLF_DEATH;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
