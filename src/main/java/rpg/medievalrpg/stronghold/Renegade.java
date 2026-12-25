package rpg.medievalrpg.stronghold;

import net.minecraft.ChatFormatting;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.king.King;
import rpg.medievalrpg.npc.NpcLaw;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.stronghold.Faction.Role;
import rpg.medievalrpg.village.Settlements;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One of the evil peoples that serves a stronghold. The type tells the faction and the role what it does there.
 * Those the stronghold was built with keep to their post and never leave the world on their own; the ones that come later,
 * by the spawn list of the structure, are soldiers, archers and shamans only, so a dead captain is not replaced.
 */
public class Renegade extends Monster implements RangedAttackMob {
    private static final EntityDataAccessor<Byte> ROLE = SynchedEntityData.defineId(Renegade.class, EntityDataSerializers.BYTE);
    private static final int BLESSING_TICKS = 160;
    private final Faction faction;
    private Goal fighting;
    private int blessing;
    /** How long those a lord called have left, or 0 for the rest. */
    private int passing;
    /** Whom they have their eye on, and where they heard something: until when, in their own ticks. */
    private @Nullable ServerPlayer eyed;
    private @Nullable BlockPos heard;
    private int eyedUntil, heardUntil;

    public Renegade(EntityType<? extends Renegade> type, Level level, Faction faction) {
        super(type, level);
        this.faction = faction;
        xpReward = 8;
        ((GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
        if (!level.isClientSide) takeUp(Role.SOLDIER);
    }

    public static AttributeSupplier.Builder attributes(Faction faction) {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, faction.health).add(Attributes.ATTACK_DAMAGE, faction.damage)
                .add(Attributes.MOVEMENT_SPEED, faction.speed).add(Attributes.ARMOR, faction.armour).add(Attributes.FOLLOW_RANGE, 28)
                .add(Attributes.SCALE, faction.scale).add(Attributes.STEP_HEIGHT, faction == Faction.TROLL ? 1.1 : 0.6)
                .add(Attributes.KNOCKBACK_RESISTANCE, faction == Faction.TROLL ? 0.7 : 0).add(Attributes.ATTACK_KNOCKBACK, faction == Faction.TROLL ? 1.4 : 0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROLE, (byte) 0);
    }

    /** Whose model they have. */
    public ResourceLocation race() {
        return faction.race();
    }

    public Faction faction() {
        return faction;
    }

    public Role role() {
        return Role.values()[Mth.clamp(entityData.get(ROLE), 0, Role.values().length - 1)];
    }

    /** Half of them are women; the same half on every computer. */
    public boolean female() {
        return (getUUID().getLeastSignificantBits() & 1) == 0;
    }

    /** Gives them the strength, the weapon and the way of fighting of {@code role}. */
    public void takeUp(Role role) {
        entityData.set(ROLE, (byte) role.ordinal());
        train(role);
        setItemSlot(EquipmentSlot.MAINHAND, role == Role.CAPTAIN ? BossWeapon.captain(faction).bare() : new ItemStack(faction.weapon(role, random)));
        for (var slot : EquipmentSlot.values()) setDropChance(slot, 0);
        setHealth(getMaxHealth());
    }

    /** What is worked out from the role alone, also after loading. */
    private void train(Role role) {
        base(Attributes.MAX_HEALTH, faction.health * role.health);
        base(Attributes.ATTACK_DAMAGE, faction.damage * role.damage);
        base(Attributes.ARMOR, faction.armour + role.armour);
        // A captain stands out among the others, but still goes through their doors.
        base(Attributes.SCALE, faction.scale * (role == Role.CAPTAIN ? 1.1 : 1));
        xpReward = role == Role.CAPTAIN ? 60 : role == Role.GUARD ? 14 : 8;
        if (fighting != null) goalSelector.removeGoal(fighting);
        fighting = switch (role) {
            case ARCHER -> new RangedBowAttackGoal<>(this, 1, level().getDifficulty() == Difficulty.HARD ? 22 : 34, 18);
            case SHAMAN -> new RangedAttackGoal(this, 1, 50, 80, 14);
            default -> new MeleeAttackGoal(this, 1.15, false) {
                @Override
                public void start() {
                    super.start();
                    setAggressive(true);
                }

                @Override
                public void stop() {
                    super.stop();
                    setAggressive(false);
                }
            };
        };
        goalSelector.addGoal(3, fighting);
    }

    final void base(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, double value) {
        var instance = getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    /** Puts them on guard at {@code post}, for good: they come back to within {@code reach} blocks of it. */
    public void station(BlockPos post, int reach) {
        restrictTo(post, reach);
        setPersistenceRequired();
    }

    /** Whether a lord called them, for a while. */
    boolean passing() {
        return passing > 0;
    }

    void pass(int ticks) {
        passing = ticks;
        xpReward = 0;
    }

    @Override
    protected boolean shouldDropLoot() {
        return passing == 0 && super.shouldDropLoot();
    }

    /** Captains have a name of their own; lords have a title too. */
    public void nameAfter(RandomSource random) {
        setCustomName(Component.translatable("entity.medievalrpg.captain.named", faction.name(random)));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 0.9));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7, 0.002F));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Renegade.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (passing > 0 && --passing == 0) {
            ((ServerLevel) level()).sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY(0.5), getZ(), 20, 0.4, 0.8, 0.4, 0.02);
            discard();
            return;
        }
        watch();
        if (faction == Faction.TROLL && tickCount % 40 == 0 && getHealth() < getMaxHealth() && !isOnFire()) heal(1);
        if (faction == Faction.LIZARDMAN && tickCount % 20 == 0 && isInWaterOrRain()) heal(1);
        if (role() == Role.SHAMAN && --blessing <= 0 && getTarget() != null) bless();
    }

    /** Keeps their eyes on {@code player} for a moment. */
    public void eye(ServerPlayer player) {
        eyed = player;
        eyedUntil = tickCount + 60;
    }

    /** They go and see what made a noise at {@code pos}; a lord does not leave the throne for that. */
    public void hear(BlockPos pos) {
        if (this instanceof Lord) return;
        heard = pos.immutable();
        heardUntil = tickCount + 200;
    }

    /** Goes for {@code player} at once, if the capital wants them. Lords leave that to their soldiers. */
    public void arrest(ServerPlayer player) {
        if (!(this instanceof Lord) && getTarget() == null && !isAlliedTo(player) && canAttack(player)) setTarget(player);
    }

    private void watch() {
        // Whoever has paid, or whose offence is forgotten, is one of theirs again.
        if (!(this instanceof Lord) && tickCount % 20 == 0 && getTarget() instanceof ServerPlayer player && isAlliedTo(player)) setTarget(null);
        if (getTarget() != null || eyed != null && (tickCount > eyedUntil || !eyed.isAlive() || eyed.level() != level())) eyed = null;
        if (getTarget() != null || tickCount > heardUntil) heard = null;
        if (eyed != null) getLookControl().setLookAt(eyed, 30, 30);
        if (heard != null && tickCount % 10 == 0) {
            if (heard.closerToCenterThan(position(), 3)) heard = null;
            else getNavigation().moveTo(heard.getX() + 0.5, heard.getY(), heard.getZ() + 0.5, 0.9);
        }
    }

    /** A shaman mends the wounds of those who fight beside them. */
    private void bless() {
        blessing = BLESSING_TICKS;
        var level = (ServerLevel) level();
        boolean any = false;
        for (var ally : level.getEntitiesOfClass(Renegade.class, getBoundingBox().inflate(10), ally -> ally.isAlive() && !ally.role().leads())) {
            if (ally.getHealth() >= ally.getMaxHealth()) continue;
            ally.heal(8);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, ally.getX(), ally.getY(0.7), ally.getZ(), 8, 0.4, 0.5, 0.4, 0);
            any = true;
        }
        if (any) playSound(SoundEvents.EVOKER_CAST_SPELL, 1, 1.2F);
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (role() == Role.ARCHER) shoot(target, power);
        else cast(target);
    }

    private void shoot(LivingEntity target, float power) {
        var bow = getItemInHand(ProjectileUtil.getWeaponHoldingHand(this, item -> item instanceof BowItem));
        var arrow = ProjectileUtil.getMobArrow(this, getProjectile(bow), power, rpg.medievalrpg.npc.NpcGuards.bow(bow));
        arrow.setBaseDamage(faction.damage * 0.45);
        double x = target.getX() - getX(), y = target.getY(1 / 3.0) - arrow.getY(), z = target.getZ() - getZ();
        arrow.shoot(x, y + Math.sqrt(x * x + z * z) * 0.2, z, 1.7F, 10 - level().getDifficulty().getId() * 3);
        playSound(SoundEvents.SKELETON_SHOOT, 1, 0.9F + random.nextFloat() * 0.3F);
        level().addFreshEntity(arrow);
    }

    private void cast(LivingEntity target) {
        var level = (ServerLevel) level();
        swing(getUsedItemHand());
        switch (faction) {
            case ORC -> {
                // Two bolts of fire, one after the other's shoulder.
                for (int k = 0; k < 2; k++) {
                    var way = new Vec3(target.getX() - getX() + random.nextGaussian() * 0.4, target.getY(0.5) - getEyeY(), target.getZ() - getZ() + random.nextGaussian() * 0.4);
                    var bolt = new SmallFireball(level, this, way.normalize()) {
                        /** The forts are of wood: their own shamans do not burn them down. */
                        @Override
                        protected void onHitBlock(BlockHitResult hit) {}
                    };
                    bolt.setPos(getX(), getEyeY() - 0.2, getZ());
                    level.addFreshEntity(bolt);
                }
                playSound(SoundEvents.BLAZE_SHOOT, 1, 0.8F);
            }
            case DARK_ELF -> {
                // A row of fangs that runs along the ground to the target and past it.
                float yaw = (float) Mth.atan2(target.getZ() - getZ(), target.getX() - getX());
                for (int k = 0; k < 14; k++) {
                    double far = 1.25 * (k + 1), x = getX() + Mth.cos(yaw) * far, z = getZ() + Mth.sin(yaw) * far;
                    var ground = ground(level, x, Math.max(getY(), target.getY()) + 1, z, Math.min(getY(), target.getY()) - 2);
                    if (ground != null) level.addFreshEntity(new EvokerFangs(level, x, ground, z, yaw, k, this));
                }
                playSound(SoundEvents.EVOKER_CAST_SPELL, 1, 1);
            }
            case UNDEAD -> {
                // It takes the life of whoever they look at, and keeps it.
                if (!hasLineOfSight(target) || !target.hurt(level.damageSources().indirectMagic(this, this), 4)) return;
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0), this);
                heal(4);
                trail(level, ParticleTypes.SOUL, getEyePosition(), target.getEyePosition());
                playSound(SoundEvents.SOUL_ESCAPE.value(), 2, 0.8F);
            }
            case LIZARDMAN -> {
                // A gust of water that pushes back.
                if (!hasLineOfSight(target) || !target.hurt(level.damageSources().indirectMagic(this, this), 5)) return;
                target.knockback(1.1, getX() - target.getX(), getZ() - target.getZ());
                target.hurtMarked = true;
                trail(level, ParticleTypes.SPLASH, getEyePosition(), target.getEyePosition());
                playSound(SoundEvents.BREEZE_SHOOT, 1, 0.8F);
            }
            case DEMON -> {
                for (int k = -1; k <= 1; k++) {
                    var way = target.getEyePosition().subtract(getEyePosition()).normalize().yRot(k * 0.16F);
                    var bolt = new SmallFireball(level, this, way) {
                        @Override
                        protected void onHitBlock(BlockHitResult hit) {}
                    };
                    bolt.setPos(getX(), getEyeY() - 0.2, getZ());
                    level.addFreshEntity(bolt);
                }
                playSound(SoundEvents.BLAZE_SHOOT, 1, 0.6F);
            }
            default -> {
                var flask = new ThrownPotion(level, this);
                var brew = target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) ? target.hasEffect(MobEffects.POISON) ? Potions.HARMING : Potions.POISON : Potions.SLOWNESS;
                flask.setItem(PotionContents.createItemStack(Items.SPLASH_POTION, brew));
                double x = target.getX() + target.getDeltaMovement().x - getX(), y = target.getEyeY() - 1.1 - getY(), z = target.getZ() + target.getDeltaMovement().z - getZ();
                flask.shoot(x, y + Math.sqrt(x * x + z * z) * 0.2, z, 0.75F, 8);
                playSound(SoundEvents.WITCH_THROW, 1, 0.8F);
                level.addFreshEntity(flask);
            }
        }
    }

    static void trail(ServerLevel level, net.minecraft.core.particles.ParticleOptions what, Vec3 from, Vec3 to) {
        int steps = (int) (from.distanceTo(to) * 3);
        for (int k = 1; k < steps; k++) {
            var at = from.lerp(to, k / (double) steps);
            level.sendParticles(what, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    /** The top of the floor under {@code x, y, z}, or null if there is none above {@code low}. */
    static @Nullable Double ground(ServerLevel level, double x, double y, double z, double low) {
        for (var pos = BlockPos.containing(x, y, z); pos.getY() >= low; pos = pos.below()) {
            var shape = level.getBlockState(pos.below()).getCollisionShape(level, pos.below());
            if (!shape.isEmpty() && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return pos.getY() - 1 + shape.max(net.minecraft.core.Direction.Axis.Y);
        }
        return null;
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && !free() && target instanceof LivingEntity victim && random.nextInt(3) == 0) {
            switch (faction) {
                case DARK_ELF, RATMAN -> victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), this);
                case UNDEAD -> victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0), this);
                case DEMON -> victim.igniteForSeconds(3);
                default -> {}
            }
        }
        return hit;
    }

    /** Stray arrows and spells of the same side do nothing. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Renegade other && other != this) return false;
        if (!free() && source.getEntity() instanceof ServerPlayer player) betrayed(player);
        return super.hurt(source, amount);
    }

    /** Until when those of the Legion who raised a hand against their own are enemies. */
    private static final Map<UUID, Long> TRAITORS = new ConcurrentHashMap<>();
    private static final int GRUDGE = 1_200;

    /** Their people, those of the dark capital and the players who fight for it, unless they turn on them. */
    @Override
    public boolean isAlliedTo(net.minecraft.world.entity.Entity other) {
        if (super.isAlliedTo(other)) return true;
        if (getTeam() != null || other.getTeam() != null) return false;
        if (other instanceof Renegade) return true;
        if (free()) return false;
        if (!(level() instanceof ServerLevel level) || !Sides.legion(other)) return false;
        return !(other instanceof ServerPlayer player) || !King.fighting(this, player) && TRAITORS.getOrDefault(player.getUUID(), 0L) <= level.getGameTime()
                && Settlements.get(level).dark().filter(capital -> capital.contains(blockPosition()) && NpcLaw.wanted(level, capital.center, player)).isEmpty();
    }

    /** Whether they serve nobody, neither the Legion nor the Crown. */
    public boolean free() {
        return false;
    }

    /** An ally strikes one of them: for a while they are no ally, and it is a crime if it happens in the capital. */
    private void betrayed(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator() || !Sides.evil(player) || King.serves(player, this)) return;
        long now = level().getGameTime();
        var before = TRAITORS.put(player.getUUID(), now + GRUDGE);
        if (before != null && before > now) return;
        player.displayClientMessage(Component.translatable("stronghold.medievalrpg.traitor").withStyle(ChatFormatting.RED), false);
        var level = (ServerLevel) level();
        Settlements.get(level).dark().filter(capital -> capital.contains(blockPosition())).ifPresent(capital -> NpcLaw.crime(level, player, capital.center, NpcLaw.ASSAULT, "assault"));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData group) {
        var data = super.finalizeSpawn(level, difficulty, reason, group);
        // The garrison is given its roles by its stronghold.
        if (reason != MobSpawnType.STRUCTURE && !role().leads()) {
            int roll = random.nextInt(10);
            takeUp(roll < 3 && faction.archers() ? Role.ARCHER : roll == 9 ? Role.SHAMAN : Role.SOLDIER);
        }
        return data;
    }

    /** Whether one more may turn up at {@code pos}: a stronghold gets reinforcements slowly, and only a few at once. */
    public static boolean reinforce(EntityType<? extends Renegade> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (!checkAnyLightMonsterSpawnRules(type, level, reason, pos, random)) return false;
        if (reason != MobSpawnType.NATURAL) return true;
        return random.nextInt(24) == 0
                && level.getEntitiesOfClass(Renegade.class, new net.minecraft.world.phys.AABB(pos).inflate(40, 16, 40)).size() < 10;
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        var role = role();
        if (role != Role.CAPTAIN) return super.getDefaultLootTable();
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "entities/captain/" + faction.getSerializedName()));
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return !role().leads();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Role", role().name());
        if (passing > 0) tag.putInt("Passing", passing);
        if (hasRestriction()) {
            tag.putLong("Post", getRestrictCenter().asLong());
            tag.putInt("Reach", (int) getRestrictRadius());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        Role role = Role.SOLDIER;
        for (var one : Role.values()) if (one.name().equals(tag.getString("Role"))) role = one;
        entityData.set(ROLE, (byte) role.ordinal());
        float health = tag.contains("Health") ? tag.getFloat("Health") : Float.MAX_VALUE;
        train(role);
        setHealth(Math.min(health, getMaxHealth()));
        // An egg or a command may ask for a role without giving them its weapon.
        if (getMainHandItem().isEmpty()) setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(faction.weapon(role, random)));
        if (tag.contains("Passing")) pass(tag.getInt("Passing"));
        if (tag.contains("Post")) restrictTo(BlockPos.of(tag.getLong("Post")), tag.getInt("Reach"));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return switch (faction) {
            case ORC -> SoundEvents.PIGLIN_BRUTE_AMBIENT;
            case GOBLIN -> SoundEvents.PIGLIN_AMBIENT;
            case DARK_ELF -> SoundEvents.VINDICATOR_AMBIENT;
            case TROLL -> SoundEvents.RAVAGER_AMBIENT;
            case UNDEAD -> SoundEvents.ZOMBIE_VILLAGER_AMBIENT;
            case RATMAN -> SoundEvents.SILVERFISH_AMBIENT;
            case LIZARDMAN -> SoundEvents.HOGLIN_AMBIENT;
            case DEMON -> SoundEvents.WITHER_SKELETON_AMBIENT;
        };
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return switch (faction) {
            case ORC -> SoundEvents.PIGLIN_BRUTE_HURT;
            case GOBLIN -> SoundEvents.PIGLIN_HURT;
            case DARK_ELF -> SoundEvents.VINDICATOR_HURT;
            case TROLL -> SoundEvents.RAVAGER_HURT;
            case UNDEAD -> SoundEvents.ZOMBIE_VILLAGER_HURT;
            case RATMAN -> SoundEvents.SILVERFISH_HURT;
            case LIZARDMAN -> SoundEvents.HOGLIN_HURT;
            case DEMON -> SoundEvents.WITHER_SKELETON_HURT;
        };
    }

    @Override
    protected SoundEvent getDeathSound() {
        return switch (faction) {
            case ORC -> SoundEvents.PIGLIN_BRUTE_DEATH;
            case GOBLIN -> SoundEvents.PIGLIN_DEATH;
            case DARK_ELF -> SoundEvents.VINDICATOR_DEATH;
            case TROLL -> SoundEvents.RAVAGER_DEATH;
            case UNDEAD -> SoundEvents.ZOMBIE_VILLAGER_DEATH;
            case RATMAN -> SoundEvents.SILVERFISH_DEATH;
            case LIZARDMAN -> SoundEvents.HOGLIN_DEATH;
            case DEMON -> SoundEvents.WITHER_SKELETON_DEATH;
        };
    }

    @Override
    public float getVoicePitch() {
        float pitch = switch (faction) {
            case ORC -> 0.8F;
            case GOBLIN -> 1.5F;
            case DARK_ELF -> female() ? 1.3F : 1.05F;
            case TROLL -> 0.75F;
            case UNDEAD -> 0.7F;
            case RATMAN -> 0.8F;
            case LIZARDMAN -> 1.35F;
            case DEMON -> 0.6F;
        };
        return pitch * (role().leads() ? 0.85F : 1) + (random.nextFloat() - 0.5F) * 0.15F;
    }
}
