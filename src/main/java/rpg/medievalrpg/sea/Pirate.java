package rpg.medievalrpg.sea;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;

import java.util.EnumSet;

/**
 * One of those who sail under the black flag, or the captain of them all. On a ship they find their own way over the deck,
 * cross to that of whoever they rob and come back; on land they are like any other bandit.
 */
public final class Pirate extends Monster {
    private static final EntityDataAccessor<Integer> KIN = SynchedEntityData.defineId(Pirate.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DOES = SynchedEntityData.defineId(Pirate.class, EntityDataSerializers.BYTE);
    /** What they are seen doing. */
    public static final byte STANDS = 0, LEAPS = 1, YIELDS = 2, AIMS = 3, WHIRLS = 4;
    /** Who goes robbing, and the size of each; the last ones have been dead for a while. */
    private static final String[] PEOPLES = {"human", "human", "beastfolk", "goblin", "orc", "dark_elf", "ratman", "undead"};
    private static final double[] SIZES = {1, 1, 1, 0.74, 1.08, 1, 0.82, 1};
    static final int DEAD = PEOPLES.length - 1;
    public static final int CAPTAINS = 10;
    private static final int CROSSING = 22, BEGS = 4;

    /** The ship they belong to and where on it they stand. */
    @Nullable private Ship home;
    private BlockPos post = BlockPos.ZERO;
    /** What they keep on land. */
    @Nullable private BlockPos keeps;
    /** Crossing: how long still, from where and to where. */
    private int crossing;
    private Vec3 from = Vec3.ZERO, spot = Vec3.ZERO;
    @Nullable private Ship into;
    private boolean drifts;
    private int wet, idle, rest, shot, pistol = 60, whirl = 80, roar = 40, windup, said;
    @Nullable private LivingEntity mark;
    @Nullable private ServerBossEvent bar;

    public Pirate(EntityType<? extends Pirate> type, Level level) {
        super(type, level);
        xpReward = captain() ? 60 : 9;
        if (captain() && !level.isClientSide) {
            bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
            bar.setVisible(false);
        }
    }

    static AttributeSupplier.Builder attributes(boolean captain) {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, captain ? 130 : 26).add(Attributes.ATTACK_DAMAGE, captain ? 4 : 1.5).add(Attributes.MOVEMENT_SPEED, captain ? 0.31 : 0.3)
                .add(Attributes.ARMOR, captain ? 9 : 3).add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1.05).add(Attributes.SCALE, captain ? 1.12 : 1).add(Attributes.KNOCKBACK_RESISTANCE, captain ? 0.6 : 0.1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIN, 0).define(DOES, STANDS);
    }

    // ---- who they are

    public boolean captain() {
        return getType() == SeaThings.PIRATE_CAPTAIN.get();
    }

    public ResourceLocation race() {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, PEOPLES[Math.floorMod(entityData.get(KIN) >> 1 & 15, PEOPLES.length)]);
    }

    public boolean female() {
        return (entityData.get(KIN) & 1) == 1;
    }

    public boolean dead() {
        return Math.floorMod(entityData.get(KIN) >> 1 & 15, PEOPLES.length) == DEAD;
    }

    public byte does() {
        return entityData.get(DOES);
    }

    public boolean yields() {
        return does() == YIELDS;
    }

    /** Which of the names a captain has. */
    int called() {
        return entityData.get(KIN) >> 5;
    }

    /** Dresses and arms them. {@code cursed} are those who died at sea. */
    void enlist(RandomSource random, boolean cursed, boolean shoots) {
        int people = cursed ? DEAD : random.nextInt(DEAD);
        // A captain has to be looked up to.
        if (captain() && SIZES[people] < 1) people = 0;
        entityData.set(KIN, random.nextInt(2) | people << 1 | random.nextInt(CAPTAINS) << 5);
        getAttribute(Attributes.SCALE).setBaseValue(SIZES[people] * (captain() ? 1.12 : 1));
        // Of that size before they stand anywhere: growing on a deck, they would fall through it.
        refreshDimensions();
        if (captain()) {
            setItemSlot(EquipmentSlot.MAINHAND, SeaThings.SABRE.toStack());
            setItemSlot(EquipmentSlot.HEAD, SeaThings.TRICORNE.toStack());
        } else setItemSlot(EquipmentSlot.MAINHAND, shoots ? new ItemStack(Items.CROSSBOW) : random.nextInt(4) == 0 ? new ItemStack(Items.IRON_AXE) : SeaThings.CUTLASS.toStack());
        for (var slot : EquipmentSlot.values()) setDropChance(slot, 0);
        setHealth(getMaxHealth());
        if (bar != null) bar.setName(getDisplayName());
    }

    /** Leaves one of them on land to keep a place. */
    @Nullable
    public static Pirate settle(ServerLevelAccessor level, BlockPos at, boolean captain, boolean cursed) {
        var one = (captain ? SeaThings.PIRATE_CAPTAIN : SeaThings.PIRATE).get().create(level.getLevel());
        if (one == null) return null;
        one.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        one.enlist(level.getRandom(), cursed, !captain && level.getRandom().nextInt(3) == 0);
        one.keep(at);
        return level.addFreshEntity(one) ? one : null;
    }

    private void keep(BlockPos at) {
        keeps = at.immutable();
        restrictTo(keeps, 13);
        setPersistenceRequired();
    }

    /** A place on {@code ship} from now on. */
    void sign(Ship ship, BlockPos post) {
        home = ship;
        this.post = post;
    }

    @Nullable
    Ship home() {
        return home;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        enlist(level.getRandom(), false, level.getRandom().nextInt(3) == 0);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected Component getTypeName() {
        return captain() ? Component.translatable("ship.medievalrpg.captain." + called()) : super.getTypeName();
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        // Whoever has given up has thrown away what they had.
        return yields() ? net.minecraft.world.level.storage.loot.BuiltInLootTables.EMPTY : ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "entities/pirate" + (captain() ? "_captain" : "")));
    }

    // ---- what they do

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Aboard());
        goalSelector.addGoal(2, new Ashore());
        goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 0.9));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Pirate.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !yields() && !(target instanceof Pirate) && super.canAttack(target);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return other instanceof Pirate || super.isAlliedTo(other);
    }

    /** Over the water to a place of {@code ship}, holding on to a rope. */
    void cross(Ship ship, Vec3 local) {
        if (crossing > 0) return;
        into = ship;
        spot = local;
        from = position();
        crossing = CROSSING;
        stopRiding();
        noPhysics = true;
        setNoGravity(true);
        entityData.set(DOES, LEAPS);
        playSound(SoundEvents.LEASH_KNOT_PLACE, 1.5F, 0.6F);
        shout();
    }

    boolean crossing() {
        return crossing > 0;
    }

    private void shout() {
        playSound(dead() ? SoundEvents.DROWNED_AMBIENT : SoundEvents.PILLAGER_CELEBRATE, 1.4F, female() ? 1.3F : 0.8F + random.nextFloat() * 0.2F);
    }

    @Override
    public void tick() {
        if (crossing > 0 && !level().isClientSide) fly();
        super.tick();
        if (bar != null) {
            bar.setProgress(getHealth() / getMaxHealth());
            bar.setVisible(isAlive() && (getTarget() != null || mark != null || home != null && home.crew != null && home.crew.engaged()));
        }
    }

    private void fly() {
        crossing--;
        if (into == null || into.isRemoved() || !into.solid()) {
            land();
            return;
        }
        float t = 1 - crossing / (float) CROSSING;
        var to = into.toWorld(spot);
        var at = from.lerp(to, t).add(0, 4 * 3.2 * t * (1 - t), 0);
        setPos(at);
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        var way = to.subtract(from);
        setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
        yBodyRot = yHeadRot = getYRot();
        if (crossing > 0) return;
        land();
        setPos(to.add(0, 0.02, 0));
        playSound(SoundEvents.PLAYER_BIG_FALL, 1, 0.8F);
    }

    private void land() {
        crossing = 0;
        into = null;
        noPhysics = false;
        setNoGravity(false);
        if (does() == LEAPS) entityData.set(DOES, STANDS);
    }

    @Override
    public void travel(Vec3 way) {
        if (crossing <= 0) super.travel(way);
    }

    /** The fight is lost: down with the weapons. */
    void giveUp() {
        if (yields() || captain() || !isAlive()) return;
        entityData.set(DOES, YIELDS);
        windup = 0;
        mark = null;
        setTarget(null);
        if (!getMainHandItem().isEmpty()) playSound(SoundEvents.ANVIL_PLACE, 0.4F, 1.8F);
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        said = random.nextInt(BEGS);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!yields() || hand != InteractionHand.MAIN_HAND) return super.mobInteract(player, hand);
        if (player instanceof ServerPlayer server) {
            server.displayClientMessage(Component.translatable("ship.medievalrpg.folk.says", getDisplayName(), Component.translatable("ship.medievalrpg.pirates.begs." + said)), false);
            said = (said + 1) % BEGS;
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Everything they do while they have a deck under them, or ought to. */
    private final class Aboard extends Goal {
        Aboard() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return home != null || crossing > 0 || Ships.under(Pirate.this) != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            windup = 0;
            mark = null;
        }

        @Override
        public void tick() {
            if (crossing > 0) return;
            if (rest > 0) rest--;
            if (shot > 0) shot--;
            var ship = Ships.under(Pirate.this);
            if (ship == null) {
                overboard();
                return;
            }
            wet = 0;
            if (yields()) {
                // Back to their own, out of the way.
                if (ship != home && home != null && home.solid() && tickCount % 20 == 0) cross(home, onDeck());
                else stand(ship);
                return;
            }
            if (mark == null || tickCount % 10 == 0) mark = foe(ship);
            setTarget(mark);
            if (mark == null) {
                if (ship != home && home != null && home.solid() && ++idle > 60 && home.position().distanceToSqr(position()) < 50 * 50) {
                    idle = 0;
                    cross(home, onDeck());
                } else afar(ship);
                return;
            }
            idle = 0;
            if (captain() && tricks(ship)) return;
            var here = ship.toLocal(position());
            var there = ship.toLocal(mark.position());
            double far = here.distanceTo(there), flat = here.subtract(there).horizontalDistance();
            getLookControl().setLookAt(mark, 40, 40);
            if (getMainHandItem().is(Items.CROSSBOW) && far > 3.5 && sees(ship, mark)) {
                hold(ship);
                shoot(mark, 45);
                return;
            }
            if (flat < 1.5 + getBbWidth() / 2 + mark.getBbWidth() / 2 && Math.abs(here.y - there.y) < 1.7) {
                if (flat > 1.1) walk(ship, there, 1);
                if (rest == 0) {
                    rest = captain() ? 18 : 24 + random.nextInt(8);
                    swing(InteractionHand.MAIN_HAND);
                    if (getMainHandItem().is(Items.CROSSBOW)) mark.hurt(damageSources().mobAttack(Pirate.this), 3);
                    else doHurtTarget(mark);
                    if (random.nextInt(5) == 0) shout();
                }
                return;
            }
            var next = ship.shape().footing().next(here, there);
            if (next != null) walk(ship, next, 1.1);
        }

        /** Whom they fight on this deck. */
        @Nullable
        private LivingEntity foe(Ship ship) {
            LivingEntity best = null;
            double least = Double.MAX_VALUE;
            for (var player : level().players()) {
                double far = player.distanceToSqr(Pirate.this);
                if (far > 45 * 45 || far > least || !canAttack(player) || Ships.under(player) != ship) continue;
                least = far;
                best = player;
            }
            if (best == null && getLastHurtByMob() instanceof LivingEntity other && other.isAlive() && canAttack(other) && Ships.under(other) == ship) best = other;
            return best;
        }

        /** Nobody aboard to fight: those with crossbows shoot at whoever is in reach, and the rest stand by. */
        private void afar(Ship ship) {
            LivingEntity far = null;
            if (home != null && home.crew != null && home.crew.engaged() || home == null) for (var player : level().players()) if (canAttack(player) && player.distanceToSqr(Pirate.this) < 30 * 30 && (far == null || player.distanceToSqr(Pirate.this) < far.distanceToSqr(Pirate.this))) far = player;
            stand(ship);
            if (far == null) return;
            getLookControl().setLookAt(far, 30, 30);
            if (getMainHandItem().is(Items.CROSSBOW)) shoot(far, 70);
            else if (random.nextInt(50) == 0) {
                // They cannot wait.
                swing(InteractionHand.MAIN_HAND);
                shout();
            }
        }

        /** To their post and there they stay. */
        private void stand(Ship ship) {
            var at = ship.toLocal(position());
            var to = ship == home ? Vec3.atLowerCornerOf(post) : at;
            if (at.distanceToSqr(to) < 0.5) {
                hold(ship);
                return;
            }
            var next = ship.shape().footing().next(at, to);
            if (next == null) hold(ship);
            else walk(ship, next, 0.8);
        }

        private void hold(Ship ship) {
            var at = position();
            getMoveControl().setWantedPosition(at.x, at.y, at.z, 0);
        }

        private void walk(Ship ship, Vec3 local, double speed) {
            // Where it will be when they get there.
            var to = ship.toWorld(local);
            getMoveControl().setWantedPosition(to.x, to.y, to.z, speed);
        }
    }

    /** On firm ground: the same tricks, and their own feet. */
    private final class Ashore extends Goal {
        private int path;

        Ashore() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return home == null && getTarget() != null && getTarget().isAlive() && canAttack(getTarget());
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            windup = 0;
            mark = null;
            if (does() == AIMS || does() == WHIRLS) entityData.set(DOES, STANDS);
            getNavigation().stop();
        }

        @Override
        public void tick() {
            mark = getTarget();
            if (mark == null) return;
            if (rest > 0) rest--;
            if (shot > 0) shot--;
            getLookControl().setLookAt(mark, 40, 40);
            if (captain() && tricks(null)) {
                getNavigation().stop();
                return;
            }
            boolean crossbow = getMainHandItem().is(Items.CROSSBOW);
            if (crossbow && distanceTo(mark) > 3.5 && distanceTo(mark) < 22 && hasLineOfSight(mark)) {
                getNavigation().stop();
                shoot(mark, 45);
                return;
            }
            if (isWithinMeleeAttackRange(mark) && hasLineOfSight(mark)) {
                if (rest > 0) return;
                rest = captain() ? 18 : 24 + random.nextInt(8);
                swing(InteractionHand.MAIN_HAND);
                if (crossbow) mark.hurt(damageSources().mobAttack(Pirate.this), 3);
                else doHurtTarget(mark);
                if (random.nextInt(5) == 0) shout();
            } else if (--path <= 0) {
                path = 8;
                getNavigation().moveTo(mark, 1.05);
            }
        }
    }

    /** A place on the deck of their own ship, their post if one gets there. */
    private Vec3 onDeck() {
        return Vec3.atLowerCornerOf(post);
    }

    /** In the water, or on land: back aboard if there is somewhere to go back to. */
    private void overboard() {
        mark = null;
        wet++;
        if (home != null && (home.isRemoved() || !home.solid())) home = null;
        if (home != null && wet > 50 && home.position().distanceToSqr(position()) < 45 * 45) {
            wet = 0;
            cross(home, onDeck());
        } else if (wet > 500) {
            if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.BUBBLE, getX(), getY() + 1, getZ(), 20, 0.3, 0.5, 0.3, 0.1);
            discard();
        }
    }

    /** Their ship is gone, and nobody will look for them. */
    void adrift() {
        home = null;
        drifts = true;
    }

    private boolean sees(@Nullable Ship ship, Entity other) {
        return ship == null ? hasLineOfSight(other) : ship.shape().hit(ship.toLocal(getEyePosition()), ship.toLocal(other.getEyePosition()), false) == null;
    }

    private void shoot(LivingEntity at, int every) {
        if (shot > 0) return;
        shot = every + random.nextInt(25);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, new ItemStack(Items.ARROW), 1, rpg.medievalrpg.npc.NpcGuards.bow(getMainHandItem()));
        double dx = at.getX() - getX(), dy = at.getY(0.4) - arrow.getY(), dz = at.getZ() - getZ(), flat = Math.sqrt(dx * dx + dz * dz);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        arrow.shoot(dx, dy + flat * 0.12, dz, 2, flat > 14 ? 5 : 3);
        playSound(SoundEvents.CROSSBOW_SHOOT, 1, 0.9F + random.nextFloat() * 0.2F);
        swing(InteractionHand.MAIN_HAND);
        level().addFreshEntity(arrow);
    }

    // ---- what only the captain knows

    /** The pistol, the whirl and the roar; whether one of them is keeping them busy. */
    private boolean tricks(@Nullable Ship ship) {
        var level = (ServerLevel) level();
        boolean furious = getHealth() < getMaxHealth() / 2;
        int faster = furious ? 2 : 1;
        pistol -= faster;
        whirl -= faster;
        roar -= faster;
        if (windup > 0) {
            windup--;
            getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
            getLookControl().setLookAt(mark, 60, 60);
            if (does() == AIMS) {
                var hand = getEyePosition().add(Vec3.directionFromRotation(0, getYRot()).scale(0.7));
                level.sendParticles(ParticleTypes.SMALL_FLAME, hand.x, hand.y - 0.2, hand.z, 1, 0.02, 0.02, 0.02, 0);
                if (windup == 0) fire(level, ship);
            } else {
                // Turning, faster and faster: time enough to get away.
                level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1, getZ(), 6, 1.6, 0.1, 1.6, 0.1);
                if (windup == 0) reap(level);
            }
            if (windup == 0) entityData.set(DOES, STANDS);
            return true;
        }
        double far = distanceTo(mark);
        if (whirl <= 0 && far < 3.4) {
            whirl = 130;
            windup = 18;
            entityData.set(DOES, WHIRLS);
            playSound(SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.4F, 0.7F);
            return true;
        }
        if (pistol <= 0 && far > 4 && far < 22 && sees(ship, mark)) {
            pistol = 90;
            windup = 24;
            entityData.set(DOES, AIMS);
            playSound(SoundEvents.FLINTANDSTEEL_USE, 1.6F, 0.6F);
            return true;
        }
        if (roar <= 0) {
            roar = 300;
            playSound(SoundEvents.RAVAGER_ROAR, 1.6F, dead() ? 0.6F : 1.15F);
            level.sendParticles(ParticleTypes.SONIC_BOOM, getX(), getEyeY(), getZ(), 1, 0, 0, 0, 0);
            // The others fear them more than they fear anybody else.
            for (var one : level.getEntitiesOfClass(Pirate.class, getBoundingBox().inflate(30), one -> one != this && !one.yields())) {
                one.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 140, 0));
                one.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 140, 0));
                one.heal(6);
            }
            if (furious) for (var player : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(7), this::canAttack)) player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0), this);
        }
        return false;
    }

    private void fire(ServerLevel level, @Nullable Ship ship) {
        var muzzle = getEyePosition().add(Vec3.directionFromRotation(0, getYRot()).scale(0.9)).add(0, -0.2, 0);
        var way = mark.getEyePosition().add(0, -0.4, 0).subtract(muzzle);
        level.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), getSoundSource(), 1.4F, 1.9F);
        level.sendParticles(ParticleTypes.POOF, muzzle.x, muzzle.y, muzzle.z, 14, 0.15, 0.15, 0.15, 0.04);
        for (double t = 0.5; t < way.length(); t += 0.7) {
            var at = muzzle.add(way.normalize().scale(t));
            level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        // Behind the mast there is no danger.
        if (sees(ship, mark) && way.length() < 26) mark.hurt(damageSources().mobAttack(this), 9);
    }

    private void reap(ServerLevel level) {
        swing(InteractionHand.MAIN_HAND);
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, 0.7F);
        for (int k = 0; k < 10; k++) level.sendParticles(ParticleTypes.SWEEP_ATTACK, getX() + Mth.cos(k * 0.628F) * 2.2, getY() + 1, getZ() + Mth.sin(k * 0.628F) * 2.2, 1, 0, 0, 0, 0);
        for (var near : level.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(3.4, 2, 3.4), near -> near.isAlive() && canAttack(near) && near.distanceTo(this) < 3.6)) {
            if (near.hurt(damageSources().mobAttack(this), 11)) near.knockback(1.3, getX() - near.getX(), getZ() - near.getZ());
        }
    }

    // ---- the rest

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide || !captain()) return;
        for (var player : level().players()) if (player.distanceToSqr(this) < 70 * 70) player.displayClientMessage(Component.translatable("ship.medievalrpg.pirates.slain", getDisplayName()).withStyle(ChatFormatting.GOLD), false);
        Pirates.beaten(this, source);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (bar != null) bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (bar != null) bar.removePlayer(player);
    }

    /** What goes with a ship comes and goes with it. */
    @Override
    public boolean shouldBeSaved() {
        return home == null && !drifts && !yields() && super.shouldBeSaved();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return home == null && (drifts || !captain());
    }

    @Override
    public boolean causeFallDamage(float height, float times, DamageSource source) {
        return height > 12 && super.causeFallDamage(height, times, source);
    }

    /** Those who died in the sea are at home in it. */
    @Override
    protected int decreaseAirSupply(int air) {
        return dead() ? air : super.decreaseAirSupply(air);
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("kin", entityData.get(KIN));
        if (keeps != null) tag.putLong("keeps", keeps.asLong());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(KIN, tag.getInt("kin"));
        if (tag.contains("keeps")) keep(BlockPos.of(tag.getLong("keeps")));
        if (bar != null) bar.setName(getDisplayName());
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return yields() ? null : dead() ? SoundEvents.DROWNED_AMBIENT : SoundEvents.PILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return dead() ? SoundEvents.DROWNED_HURT : SoundEvents.PILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return dead() ? SoundEvents.DROWNED_DEATH : SoundEvents.PILLAGER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return (female() ? 1.2F : captain() ? 0.7F : 0.9F) + random.nextFloat() * 0.15F;
    }
}
