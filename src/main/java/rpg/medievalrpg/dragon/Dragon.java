package rpg.medievalrpg.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.sound.ModSounds;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * A wild dragon. It sleeps on its hoard until somebody comes near without care or touches what is its own; then its wrath
 * kills all that lives around but the players, to whom it talks, see {@link DragonTalk}, or whom it fights: on the ground with its jaws, its tail, its wings, its breath and all its weight, and now and then from
 * the air, where it rains its element on marked places and then falls on its prey, which leaves it dazed for a while. What
 * it remembers and what becomes of its lair is kept by {@link Lairs}. The same creature burns villages: {@link Raids}.
 */
public final class Dragon extends PathfinderMob implements Enemy {
    public enum State {
        SLEEP, AWAKE, GROUND, RISE, AIR, DIVE, STUNNED;

        public boolean flies() {
            return this == RISE || this == AIR || this == DIVE;
        }
    }

    /** What it does with its body, how long it warns and how long it lasts after that, in ticks. */
    public enum Move {
        NONE(0, 0), BITE(11, 8), TAIL(14, 10), BREATH(18, 56), GUST(18, 14), ROAR(12, 46), CHARGE(24, 18);

        public final int warns, lasts;

        Move(int warns, int lasts) {
            this.warns = warns;
            this.lasts = lasts;
        }
    }

    private static final EntityDataAccessor<Integer> COAT = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MOVE = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.INT);
    /** Which of the {@link DragonStage}s it is in. All the distances below are those of the last one. */
    private static final EntityDataAccessor<Integer> STAGE = SynchedEntityData.defineId(Dragon.class, EntityDataSerializers.INT);
    /** How near it wakes, how far from its lair it fights and from how far it can be hurt in earnest. */
    static final int HEARS = 11, TALKS = 24, LEASH = 50, FAR = 56;
    private static final int BORED = 240, DAZED = 70, FELLED = 110;
    /** How far its wrath reaches when it is woken, how far up and down, and how much it hurts. */
    static final int WRATH = 32;
    private static final int WRATH_HIGH = 14, DOOM = 250;
    public static final int DIES = 80;
    /** What a young one has to be given to trust somebody, in meals of the best, and how long it takes to eat each. */
    static final double TRUSTS = 8;
    static final int CHEWS = 300;

    private final DragonPart[] parts = {new DragonPart(this, 8.4, 3.5, new Vec3(4.7, 0.4, 5), 3, 1.4F), new DragonPart(this, 4.6, 3.4, new Vec3(4.2, 1.2, 1), 2.8F, 1),
            new DragonPart(this, -5.6, 2.6, new Vec3(-5.1, 0.9, 1.5), 2.2F, 1), new DragonPart(this, -10.6, 2.4, new Vec3(-5.1, 1.1, 6), 1.8F, 0.8F)};
    private final DragonKind kind;
    private final ServerBossEvent bar;
    @Nullable private BlockPos home;
    /** Whether the world made it with its lair, and not somebody. */
    private boolean native_;
    /** Whether its lair already knows it is in the world. */
    private boolean met;
    private int phase = 1, crowd = 1, moving, cooldown = 30, aloft, volleys, idle, timer, turning;
    /** What it has lost since it took off: enough brings it down. */
    private float bled;
    /** Who it has already run over. */
    private final java.util.Set<Integer> trampled = new java.util.HashSet<>();
    /** How far its wrath has already gone, or 0 if it is not on its way, and who it has reached. */
    private int wrath;
    private final java.util.Set<Integer> razed = new java.util.HashSet<>();
    private Vec3 aim = Vec3.ZERO, landing = Vec3.ZERO;
    @Nullable private LivingEntity foe;
    /** Who it speaks to, and who has angered it for good. */
    @Nullable private UUID listener;
    /** Those who were by its side when it fell asleep: their steps do not wake it until they have gone away. */
    private final java.util.Set<UUID> familiar = new java.util.HashSet<>();
    /** Who is winning it over with food, how much it trusts them and when it can eat again. */
    @Nullable private UUID tamer;
    private double trust;
    private long chews;
    @Nullable Raids.Flight raid;
    /** If it only acts for whoever looks at it. */
    @Nullable DragonShow show;
    private final List<Falling> falling = new ArrayList<>();
    // On the client: how much of each posture it shows, and since when it does what it does.
    private float wings, wingsBefore, sleep = -1, sleepBefore, daze, dazeBefore, lean, leanBefore, fury, furyBefore, loom, loomBefore, paces, pacesBefore, pace, paceBefore;
    private int since, stands;

    /** Something of its element about to fall on {@code at}, or already there and hurting for a while. */
    private static final class Falling {
        final Vec3 at;
        final double radius;
        int left, stays;

        Falling(Vec3 at, double radius, int left) {
            this.at = at;
            this.radius = radius;
            this.left = left;
        }
    }

    public Dragon(EntityType<? extends Dragon> type, Level level, DragonKind kind) {
        super(type, level);
        this.kind = kind;
        // Its parts have the numbers after its own: the client works them out from it.
        setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
        bar = (ServerBossEvent) new ServerBossEvent(getType().getDescription(), switch (kind) {
            case FIRE -> BossEvent.BossBarColor.RED;
            case ICE -> BossEvent.BossBarColor.BLUE;
            case VENOM -> BossEvent.BossBarColor.GREEN;
            case STORM -> BossEvent.BossBarColor.YELLOW;
        }, BossEvent.BossBarOverlay.NOTCHED_6).setDarkenScreen(true);
        bar.setVisible(false);
        noCulling = true;
        setPersistenceRequired();
        stage(DragonStage.LAST);
    }

    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, DragonStage.health(DragonStage.LAST)).add(Attributes.ATTACK_DAMAGE, DragonStage.damage(DragonStage.LAST)).add(Attributes.ARMOR, 8).add(Attributes.ARMOR_TOUGHNESS, 4).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 2.1).add(Attributes.FOLLOW_RANGE, 48);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(COAT, 0);
        builder.define(STATE, 0);
        builder.define(MOVE, 0);
        builder.define(STAGE, DragonStage.LAST);
    }

    // ---- what it is like

    public DragonKind kind() {
        return kind;
    }

    public int coat() {
        return Math.floorMod(entityData.get(COAT), rpg.medievalrpg.mount.Mount.COATS);
    }

    void setCoat(int coat) {
        entityData.set(COAT, coat);
    }

    /** From the first of those that are ridden to the last. */
    public int stage() {
        return DragonStage.check(entityData.get(STAGE));
    }

    /** What it is like follows from its stage; it is whole again. */
    public void stage(int stage) {
        stage = DragonStage.check(stage);
        entityData.set(STAGE, stage);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(DragonStage.damage(stage));
        getAttribute(Attributes.ARMOR).setBaseValue(DragonStage.armor(stage));
        getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(stage);
        getAttribute(Attributes.STEP_HEIGHT).setBaseValue(stage == DragonStage.LAST ? 2.1 : 1.1);
        xpReward = DragonStage.xp(stage);
        harden();
        setHealth(getMaxHealth());
        refreshDimensions();
    }

    /** Blocks for every 16 pixels of its body. */
    public float size() {
        return DragonStage.size(stage());
    }

    /** What for the greatest is {@code far}, for its body. */
    private double reach(double far) {
        return far * DragonStage.part(stage());
    }

    /** The same for what does not depend only on its body, such as how far it breathes or hears. */
    private double range(double far) {
        return far * (0.4 + 0.6 * DragonStage.part(stage()));
    }

    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        return DragonStage.room(size(), stage());
    }

    /** The young ones have less voice, and a higher one. */
    @Override
    public void playSound(SoundEvent sound, float volume, float pitch) {
        super.playSound(sound, (float) range(volume), pitch * (1.4F - 0.4F * DragonStage.part(stage())));
    }

    /** Those of each stage leave what they are worth. */
    @Override
    protected net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> getDefaultLootTable() {
        var table = super.getDefaultLootTable();
        return stage() == DragonStage.LAST ? table : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, table.location().withSuffix("_" + stage()));
    }

    /** Its name and its stage, for the bar and for whoever looks for it. */
    Component styled() {
        return Component.translatable("dragon.medievalrpg.stage", getDisplayName(), stage());
    }

    public State state() {
        return State.values()[Math.floorMod(entityData.get(STATE), State.values().length)];
    }

    private void become(State state) {
        entityData.set(STATE, state.ordinal());
        timer = 0;
        boolean flies = state.flies();
        setNoGravity(flies);
        noPhysics = flies;
        if (state != State.GROUND) getNavigation().stop();
        if (!level().isClientSide) bar.setVisible(state != State.SLEEP && state != State.AWAKE);
    }

    public Move move() {
        return Move.values()[Math.floorMod(entityData.get(MOVE), Move.values().length)];
    }

    private void begin(Move move) {
        entityData.set(MOVE, move.ordinal());
        moving = 0;
        if (move != Move.NONE) getNavigation().stop();
    }

    public int phase() {
        return phase;
    }

    @Nullable
    BlockPos home() {
        return home;
    }

    boolean fromWorld() {
        return native_;
    }

    /** Where it lives from now on. */
    void settle(BlockPos home, boolean fromWorld) {
        this.home = home;
        native_ = fromWorld;
    }

    /** Whether it and {@code player} are at blows. */
    public boolean fights(ServerPlayer player) {
        return isAlive() && state() != State.SLEEP && state() != State.AWAKE && player.distanceToSqr(this) < 56 * 56;
    }

    private float strength() {
        return (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * (phase == 3 ? 1.2F : 1);
    }

    private void harden() {
        float part = getHealth() / getMaxHealth();
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(DragonStage.health(stage()) * (1 + 0.6 * (crowd - 1)));
        setHealth(part * getMaxHealth());
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData group) {
        setCoat(level.getRandom().nextInt(rpg.medievalrpg.mount.Mount.COATS));
        native_ = reason == MobSpawnType.STRUCTURE;
        // One of a lair is told by it.
        if (!native_ && show == null) stage(DragonStage.any(level.getRandom()));
        return super.finalizeSpawn(level, difficulty, reason, group);
    }

    // ---- its mind

    /** Whether {@code victim} is somebody to fight. */
    private boolean hates(LivingEntity victim) {
        if (show != null || !victim.isAlive() || victim == this || victim.level() != level() || victim instanceof Dragon) return false;
        if (victim instanceof Player player) return !player.isCreative() && !player.isSpectator() && level().getDifficulty() != Difficulty.PEACEFUL;
        // Over a village it leaves the cattle alone; at home it spares nothing.
        return raid == null ? prey(victim) : victim instanceof Villager || provokes(victim);
    }

    /** Whether {@code victim}, who is no player, has done something to it or belongs to those who may have. */
    private boolean provokes(LivingEntity victim) {
        return victim == getLastHurtByMob() || victim instanceof OwnableEntity pet && pet.getOwnerUUID() != null || victim instanceof Mob mob && mob.getTarget() == this;
    }

    /** Whether {@code victim} is alive and can be killed, whatever it is, players apart. */
    private boolean prey(LivingEntity victim) {
        return victim.isAlive() && !(victim instanceof Player) && !(victim instanceof Dragon) && !(victim instanceof net.minecraft.world.entity.decoration.ArmorStand) && !victim.isInvulnerableTo(damageSources().mobAttack(this));
    }

    /** Whether it goes after {@code victim}: what has done nothing to it, only while it sees it near. */
    private boolean notices(LivingEntity victim) {
        return raid != null || victim instanceof Player || provokes(victim) || victim.distanceToSqr(this) < range(WRATH) * range(WRATH) && hasLineOfSight(victim);
    }

    private List<LivingEntity> foes(Vec3 at, double radius) {
        return level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(radius + 2), each -> hates(each) && each.position().distanceTo(at) < radius + each.getBbWidth() / 2);
    }

    /** The middle of where it fights. */
    private Vec3 middle() {
        return raid != null ? Vec3.atBottomCenterOf(raid.village()) : home == null ? position() : Vec3.atBottomCenterOf(home);
    }

    private double leash() {
        return raid != null ? raid.radius() + 24 : LEASH;
    }

    private void choose() {
        var middle = middle();
        double leash = leash();
        foe = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(leash), each -> hates(each) && each.position().multiply(1, 0, 1).distanceTo(middle.multiply(1, 0, 1)) < leash && notices(each)).stream()
                // It goes for those who fight it before the neighbours and the beasts.
                .min(Comparator.comparingDouble(each -> each.distanceToSqr(this) * (each instanceof Player ? 1 : each instanceof Villager || !provokes(each) ? 12 : 3))).orElse(null);
        setTarget(foe instanceof Villager ? null : foe);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        var level = (ServerLevel) level();
        timer++;
        if (tickCount % 10 == 0) {
            bar.setProgress(getHealth() / getMaxHealth());
            bar.setName(styled());
        }
        fall(level);
        if (show != null) {
            bar.setVisible(true);
            bar.setProgress(1);
            bar.setName(show.title(this));
            show.tick(level, this);
            return;
        }
        if (wrath > 0) raze(level);
        var state = state();
        if (state == State.SLEEP) {
            slumber(level);
            return;
        }
        if (state == State.AWAKE) {
            listen(level);
            return;
        }
        if (tickCount % 10 == 0 || foe != null && !hates(foe)) choose();
        if (tickCount % 40 == 0) count(level);
        if (raid != null && !raid.tick(level, this)) return;
        if (raid == null && (foe == null || !(foe instanceof Player) && !provokes(foe))) {
            // Beasts alone do not keep it awake for more than a minute.
            idle += foe == null ? 5 : 1;
            if (idle > BORED * 5) rest(level);
        } else idle = 0;
        if (raid == null && home != null && distanceToSqr(middle()) > (LEASH + 14) * (LEASH + 14)) {
            rest(level);
            return;
        }
        if (phase < 3 && getHealth() < getMaxHealth() * (3 - phase) / 3F && state == State.GROUND) {
            phase++;
            begin(Move.ROAR);
            become(State.GROUND);
            // From the first wound on it takes to the air sooner.
            aloft = 40;
            for (var player : bar.getPlayers()) player.displayClientMessage(Component.translatable("dragon.medievalrpg.phase_" + phase, getDisplayName()).withStyle(ChatFormatting.RED), true);
        }
        switch (state()) {
            case GROUND -> ground(level);
            case RISE, AIR, DIVE -> air(level);
            case STUNNED -> {
                if (timer % 6 == 0) level.sendParticles(ParticleTypes.CRIT, mouth().x, mouth().y + 1.2, mouth().z, 6, 0.8, 0.2, 0.8, 0.05);
                if (timer >= turning) {
                    become(State.GROUND);
                    aloft = 260 - phase * 40;
                }
            }
            default -> {}
        }
    }

    /** Something of its show begins. */
    void play(State state, Move move, @Nullable LivingEntity at) {
        foe = at;
        phase = 2;
        if (state == State.RISE) rise((ServerLevel) level());
        else {
            if (state != state()) become(state);
            begin(move);
            if (at != null) aim = at.getBoundingBox().getCenter();
            if (move == Move.BREATH) playSound(ModSounds.DRAGON_INHALE.get(), 5, 0.9F);
            else if (move != Move.NONE || state == State.AWAKE) playSound(ModSounds.DRAGON_GROWL.get(), 4, 0.9F);
        }
    }

    /** It goes on with its show, without choosing anything by itself. */
    void perform(ServerLevel level) {
        cooldown = aloft = 1000;
        var state = state();
        if (state == State.GROUND) ground(level);
        else if (state.flies()) air(level);
        else if (state == State.STUNNED && timer >= turning) become(State.GROUND);
        else if (state == State.SLEEP && tickCount % 38 == 0) level.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_HEARTBEAT, getSoundSource(), 2, 0.5F);
        else if (state == State.AWAKE && level.getNearestPlayer(this, 48) instanceof Player player) {
            face(player.position(), 3);
            getLookControl().setLookAt(player, 10, 30);
        }
    }

    /** It falls dead in its show: nobody has beaten it and it leaves nothing. */
    void collapse() {
        begin(Move.NONE);
        become(State.GROUND);
        falling.clear();
        setHealth(0);
        bar.setName(show.title(this));
        playSound(ModSounds.DRAGON_ROAR.get(), 7, 0.7F);
    }

    private void slumber(ServerLevel level) {
        if (tickCount % 20 == 0 && getHealth() < getMaxHealth()) heal(getMaxHealth() / 40);
        if (tickCount % 90 == 0) level.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_DRAGON_AMBIENT, getSoundSource(), 0.5F, 0.5F);
        if (tickCount % 38 == 0) level.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_HEARTBEAT, getSoundSource(), 2, 0.5F);
        if (tickCount % 10 != 0) return;
        familiar.removeIf(one -> !(level.getPlayerByUUID(one) instanceof Player player) || !player.isAlive() || player.distanceToSqr(this) > TALKS * TALKS);
        // Whoever goes on tiptoe does not wake it.
        for (var player : level.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(range(HEARS)), player -> hates(player) && !player.isShiftKeyDown() && !player.isInvisible() && !familiar.contains(player.getUUID()))) {
            wake(player);
            return;
        }
    }

    /** It opens its eyes and has something to say to {@code player}. */
    void wake(ServerPlayer player) {
        if (state() != State.SLEEP) return;
        become(State.AWAKE);
        unleash();
        listener = player.getUUID();
        playSound(ModSounds.DRAGON_GROWL.get(), 4, 0.8F);
        // Those it hates get no words.
        if (Lairs.furious(this, player)) anger(player);
        else DragonTalk.greet(this, player);
    }

    /** It has been woken: its wrath begins to spread. */
    private void unleash() {
        wrath = 1;
        razed.clear();
        playSound(ModSounds.DRAGON_ROAR.get(), 7, 0.8F);
        if (level() instanceof ServerLevel level) kind.erupt(level, position(), reach(13), true);
    }

    /** A ring of its element that opens around it and kills all that lives, except for the players: those it speaks to, or fights. */
    private void raze(ServerLevel level) {
        wrath += 2;
        for (int k = 0; k < wrath * 2; k++) {
            double angle = Math.PI * k / wrath;
            var at = position().add(Math.cos(angle) * wrath, 0.6, Math.sin(angle) * wrath);
            level.sendParticles(kind.spark(), at.x, at.y, at.z, 4, 0.5, 0.7, 0.5, 0.03);
            if (k % 3 == 0) level.sendParticles(kind.shroud(), at.x, at.y + 0.6, at.z, 2, 0.6, 0.8, 0.6, 0.02);
        }
        for (var victim : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(range(WRATH), WRATH_HIGH, range(WRATH)), this::prey)) {
            if (victim.position().subtract(position()).horizontalDistance() > wrath || !razed.add(victim.getId())) continue;
            // Something else may have just struck it.
            victim.invulnerableTime = 0;
            wound(victim, DOOM, 0.8, 0.4);
        }
        if (wrath < range(WRATH)) return;
        wrath = 0;
        razed.clear();
    }

    private void listen(ServerLevel level) {
        var player = listener == null ? null : level.getPlayerByUUID(listener);
        if (player != null && player.distanceToSqr(this) < TALKS * TALKS) {
            face(player.position(), 3);
            getLookControl().setLookAt(player, 10, 30);
        } else if (timer > 100) sleep();
        // Nobody says anything for a while.
        if (timer > 1200) sleep();
    }

    /** It goes on listening. */
    void attend(ServerPlayer player) {
        listener = player.getUUID();
        timer = 0;
    }

    void sleep() {
        begin(Move.NONE);
        become(State.SLEEP);
        familiar.clear();
        for (var player : level().players()) if (player.distanceToSqr(this) < TALKS * TALKS) familiar.add(player.getUUID());
        foe = null;
        setTarget(null);
        listener = null;
        phase = 1;
        crowd = 1;
        falling.clear();
        harden();
    }

    /** No more words. */
    void anger(@Nullable LivingEntity by) {
        var state = state();
        if (state != State.SLEEP && state != State.AWAKE) return;
        tamer = null;
        if (state == State.SLEEP) unleash();
        become(State.GROUND);
        begin(Move.ROAR);
        cooldown = 20;
        aloft = 320;
        idle = 0;
        foe = by;
        playSound(ModSounds.BOSS_APPEAR.get(), 3, 1);
        if (by instanceof ServerPlayer player) DragonTalk.close(player);
    }

    /** With nobody left to fight it goes back to its hoard. */
    private void rest(ServerLevel level) {
        if (home != null && distanceToSqr(Vec3.atBottomCenterOf(home)) > 16) {
            level.sendParticles(ParticleTypes.CLOUD, getX(), getY(0.5), getZ(), 80, 2.5, 1, 2.5, 0.05);
            level.playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, getSoundSource(), 4, 0.8F);
            moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, getYRot(), 0);
        }
        setDeltaMovement(Vec3.ZERO);
        sleep();
    }

    private void count(ServerLevel level) {
        int now = Math.clamp(level.getPlayers(player -> !player.isCreative() && !player.isSpectator() && player.distanceToSqr(this) < 48 * 48).size(), 1, 8);
        if (now <= crowd) return;
        crowd = now;
        harden();
    }

    // ---- on the ground

    private Vec3 forward() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    Vec3 mouth() {
        // Its head hangs from the end of its neck, and turns more than its body; lower when it breathes and when it is after somebody.
        var neck = position().add(forward().scale(reach(4.6)));
        return neck.add(Vec3.directionFromRotation(0, state() == State.STUNNED ? getYRot() : Mth.rotLerp(0.7F, getYRot(), getYHeadRot())).scale(reach(5.4))).add(0, reach(state() == State.STUNNED ? 0.8 : state() == State.AWAKE ? 5.4 : state().flies() ? 4.2 : 3.2), 0);
    }

    private void face(Vec3 at, float most) {
        var way = at.subtract(position());
        if (way.horizontalDistanceSqr() < 0.5) return;
        float yaw = Mth.approachDegrees(getYRot(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)), most);
        setYRot(yaw);
        yBodyRot = yaw;
    }

    private void ground(ServerLevel level) {
        if (move() != Move.NONE) {
            act(level);
            return;
        }
        if (--aloft <= 0 && (foe != null || raid != null)) {
            rise(level);
            return;
        }
        if (foe == null) return;
        getLookControl().setLookAt(foe, 20, 40);
        var way = foe.position().subtract(position());
        // How far it is for a body like its own, and how far its breath gets.
        double far = way.horizontalDistance() / DragonStage.part(stage()), breath = (range(28) - 1) / DragonStage.part(stage()), front = far < 0.1 ? 1 : way.multiply(1, 0, 1).normalize().dot(forward());
        if (cooldown > 0) cooldown--;
        if (cooldown == 0) {
            var next = far < 12.5 && front > 0.75 ? random.nextInt(4) == 0 ? Move.BREATH : Move.BITE
                    : far < 15 && front < -0.1 ? Move.TAIL
                    : far < 10 ? random.nextBoolean() ? Move.GUST : Move.TAIL
                    : far > 11 && far < 27 && front > 0.85 && random.nextInt(5) < 2 && clear(position().add(0, reach(2.5), 0), foe) ? Move.CHARGE
                    : far < breath && front > 0.6 && hasLineOfSight(foe) ? Move.BREATH : Move.NONE;
            if (next != Move.NONE) {
                aim = foe.getBoundingBox().getCenter();
                begin(next);
                if (next == Move.BREATH) playSound(ModSounds.DRAGON_INHALE.get(), 5, 0.9F);
                else playSound(ModSounds.DRAGON_GROWL.get(), 4, next == Move.CHARGE ? 0.75F : 1.1F);
                return;
            }
        }
        if (far > 10.5) {
            if (tickCount % 10 == 0) getNavigation().moveTo(foe, 1.1 + phase * 0.08);
            if (getNavigation().isDone()) face(foe.position(), 5);
            // Whoever hides where it cannot walk to gets it from the air.
            if (far > breath - 1 && getNavigation().isDone()) aloft -= 3;
        } else {
            getNavigation().stop();
            face(foe.position(), 4 + phase);
        }
    }

    private void act(ServerLevel level) {
        var move = move();
        moving++;
        if (moving < move.warns) {
            if (move == Move.CHARGE) {
                if (foe != null && moving < move.warns - 6) {
                    face(foe.position(), 7);
                    aim = foe.position();
                }
                // It paws the ground.
                if (moving % 6 == 0) {
                    var paw = position().add(forward().scale(reach(3)));
                    playSound(SoundEvents.RAVAGER_STEP, 3, 0.5F);
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(paw).below())), paw.x, paw.y + 0.2, paw.z, 40, 1.6, 0.2, 1.6, 0.2);
                }
            }
            if (move == Move.BITE || move == Move.BREATH) {
                if (foe != null) {
                    face(foe.position(), 4);
                    aim = foe.getBoundingBox().getCenter();
                }
                if (move == Move.BREATH) {
                    // Everything goes into its mouth.
                    for (int k = 0; k < 5; k++) {
                        var from = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(reach(3.5)).add(forward().scale(reach(2)));
                        var at = mouth().add(from);
                        level.sendParticles(kind.spark(), at.x, at.y, at.z, 0, -from.x, -from.y, -from.z, 0.14);
                    }
                    level.sendParticles(kind.shroud(), mouth().x, mouth().y, mouth().z, 2, 0.5, 0.4, 0.5, 0.01);
                }
            }
            return;
        }
        int since = moving - move.warns;
        switch (move) {
            case BITE -> {
                if (since == 0) {
                    playSound(SoundEvents.EVOKER_FANGS_ATTACK, 3, 0.5F);
                    playSound(ModSounds.DRAGON_GROWL.get(), 3, 1.5F);
                    var jaws = position().add(forward().scale(reach(9)));
                    level.sendParticles(ParticleTypes.CRIT, jaws.x, jaws.y + 1.4, jaws.z, 30, 1.3, 0.6, 1.3, 0.3);
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(jaws).below())), jaws.x, jaws.y + 0.2, jaws.z, 40, 1.4, 0.2, 1.4, 0.2);
                    for (var victim : foes(position().add(forward().scale(reach(8.2))), reach(5) + 0.4)) wound(victim, strength() * 1.2F, 0.6, 0.25);
                }
            }
            case TAIL -> {
                if (since == 0) {
                    playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 3, 0.4F);
                    playSound(ModSounds.DRAGON_SLAM.get(), 3, 1.4F);
                    var behind = position().subtract(forward().scale(reach(6)));
                    for (int k = 0; k < 14; k++) {
                        var at = position().add(Vec3.directionFromRotation(0, getYRot() + 60 + k * 18).scale(reach(11.5)));
                        level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y + 0.6, at.z, 1, 0, 0, 0, 0);
                        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(BlockPos.containing(at).below())), at.x, at.y + 0.2, at.z, 14, 0.7, 0.3, 0.7, 0.3);
                        level.sendParticles(kind.shroud(), at.x, at.y + 0.5, at.z, 2, 0.6, 0.3, 0.6, 0.02);
                    }
                    for (var victim : foes(behind, reach(10.5))) if (victim.position().subtract(position()).dot(forward()) < reach(3.5)) wound(victim, strength(), 1.6, 0.55);
                }
            }
            case GUST -> {
                if (since == 0) {
                    // It falls with all its weight, and the ground breaks as far as its wings throw people.
                    playSound(SoundEvents.ENDER_DRAGON_FLAP, 4, 0.5F);
                    playSound(ModSounds.DRAGON_SLAM.get(), 6, 0.8F);
                    kind.erupt(level, position(), reach(13), true);
                    storm(level, position(), reach(9), stage());
                    level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.5, getZ(), 50 * stage(), reach(7), 0.4, reach(7), 0.14);
                    for (var victim : foes(position(), reach(13.5))) wound(victim, strength() * 0.45F, 2.2, 0.75);
                }
            }
            case BREATH -> {
                if (foe != null) {
                    // It follows its prey, but whoever runs around it is faster.
                    aim = aim.lerp(foe.getBoundingBox().getCenter(), 0.07 + 0.015 * phase);
                    face(aim, 2.2F + phase * 0.4F);
                    getLookControl().setLookAt(aim.x, aim.y, aim.z, 20, 40);
                }
                if (since < move.lasts - 8 && since % 2 == 0) breathe(level, since);
            }
            case ROAR -> {
                if (since == 0) {
                    playSound(ModSounds.DRAGON_ROAR.get(), 7, 0.9F + 0.1F * random.nextFloat());
                    // The light goes out of the eyes of whoever hears it so near.
                    for (var player : level.getPlayers(player -> hates(player) && player.distanceToSqr(this) < 30 * 30)) player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0, false, false), this);
                    kind.erupt(level, position(), reach(9), true);
                    for (var victim : foes(position(), reach(13))) wound(victim, 2, 1.7, 0.5);
                }
                if (since % 2 == 0 && since < 36) {
                    // Its voice carries the dust and what it is made of.
                    var mouth = mouth().add(0, reach(2), 0);
                    level.sendParticles(kind.shroud(), mouth.x, mouth.y, mouth.z, 8, 0.9, 0.7, 0.9, 0.05);
                    for (int k = 0; k < 5; k++) {
                        var way = forward().add(random.nextGaussian() * 0.4, random.nextGaussian() * 0.25, random.nextGaussian() * 0.4);
                        level.sendParticles(kind.spark(), mouth.x, mouth.y, mouth.z, 0, way.x, way.y, way.z, 0.7);
                    }
                    double far = reach(4 + since * 0.5), angle = random.nextDouble() * Math.PI * 2;
                    for (int k = 0; k < 10; k++) level.sendParticles(ParticleTypes.CLOUD, getX() + Math.cos(angle + k * 0.63) * far, getY() + 0.3, getZ() + Math.sin(angle + k * 0.63) * far, 0, Math.cos(angle + k * 0.63), 0.1, Math.sin(angle + k * 0.63), 0.5);
                }
            }
            case CHARGE -> {
                var way = aim.subtract(position()).multiply(1, 0, 1);
                if (since == 0) {
                    trampled.clear();
                    playSound(ModSounds.DRAGON_ROAR.get(), 5, 1.35F);
                    // Past where its prey was: whoever steps aside is safe.
                    aim = position().add((way.lengthSqr() < 1 ? forward() : way.normalize()).scale(60));
                    way = aim.subtract(position()).multiply(1, 0, 1);
                }
                way = way.normalize();
                face(aim, 10);
                boolean far = position().add(way.scale(reach(6))).multiply(1, 0, 1).distanceTo(middle().multiply(1, 0, 1)) > leash() - 4;
                setDeltaMovement(far ? new Vec3(0, getDeltaMovement().y, 0) : new Vec3(way.x * 0.95, getDeltaMovement().y, way.z * 0.95));
                if (since % 3 == 0) {
                    playSound(SoundEvents.RAVAGER_STEP, 4, 0.4F);
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(blockPosition().below())), getX(), getY() + 0.2, getZ(), 15 * stage(), reach(2.4), 0.2, reach(2.4), 0.25);
                    level.sendParticles(kind.shroud(), getX(), getY() + 1, getZ(), 3 * stage(), reach(2.4), reach(0.8), reach(2.4), 0.03);
                }
                for (var victim : foes(position().add(way.scale(reach(5))), reach(4.2) + 0.4)) if (trampled.add(victim.getId())) wound(victim, strength() * 1.1F, 2.1, 0.7);
                if (horizontalCollision && since > 4) {
                    // Led against the rock it hurts itself.
                    kind.erupt(level, position().add(way.scale(reach(5))), reach(5), false);
                    playSound(ModSounds.DRAGON_SLAM.get(), 6, 1);
                    crash(level, DAZED);
                    return;
                }
                if (far) moving = Math.max(moving, move.warns + move.lasts);
            }
            default -> {}
        }
        if (since >= move.lasts) {
            begin(Move.NONE);
            cooldown = Math.max(8, 34 - phase * 7) + random.nextInt(10);
        }
    }

    /** Two ticks of its breath towards where it aims. */
    private void breathe(ServerLevel level, int since) {
        double range = range(28);
        var mouth = mouth();
        var way = aim.subtract(mouth).normalize();
        kind.torrent(level, mouth, way, range, since);
        if (since == 0) playSound(ModSounds.DRAGON_BREATH.get(), 6, 1);
        if (since % 6 == 0 && since > 6) {
            // Where it touches the ground, the ground breaks.
            var hit = level.clip(new net.minecraft.world.level.ClipContext(mouth, mouth.add(way.scale(range)), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this));
            if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) kind.erupt(level, hit.getLocation(), 1.8, false);
        }
        if (since % 8 != 0) return;
        level.playSound(null, mouth.x, mouth.y, mouth.z, kind.sound, getSoundSource(), 2.5F, kind.pitch);
        for (var victim : foes(mouth.add(way.scale(range / 2)), range / 2 + 2)) {
            var to = victim.getBoundingBox().getCenter().subtract(mouth);
            if (to.length() > range || to.normalize().dot(way) < 0.9 && to.length() > reach(4.5) || !clear(mouth, victim)) continue;
            scorch(victim, strength() * 0.42F);
        }
    }

    private boolean clear(Vec3 from, LivingEntity victim) {
        return level().clip(new net.minecraft.world.level.ClipContext(from, victim.getEyePosition(), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    // ---- in the air

    private void rise(ServerLevel level) {
        begin(Move.NONE);
        become(State.RISE);
        bled = 0;
        volleys = raid != null ? 3 : 2 + phase;
        playSound(SoundEvents.ENDER_DRAGON_FLAP, 5, 0.6F);
        playSound(ModSounds.DRAGON_SLAM.get(), 4, 1.2F);
        level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.3, getZ(), 25 * stage(), reach(4), 0.3, reach(4), 0.1);
        for (var victim : foes(position(), reach(10))) wound(victim, 3, 1.5, 0.5);
    }

    /** It takes off for a village it is about to burn. */
    void swoop(Vec3 from) {
        moveTo(from.x, from.y, from.z, 0, 0);
        become(State.AIR);
        volleys = 3;
        aloft = 0;
    }

    /** Away it goes, whatever it was doing. */
    void depart(Vec3 way) {
        if (!state().flies()) {
            begin(Move.NONE);
            become(State.AIR);
        }
        glide(position().add(way.scale(30)), 0.9, 0.08);
    }

    private void glide(Vec3 to, double fast, double keen) {
        var way = to.subtract(position());
        var goal = way.length() < 0.5 ? Vec3.ZERO : way.normalize().scale(Math.min(fast, way.length() * 0.25));
        setDeltaMovement(getDeltaMovement().lerp(goal, keen));
        if (goal.horizontalDistance() > 0.05) face(position().add(getDeltaMovement().multiply(1, 0, 1).scale(10)), 6);
        if (tickCount % 28 == 0) playSound(SoundEvents.ENDER_DRAGON_FLAP, 5, 0.5F);
    }

    private void air(ServerLevel level) {
        var middle = middle();
        double high = middle.y + (raid != null ? 21 : 16);
        switch (state()) {
            case RISE -> {
                glide(new Vec3(getX(), high, getZ()), 0.5, 0.15);
                if (getY() > high - 1.5 || timer > 70) become(State.AIR);
            }
            case AIR -> {
                double angle = tickCount * 0.034, round = raid != null ? Math.min(raid.radius(), 26) : range(13);
                glide(new Vec3(middle.x + Math.cos(angle) * round, high, middle.z + Math.sin(angle) * round), 0.62, 0.12);
                if (foe != null) getLookControl().setLookAt(foe, 30, 60);
                if (timer % 46 == 40) {
                    if (volleys-- > 0) rain(level);
                    else if (foe != null && !(foe instanceof Villager) || raid == null) dive(level);
                    else volleys = 3;
                }
            }
            case DIVE -> {
                if (timer < 30) {
                    glide(landing.add(0, high - middle.y, 0), 0.4, 0.2);
                    ring(level, landing, reach(8));
                    // Its shadow grows on the ground.
                    level.sendParticles(ParticleTypes.LARGE_SMOKE, landing.x, landing.y + 0.1, landing.z, 4 + timer / 2, reach(timer * 0.12), 0.02, reach(timer * 0.12), 0);
                    if (foe != null && timer < 12) landing = floor(level, foe.position());
                    return;
                }
                var way = landing.subtract(position());
                setDeltaMovement(way.length() < 2.4 ? way : way.normalize().scale(1.5));
                if (way.length() > 2 && timer < 70) return;
                moveTo(landing.x, landing.y, landing.z, getYRot(), 0);
                setDeltaMovement(Vec3.ZERO);
                crash(level, DAZED);
                for (var victim : foes(position(), reach(7.5))) wound(victim, strength() * 1.3F, 1.7, 0.6);
            }
            default -> {}
        }
    }

    private void dive(ServerLevel level) {
        landing = floor(level, foe == null ? middle() : foe.position());
        become(State.DIVE);
        playSound(ModSounds.DRAGON_SCREAM.get(), 8, 1);
    }

    /** The ground under the open sky at {@code at}, not far over nor under where it fights. */
    private Vec3 floor(ServerLevel level, Vec3 at) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
        double base = middle().y;
        return new Vec3(at.x, y > base + 9 || y < base - 12 ? raid != null ? y : base : y, at.z);
    }

    /** It hits the ground and stays there dazed for {@code ticks}: the moment to strike. */
    private void crash(ServerLevel level, int ticks) {
        begin(Move.NONE);
        become(State.STUNNED);
        turning = ticks;
        var under = level.getBlockState(blockPosition().below());
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under.isAir() ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState() : under), getX(), getY() + 0.2, getZ(), 105 * stage(), reach(6), 0.3, reach(6), 0.25);
        kind.burst(level, position(), reach(6.5));
        kind.erupt(level, position(), reach(9), true);
        storm(level, position(), reach(7), Math.min(3, stage()));
        playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 4, 0.6F);
        playSound(ModSounds.DRAGON_SLAM.get(), 7, 0.7F);
    }

    /** Marks the places where its element is about to fall. */
    private void rain(ServerLevel level) {
        playSound(ModSounds.DRAGON_ROAR.get(), 7, 1.2F);
        if (raid != null) raid.burn(level, this);
        var marked = 0;
        var targets = new ArrayList<>(show != null && foe != null ? List.of(foe) : foes(middle(), leash()));
        if (show == null) {
            targets.removeIf(victim -> !notices(victim));
            // Those who fight it first; of the neighbours of a village, one at a time.
            java.util.Collections.shuffle(targets, new java.util.Random(random.nextLong()));
            targets.sort(Comparator.comparingInt(victim -> victim instanceof Player ? 0 : provokes(victim) ? 1 : 2));
        }
        boolean neighbour = false;
        for (var victim : targets) {
            if (raid != null && victim instanceof Villager && !provokes(victim)) {
                if (neighbour) continue;
                neighbour = true;
            } else if (marked++ >= 1 + stage()) continue;
            falling.add(new Falling(floor(level, victim.position()), 1.5 + 0.3 * stage(), 26));
            // Whoever runs in a straight line meets the next one.
            var ahead = victim.position().add(random.nextGaussian() * 4, 0, random.nextGaussian() * 4);
            for (int k = 0; k < phase; k++) falling.add(new Falling(floor(level, ahead.add(random.nextGaussian() * 3, 0, random.nextGaussian() * 3)), 1.2 + 0.3 * stage(), 30 + k * 7));
        }
    }

    /** Lightning around it, if that is what it is made of. Nobody is hurt by it. */
    private void storm(ServerLevel level, Vec3 at, double radius, int bolts) {
        if (kind == DragonKind.STORM) for (int k = 0; k < bolts; k++) {
            double angle = Math.PI * 2 * (k + random.nextDouble() * 0.5) / bolts;
            bolt(level, floor(level, at.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius)));
        }
    }

    private static void bolt(ServerLevel level, Vec3 at) {
        var bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(at);
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
    }

    private void ring(ServerLevel level, Vec3 at, double radius) {
        for (int k = 0; k < 14; k++) {
            double angle = Math.PI * 2 * (k + tickCount * 0.13) / 14;
            level.sendParticles(kind.spark(), at.x + Math.cos(angle) * radius, at.y + 0.2, at.z + Math.sin(angle) * radius, 1, 0.05, 0.02, 0.05, 0);
        }
    }

    private void fall(ServerLevel level) {
        for (var one : List.copyOf(falling)) {
            if (one.stays > 0) {
                // A pool of venom goes on for a while.
                if (--one.stays == 0) falling.remove(one);
                if (one.stays % 4 == 0) level.sendParticles(kind.spark(), one.at.x, one.at.y + 0.2, one.at.z, 10, one.radius / 2, 0.1, one.radius / 2, 0);
                if (one.stays % 15 == 0) for (var victim : foes(one.at, one.radius)) scorch(victim, 2);
                continue;
            }
            if (one.left % 2 == 0) ring(level, one.at, one.radius * Math.min(1, 0.3 + one.left / 26.0));
            if (kind != DragonKind.STORM && one.left < 14) {
                var from = one.at.add(0, one.left * 1.4, 0);
                level.sendParticles(kind.spark(), from.x, from.y, from.z, 26, 0.6, 0.6, 0.6, 0.02);
                level.sendParticles(kind.shroud(), from.x, from.y + 1.6, from.z, 8, 0.6, 1, 0.6, 0.02);
            }
            if (--one.left > 0) continue;
            kind.burst(level, one.at, one.radius);
            kind.erupt(level, one.at, one.radius, false);
            if (kind == DragonKind.STORM) bolt(level, one.at);
            else level.playSound(null, one.at.x, one.at.y, one.at.z, kind == DragonKind.FIRE ? SoundEvents.GENERIC_EXPLODE.value() : kind == DragonKind.ICE ? SoundEvents.GLASS_BREAK : SoundEvents.SLIME_BLOCK_BREAK, getSoundSource(), 1.5F, 0.8F);
            for (var victim : foes(one.at, one.radius)) {
                wound(victim, strength() * 0.8F, 0.3, 0.3);
                kind.mark(victim, this, 1);
            }
            if (kind == DragonKind.VENOM) one.stays = 110;
            else falling.remove(one);
        }
    }

    // ---- wounds

    /** The neighbours of a village die of it like anybody else; families, kings and the villages of the players look after their own. */
    private void wound(LivingEntity victim, float much, double push, double up) {
        if (!victim.hurt(damageSources().mobAttack(this), much) || push <= 0) return;
        var away = victim.position().subtract(position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 0.01 ? forward() : away.normalize();
        double holds = 1 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        victim.setDeltaMovement(away.x * push * holds, up * holds, away.z * push * holds);
        victim.hurtMarked = true;
    }

    /** Its breath: a shield stops it as it does a blow. */
    private void scorch(LivingEntity victim, float much) {
        if (victim.hurt(damageSources().mobProjectile(this, this), much)) kind.mark(victim, this, 0.7F);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        var by = source.getEntity() instanceof LivingEntity one ? one : null;
        if (by == null || by == this || show != null) return false;
        var state = state();
        if (state == State.SLEEP) amount *= 2;
        if (state == State.STUNNED) amount *= 1.5F;
        if (by.distanceToSqr(this) > FAR * FAR) amount /= 10;
        // No single blow counts for more than an eighth of its strength.
        amount = Math.min(amount, (float) DragonStage.health(stage()) / 8);
        float before = getHealth();
        if (!super.hurt(source, amount)) return false;
        if (by instanceof ServerPlayer player) {
            Lairs.attacked(this, player);
            if (raid != null) raid.fought(player);
        }
        anger(by);
        if (state().flies() && isAlive()) {
            bled += before - getHealth();
            if (state() == State.AIR && bled > getMaxHealth() * 0.09F && level() instanceof ServerLevel level) {
                // Shot down.
                landing = floor(level, position());
                moveTo(landing.x, landing.y, landing.z, getYRot(), 0);
                setDeltaMovement(Vec3.ZERO);
                crash(level, FELLED);
                for (var player : bar.getPlayers()) player.displayClientMessage(Component.translatable("dragon.medievalrpg.felled", getDisplayName()).withStyle(ChatFormatting.GOLD), true);
            }
        }
        return true;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (super.isInvulnerableTo(source)) return true;
        return switch (kind) {
            case FIRE -> source.is(DamageTypeTags.IS_FIRE);
            case ICE -> source.is(DamageTypeTags.IS_FREEZING);
            case STORM -> source.is(DamageTypeTags.IS_LIGHTNING);
            case VENOM -> false;
        };
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return !effect.is(MobEffects.MOVEMENT_SLOWDOWN) && !effect.is(MobEffects.WEAKNESS) && !effect.is(MobEffects.LEVITATION) && !(kind == DragonKind.VENOM && effect.is(MobEffects.POISON)) && super.canBeAffected(effect);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel level) || !dead) return;
        noPhysics = false;
        setNoGravity(false);
        bar.removeAllPlayers();
        falling.clear();
        var winner = source.getEntity() instanceof ServerPlayer player ? player : null;
        level.getServer().getPlayerList().broadcastSystemMessage((winner == null ? Component.translatable("dragon.medievalrpg.fell", getDisplayName()) : Component.translatable("dragon.medievalrpg.slain", winner.getDisplayName(), getDisplayName())).withStyle(ChatFormatting.GOLD), false);
        level.playSound(null, blockPosition(), ModSounds.BOSS_FALL.get(), getSoundSource(), 4, 1);
        var there = level.getPlayers(player -> player.isAlive() && !player.isSpectator() && player.distanceToSqr(this) < 56 * 56);
        if (winner != null && !there.contains(winner)) there.add(winner);
        for (var player : there) rpg.medievalrpg.player.Milestones.grant(player, "slay_dragon");
        if (raid != null) raid.won(level);
        Lairs.slain(this, there);
    }

    // ---- being a mob

    /** It takes a while to die, and what burnt inside goes out with it. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime == DIES - 12 && level() instanceof ServerLevel level) {
            playSound(ModSounds.DRAGON_SLAM.get(), 6, 0.7F);
            level.sendParticles(kind.shroud(), getX(), getY() + 1.5, getZ(), 40 * stage(), reach(4), reach(1.2), reach(4), 0.05);
        }
        if (deathTime < DIES || level().isClientSide || isRemoved()) return;
        level().broadcastEntityEvent(this, net.minecraft.world.entity.EntityEvent.POOF);
        remove(RemovalReason.KILLED);
        if (show != null) show.next(this);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || state() != State.AWAKE && state() != State.SLEEP) return InteractionResult.PASS;
        var stack = player.getItemInHand(hand);
        if (stage() == DragonStage.YOUNG && kind.mount().eats(stack)) {
            if (player instanceof ServerPlayer server) feed(server, stack);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (player instanceof ServerPlayer server && hates(player)) {
            if (state() == State.SLEEP) wake(server);
            else {
                attend(server);
                DragonTalk.greet(this, server);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** For tests: it has swallowed what it had in its mouth. */
    void chewed() {
        chews = 0;
    }

    /** The youngest ones can still be won over, meal after meal, by whoever has done them no harm. The better the food, the sooner. */
    private void feed(ServerPlayer player, ItemStack stack) {
        if (show != null || raid != null) return;
        if (Lairs.furious(this, player)) {
            anger(player);
            return;
        }
        if (rpg.medievalrpg.mount.Stable.full(player)) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.full", rpg.medievalrpg.mount.Stable.MOST), true);
            return;
        }
        // Woken by the smell, and not by steps: nobody dies of it.
        if (state() == State.SLEEP) become(State.AWAKE);
        attend(player);
        long now = level().getGameTime();
        if (!player.getUUID().equals(tamer)) {
            tamer = player.getUUID();
            trust = 0;
        } else if (now < chews) {
            player.displayClientMessage(Component.translatable("dragon.medievalrpg.tame.chews", getDisplayName()), true);
            return;
        }
        trust += rpg.medievalrpg.mount.DragonFood.quality(stack);
        chews = now + CHEWS;
        stack.consume(1, player);
        playSound(SoundEvents.HORSE_EAT, 3, 0.7F);
        var mouth = mouth();
        if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.HEART, mouth.x, mouth.y + 0.6, mouth.z, 4, 0.4, 0.3, 0.4, 0);
        if (trust < TRUSTS) {
            player.displayClientMessage(Component.translatable("dragon.medievalrpg.tame.trusts", getDisplayName(), (int) (100 * trust / TRUSTS)), true);
            return;
        }
        if (!rpg.medievalrpg.mount.Mount.tame(player, kind.mount(), this, coat())) return;
        DragonTalk.close(player);
        Lairs.tamed(this);
        discard();
    }

    /** Its body goes where it does; only its neck looks elsewhere. */
    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = getYRot();
            }
        };
    }

    /** It is heard before it is seen. */
    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        playSound(SoundEvents.RAVAGER_STEP, 3, 0.5F);
        if (level() instanceof ServerLevel level) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), getX(), getY() + 0.1, getZ(), 6 * stage(), reach(2), 0.1, reach(2), 0.1);
    }

    @Override
    public int getMaxHeadYRot() {
        return 55;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return parts;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        var forward = forward();
        for (var part : parts) {
            var was = part.position();
            // Asleep it lies curled up, with its head by its right side.
            var at = state() == State.SLEEP ? position().add(forward.scale(reach(part.curled.x))).add(Vec3.directionFromRotation(0, getYRot() + 90).scale(reach(part.curled.z))).add(0, reach(part.curled.y), 0)
                    : position().add(forward.scale(reach(part.ahead))).add(0, reach(part.high) * (state() == State.STUNNED ? 0.35 : 1), 0);
            part.setPos(at);
            part.xo = part.xOld = was.x;
            part.yo = part.yOld = was.y;
            part.zo = part.zOld = was.z;
        }
    }

    @Override
    public void tick() {
        if (!level().isClientSide && !met) {
            met = true;
            if (raid == null && show == null && !Lairs.known(this)) {
                discard();
                return;
            }
        }
        super.tick();
        if (!level().isClientSide) return;
        since++;
        stands++;
        // Its paws go as far as it does, and it takes steps to turn round too.
        double going = Math.hypot(getX() - xo, getZ() - zo);
        float turns = Math.abs(Mth.degreesDifference(yRotO, getYRot()));
        pacesBefore = paces;
        paceBefore = pace;
        paces += (float) (going * 16 / size() + Math.min(turns, 8) * 0.55) / 40;
        pace = Mth.lerp(0.25F, pace, state().flies() ? 0 : (float) Math.min(1, going * 7 + turns * 0.22));
        furyBefore = fury;
        loomBefore = loom;
        wingsBefore = wings;
        sleepBefore = sleep;
        dazeBefore = daze;
        leanBefore = lean;
        var state = state();
        var move = move();
        wings = Mth.lerp(0.18F, wings, state.flies() ? 1 : 0);
        // One that is seen for the first time already sleeps.
        if (sleep < 0) sleepBefore = sleep = state == State.SLEEP ? 1 : 0;
        sleep = Mth.lerp(0.08F, sleep, state == State.SLEEP ? 1 : 0);
        fury = Mth.lerp(0.1F, fury, state == State.SLEEP || state == State.AWAKE || state == State.STUNNED ? 0 : 1);
        loom = Mth.lerp(0.06F, loom, state == State.AWAKE ? 1 : 0);
        daze = Mth.lerp(0.2F, daze, state == State.STUNNED ? 1 : 0);
        var gone = position().subtract(xo, yo, zo);
        lean = Mth.lerp(0.15F, lean, !state.flies() || gone.length() < 0.1 ? 0 : (float) (gone.y / gone.length()));
        if (state == State.SLEEP && random.nextInt(14) == 0) {
            var nose = position().add(forward().scale(reach(4.5))).add(Vec3.directionFromRotation(0, getYRot() + 90).scale(reach(6.4))).add(0, reach(1.4), 0);
            level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, nose.x, nose.y, nose.z, 0, 0.03, 0);
        }
        if (state != State.SLEEP && isAlive() && random.nextInt(3) == 0) {
            // What it holds back comes out between its teeth.
            var mouth = mouth();
            level().addParticle(random.nextBoolean() ? kind.shroud() : kind.spark(), mouth.x + random.nextGaussian() * reach(0.4), mouth.y - reach(0.4), mouth.z + random.nextGaussian() * reach(0.4), 0, -0.02, 0);
        }
        if (random.nextInt(4) == 0) level().addParticle(kind.spark(), getRandomX(0.9), getRandomY(), getRandomZ(0.9), 0, 0.02, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
        super.onSyncedDataUpdated(data);
        if (STAGE.equals(data)) {
            refreshDimensions();
            if (parts != null) for (var part : parts) part.refreshDimensions();
        }
        if (MOVE.equals(data)) since = 0;
        if (STATE.equals(data)) stands = 0;
        // The one who sees it must not make it fall between two of its places.
        if (STATE.equals(data) && level().isClientSide) noPhysics = state().flies();
    }

    public float wings(float partial) {
        return Mth.lerp(partial, wingsBefore, wings);
    }

    public float asleep(float partial) {
        return Math.max(0, Mth.lerp(partial, sleepBefore, sleep));
    }

    /** How many steps it has taken, and how much of a step they are. */
    public float paces(float partial) {
        return Mth.lerp(partial, pacesBefore, paces);
    }

    public float pace(float partial) {
        return Mth.lerp(partial, paceBefore, pace);
    }

    /** How ready to kill it looks. */
    public float fury(float partial) {
        return Mth.lerp(partial, furyBefore, fury);
    }

    /** How much it stands over whoever has woken it. */
    public float looms(float partial) {
        return Mth.lerp(partial, loomBefore, loom);
    }

    /** On the client: how long it has been in its state. */
    public int stands() {
        return stands;
    }

    public float dazed(float partial) {
        return Mth.lerp(partial, dazeBefore, daze);
    }

    public float lean(float partial) {
        return Mth.lerp(partial, leanBefore, lean);
    }

    /** On the client: how long it has been doing what it does. */
    public float since(float partial) {
        return since + partial;
    }

    /** For the pictures: it does this at once. */
    public void rehearse(State state, Move move, LivingEntity at) {
        become(state);
        begin(move);
        foe = at;
        aim = at.getBoundingBox().getCenter();
        aloft = 400;
        volleys = 4;
        turning = 200;
        landing = at.position();
        idle = -2_000;
    }

    @Override
    public boolean causeFallDamage(float distance, float times, DamageSource source) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    /** One that burns a village belongs to the raid, and not to the land. */
    @Override
    public boolean shouldBeSaved() {
        return raid == null && super.shouldBeSaved();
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
    public boolean fireImmune() {
        return kind == DragonKind.FIRE;
    }

    @Override
    public boolean canFreeze() {
        return kind != DragonKind.ICE && super.canFreeze();
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (isAlive()) bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bar.removeAllPlayers();
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return state() == State.SLEEP ? null : ModSounds.DRAGON_GROWL.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENDER_DRAGON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.DRAGON_ROAR.get();
    }

    @Override
    protected float getSoundVolume() {
        return 2;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Coat", coat());
        tag.putInt("Stage", stage());
        tag.putBoolean("Native", native_);
        if (home != null) tag.putLong("Home", home.asLong());
        if (show != null) {
            tag.putBoolean("Show", show.changes);
            tag.putBoolean("Grows", show.grows);
        }
    }

    /** Whatever it was doing, after a while away it sleeps again where it lives. */
    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // Those of before had no stages: they are what now is the last one.
        float health = tag.getFloat("Health");
        stage(tag.contains("Stage") ? tag.getInt("Stage") : DragonStage.LAST);
        super.readAdditionalSaveData(tag);
        if (tag.contains("Health")) setHealth(health);
        setCoat(tag.getInt("Coat"));
        native_ = tag.getBoolean("Native");
        home = tag.contains("Home") ? BlockPos.of(tag.getLong("Home")) : null;
        if (home != null) setPos(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
        setNoGravity(false);
        noPhysics = false;
        if (tag.contains("Show") && home != null) {
            show = new DragonShow(home, tag.getBoolean("Show"), tag.getBoolean("Grows"));
            setPos(getX() + 14, getY(), getZ());
        }
    }
}
