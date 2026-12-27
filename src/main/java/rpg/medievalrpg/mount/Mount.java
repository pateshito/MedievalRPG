package rpg.medievalrpg.mount;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.dragon.DragonStage;
import rpg.medievalrpg.dragon.DragonVoice;
import rpg.medievalrpg.party.Parties;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.UUID;

/**
 * A mount of the mod: tamed, fed, saddled and armoured as a horse is. It also has a coat, three talents that its young
 * take after, a level and a gift of its kind ({@link MountGifts}). {@link Stable} knows those that have an owner.
 */
public final class Mount extends AbstractHorse {
    public static final int TOP = 20;
    /** The levels at which it fights beside its owner, takes somebody else, does more with its gift and rests half as long. */
    public static final int FIGHTS = 5, CARRIES = 10, STRONGER = 15, TIRELESS = 20;
    /** How good a talent may be: born in the wild between the first two, and the last at most after many generations. */
    static final double WORST = 0.88, WILD = 1.12, BEST = 1.4;
    public static final int COATS = 3;
    /** The entity event that tells the client to show the gift. */
    static final byte SHOW = 100;

    private static final EntityDataAccessor<Integer> COAT = SynchedEntityData.defineId(Mount.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(Mount.class, EntityDataSerializers.INT);
    /** What it costs, or 0 if it is not for sale. */
    private static final EntityDataAccessor<Integer> PRICE = SynchedEntityData.defineId(Mount.class, EntityDataSerializers.INT);
    /** How many times as fast as usual it goes now. */
    private static final EntityDataAccessor<Float> RUSH = SynchedEntityData.defineId(Mount.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> GHOST = SynchedEntityData.defineId(Mount.class, EntityDataSerializers.BOOLEAN);
    /** When its gift will be ready, and how long the whole rest is. */
    private static final EntityDataAccessor<Long> READY = SynchedEntityData.defineId(Mount.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> REST = SynchedEntityData.defineId(Mount.class, EntityDataSerializers.INT);

    /** What a dragon has grown, in ticks of the best food: {@link DragonFood#GROWTH} says its stage. */
    private static final EntityDataAccessor<Integer> GROWN = SynchedEntityData.defineId(Mount.class, EntityDataSerializers.INT);
    /** How much of the life, the blows and the speed of its kind a dragon has in each stage. */
    private static final double[] LIFE = {0.7, 1, 1.35, 1.7, 2.05}, BLOW = {0.5, 1, 1.1, 1.2, 1.3}, HASTE = {1, 1, 1.05, 1.1, 1.15};

    /** Speed, health and leap, as parts of what is usual in its kind. */
    final double[] talents = {1, 1, 1};
    private int xp;
    /** Which one of the stable it is, and which of its bodies: an older one that turns up is gone. */
    @Nullable UUID stabled;
    int body;
    private int rushing, soft, coming;
    /** When it last bit what its rider struck. */
    int bit;
    private double walked;
    private Vec3 before = Vec3.ZERO;
    /** On the client: ticks left of the movement of its gift. */
    private int showing;
    /** On the client: how much its wings are open, now and a tick ago. */
    private float wings, wingsBefore, climbing, climbingBefore;
    private double rolled, rolledBefore;
    private float steer, steerBefore;
    /** Of a dragon: whether it flies, on the side of whoever rides it, and whether a cub waits. */
    private boolean flying, waits;
    /** How long what it has eaten still lasts it, how much it will grow with that and until when it has been counted. */
    private int belly;
    private double owed;
    long digested;
    /** Whether it has come to a new stage and nobody has been told yet. */
    private boolean aged;
    /** On the client: how many steps a dragon has taken, and how much of a step they are. */
    private float paces, pacesBefore, pace, paceBefore;
    private float lean, leanBefore;
    /** Where the smoke of the car comes out. */
    private static final Vec3 CHIMNEY = new Vec3(0.33, 2.1, -0.95);

    public Mount(EntityType<? extends Mount> type, Level level) {
        super(type, level);
    }

    public MountKind kind() {
        return MountKind.of(getType());
    }

    static AttributeSupplier.Builder attributes(MountKind kind) {
        return createBaseHorseAttributes().add(Attributes.MAX_HEALTH, kind.health).add(Attributes.MOVEMENT_SPEED, kind.speed).add(Attributes.JUMP_STRENGTH, kind.jump)
                .add(Attributes.ATTACK_DAMAGE, kind.attack).add(Attributes.FOLLOW_RANGE, 24)
                // The goat goes up a mountain as if it were a stair.
                .add(Attributes.STEP_HEIGHT, kind == MountKind.GOAT ? 2.1 : kind == MountKind.MAMMOTH ? 1.6 : 1.1)
                .add(Attributes.SAFE_FALL_DISTANCE, kind == MountKind.STAG ? 16 : 7)
                .add(Attributes.KNOCKBACK_RESISTANCE, kind == MountKind.MAMMOTH ? 1 : kind == MountKind.RHINO ? 0.8 : 0.2);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(COAT, 0);
        builder.define(LEVEL, 1);
        builder.define(PRICE, 0);
        builder.define(RUSH, 1F);
        builder.define(GHOST, false);
        builder.define(READY, 0L);
        builder.define(REST, 0);
        builder.define(GROWN, DragonFood.GROWTH[DragonStage.YOUNG]);
    }

    @Override
    protected void registerGoals() {
        // A machine neither wanders nor grazes nor runs away.
        if (!kind().made()) super.registerGoals();
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.3, true) {
            @Override
            public boolean canUse() {
                return fights() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return fights() && super.canContinueToUse();
            }
        });
    }

    // ---- what it is like

    public int coat() {
        return Math.floorMod(entityData.get(COAT), COATS);
    }

    void setCoat(int coat) {
        entityData.set(COAT, coat);
    }

    /** Its level, from 1 to {@link #TOP}. */
    public int grade() {
        return entityData.get(LEVEL);
    }

    public int xp() {
        return xp;
    }

    /** What it takes to go from {@code level} to the next. */
    public static int needed(int level) {
        return level >= TOP ? 0 : 40 + level * 20;
    }

    void setLevel(int level) {
        entityData.set(LEVEL, Math.clamp(level, 1, TOP));
        refresh();
    }

    public int price() {
        return entityData.get(PRICE);
    }

    void setPrice(int copper) {
        entityData.set(PRICE, copper);
    }

    public boolean ghost() {
        return entityData.get(GHOST);
    }

    void setGhost(boolean ghost) {
        entityData.set(GHOST, ghost);
    }

    public float rush() {
        return entityData.get(RUSH);
    }

    public long ready() {
        return entityData.get(READY);
    }

    public int rest() {
        return entityData.get(REST);
    }

    void rest(int ticks) {
        entityData.set(READY, level().getGameTime() + ticks);
        entityData.set(REST, ticks);
    }

    /** From one to five, how good its talent number {@code which} is. */
    int stars(int which) {
        return Math.clamp((int) Math.round((talents[which] - WORST) / (BEST - WORST) * 4) + 1, 1, 5);
    }

    /** What it is like follows from its kind, its talents and its level. */
    void refresh() {
        var kind = kind();
        int more = grade() - 1;
        float part = getHealth() / getMaxHealth();
        int stage = stage();
        double life = kind.dragon() ? LIFE[stage] : 1, blow = kind.dragon() ? BLOW[stage] : 1, haste = kind.dragon() ? HASTE[stage] : 1;
        if (kind.dragon()) getAttribute(Attributes.STEP_HEIGHT).setBaseValue(stage == DragonStage.LAST ? 2.1 : stage == 3 ? 1.6 : 1.1);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind.speed * haste * talents[0] * (1 + 0.012 * more));
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.round(kind.health * life * talents[1] * (1 + 0.04 * more)));
        getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(kind.jump * Math.sqrt(talents[2]));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(kind.attack * blow * (1 + 0.05 * more));
        setHealth(part * getMaxHealth());
    }

    /** The race of {@code rider} is the one that rides this kind best. */
    boolean own(LivingEntity rider) {
        return rider instanceof Player player && player.getData(ModAttachments.PLAYER_PROFILE).character().map(CharacterIdentity::race).filter(race -> race.equals(kind().race())).isPresent();
    }

    /** It has learnt something with {@code rider}. */
    void grow(LivingEntity rider, double much) {
        if (grade() >= TOP || !isTamed()) return;
        xp += Math.max(1, (int) Math.round(much * (own(rider) ? 1.5 : 1)));
        boolean more = false;
        while (grade() < TOP && xp >= needed(grade())) {
            xp -= needed(grade());
            setLevel(grade() + 1);
            more = true;
        }
        if (grade() >= TOP) xp = 0;
        if (!more || !(level() instanceof ServerLevel world)) return;
        setHealth(getMaxHealth());
        world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, getX(), getY(0.7), getZ(), 30, getBbWidth() / 2, 0.5, getBbWidth() / 2, 0.3);
        world.playSound(null, blockPosition(), SoundEvents.PLAYER_LEVELUP, getSoundSource(), 0.8F, 1.3F);
        if (rider instanceof ServerPlayer player) {
            int level = grade();
            boolean learnt = level == FIGHTS || level == CARRIES || level == STRONGER || level == TIRELESS;
            player.displayClientMessage(Component.translatable("mount.medievalrpg.level", getDisplayName(), level), !learnt);
            if (learnt) player.displayClientMessage(Component.translatable("mount.medievalrpg.learns." + level, getDisplayName()).withStyle(net.minecraft.ChatFormatting.GOLD), false);
            if (level >= TOP) rpg.medievalrpg.player.Milestones.grant(player, "mount_master");
        }
        Stable.keep(this);
    }

    void talent(net.minecraft.util.RandomSource random) {
        for (int i = 0; i < talents.length; i++) talents[i] = Mth.lerp(random.nextDouble(), WORST, WILD);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData group) {
        talent(level.getRandom());
        setCoat(level.getRandom().nextInt(COATS));
        refresh();
        setHealth(getMaxHealth());
        return super.finalizeSpawn(level, difficulty, reason, group);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Coat", coat());
        tag.putInt("MountLevel", grade());
        tag.putInt("MountXp", xp);
        tag.putInt("Price", price());
        for (int i = 0; i < talents.length; i++) tag.putDouble("Talent" + i, talents[i]);
        if (stabled != null) tag.putUUID("Stabled", stabled);
        tag.putInt("Body", body);
        if (kind().dragon()) {
            tag.putBoolean("Waits", waits);
            tag.putInt("Growth", entityData.get(GROWN));
            tag.putInt("Belly", belly);
            tag.putDouble("Owed", owed);
            tag.putLong("Digested", digested);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // Before its health, that depends on it.
        if (kind().dragon()) {
            // Those of before had no stages: a cub keeps what it had grown, and a grown one can be ridden and goes on from there.
            int young = DragonFood.GROWTH[DragonStage.YOUNG];
            growth(tag.contains("Growth") ? tag.getInt("Growth") : tag.getInt("Age") < 0 ? (int) (young * Math.clamp(1 + tag.getInt("Age") / 96_000.0, 0, 0.99)) : young);
            belly = tag.getInt("Belly");
            owed = tag.getDouble("Owed");
            digested = tag.getLong("Digested");
        }
        super.readAdditionalSaveData(tag);
        if (kind().dragon()) setAge(0);
        setCoat(tag.getInt("Coat"));
        xp = tag.getInt("MountXp");
        setPrice(tag.getInt("Price"));
        for (int i = 0; i < talents.length; i++) if (tag.contains("Talent" + i)) talents[i] = Math.clamp(tag.getDouble("Talent" + i), WORST, BEST);
        entityData.set(LEVEL, Math.clamp(tag.getInt("MountLevel"), 1, TOP));
        stabled = tag.hasUUID("Stabled") ? tag.getUUID("Stabled") : null;
        body = tag.getInt("Body");
        waits = tag.getBoolean("Waits");
        if (kind().dragon() && level() instanceof ServerLevel) digest();
    }

    // ---- whose it is

    @Nullable
    ServerPlayer owner() {
        return getOwnerUUID() != null && level() instanceof ServerLevel world ? world.getServer().getPlayerList().getPlayer(getOwnerUUID()) : null;
    }

    boolean owned(@Nullable Entity by) {
        return by != null && isTamed() && by.getUUID().equals(getOwnerUUID());
    }

    /** Whether {@code player} may ride it, dress it and feed it for young: the owner and those of the owner's group. */
    private boolean lets(Player player) {
        if (!isTamed() || getOwnerUUID() == null || owned(player)) return true;
        return player instanceof ServerPlayer other && owner() != null && Parties.friend(other, owner());
    }

    @Override
    public boolean tameWithName(Player player) {
        if (player instanceof ServerPlayer owner && !Stable.take(owner, this)) {
            owner.displayClientMessage(Component.translatable("mount.medievalrpg.full", Stable.MOST), true);
            ejectPassengers();
            return false;
        }
        super.tameWithName(player);
        if (player instanceof ServerPlayer owner) {
            Stable.keep(this);
            owner.displayClientMessage(Component.translatable(kind().made() ? "mount.medievalrpg.built" : "mount.medievalrpg.tamed", kind().title()).withStyle(net.minecraft.ChatFormatting.GOLD), false);
            rpg.medievalrpg.player.Milestones.grant(owner, "mount");
        }
        return true;
    }

    @Override
    public int getMaxTemper() {
        return 60;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return kind().eats(stack);
    }

    /** What it likes heals it, wins it over and, once grown, tame and whole, makes it look for a partner. */
    @Override
    protected boolean handleEating(Player player, ItemStack stack) {
        if (!isFood(stack)) return false;
        boolean ate = false;
        if (getHealth() < getMaxHealth()) {
            heal(6 + getMaxHealth() * 0.08F);
            ate = true;
        } else if (isTamed() && getAge() == 0 && !isInLove() && !kind().made() && !kind().dragon()) {
            if (!level().isClientSide) setInLove(player);
            ate = true;
        }
        if (kind().dragon() && isTamed() && stage() < DragonStage.LAST) {
            // It grows with what it digests, and there is only so much room for that.
            if (!level().isClientSide) digest();
            if (belly <= DragonFood.FULL - DragonFood.MEAL) {
                if (!level().isClientSide) {
                    belly += DragonFood.MEAL;
                    owed += DragonFood.MEAL * DragonFood.quality(stack);
                    Stable.keep(this);
                }
                ate = true;
            }
            if (!level().isClientSide) player.displayClientMessage(Component.translatable(ate ? "mount.medievalrpg.dragon.eats" : "mount.medievalrpg.dragon.full", getDisplayName(), stage(), grown(), (belly + 1_199) / 1_200), true);
        } else if (isBaby() && !kind().dragon()) {
            if (!level().isClientSide) ageUp(60);
            ate = true;
        }
        if (!isTamed() && getTemper() < getMaxTemper()) {
            if (!level().isClientSide) modifyTemper(own(player) ? 14 : 7);
            ate = true;
        }
        if (ate) {
            if (!level().isClientSide) level().playSound(null, blockPosition(), kind().made() ? SoundEvents.ANVIL_USE : SoundEvents.HORSE_EAT, getSoundSource(), kind().made() ? 0.4F : 1, kind().made() ? 1.5F : kind().pitch);
            for (int i = 0; i < 4; i++) level().addParticle(ParticleTypes.HAPPY_VILLAGER, getRandomX(0.8), getRandomY() + 0.4, getRandomZ(0.8), 0, 0, 0);
        }
        return ate;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        boolean client = level().isClientSide;
        if (price() > 0) {
            if (!client && hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer buyer) StableYards.offer(buyer, this);
            return InteractionResult.sidedSuccess(client);
        }
        var stack = player.getItemInHand(hand);
        if (!client && !lets(player)) {
            var owner = owner();
            player.displayClientMessage(owner == null ? Component.translatable("mount.medievalrpg.not_yours") : Component.translatable("mount.medievalrpg.owner", owner.getDisplayName()), true);
            return InteractionResult.CONSUME;
        }
        if (isFood(stack) && !(isTamed() && player.isSecondaryUseActive())) {
            var fed = fedFood(player, stack);
            if (fed.consumesAction()) return fed;
        }
        if (isBaby() && kind().dragon() && owned(player) && hand == InteractionHand.MAIN_HAND && !stack.is(net.minecraft.world.item.Items.LEAD) && !stack.is(net.minecraft.world.item.Items.NAME_TAG)) {
            if (!client) {
                waits = !waits;
                if (waits) restrictTo(blockPosition(), 6);
                else clearRestriction();
                player.displayClientMessage(Component.translatable(waits ? "mount.medievalrpg.dragon.waits" : "mount.medievalrpg.dragon.follows", getDisplayName(), stage(), grown()), true);
                playAmbientSound();
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (isBaby()) return InteractionResult.PASS;
        // One that nobody owns belongs to whoever gets in.
        if (kind().made() && !isTamed() && !client && !tameWithName(player)) return InteractionResult.CONSUME;
        if (isVehicle()) {
            // Somebody else gets on behind.
            if (!client && canAddPassenger(player)) player.startRiding(this);
            return InteractionResult.sidedSuccess(client);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    protected boolean canAddPassenger(Entity one) {
        return getPassengers().size() < (isTamed() && (grade() >= CARRIES || kind().made()) ? 2 : 1);
    }

    @Override
    protected void addPassenger(Entity one) {
        super.addPassenger(one);
        before = position();
        if (one instanceof ServerPlayer player && isTamed()) Stable.choose(player, this);
    }

    /** Left alone, it waits near where it was left. */
    @Override
    protected void removePassenger(Entity one) {
        super.removePassenger(one);
        if (level().isClientSide || !isTamed()) return;
        restrictTo(blockPosition(), 8);
        setDeltaMovement(Vec3.ZERO);
        stopRush();
        setGhost(false);
        // Whoever gets off up there does not fall to their death.
        if (kind().dragon() && !onGround() && one instanceof ServerPlayer player && player.isAlive()) player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 300, 0, true, false, true));
    }

    @Override
    public boolean canUseSlot(EquipmentSlot slot) {
        return true;
    }

    @Override
    public boolean isBodyArmorItem(ItemStack stack) {
        return stack.getItem() instanceof AnimalArmorItem armor && armor.getBodyType() == AnimalArmorItem.BodyType.EQUESTRIAN;
    }

    // ---- a dragon

    /** Which of the {@link DragonStage}s it is in; what is no dragon has none. */
    public int stage() {
        if (!kind().dragon()) return 0;
        int stage = DragonStage.LAST;
        while (stage > 0 && entityData.get(GROWN) < DragonFood.GROWTH[stage]) stage--;
        return stage;
    }

    /** From 0 to 100, how near the next stage is. */
    public int grown() {
        int stage = stage();
        return stage == DragonStage.LAST ? 100 : (int) (100L * (entityData.get(GROWN) - DragonFood.GROWTH[stage]) / (DragonFood.GROWTH[stage + 1] - DragonFood.GROWTH[stage]));
    }

    private void growth(int much) {
        entityData.set(GROWN, Math.clamp(much, 0, DragonFood.GROWTH[DragonStage.LAST]));
    }

    /** For tests, pictures and commands: at once in {@code stage}. */
    public void stage(int stage) {
        growth(DragonFood.GROWTH[stage]);
        refresh();
        setHealth(getMaxHealth());
    }

    /** Blocks for every 16 pixels of the body of a dragon. It grows a little all the time, and a good deal with each stage. */
    public float size() {
        int stage = stage();
        float now = DragonStage.size(stage), part = grown() / 100F;
        return stage == DragonStage.CUB ? Mth.lerp(part, 0.2F, 0.52F) : stage == DragonStage.LAST ? now : Mth.lerp(part * 0.3F, now, DragonStage.size(stage + 1));
    }

    /** What it has eaten turns into growth as time goes by, also at home and far away; with nothing in its belly it stays as it is. */
    void digest() {
        long now = level().getGameTime();
        int gone = (int) Math.clamp(now - digested, 0, belly);
        digested = now;
        if (gone == 0) return;
        double grows = owed * gone / belly;
        int before = stage();
        owed -= grows;
        belly -= gone;
        // What does not make a whole tick waits for the next time.
        int whole = belly == 0 ? (int) Math.round(grows) : (int) grows;
        owed += belly == 0 ? 0 : grows - whole;
        growth(entityData.get(GROWN) + whole);
        if (stage() == before) return;
        refresh();
        aged = true;
    }

    /** It has come to a new stage, before everybody. */
    private void older() {
        aged = false;
        setHealth(getMaxHealth());
        waits = false;
        clearRestriction();
        if (!isVehicle()) restrictTo(blockPosition(), 8);
        Stable.keep(this);
        if (!(level() instanceof ServerLevel world)) return;
        world.sendParticles(kind().element().spark(), getX(), getY(0.5), getZ(), 120, getBbWidth() / 2, getBbHeight() / 3, getBbWidth() / 2, 0.08);
        world.playSound(null, blockPosition(), DragonVoice.ROAR.of(kind().element(), stage()), getSoundSource(), 1 + stage(), 1);
        if (owner() == null) return;
        owner().displayClientMessage(Component.translatable("mount.medievalrpg.dragon.stage." + stage(), getDisplayName()).withStyle(net.minecraft.ChatFormatting.GOLD), false);
        if (stage() == DragonStage.LAST) rpg.medievalrpg.player.Milestones.grant(owner(), "dragon_elder");
    }

    /** Only what has just come out of the egg is a child. */
    @Override
    public boolean isBaby() {
        return kind().dragon() ? stage() == DragonStage.CUB : super.isBaby();
    }

    /** A wild one, still young, that {@code owner} has won over, in its own place. */
    public static boolean tame(ServerPlayer owner, MountKind kind, Entity wild, int coat) {
        return join(owner.serverLevel(), owner, kind, wild.position(), wild.getYRot(), DragonStage.YOUNG, coat, "mount.medievalrpg.dragon.won");
    }

    /** Just out of the egg of {@code owner}, who has room for it. */
    public static boolean hatch(ServerLevel world, ServerPlayer owner, MountKind kind, Vec3 at) {
        return join(world, owner, kind, at, world.random.nextFloat() * 360, DragonStage.CUB, world.random.nextInt(COATS), "mount.medievalrpg.dragon.born");
    }

    private static boolean join(ServerLevel world, ServerPlayer owner, MountKind kind, Vec3 at, float yaw, int stage, int coat, String told) {
        var young = kind.type().create(world);
        if (young == null || Stable.full(owner)) return false;
        young.finalizeSpawn(world, world.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.BREEDING, null);
        young.setCoat(coat);
        young.stage(stage);
        young.moveTo(at.x, at.y, at.z, yaw, 0);
        if (!Stable.take(owner, young)) return false;
        young.setOwnerUUID(owner.getUUID());
        young.setTamed(true);
        young.setBred(true);
        world.addFreshEntity(young);
        Stable.keep(young);
        owner.displayClientMessage(Component.translatable(told, kind.title()).withStyle(net.minecraft.ChatFormatting.GOLD), false);
        rpg.medievalrpg.player.Milestones.grant(owner, stage == DragonStage.CUB ? "dragon_raised" : "dragon_tamed");
        return true;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
        if (GROWN.equals(data)) refreshDimensions();
        super.onSyncedDataUpdated(data);
    }

    /** A dragon takes as much room as its body, and its seats go up with its back. */
    @Override
    protected EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        return kind().dragon() ? DragonStage.room(size(), stage()) : super.getDefaultDimensions(pose);
    }

    /** On the client: how many steps it has taken, and how much of a step they are. */
    public float paces(float partial) {
        return Mth.lerp(partial, pacesBefore, paces);
    }

    public float pace(float partial) {
        return Mth.lerp(partial, paceBefore, pace);
    }

    /** They rise with the key of jumping, but do not leap. */
    @Override
    public boolean canJump() {
        return !kind().dragon() && super.canJump();
    }

    /** The server only sees that it does not fall, and would throw out whoever rides it. */
    @Override
    protected double getDefaultGravity() {
        return kind().dragon() && isVehicle() && !level().isClientSide ? 0 : super.getDefaultGravity();
    }

    /** How much it points up, from -1 to 1. */
    public float lean(float partial) {
        return Mth.lerp(partial, leanBefore, lean);
    }

    /** Where the rider looks and as fast as it can; up with the key of jumping, and still with none. */
    private void fly(LivingEntity rider, Vec3 way) {
        boolean up = ((rpg.medievalrpg.mixin.JumpingAccess) rider).medievalrpg$jumping();
        if (onGround() && !up) {
            flying = false;
            return;
        }
        var look = rider.getLookAngle();
        double fast = getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.9;
        // Down it gathers speed, up it loses some.
        var goal = way.z > 0 ? look.scale(fast * (1 - look.y * 0.35)) : way.z < 0 ? Vec3.directionFromRotation(0, getYRot()).scale(-0.3 * fast) : Vec3.ZERO;
        if (way.x != 0) goal = goal.add(new Vec3(Math.signum(way.x) * 0.4 * fast, 0, 0).yRot(-getYRot() * Mth.DEG_TO_RAD));
        goal = goal.add(0, up ? 0.42 : way.z == 0 ? Math.sin(tickCount * 0.2) * 0.02 : 0, 0);
        setDeltaMovement(getDeltaMovement().lerp(goal, way.z > 0 ? 0.1 : 0.16));
        resetFallDistance();
        move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
        calculateEntityAnimation(false);
    }

    /** A young one goes after its owner wherever they go. */
    private void follow(ServerPlayer owner) {
        double far = distanceToSqr(owner);
        if (isLeashed() || waits || far > 48 * 48) return;
        clearRestriction();
        if (far > 20 * 20 && owner.onGround() && !owner.isSpectator()) teleportTo(owner.getX(), owner.getY(), owner.getZ());
        else if (far > 5 * 5) getNavigation().moveTo(owner, 1.6);
    }

    // ---- a machine

    /** Its seats are part of it. */
    @Override
    public boolean isSaddleable() {
        return !kind().made() && super.isSaddleable();
    }

    @Override
    public boolean isSaddled() {
        return kind().made() || super.isSaddled();
    }

    @Override
    public void equipSaddle(ItemStack saddle, @Nullable net.minecraft.sounds.SoundSource source) {
        if (!kind().made()) super.equipSaddle(saddle, source);
    }

    /** Short drivers sit on something, or they would see nothing but the bonnet. */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity one, EntityDimensions size, float scale) {
        var seat = super.getPassengerAttachmentPoint(one, size, scale);
        if (kind().dragon() && level().isClientSide && lean != 0) {
            // Its whole body points up or down around its hips, and whoever is on its back goes with it.
            float angle = -lean * 0.7F, cos = Mth.cos(angle), sin = Mth.sin(angle);
            var hips = new Vec3(0, 30 / 16.0 * size(), -3 / 16.0 * size());
            var way = seat.yRot(getYRot() * Mth.DEG_TO_RAD).subtract(hips);
            return hips.add(way.x, way.y * cos - way.z * sin, way.z * cos + way.y * sin).yRot(-getYRot() * Mth.DEG_TO_RAD);
        }
        return kind().made() ? seat.add(0, Mth.clamp(0.88 - one.getEyeHeight() * 0.63, 0, 0.45), 0) : seat;
    }

    /** How far its wheels have gone, in blocks. */
    public double rolled(float partial) {
        return Mth.lerp(partial, rolledBefore, rolled);
    }

    /** Where its front wheels look, in degrees. */
    public float steer(float partial) {
        return Mth.lerp(partial, steerBefore, steer);
    }

    /** For one that is only drawn in the place of something else: its wheels turn as if it had moved by itself. */
    public void mimic() {
        if (kind().made()) roll();
    }

    /** On the client, what its wheels do. */
    private void roll() {
        rolledBefore = rolled;
        steerBefore = steer;
        double x = getX() - xo, z = getZ() - zo;
        double ahead = -Mth.sin(getYRot() * Mth.DEG_TO_RAD) * x + Mth.cos(getYRot() * Mth.DEG_TO_RAD) * z;
        if (Math.abs(ahead) < 4) rolled += ahead;
        steer = Mth.lerp(0.35F, steer, Mth.clamp(Mth.wrapDegrees(getYRot() - yRotO) * 4, -35, 35));
        boolean goes = Math.abs(ahead) > 0.02;
        if (price() > 0 || isVehicle() || goes) if (tickCount % (goes ? 2 : 8) == 0) {
            var top = position().add(new Vec3(CHIMNEY.x, CHIMNEY.y, CHIMNEY.z).yRot(-getYRot() * Mth.DEG_TO_RAD));
            level().addParticle(rush() > 1 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.LARGE_SMOKE, top.x, top.y, top.z, 0, 0.05, 0);
        }
    }

    // ---- young

    @Override
    public boolean canMate(Animal other) {
        return !kind().made() && !kind().dragon() && other != this && other.getType() == getType() && canParent() && ((Mount) other).canParent();
    }

    /** Each talent is between those of its parents or a little better, and the coat that of one of them, or now and then any. */
    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel world, AgeableMob other) {
        var young = kind().type().create(world);
        if (young == null || !(other instanceof Mount mate)) return young;
        for (int i = 0; i < talents.length; i++) {
            double low = Math.min(talents[i], mate.talents[i]), high = Math.max(talents[i], mate.talents[i]);
            young.talents[i] = Math.clamp(Mth.lerp(random.nextDouble(), low, high) + Mth.lerp(random.nextDouble(), -0.02, 0.08), WORST, BEST);
        }
        young.setCoat(random.nextInt(8) == 0 ? random.nextInt(COATS) : random.nextBoolean() ? coat() : mate.coat());
        young.refresh();
        young.setHealth(young.getMaxHealth());
        return young;
    }

    /** It is born tame, of whoever fed its parents. */
    @Override
    public void finalizeSpawnChildFromBreeding(ServerLevel world, Animal mate, @Nullable AgeableMob young) {
        var breeder = getLoveCause() != null ? getLoveCause() : mate.getLoveCause();
        super.finalizeSpawnChildFromBreeding(world, mate, young);
        if (breeder == null || !(young instanceof Mount born)) return;
        if (!Stable.take(breeder, born)) {
            breeder.displayClientMessage(Component.translatable("mount.medievalrpg.full", Stable.MOST), true);
            return;
        }
        born.setOwnerUUID(breeder.getUUID());
        born.setTamed(true);
        born.setBred(true);
        Stable.keep(born);
        breeder.displayClientMessage(Component.translatable("mount.medievalrpg.born", kind().title()).withStyle(net.minecraft.ChatFormatting.GOLD), false);
        rpg.medievalrpg.player.Milestones.grant(breeder, "mount_bred");
    }

    // ---- how it moves

    @Override
    protected float getRiddenSpeed(Player player) {
        return super.getRiddenSpeed(player) * rush();
    }

    /** The spider goes up whatever it walks into. */
    @Override
    public boolean onClimbable() {
        return kind() == MountKind.SPIDER && horizontalCollision && !isSpectator();
    }

    @Override
    public boolean canStandOnFluid(FluidState fluid) {
        return kind() == MountKind.SPECTRAL_STEED && fluid.is(FluidTags.WATER) || kind() == MountKind.HELLBEAST && fluid.is(FluidTags.LAVA);
    }

    @Override
    public boolean dismountsUnderwater() {
        return false;
    }

    @Override
    public void travel(Vec3 way) {
        var rider = getControllingPassenger();
        if (rider == null || !isControlledByLocalInstance()) {
            super.travel(way);
            floatUp();
            return;
        }
        if (kind() == MountKind.CROCODILE && isInWater()) {
            swim(rider, way);
            return;
        }
        if (kind().dragon()) {
            if (!flying && !isInWater()) flying = fallDistance > 2 || ((rpg.medievalrpg.mixin.JumpingAccess) rider).medievalrpg$jumping();
            else if (isInWater() && ((rpg.medievalrpg.mixin.JumpingAccess) rider).medievalrpg$jumping()) flying = true;
            if (flying) fly(rider, way);
            if (flying) return;
        }
        super.travel(way);
        floatUp();
        // What is not made for water keeps its head out of it.
        if (isInWater() && !canStandOnFluid(level().getFluidState(blockPosition())) && getFluidHeight(FluidTags.WATER) > getBbHeight() * 0.45) {
            setDeltaMovement(getDeltaMovement().add(0, 0.05, 0).add(ahead(way).scale(0.035)));
        }
        if (kind() == MountKind.GOOSE && !onGround() && !isInWater() && getDeltaMovement().y < 0) glide(way);
    }

    private Vec3 ahead(Vec3 way) {
        return way.lengthSqr() < 0.0001 ? Vec3.ZERO : way.normalize().yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    /** Where the rider looks, up and down too, and fast. */
    private void swim(LivingEntity rider, Vec3 way) {
        var look = rider.getLookAngle();
        double fast = getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.9 * rush();
        var goal = way.z == 0 && way.x == 0 ? Vec3.ZERO : look.scale(Math.signum(way.z) * (way.z < 0 ? 0.3 : 1) * fast).add(new Vec3(way.x * 0.5, 0, 0).yRot(-getYRot() * Mth.DEG_TO_RAD).scale(fast));
        // At the surface it does not leap out of the water, but it can climb the bank.
        if (goal.y > 0 && !isUnderWater() && !horizontalCollision) goal = goal.multiply(1, 0.15, 1);
        setDeltaMovement(getDeltaMovement().lerp(goal, 0.22));
        if (horizontalCollision && way.z > 0) setDeltaMovement(getDeltaMovement().x, 0.32, getDeltaMovement().z);
        move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
        calculateEntityAnimation(false);
    }

    /** It comes down slowly and goes as far as the rider wants. */
    private void glide(Vec3 way) {
        var now = getDeltaMovement();
        var on = Vec3.directionFromRotation(0, getYRot()).scale(way.z > 0 ? 0.42 : 0.12);
        setDeltaMovement(Mth.lerp(0.12, now.x, on.x), Math.max(now.y, -0.11), Mth.lerp(0.12, now.z, on.z));
        resetFallDistance();
    }

    /** Those that walk on water or lava come up to the surface, as striders do. */
    private void floatUp() {
        var fluid = level().getFluidState(blockPosition());
        if (!canStandOnFluid(fluid)) return;
        if (CollisionContext.of(this).isAbove(LiquidBlock.STABLE_SHAPE, blockPosition(), true) && !canStandOnFluid(level().getFluidState(blockPosition().above()))) setOnGround(true);
        else setDeltaMovement(getDeltaMovement().scale(0.5).add(0, 0.08, 0));
    }

    /** For a while it goes {@code times} as fast. */
    void rush(float times, int ticks) {
        entityData.set(RUSH, times);
        rushing = ticks;
    }

    void stopRush() {
        rushing = 0;
        if (rush() != 1) entityData.set(RUSH, 1F);
    }

    int rushing() {
        return rushing;
    }

    /** Thrown somewhere: whoever rides it moves it, so they are told. The fall does not hurt. */
    void leap(Vec3 way, int soft) {
        this.soft = tickCount + soft;
        resetFallDistance();
        // To those who ride it only once: the server knows nothing of its speed, and would stop them the next moment.
        if (getControllingPassenger() instanceof ServerPlayer rider) {
            rider.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(getId(), way));
            return;
        }
        setDeltaMovement(way);
        hasImpulse = true;
        hurtMarked = true;
    }

    @Override
    public boolean causeFallDamage(float distance, float times, DamageSource source) {
        if (kind().soft() || tickCount < soft) return false;
        return super.causeFallDamage(distance, times, source);
    }

    // ---- each tick

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (showing > 0) showing--;
            wingsBefore = wings;
            boolean open = !onGround() && !isInWater() && (!kind().dragon() || !isBaby()) || showing > 0 && !kind().dragon() || rush() > 1 && kind() == MountKind.RUNNER_BIRD;
            wings = Mth.lerp(0.25F, wings, open ? 1 : 0);
            climbingBefore = climbing;
            climbing = Mth.lerp(0.2F, climbing, onClimbable() && !onGround() ? 1 : 0);
            if (kind().dragon()) {
                var gone = position().subtract(xo, yo, zo);
                float turns = Math.abs(Mth.degreesDifference(yBodyRotO, yBodyRot));
                pacesBefore = paces;
                paceBefore = pace;
                paces += (float) (gone.horizontalDistance() * 16 / size() + Math.min(turns, 8) * 0.55) / 40;
                pace = Mth.lerp(0.25F, pace, !onGround() ? 0 : (float) Math.min(1, gone.horizontalDistance() * 7 / size() + turns * 0.22));
                leanBefore = lean;
                lean = Mth.lerp(0.15F, lean, onGround() || gone.horizontalDistance() < 0.08 ? 0 : (float) (gone.y / Math.max(0.1, gone.length())));
                if (!onGround() && isVehicle() && tickCount % 14 == 0) level().playLocalSound(getX(), getY(), getZ(), DragonVoice.FLAP.of(kind().element(), stage()), getSoundSource(), 0.5F + 0.1F * stage(), DragonVoice.FLAP.pitch(stage()), false);
            }
            if (kind().made()) roll();
            dust();
            return;
        }
        if (!isAlive()) return;
        if (tickCount == 1 && getPassengers().isEmpty() && isTamed() && !hasRestriction()) restrictTo(blockPosition(), 8);
        if (rushing > 0 && --rushing == 0) stopRush();
        if (getControllingPassenger() instanceof ServerPlayer rider) ridden(rider);
        else before = position();
        if (tickCount % 10 == 0 && !isVehicle()) alone();
        if ((tickCount % 100 == 0 || tickCount == 1) && belly > 0) digest();
        if (aged) older();
        if (tickCount % 40 == 0 && level().getGameTime() - getLastHurtByMobTimestamp() > 0 && isTamed() && getHealth() < getMaxHealth() && tickCount - getLastHurtByMobTimestamp() > 200) heal(1);
        if (stabled != null && tickCount % 200 == 0) Stable.keep(this);
    }

    /** The movement of the rider reaches the server only as places, so how far it has gone is measured. */
    private void ridden(ServerPlayer rider) {
        double far = position().subtract(before).horizontalDistance();
        before = position();
        if (far < 4) walked += far;
        if (walked >= 12) {
            walked = 0;
            grow(rider, 1);
        }
        MountGifts.ride(rider, this, far);
        if (kind() == MountKind.HELLBEAST) rider.clearFire();
    }

    /** With nobody on it: it comes when called and, from some level on, defends its owner. */
    private void alone() {
        var owner = owner();
        if (owner == null || owner.level() != level()) {
            setTarget(null);
            coming = 0;
            return;
        }
        if (isBaby() && kind().dragon()) {
            follow(owner);
            return;
        }
        if (coming > 0) {
            coming -= 10;
            if (distanceToSqr(owner) < 9) coming = 0;
            else getNavigation().moveTo(owner, 1.7);
            if (coming <= 0) restrictTo(blockPosition(), 8);
            return;
        }
        if (!fights() || distanceToSqr(owner) > 24 * 24) {
            setTarget(null);
            return;
        }
        var foe = getTarget();
        if (foe != null && foe.isAlive() && rpg.medievalrpg.player.skill.SkillService.hostileTo(owner, foe)) return;
        foe = owner.getLastHurtByMob();
        if (foe == null || !foe.isAlive() || owner.tickCount - owner.getLastHurtByMobTimestamp() > 200) foe = owner.tickCount - owner.getLastHurtMobTimestamp() > 200 ? null : owner.getLastHurtMob();
        setTarget(foe != null && foe != this && foe.isAlive() && rpg.medievalrpg.player.skill.SkillService.hostileTo(owner, foe) ? foe : null);
    }

    void come() {
        clearRestriction();
        coming = 200;
        if (owner() != null) getNavigation().moveTo(owner(), 1.7);
    }

    /** Tame, grown and with experience enough, with nobody on it. */
    boolean fights() {
        return isTamed() && !isBaby() && !isVehicle() && grade() >= FIGHTS && price() == 0;
    }

    @Override
    public boolean isImmobile() {
        return super.isImmobile() || price() > 0;
    }

    @Override
    public boolean isPushable() {
        return super.isPushable() && price() == 0;
    }

    @Override
    public boolean canBeLeashed() {
        return super.canBeLeashed() && price() == 0;
    }

    @Override
    public boolean fireImmune() {
        return kind() == MountKind.HELLBEAST || kind() == MountKind.FIRE_DRAGON || super.fireImmune();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (super.isInvulnerableTo(source)) return true;
        // It may grow under a roof.
        if (kind().dragon() && source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) return true;
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        // Neither those for sale nor ghosts, nor by those who ride it.
        return price() > 0 || ghost() || owned(source.getEntity()) || source.getEntity() != null && hasPassenger(source.getEntity());
    }

    /** Those with an owner never die: they are taken home to heal. */
    @Override
    public void die(DamageSource source) {
        if (stabled != null && level() instanceof ServerLevel) {
            Stable.wounded(this);
            return;
        }
        super.die(source);
    }

    // ---- what is seen and heard

    void show() {
        level().broadcastEntityEvent(this, SHOW);
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == SHOW) showing = 14;
        else super.handleEntityEvent(event);
    }

    /** From 1 to 0 while it does what its gift is. */
    public float showing(float partial) {
        return showing <= 0 ? 0 : (showing - partial) / 14;
    }

    public float wings(float partial) {
        return Mth.lerp(partial, wingsBefore, wings);
    }

    /** How much it is going up a wall. */
    public float climbing(float partial) {
        return Mth.lerp(partial, climbingBefore, climbing);
    }

    /** For the pictures of the screens. */
    public void pose(int coat, boolean baby, int stage, boolean saddled, ItemStack armor) {
        setCoat(coat);
        if (kind().dragon()) growth(DragonFood.GROWTH[stage]);
        else setBaby(baby);
        setFlag(4, saddled);
        setBodyArmorItem(armor);
    }

    private void dust() {
        if (ghost() || kind() == MountKind.SPECTRAL_STEED && random.nextInt(4) == 0) level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.02, 0);
        if (kind() == MountKind.HELLBEAST && random.nextInt(5) == 0) level().addParticle(ParticleTypes.FLAME, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.02, 0);
        if (rush() > 1 && onGround()) for (int i = 0; i < 3; i++) level().addParticle(ParticleTypes.CLOUD, getRandomX(0.7), getY() + 0.1, getRandomZ(0.7), 0, 0.03, 0);
        if (price() > 0 && random.nextInt(30) == 0) level().addParticle(ParticleTypes.HAPPY_VILLAGER, getRandomX(0.8), getY() + getBbHeight() + 0.3, getRandomZ(0.8), 0, 0, 0);
    }

    @Override
    protected boolean canPerformRearing() {
        return kind().rears();
    }

    @Override
    public boolean canEatGrass() {
        return switch (kind()) {
            case WAR_HORSE, STAG, GOAT, MAMMOTH, RHINO, GOOSE -> price() == 0;
            default -> false;
        };
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return kind().dragon() ? DragonVoice.GROWL.of(kind().element(), stage()) : kind().ambient.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return kind().dragon() ? DragonVoice.HURT.of(kind().element(), stage()) : kind().hurt.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return kind().dragon() ? DragonVoice.DEATH.of(kind().element(), stage()) : kind().hurt.get();
    }

    @Nullable
    @Override
    protected SoundEvent getAngrySound() {
        return kind().dragon() ? getAmbientSound() : kind().angry.get();
    }

    @Override
    public float getVoicePitch() {
        // A cub of dragon already has the voice of a cub.
        return kind().dragon() ? 0.94F + 0.12F * random.nextFloat() : super.getVoicePitch() * kind().pitch;
    }

    /** The larger, the further it is heard. */
    @Override
    protected float getSoundVolume() {
        return kind().dragon() ? 0.6F + 0.35F * stage() : super.getSoundVolume();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        switch (kind()) {
            case WAR_HORSE, SPECTRAL_STEED, STAG, GOAT, HELLBEAST -> super.playStepSound(pos, state);
            case MAMMOTH, RHINO -> playSound(SoundEvents.RAVAGER_STEP, 0.3F, kind().pitch);
            case SPIDER -> playSound(SoundEvents.SPIDER_STEP, 0.15F, 0.8F);
            case STEAM_CAR -> {
                playSound(SoundEvents.CHAIN_STEP, 0.25F, 0.7F);
                playSound(SoundEvents.PISTON_CONTRACT, 0.05F, 1.8F);
            }
            default -> playSound(SoundEvents.WOLF_STEP, 0.2F, 0.7F);
        }
    }

    @Override
    protected void playGallopSound(SoundType type) {
        if (kind().made()) return;
        playSound(SoundEvents.HORSE_GALLOP, type.getVolume() * 0.15F, type.getPitch() * (kind() == MountKind.HELLBEAST ? 0.7F : 1));
    }

    @Override
    protected void playJumpSound() {
        if (kind().rears()) super.playJumpSound();
        else playSound(kind().angry.get(), 0.4F, getVoicePitch());
    }

    static boolean room(Mob mob, Vec3 at) {
        return mob.level().noCollision(mob, mob.getBoundingBox().move(at.subtract(mob.position()))) && !mob.level().containsAnyLiquid(mob.getBoundingBox().move(at.subtract(mob.position())));
    }
}
