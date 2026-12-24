package rpg.medievalrpg.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.fluids.FluidType;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gadget.Steam;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The robot a gnome builds out of scrap and rides. Fuel from its store makes steam, and walking and working spend it.
 * It takes the blows meant for whoever rides it; with no health left it throws them out and stays where it is as a
 * wreck, with everything it carries, until somebody mends half of it. Only {@code /kill} destroys one.
 */
public final class SteamRobot extends Mob implements PlayerRideableJumping, HasCustomInventoryScreen, OwnableEntity {
    public static final int FUEL_SLOTS = 9;
    public static final int CARGO_SLOTS = 27;
    private static final double BASE_PRESSURE = 1000;
    /** Pressure a lit boiler makes each tick. */
    private static final double STEAM = 1.5;
    /** Furnace ticks of fuel each tick of fire burns: a piece of coal lasts twenty seconds. */
    private static final double BURN = 4;
    /** Pressure each block walked costs. */
    private static final double WALK_COST = 6;
    /** Health a piece of scrap gives back before bonuses. */
    static final double SCRAP_REPAIR = 4;
    /** What is left of the speed with no pressure. */
    private static final float COLD_SPEED = 0.18F;
    private static final byte ARM_EVENT = 100;
    private static final ResourceLocation BOOST_ID = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "robot_boost");
    private static final ResourceLocation MODULE_ID = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "robot_module");

    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> WRECK = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.BOOLEAN);
    /** The pieces already hung on the frame, a bit for each {@link RobotPart}. */
    private static final EntityDataAccessor<Integer> PARTS = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CHASSIS = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.INT);
    /** Five bits a slot: the ordinal of its module plus one, or zero. */
    private static final EntityDataAccessor<Integer> FITTED = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PRESSURE = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CAPACITY = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.INT);
    /** Thousandths of the piece of fuel in the fire still to burn; 0 with the fire out. */
    private static final EntityDataAccessor<Integer> FIRE = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.INT);
    /** Pieces of fuel left in the store. */
    private static final EntityDataAccessor<Integer> FUEL = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.INT);
    /** Bit 0 and 1: arms at work. Bit 2: overpressure. Bit 3: walking by itself. */
    private static final EntityDataAccessor<Byte> WORKING = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.BYTE);

    /** Belongs to the guards of a village: it needs no fuel and only they ride it. */
    private static final EntityDataAccessor<Boolean> GUARDED = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.BOOLEAN);
    /** The rider looks, aims and works from the eyes of the machine and not from their own, over the barrel. */
    private static final EntityDataAccessor<Boolean> EYES = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.BOOLEAN);
    /** Where those eyes are: how high, and how far ahead without leaving its own body, which could be against a wall. */
    private static final double EYES_HEIGHT = 1.62;
    private static final double EYES_AHEAD = 0.58;
    /** Speed of one of those, which moves by itself: that of a villager. */
    private static final double GUARD_SPEED = 0.5;
    private static final double GUARD_DAMAGE = 10;
    /** Ticks without its guard until it is taken away. */
    private static final int ABANDONED = 24_000;

    /** What its engineer specialises in: the ordinal of the {@link Specialty} plus one, and how many things of it from the fourth bit; or 0. */
    private static final EntityDataAccessor<Integer> SPECIALTY = SynchedEntityData.defineId(SteamRobot.class, EntityDataSerializers.INT);

    /** Passing bonuses from the skills of the engineer. */
    public enum Boost { DAMAGE, SPEED, ARMOR, REPAIR }

    private record Boosted(double amount, int ticks) {}

    private final SimpleContainer modules = new SimpleContainer(RobotSlot.values().length) {
        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            refit();
        }

        @Override
        public boolean stillValid(Player player) {
            return reachableBy(player);
        }
    };
    private final SimpleContainer fuel = new Store(FUEL_SLOTS);
    private final SimpleContainer cargo = new Store(CARGO_SLOTS);
    private final Map<Boost, Boosted> boosts = new EnumMap<>(Boost.class);
    private final boolean[] held = new boolean[2];
    private final int[] cooldown = new int[2];
    /** Ticks that a press of the button still waits for its arm: a short one, or one while the arm rests, is not lost. */
    private final int[] pressed = new int[2];
    private static final int PRESS = 10;

    private double pressure;
    private int burning;
    private int burnTotal;
    private double economy;
    private double fuelBonus;
    private double pressureBonus;
    /** The game time from which the plates of a bulwark hold again. */
    private long holds;
    /** The game time from which the reactive plates have steam again. */
    private long bursts;
    /** Wound up by its gnome to go after them. */
    private boolean following;
    /** It moves by itself this tick. */
    private boolean alone;
    @Nullable
    private LivingEntity quarry;
    private int pilotRest;
    private int gunRest;
    private static final double PILOT_REACH = 24, PILOT_SIGHT = 10, PILOT_BLOW = 0.7, PILOT_PACE = 0.3;
    private static final double GUN_RANGE = 12, GUN_BLOW = 0.4, BLOCKED = 0.7, BURST = 4, BURST_REACH = 3.5;
    private static final int ORE_REACH = 8;
    @Nullable
    private BlockPos safe;
    /** Where the light of the headlamp is now, on the server. */
    @Nullable
    private BlockPos light;
    @Nullable
    private Vec3 lastPosition;
    private boolean loading;

    /** On the client: ticks left of the blow of each arm, for the model. */
    public final int[] swing = new int[2];
    /** On the client: how far each arm's tool has turned. */
    public final float[] spin = new float[2];
    public final float[] oldSpin = new float[2];
    private float jumpScale;
    private int unattended;

    private final class Store extends SimpleContainer {
        Store(int size) {
            super(size);
        }

        @Override
        public boolean stillValid(Player player) {
            return reachableBy(player);
        }
    }

    public SteamRobot(EntityType<? extends SteamRobot> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, RobotChassis.SCRAP.health).add(Attributes.ARMOR, RobotChassis.SCRAP.armor)
                .add(Attributes.MOVEMENT_SPEED, RobotChassis.SCRAP.speed).add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8).add(Attributes.JUMP_STRENGTH, 0.95).add(Attributes.SAFE_FALL_DISTANCE, 5);
    }

    /** Puts the bare frame of a robot of {@code owner} at {@code at}; null if there is no room for it. */
    @Nullable
    public static SteamRobot place(ServerLevel level, Vec3 at, float yaw, UUID owner) {
        var robot = Robots.ROBOT.get().create(level);
        if (robot == null) return null;
        robot.moveTo(at.x, at.y, at.z, yaw, 0);
        if (!level.noCollision(robot)) return null;
        robot.yBodyRot = robot.yHeadRot = yaw;
        robot.entityData.set(OWNER, Optional.of(owner));
        robot.entityData.set(PARTS, 0);
        robot.entityData.set(WRECK, true);
        robot.setHealth(1);
        level.addFreshEntity(robot);
        robot.report();
        return robot;
    }

    /** Puts a working robot for a guard of a village at {@code at}; null if there is no room for it. */
    @Nullable
    public static SteamRobot forGuard(ServerLevel level, Vec3 at, float yaw) {
        var robot = Robots.ROBOT.get().create(level);
        if (robot == null) return null;
        robot.moveTo(at.x, at.y, at.z, yaw, 0);
        if (!level.noCollision(robot)) return null;
        robot.yBodyRot = robot.yHeadRot = yaw;
        robot.entityData.set(GUARDED, true);
        robot.setChassis(RobotChassis.IRON);
        robot.modules.setItem(RobotSlot.RIGHT_ARM.ordinal(), new ItemStack(Robots.item(RobotModule.IRON_FIST)));
        robot.modules.setItem(RobotSlot.LEFT_ARM.ordinal(), new ItemStack(Robots.item(RobotModule.STEAM_CANNON)));
        robot.setHealth(robot.getMaxHealth());
        return level.addFreshEntity(robot) ? robot : null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(WRECK, false);
        builder.define(PARTS, RobotPart.ALL);
        builder.define(CHASSIS, 0);
        builder.define(FITTED, 0);
        builder.define(PRESSURE, 0);
        builder.define(CAPACITY, (int) BASE_PRESSURE);
        builder.define(FIRE, 0);
        builder.define(FUEL, 0);
        builder.define(WORKING, (byte) 0);
        builder.define(GUARDED, false);
        builder.define(EYES, false);
        builder.define(SPECIALTY, 0);
    }

    // ---- what it is made of

    @Override
    @Nullable
    public UUID getOwnerUUID() {
        return entityData.get(OWNER).orElse(null);
    }

    public boolean wrecked() {
        return entityData.get(WRECK);
    }

    public boolean has(RobotPart part) {
        return (entityData.get(PARTS) & part.bit()) != 0;
    }

    /** Whether it has every piece. Until then it is a frame: nothing works in it, and mending it is no use. */
    public boolean complete() {
        return entityData.get(PARTS) == RobotPart.ALL;
    }

    /** Hangs every piece that is missing. */
    public void assemble() {
        entityData.set(PARTS, RobotPart.ALL);
    }

    public RobotChassis chassis() {
        return RobotChassis.byOrdinal(entityData.get(CHASSIS));
    }

    /** The module in {@code slot}, or null. Known on both sides. */
    @Nullable
    public RobotModule module(RobotSlot slot) {
        return RobotModule.byOrdinal((entityData.get(FITTED) >> slot.ordinal() * 5 & 31) - 1);
    }

    public boolean has(RobotModule module) {
        for (var slot : RobotSlot.values()) {
            if (module(slot) == module) return true;
        }
        return false;
    }

    @Nullable
    public Specialty specialty() {
        int specialty = entityData.get(SPECIALTY) & 7;
        return specialty == 0 ? null : Specialty.values()[specialty - 1];
    }

    private int rank() {
        return entityData.get(SPECIALTY) >> 3;
    }

    private void specialise(@Nullable Specialty specialty, int rank) {
        entityData.set(SPECIALTY, specialty == null || rank <= 0 ? 0 : specialty.ordinal() + 1 | rank << 3);
    }

    /** How many things of {@code specialty} it has; 0 if its engineer has another. Known on both sides. */
    int rank(Specialty specialty) {
        return specialty() == specialty ? rank() : 0;
    }

    /** Whether its engineer can use {@code module}. One of another specialty stays where it was fitted, but does nothing. */
    public boolean opens(RobotModule module) {
        return module.specialty() == null || rank(module.specialty()) >= module.rank();
    }

    /** What its blows do for what they would do without a specialty. */
    double craftedFor() {
        return rank(Specialty.ARTILLERY) >= 1 ? 1 + Specialty.BLOWS : 1;
    }

    /** The pressure an arm tool spends each time. */
    double cost(RobotModule module) {
        return specialty() == null ? module.cost() : module.cost() * specialty().steam(module, rank());
    }

    int interval(RobotModule module, int ticks) {
        return specialty() == null ? ticks : Math.max(1, (int) Math.round(ticks * specialty().pace(module, rank())));
    }

    /** Takes the specialty of {@code owner}, keeping the share of its health. */
    private void specialise(ServerPlayer owner) {
        var mine = Specialty.of(owner).orElse(null);
        int now = mine == null ? 0 : mine.rank(owner);
        if (now == rank() && (now == 0 || mine == specialty())) return;
        float share = getHealth() / getMaxHealth();
        specialise(mine, now);
        refit();
        if (!wrecked()) setHealth(Math.max(1, share * getMaxHealth()));
    }

    public int pressure() {
        return entityData.get(PRESSURE);
    }

    public int capacity() {
        return entityData.get(CAPACITY);
    }

    public float fire() {
        return entityData.get(FIRE) / 1000F;
    }

    public int fuelLeft() {
        return entityData.get(FUEL);
    }

    public boolean working(RobotSlot arm) {
        return (entityData.get(WORKING) >> arm.ordinal() & 1) != 0;
    }

    public boolean overpressured() {
        return (entityData.get(WORKING) & 4) != 0;
    }

    public Container modules() {
        return modules;
    }

    public Container fuel() {
        return fuel;
    }

    public Container cargo() {
        return cargo;
    }

    public void setChassis(RobotChassis chassis) {
        float share = getHealth() / getMaxHealth();
        entityData.set(CHASSIS, chassis.ordinal());
        refit();
        if (!wrecked()) setHealth(Math.max(1, share * getMaxHealth()));
    }

    /** Works out again everything that depends on the chassis and the modules. */
    private void refit() {
        if (level().isClientSide() || loading) return;
        int fitted = 0;
        for (var slot : RobotSlot.values()) {
            var module = ModuleItem.of(modules.getItem(slot.ordinal()));
            if (slot.accepts(module) && opens(module)) fitted |= module.ordinal() + 1 << slot.ordinal() * 5;
        }
        entityData.set(FITTED, fitted);
        var chassis = chassis();
        base(Attributes.MAX_HEALTH, chassis.health * (rank(Specialty.BULWARK) >= 1 ? Specialty.HULL : 1));
        base(Attributes.ARMOR, chassis.armor + (rank(Specialty.BULWARK) >= 1 ? Specialty.ARMOR : 0) + (has(RobotModule.IRON_PLATING) ? 4 : has(RobotModule.REACTIVE_PLATING) ? 3 : has(RobotModule.SPIKED_PLATING) ? 2 : 0));
        base(Attributes.MOVEMENT_SPEED, guarded() ? GUARD_SPEED : chassis.speed);
        // Only that of a guard finds its own way, as far as a villager does, and one with a pilot.
        base(Attributes.FOLLOW_RANGE, guarded() ? 48 : has(RobotModule.CLOCKWORK_PILOT) ? 32 : 16);
        // With the long step of a rider's it climbs the parapets of the bridges and falls off the other side.
        base(Attributes.STEP_HEIGHT, guarded() ? 0.6 : 1.1);
        base(Attributes.JUMP_STRENGTH, guarded() ? 0.45 : 0.95);
        base(Attributes.SAFE_FALL_DISTANCE, has(RobotModule.SPRING_LEGS) ? 1000 : 5);
        modifier(MODULE_ID, has(RobotModule.STRIDE_LEGS) ? 0.25 : 0);
        if (getHealth() > getMaxHealth()) setHealth(getMaxHealth());
        measure();
    }

    private void base(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, double value) {
        getAttribute(attribute).setBaseValue(value);
    }

    private void modifier(ResourceLocation id, double faster) {
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (faster == 0) speed.removeModifier(id);
        else speed.addOrUpdateTransientModifier(new AttributeModifier(id, faster, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /** How much steam fits, from the boiler and the skills of the owner. */
    private void measure() {
        double capacity = BASE_PRESSURE * (1 + (has(RobotModule.LARGE_BOILER) ? 0.4 : 0) + pressureBonus);
        entityData.set(CAPACITY, (int) Math.round(capacity));
        pressure = Math.min(pressure, capacity);
        show();
    }

    private void show() {
        int shown = pressure <= 0 ? 0 : Math.max(1, (int) Math.round(pressure / 4) * 4);
        if (pressure >= capacity()) shown = capacity();
        entityData.set(PRESSURE, shown);
    }

    public boolean mayUse(Player player) {
        return player.getUUID().equals(getOwnerUUID());
    }

    boolean reachableBy(Player player) {
        return isAlive() && !isRemoved() && mayUse(player) && (player.getVehicle() == this || player.canInteractWithEntity(this, 4));
    }

    // ---- the guards of the gnomes

    public boolean guarded() {
        return entityData.get(GUARDED);
    }

    /** The guard that rides it, or null. */
    @Nullable
    public Villager guard() {
        return guarded() && getFirstPassenger() instanceof Villager guard ? guard : null;
    }

    /** Its guard hits {@code target} with the fist. */
    public void guardBlow(Villager guard, LivingEntity target) {
        level().broadcastEntityEvent(this, ARM_EVENT);
        playSound(SoundEvents.IRON_GOLEM_ATTACK, 0.9F, 1);
        if (target.hurt(damageSources().mobAttack(guard), (float) GUARD_DAMAGE)) target.knockback(1, getX() - target.getX(), getZ() - target.getZ());
    }

    /** Its guard fires the cannon at {@code target}. */
    public void guardShot(Villager guard, LivingEntity target) {
        if (!(level() instanceof ServerLevel level)) return;
        level.broadcastEntityEvent(this, (byte) (ARM_EVENT + 1));
        var shot = new ScrapShot(level, guard, (float) GUARD_DAMAGE / 2);
        double x = target.getX() - shot.getX(), z = target.getZ() - shot.getZ();
        shot.shoot(x, target.getY(0.5) - shot.getY() + Math.sqrt(x * x + z * z) * 0.03, z, 2.2F, 2);
        level.addFreshEntity(shot);
        playSound(SoundEvents.DISPENSER_LAUNCH, 1, 0.6F);
        playSound(SoundEvents.FIRE_EXTINGUISH, 0.4F, 1.3F);
    }

    /** Whoever drives it sits facing where it goes, and only turns the head. */
    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        super.positionRider(passenger, move);
        if (passenger instanceof Villager guard && guarded()) {
            guard.setYRot(getYRot());
            guard.yBodyRot = yBodyRot;
        }
    }

    /** One of a guard burns without fuel while they ride it, and is taken away if they never come back. */
    private void serveGuard() {
        boolean manned = guard() != null;
        entityData.set(FIRE, manned ? 1000 : 0);
        pressure = manned ? capacity() : 0;
        show();
        unattended = manned ? 0 : unattended + 1;
        if (unattended > ABANDONED) discard();
    }

    // ---- riding

    public void lookThrough(boolean eyes) {
        entityData.set(EYES, eyes);
    }

    /** Whether {@code rider} looks through the eyes of the robot. Known on both sides. */
    public boolean seenThroughBy(Entity rider) {
        return entityData.get(EYES) && !wrecked() && getFirstPassenger() == rider && rider instanceof Player;
    }

    /** The eyes of the robot when it is at {@code at} and looks to {@code yaw}. */
    public static Vec3 eyes(Vec3 at, float yaw) {
        return at.add(-Mth.sin(yaw * Mth.DEG_TO_RAD) * EYES_AHEAD, EYES_HEIGHT, Mth.cos(yaw * Mth.DEG_TO_RAD) * EYES_AHEAD);
    }

    @Override
    @Nullable
    public LivingEntity getControllingPassenger() {
        if (guarded()) return wrecked() ? null : guard();
        return !wrecked() && getFirstPassenger() instanceof Player player ? player : null;
    }

    @Nullable
    public ServerPlayer rider() {
        return getFirstPassenger() instanceof ServerPlayer player ? player : null;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        if (guarded()) return getPassengers().isEmpty() && !wrecked() && passenger instanceof Villager;
        return getPassengers().isEmpty() && !wrecked() && passenger instanceof Player player && (!(player instanceof ServerPlayer rider) || mayUse(rider) && Gnomes.is(rider));
    }

    @Override
    protected Vec3 getRiddenInput(Player rider, Vec3 input) {
        return new Vec3(rider.xxa * 0.6, 0, rider.zza > 0 ? rider.zza : rider.zza * 0.5);
    }

    @Override
    protected float getRiddenSpeed(Player rider) {
        float speed = (float) getAttributeValue(Attributes.MOVEMENT_SPEED);
        return pressure() > 0 ? speed : speed * COLD_SPEED;
    }

    @Override
    protected void tickRidden(Player rider, Vec3 input) {
        super.tickRidden(rider, input);
        if (isControlledByLocalInstance()) {
            // The whole machine turns: it takes a moment to face where the rider looks.
            float turn = Mth.clamp(Mth.wrapDegrees(rider.getYRot() - getYRot()), -14, 14);
            setRot(getYRot() + turn, rider.getXRot() * 0.5F);
            if (onGround() && jumpScale > 0) {
                var motion = getDeltaMovement();
                setDeltaMovement(motion.x, getJumpPower(jumpScale), motion.z);
                if (input.z > 0) {
                    float yaw = getYRot() * Mth.DEG_TO_RAD;
                    setDeltaMovement(getDeltaMovement().add(-0.5 * Mth.sin(yaw) * jumpScale, 0, 0.5 * Mth.cos(yaw) * jumpScale));
                }
                hasImpulse = true;
                jumpScale = 0;
            } else if (onGround()) {
                jumpScale = 0;
            }
        }
        yBodyRot = yHeadRot = getYRot();
    }

    @Override
    protected float tickHeadTurn(float yaw, float speed) {
        yBodyRot = yHeadRot = getYRot();
        return speed;
    }

    @Override
    public boolean canJump() {
        return has(RobotModule.SPRING_LEGS) && !wrecked() && pressure() > 0;
    }

    @Override
    public void onPlayerJump(int power) {
        if (canJump()) jumpScale = power >= 90 ? 1 : 0.4F + 0.4F * Math.max(0, power) / 90;
    }

    @Override
    public void handleStartJump(int power) {
        playSound(SoundEvents.PISTON_EXTEND, 1, 0.8F);
        spend(45 + power * 0.6);
        if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), 12, 0.4, 0.1, 0.4, 0.05);
    }

    @Override
    public void handleStopJump() {}

    @Override
    public void openCustomInventoryScreen(Player player) {
        if (player instanceof ServerPlayer owner && complete() && reachableBy(owner)) RobotMenu.open(owner, this);
    }

    @Override
    public boolean showVehicleHealth() {
        return false; // The panel over the hotbar shows it, with the pressure.
    }

    @Override
    public boolean canBeRiddenUnderFluidType(FluidType type, Entity rider) {
        return true;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        // To the side first, so that the robot is not between the rider and what they look at.
        for (int angle : new int[] {-90, 90, 180, 0, 45, -45, 135, -135}) {
            float yaw = (getYRot() + angle) * Mth.DEG_TO_RAD;
            double x = getX() - Mth.sin(yaw) * 1.2, z = getZ() + Mth.cos(yaw) * 1.2;
            for (int dy = 1; dy >= -1; dy--) {
                var pos = BlockPos.containing(x, getY() + dy, z);
                double floor = level().getBlockFloorHeight(pos);
                if (!net.minecraft.world.entity.vehicle.DismountHelper.isBlockFloorValid(floor) || level().getFluidState(pos).is(FluidTags.LAVA)) continue;
                var at = Vec3.upFromBottomCenterOf(pos, floor);
                if (net.minecraft.world.entity.vehicle.DismountHelper.canDismountTo(level(), at, passenger, passenger.getPose())) return at;
            }
        }
        return new Vec3(getX(), getY() + 1, getZ());
    }

    /** The eyes of the rider are inside its box: they would point at their own robot and never at what is in front. */
    @Override
    public boolean isPickable() {
        return super.isPickable() && !(getFirstPassenger() instanceof Player rider && rider.isLocalPlayer());
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer user)) return InteractionResult.PASS;
        if (guarded()) {
            // Talking to its guard is handled before this.
            if (guard() == null) user.displayClientMessage(Component.translatable("robot.medievalrpg.guards"), true);
            return InteractionResult.CONSUME;
        }
        if (!Gnomes.is(user)) {
            user.displayClientMessage(Component.translatable("robot.medievalrpg.only_gnomes"), true);
            return InteractionResult.CONSUME;
        }
        if (getOwnerUUID() == null && RobotLedger.get(user.server).of(user.getUUID()).isEmpty()) {
            entityData.set(OWNER, Optional.of(user.getUUID()));
            report();
        }
        if (!mayUse(user)) {
            user.displayClientMessage(Component.translatable("robot.medievalrpg.not_yours"), true);
            return InteractionResult.CONSUME;
        }
        if (!complete()) {
            build(user, stack);
            return InteractionResult.CONSUME;
        }
        if (stack.getItem() instanceof WrenchItem wrench && !user.isSecondaryUseActive()
                && (wrecked() || getHealth() < getMaxHealth())) {
            if (!user.getCooldowns().isOnCooldown(wrench)) mend(user);
            return InteractionResult.SUCCESS;
        }
        if (user.isSecondaryUseActive() || stack.getItem() instanceof WrenchItem || wrecked()) {
            openCustomInventoryScreen(user);
            return InteractionResult.CONSUME;
        }
        if (stack.is(Robots.GEAR.get()) && has(RobotModule.CLOCKWORK_PILOT)) {
            following = !following;
            playSound(SoundEvents.CHAIN_PLACE, 1, following ? 1.4F : 0.8F);
            user.displayClientMessage(Component.translatable(following ? "robot.medievalrpg.follows" : "robot.medievalrpg.waits"), true);
            return InteractionResult.SUCCESS;
        }
        if (isFuel(stack)) {
            int before = stack.getCount();
            var rest = fuel.addItem(stack.copy());
            if (rest.getCount() < before) {
                if (!user.hasInfiniteMaterials()) stack.setCount(rest.getCount());
                playSound(SoundEvents.GRAVEL_PLACE, 1, 0.7F);
                return InteractionResult.SUCCESS;
            }
        }
        if (user.startRiding(this)) {
            playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.8F, 0.8F);
            if (fuel.isEmpty() && burning <= 0 && pressure <= 0) {
                user.displayClientMessage(Component.translatable("robot.medievalrpg.no_fuel"), true);
            }
        }
        return InteractionResult.CONSUME;
    }

    // ---- putting it together

    /** Hangs the piece in the hand of {@code user}, or tells what is missing. Crouching with the wrench takes all apart. */
    private void build(ServerPlayer user, ItemStack stack) {
        if (user.isSecondaryUseActive() && stack.getItem() instanceof WrenchItem) {
            takeApart(user);
            return;
        }
        for (var part : RobotPart.values()) {
            if (has(part) || !stack.is(part.item())) continue;
            stack.consume(1, user);
            entityData.set(PARTS, entityData.get(PARTS) | part.bit());
            playSound(SoundEvents.ANVIL_USE, 0.6F, 1.1F + random.nextFloat() * 0.2F);
            if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.9, getZ(), 12, 0.6, 0.5, 0.6, 0.1);
            break;
        }
        user.displayClientMessage(complete() ? Component.translatable("robot.medievalrpg.assembled") : missing(), true);
    }

    /** What the frame still needs, as "2 × Arm, 1 × Boiler". */
    private Component missing() {
        var counts = new java.util.LinkedHashMap<net.minecraft.world.item.Item, Integer>();
        for (var part : RobotPart.values()) if (!has(part)) counts.merge(part.item(), 1, Integer::sum);
        var list = Component.empty();
        counts.forEach((item, count) -> {
            if (!list.getSiblings().isEmpty()) list.append(", ");
            list.append(count + " × ").append(item.getDescription());
        });
        return Component.translatable("robot.medievalrpg.missing", list);
    }

    private void takeApart(ServerPlayer user) {
        user.getInventory().placeItemBackInInventory(new ItemStack(Robots.FRAME.get()));
        for (var part : RobotPart.values()) if (has(part)) user.getInventory().placeItemBackInInventory(new ItemStack(part.item()));
        playSound(SoundEvents.CHAIN_BREAK, 1, 0.8F);
        discard();
    }

    // ---- mending

    /** Spends one piece of scrap of {@code user} on the robot. */
    boolean mend(ServerPlayer user) {
        if (!wrecked() && getHealth() >= getMaxHealth()) return false;
        if (!user.hasInfiniteMaterials() && !takeScrap(user.getInventory())) {
            user.displayClientMessage(Component.translatable("robot.medievalrpg.no_scrap"), true);
            return false;
        }
        double dexterity = Medievalrpg.progression().effectivePoints(user, RpgAttribute.DEXTERITY);
        repair(SCRAP_REPAIR * (1 + Math.max(0, dexterity) * 0.02) * (1 + SkillService.bonus(user, "robot_repair"))
                * (rank(Specialty.BULWARK) >= 2 ? 1 + Specialty.SCRAP : 1));
        user.getCooldowns().addCooldown(Robots.WRENCH.get(), 8);
        playSound(SoundEvents.ANVIL_USE, 0.5F, 1.4F + random.nextFloat() * 0.3F);
        if (level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.1, getZ(), 10, 0.6, 0.5, 0.6, 0.1);
        }
        return true;
    }

    /** One piece of scrap out of {@code inventory}, or else out of the backpack or the pockets of its owner. */
    public static boolean takeScrap(Inventory inventory) {
        int slot = inventory.findSlotMatchingItem(new ItemStack(Robots.SCRAP.get()));
        if (slot < 0) return rpg.medievalrpg.gadget.GadgetStorage.take(inventory.player, stack -> stack.is(Robots.SCRAP.get()));
        inventory.removeItem(slot, 1);
        return true;
    }

    /** Gives health back; a wreck works again once half of it is mended. */
    public void repair(double amount) {
        setHealth((float) Math.min(getMaxHealth(), getHealth() + amount));
        if (wrecked() && complete() && getHealth() >= getMaxHealth() / 2) {
            entityData.set(WRECK, false);
            playSound(SoundEvents.PISTON_EXTEND, 1, 0.6F);
            if (level() instanceof ServerLevel level) {
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 2.2, getZ(), 8, 0.2, 0.2, 0.2, 0.02);
            }
            tellOwner("robot.medievalrpg.working");
            if (owner() instanceof ServerPlayer owner) rpg.medievalrpg.manual.Manual.done(owner, rpg.medievalrpg.manual.FirstStep.ROBOT);
            if (owner() instanceof ServerPlayer owner) rpg.medievalrpg.player.Milestones.grant(owner, "gnome_robot");
            report();
        }
    }

    /** Rebuilds the body with the next metal if {@code user} has what it takes. */
    boolean upgrade(ServerPlayer user) {
        var next = chassis().next();
        if (next == null || wrecked()) return false;
        if (!user.hasInfiniteMaterials()) {
            for (var cost : next.costs) {
                if (user.getInventory().countItem(cost.item().get()) < cost.count()) {
                    user.displayClientMessage(Component.translatable("robot.medievalrpg.missing_parts"), true);
                    return false;
                }
            }
            for (var cost : next.costs) {
                var item = cost.item().get();
                user.getInventory().clearOrCountMatchingItems(stack -> stack.is(item), cost.count(), user.inventoryMenu.getCraftSlots());
            }
        }
        setChassis(next);
        setHealth(getMaxHealth());
        playSound(SoundEvents.SMITHING_TABLE_USE, 1, 0.7F);
        user.displayClientMessage(Component.translatable("robot.medievalrpg.upgraded", Component.translatable(next.translationKey())), true);
        return true;
    }

    // ---- damage

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (wrecked() || source.is(DamageTypeTags.IS_DROWNING)) return true;
        // Neither the owner nor somebody who could not hurt the owner can harm it.
        if (source.getEntity() instanceof Player attacker) {
            if (mayUse(attacker)) return true;
            if (getOwner() instanceof Player owner && !attacker.canHarmPlayer(owner)) return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            amount *= (float) (1 - boost(Boost.ARMOR));
            if (owner() instanceof ServerPlayer owner) amount *= (float) (1 - SkillService.bonus(owner, "robot_armor"));
            if (blocks(source)) {
                amount *= (float) (1 - BLOCKED);
                spend(amount * 5);
                playSound(SoundEvents.SHIELD_BLOCK, 1, 0.7F);
            }
        }
        var rider = rider();
        boolean hurt = super.hurt(source, amount);
        if (hurt && rider != null) burst(rider, source);
        if (hurt && has(RobotModule.SPIKED_PLATING) && source.getDirectEntity() instanceof LivingEntity attacker && attacker == source.getEntity()
                && !source.is(DamageTypeTags.AVOIDS_GUARDIAN_THORNS)) {
            attacker.hurt(damageSources().thorns(rider() == null ? this : rider()), 3);
        }
        return hurt;
    }

    /** Whether an arm holds the tower shield up between the robot and {@code source}. */
    private boolean blocks(DamageSource source) {
        var from = source.getSourcePosition();
        if (from == null || pressure <= 0 || wrecked()) return false;
        var way = from.subtract(position()).multiply(1, 0, 1).normalize();
        return way.dot(Vec3.directionFromRotation(0, getYRot())) > 0.3 && (shielding(RobotSlot.RIGHT_ARM) || shielding(RobotSlot.LEFT_ARM));
    }

    /** Whether {@code arm} holds the tower shield up. Known on both sides. */
    public boolean shielding(RobotSlot arm) {
        return module(arm) == RobotModule.TOWER_SHIELD && working(arm);
    }

    /** The reactive plates answer a blow from near. */
    private void burst(ServerPlayer rider, DamageSource source) {
        var module = RobotModule.REACTIVE_PLATING;
        if (!has(module) || !(level() instanceof ServerLevel level) || level.getGameTime() < bursts || !affords(cost(module))
                || !(source.getEntity() instanceof LivingEntity attacker) || attacker.distanceTo(this) > BURST_REACH + 1) return;
        bursts = level.getGameTime() + module.interval();
        spend(cost(module));
        var at = position().add(0, 0.9, 0);
        Steam.burst(level, rider, this, at, at, BURST_REACH, RobotArms.damage(rider, this, BURST), 1.3, target -> target == attacker && RobotArms.mayHurt(rider, target) || RobotArms.isEnemy(rider, target));
    }

    @Override
    public void die(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) super.die(source);
        else if (!hold()) breakDown();
    }

    /** The plates of an experienced bulwark hold the blow that would have broken it, now and then. */
    private boolean hold() {
        if (rank(Specialty.BULWARK) < 3 || wrecked() || level().getGameTime() < holds) return false;
        holds = level().getGameTime() + Specialty.LAST_STAND_REST;
        setHealth((float) (getMaxHealth() * Specialty.LAST_STAND));
        playSound(SoundEvents.ANVIL_LAND, 0.9F, 0.7F);
        if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.2, getZ(), 40, 0.7, 0.7, 0.7, 0.3);
        tellOwner("specialty.medievalrpg.held");
        return true;
    }

    /** Out of health: the fire goes out, the rider is thrown and what remains waits to be mended. */
    public void breakDown() {
        setHealth(1);
        entityData.set(WRECK, true);
        entityData.set(WORKING, (byte) 0);
        boosts.clear();
        modifier(BOOST_ID, 0);
        pressure = 0;
        burning = 0;
        entityData.set(FIRE, 0);
        show();
        var rider = rider();
        ejectPassengers();
        if (level() instanceof ServerLevel level) {
            if (rider != null) {
                rider.setDeltaMovement(rider.getDeltaMovement().add(-Mth.sin(getYRot() * Mth.DEG_TO_RAD) * -0.4, 0.5, Mth.cos(getYRot() * Mth.DEG_TO_RAD) * -0.4));
                rider.hurtMarked = true;
                rider.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, true, false));
            }
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 1.5, getZ(), 25, 0.5, 0.5, 0.5, 0.03);
            level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1.2, getZ(), 2, 0.4, 0.4, 0.4, 0);
        }
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.4F);
        tellOwner("robot.medievalrpg.broken");
        report();
    }

    @Override
    protected void onBelowWorld() {
        if (level().isClientSide()) return;
        // Never lost: it comes back to the last ground it stood on.
        var back = safe == null ? level().getSharedSpawnPos() : safe;
        if (!wrecked()) breakDown();
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        teleportTo(back.getX() + 0.5, back.getY(), back.getZ() + 0.5);
        if (getY() < level().getMinBuildHeight()) setPos(getX(), level().getMaxBuildHeight(), getZ());
        report();
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        // Only its own frame suffers, not whoever rides it.
        int damage = calculateFallDamage(distance, multiplier);
        if (damage <= 0 || wrecked()) return false;
        playSound(SoundEvents.IRON_GOLEM_DAMAGE, 1, 0.8F);
        return hurt(source, damage);
    }

    @Override
    protected void dropEquipment() {
        super.dropEquipment();
        Containers.dropContents(level(), this, modules);
        Containers.dropContents(level(), this, fuel);
        Containers.dropContents(level(), this, cargo);
        spawnAtLocation(new ItemStack(Robots.SCRAP.get(), 8));
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason.shouldDestroy() && level() instanceof ServerLevel level && getOwnerUUID() != null) {
            RobotLedger.get(level.getServer()).forget(getOwnerUUID(), getUUID());
        }
        if (light != null && (reason.shouldDestroy() || reason == RemovalReason.CHANGED_DIMENSION) && level() instanceof ServerLevel level) {
            light = HeadlampLightBlock.carry(level, light, null);
        }
        super.remove(reason);
    }

    @Nullable
    private ServerPlayer owner() {
        return level() instanceof ServerLevel level && getOwnerUUID() != null ? level.getServer().getPlayerList().getPlayer(getOwnerUUID()) : null;
    }

    private void tellOwner(String message) {
        var owner = owner();
        if (owner != null) owner.displayClientMessage(Component.translatable(message), true);
    }

    private void report() {
        if (level() instanceof ServerLevel level && getOwnerUUID() != null) {
            RobotLedger.get(level.getServer()).seen(getOwnerUUID(), new RobotLedger.Entry(getUUID(), level.dimension(), blockPosition(), wrecked()));
        }
    }

    // ---- steam

    public static boolean isFuel(ItemStack stack) {
        return !stack.isEmpty() && stack.getBurnTime(RecipeType.SMELTING) > 0;
    }

    /** Adds steam, for the skill that stokes the fire. */
    public void addPressure(double amount) {
        pressure = Math.min(capacity(), pressure + amount);
        show();
    }

    public void spend(double amount) {
        pressure = Math.max(0, pressure - amount * (1 - fuelBonus));
        show();
    }

    boolean affords(double amount) {
        return pressure >= amount * (1 - fuelBonus);
    }

    public void boost(Boost boost, double amount, int ticks) {
        boosts.put(boost, new Boosted(amount, ticks));
        if (boost == Boost.SPEED) modifier(BOOST_ID, amount);
    }

    public double boost(Boost boost) {
        var active = boosts.get(boost);
        return active == null ? 0 : active.amount();
    }

    private void stoke() {
        boolean room = pressure < capacity();
        if (rider() == null && !alone || !room || isEyeInFluid(FluidTags.WATER)) return; // The fire is banked: nothing is wasted.
        if (burning <= 0) light();
        if (burning > 0) {
            // A larger boiler makes more steam out of a larger fire: it is faster, not cheaper.
            double draught = has(RobotModule.LARGE_BOILER) ? 1.25 : 1;
            economy += BURN * draught * (has(RobotModule.ECONOMIZER) ? 0.75 : 1);
            int burned = (int) economy;
            economy -= burned;
            burning = Math.max(0, burning - burned);
            pressure = Math.min(capacity(), pressure + STEAM * draught);
            show();
        }
        entityData.set(FIRE, burning <= 0 ? 0 : Math.max(1, burning * 1000 / Math.max(1, burnTotal)));
    }

    /** Puts the next piece of fuel in the fire. */
    private void light() {
        for (int slot = 0; slot < fuel.getContainerSize(); slot++) {
            var stack = fuel.getItem(slot);
            if (!isFuel(stack)) continue;
            burning = burnTotal = stack.getBurnTime(RecipeType.SMELTING);
            var rest = stack.getCraftingRemainingItem();
            stack.shrink(1);
            if (stack.isEmpty()) fuel.setItem(slot, rest);
            fuel.setChanged();
            return;
        }
    }

    // ---- every tick

    public void hold(RobotSlot arm, boolean held) {
        this.held[arm.ordinal()] = held;
        if (held) pressed[arm.ordinal()] = PRESS;
    }

    @Override
    public void tick() {
        super.tick();
        if (has(RobotModule.FLOATS)) keepAfloat();
        if (level() instanceof ServerLevel level) {
            if (isAlive()) serverTick(level);
        } else {
            clientTick();
        }
    }

    private void serverTick(ServerLevel level) {
        if (tickCount % 20 == 1) {
            var owner = owner();
            fuelBonus = owner == null ? 0 : Math.min(0.6, SkillService.bonus(owner, "robot_fuel"));
            pressureBonus = owner == null ? 0 : SkillService.bonus(owner, "robot_pressure");
            if (owner instanceof ServerPlayer engineer) specialise(engineer);
            measure();
            int left = 0;
            for (int slot = 0; slot < FUEL_SLOTS; slot++) if (isFuel(fuel.getItem(slot))) left += fuel.getItem(slot).getCount();
            entityData.set(FUEL, left);
            if (onGround() && !isInWater() && !isInLava()) safe = blockPosition();
            report();
        }
        shine(level);
        if (guarded()) serveGuard();
        if (getPassengers().isEmpty() && entityData.get(EYES)) lookThrough(false);
        if (wrecked()) {
            if (tickCount % 30 == 0) level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.4, getZ(), 3, 0.3, 0.1, 0.3, 0.01);
            return;
        }
        var rider = rider();
        if (rider != null && !Gnomes.is(rider)) {
            rider.stopRiding(); // Reborn as somebody else while on it.
            rider = null;
        }
        pilot(level, rider);
        stoke();
        if ((rider != null || alone) && lastPosition != null) {
            double walked = position().subtract(lastPosition).horizontalDistance();
            if (walked > 0.01 && walked < 4 && onGround()) spend(walked * WALK_COST);
        }
        lastPosition = position();
        fade();
        work(level, rider);
        if (rider != null) {
            shoot(level, rider);
            prospect(level, rider);
        }
        if (has(RobotModule.REPAIR_ARM) && tickCount % 40 == 0 && getHealth() < getMaxHealth() && spareScrap(rider)) {
            repair(2);
            playSound(SoundEvents.ANVIL_USE, 0.25F, 1.8F);
            level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.2, getZ(), 6, 0.5, 0.4, 0.5, 0.1);
        }
    }

    // ---- what works by itself

    /** Wound up, it goes after its gnome on foot and hits what threatens them. */
    private void pilot(ServerLevel level, @Nullable ServerPlayer rider) {
        var owner = rider == null && following && has(RobotModule.CLOCKWORK_PILOT) ? owner() : null;
        boolean before = alone;
        alone = owner != null && owner.level() == level && owner.isAlive() && !owner.isSpectator() && Gnomes.is(owner) && distanceToSqr(owner) < PILOT_REACH * PILOT_REACH;
        if (!alone || pressure <= 0) {
            if (before) getNavigation().stop();
            quarry = null;
            return;
        }
        if (pilotRest > 0) pilotRest--;
        if (quarry != null && (!quarry.isAlive() || quarry.distanceToSqr(owner) > PILOT_REACH * PILOT_REACH)) quarry = null;
        if (tickCount % 10 == 0) {
            quarry = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(PILOT_SIGHT), target -> Steam.threatens(owner, target) && hasLineOfSight(target))
                    .stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            double pace = PILOT_PACE / getAttributeValue(Attributes.MOVEMENT_SPEED);
            if (quarry != null) getNavigation().moveTo(quarry, pace);
            else if (distanceToSqr(owner) > 25) getNavigation().moveTo(owner, pace);
            else getNavigation().stop();
        }
        var module = RobotModule.CLOCKWORK_PILOT;
        if (quarry == null || pilotRest > 0 || !affords(cost(module)) || !getBoundingBox().inflate(1.2, 0.5, 1.2).intersects(quarry.getBoundingBox())) return;
        pilotRest = module.interval();
        spend(cost(module));
        level.broadcastEntityEvent(this, (byte) (ARM_EVENT + random.nextInt(2)));
        playSound(SoundEvents.IRON_GOLEM_ATTACK, 0.9F, 1);
        RobotArms.strike(owner, this, quarry, RobotArms.damage(owner, this, 3) * PILOT_BLOW, 0.4);
    }

    /** Whether it walks by itself. Known on both sides. */
    public boolean alone() {
        return (entityData.get(WORKING) & 8) != 0;
    }

    /** The gun on its back, at the nearest enemy of its rider. */
    private void shoot(ServerLevel level, ServerPlayer rider) {
        var module = RobotModule.SHOULDER_GUN;
        if (gunRest > 0) gunRest--;
        if (gunRest > 0 || tickCount % 5 != 0 || !has(module) || !affords(cost(module))) return;
        var target = level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(GUN_RANGE), near -> near.distanceToSqr(this) < GUN_RANGE * GUN_RANGE
                && Steam.threatens(rider, near) && rider.hasLineOfSight(near)).stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (target == null) return;
        gunRest = module.interval();
        spend(cost(module));
        var shot = new ScrapShot(level, rider, (float) (RobotArms.damage(rider, this, 3) * GUN_BLOW));
        var from = rider.getEyePosition().add(0, 0.2, 0);
        var way = target.getBoundingBox().getCenter().subtract(from);
        shot.setPos(from);
        shot.shoot(way.x, way.y + way.lengthSqr() * 0.0025, way.z, 2, 1);
        level.addFreshEntity(shot);
        level.sendParticles(ParticleTypes.CLOUD, from.x, from.y, from.z, 3, 0.1, 0.05, 0.1, 0.02);
        playSound(SoundEvents.DISPENSER_LAUNCH, 0.6F, 1.5F);
    }

    /** Tells the rider the nearest block of the two kinds of ore that are closest, and where from where they look. */
    private void prospect(ServerLevel level, ServerPlayer rider) {
        var module = RobotModule.PROSPECTOR;
        if (tickCount % module.interval() != 0 || !has(module) || !affords(cost(module))) return;
        spend(cost(module));
        var nearest = new java.util.HashMap<net.minecraft.world.level.block.Block, BlockPos>();
        var centre = blockPosition().above();
        for (var each : BlockPos.withinManhattan(centre, ORE_REACH, ORE_REACH, ORE_REACH)) {
            // The closest come first.
            var state = level.getBlockState(each);
            if (state.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) nearest.putIfAbsent(state.getBlock(), each.immutable());
        }
        var found = nearest.entrySet().stream().sorted(java.util.Comparator.comparingDouble(entry -> entry.getValue().distSqr(centre))).limit(2).toList();
        if (found.isEmpty()) return;
        var message = Component.empty();
        for (var ore : found) {
            if (!message.getSiblings().isEmpty()) message.append("  ·  ");
            message.append(ore.getKey().getName()).append(" " + bearing(rider, centre, ore.getValue()));
        }
        rider.displayClientMessage(message, true);
        level.playSound(null, blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), getSoundSource(), 0.25F, 1.6F);
    }

    /** How far {@code to} is, with an arrow that turns with whoever looks. */
    public static String bearing(ServerPlayer rider, BlockPos from, BlockPos to) {
        int x = to.getX() - from.getX(), y = to.getY() - from.getY(), z = to.getZ() - from.getZ();
        double turn = Mth.wrapDegrees(Mth.atan2(z, x) * Mth.RAD_TO_DEG - 90 - rider.getYRot());
        String arrow = x * x + z * z < 3 ? "" : String.valueOf("↑↗→↘↓↙←↖".charAt((int) Math.round(turn / 45) & 7));
        return Math.round(Math.sqrt(x * x + y * y + z * z)) + " m " + arrow + (y > 1 ? "▲" + y : y < -1 ? "▼" + -y : "");
    }

    // ---- headlamp

    /** Whether the light at {@code pos} is the one of this robot. */
    boolean lights(BlockPos pos) {
        return pos.equals(light);
    }

    /** Carries the light of the headlamp along: it is on while the robot works, with or without a rider. */
    private void shine(ServerLevel level) {
        light = HeadlampLightBlock.carry(level, light, has(RobotModule.HEADLAMP) && !wrecked() ? blockPosition().above() : null);
    }

    private boolean spareScrap(@Nullable ServerPlayer rider) {
        for (int slot = 0; slot < CARGO_SLOTS; slot++) {
            if (cargo.getItem(slot).is(Robots.SCRAP.get())) {
                cargo.removeItem(slot, 1);
                return true;
            }
        }
        return rider != null && takeScrap(rider.getInventory());
    }

    private void fade() {
        if (boosts.isEmpty()) return;
        if (boosts.containsKey(Boost.REPAIR) && tickCount % 20 == 0) repair(boost(Boost.REPAIR));
        boosts.replaceAll((boost, active) -> new Boosted(active.amount(), active.ticks() - 1));
        if (boosts.entrySet().removeIf(entry -> entry.getValue().ticks() <= 0) && !boosts.containsKey(Boost.SPEED)) modifier(BOOST_ID, 0);
    }

    private void work(ServerLevel level, @Nullable ServerPlayer rider) {
        int working = (boosts.containsKey(Boost.DAMAGE) || boosts.containsKey(Boost.SPEED) ? 4 : 0) | (alone ? 8 : 0);
        for (var arm : new RobotSlot[] {RobotSlot.RIGHT_ARM, RobotSlot.LEFT_ARM}) {
            int side = arm.ordinal();
            if (cooldown[side] > 0) cooldown[side]--;
            if (rider == null) {
                held[side] = false;
                pressed[side] = 0;
            }
            if (!held[side] && pressed[side] <= 0) continue;
            if (pressed[side] > 0) pressed[side]--;
            if (cooldown[side] <= 0) {
                pressed[side] = 0;
                var module = module(arm);
                if (!affords(module == null ? RobotArms.CLAW_COST : cost(module))) {
                    rider.displayClientMessage(Component.translatable("robot.medievalrpg.no_pressure"), true);
                    cooldown[side] = 20;
                    continue;
                }
                cooldown[side] = RobotArms.use(level, this, rider, module);
                if (module != RobotModule.TOWER_SHIELD) level.broadcastEntityEvent(this, (byte) (ARM_EVENT + side));
                gameEvent(GameEvent.ENTITY_ACTION);
            }
            working |= 1 << side;
        }
        entityData.set(WORKING, (byte) working);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == ARM_EVENT || id == ARM_EVENT + 1) swing[id - ARM_EVENT] = 8;
        else super.handleEntityEvent(id);
    }

    private void clientTick() {
        for (int side = 0; side < 2; side++) {
            if (swing[side] > 0) swing[side]--;
            oldSpin[side] = spin[side];
            if (working(side == 0 ? RobotSlot.RIGHT_ARM : RobotSlot.LEFT_ARM)) spin[side] += 0.9F;
        }
        if (wrecked()) return;
        boolean lit = fire() > 0;
        if (lit && tickCount % (getPassengers().isEmpty() ? 12 : 3) == 0) {
            var top = chimney();
            level().addParticle(overpressured() ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.LARGE_SMOKE, top.x, top.y, top.z, 0, 0.05, 0);
            if (random.nextInt(4) == 0) level().addParticle(ParticleTypes.CLOUD, top.x, top.y, top.z, 0, 0.08, 0);
        }
        if (getHealth() < getMaxHealth() * 0.35 && random.nextInt(6) == 0) {
            level().addParticle(ParticleTypes.CLOUD, getRandomX(0.6), getY() + 0.6 + random.nextDouble(), getRandomZ(0.6), 0, 0.04, 0);
        }
        if (lit && !getPassengers().isEmpty() && tickCount % 14 == 0) {
            level().playLocalSound(getX(), getY() + 1, getZ(), SoundEvents.FIRE_EXTINGUISH, getSoundSource(), 0.06F, 0.5F, false);
        }
    }

    /** Where the smoke comes out: the back left of the boiler. */
    private Vec3 chimney() {
        float yaw = yBodyRot * Mth.DEG_TO_RAD;
        return new Vec3(getX() + Mth.sin(yaw) * 0.62 + Mth.cos(yaw) * 0.25, getY() + 2.65, getZ() - Mth.cos(yaw) * 0.62 + Mth.sin(yaw) * 0.25);
    }

    // ---- water

    @Override
    public boolean canStandOnFluid(FluidState fluid) {
        return has(RobotModule.FLOATS) && fluid.is(FluidTags.WATER);
    }

    private void keepAfloat() {
        if (!isInWater()) return;
        if (CollisionContext.of(this).isAbove(LiquidBlock.STABLE_SHAPE, blockPosition(), true)
                && !level().getFluidState(blockPosition().above()).is(FluidTags.WATER)) {
            setOnGround(true);
        } else {
            setDeltaMovement(getDeltaMovement().scale(0.5).add(0, 0.08, 0));
        }
    }

    // ---- not an animal

    @Override
    protected void registerGoals() {}

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_DAMAGE;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.IRON_GOLEM_STEP, 0.6F, 1.1F);
        playSound(SoundEvents.CHAIN_STEP, 0.35F, 0.7F);
    }

    // ---- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (getOwnerUUID() != null) tag.putUUID("Owner", getOwnerUUID());
        tag.putBoolean("Wreck", wrecked());
        if (guarded()) tag.putBoolean("Guarded", true);
        tag.putInt("Parts", entityData.get(PARTS));
        tag.putString("Chassis", chassis().name());
        if (specialty() != null) {
            tag.putString("Specialty", specialty().getSerializedName());
            tag.putInt("Rank", rank());
            tag.putLong("Holds", holds);
        }
        if (following) tag.putBoolean("Following", true);
        tag.putDouble("Pressure", pressure);
        tag.putInt("Burning", burning);
        tag.putInt("BurnTotal", burnTotal);
        if (safe != null) tag.putLong("Safe", safe.asLong());
        tag.put("Modules", items(modules, registryAccess()));
        tag.put("Fuel", items(fuel, registryAccess()));
        tag.put("Cargo", items(cargo, registryAccess()));
    }

    private static CompoundTag items(SimpleContainer container, HolderLookup.Provider registries) {
        return ContainerHelper.saveAllItems(new CompoundTag(), container.getItems(), registries);
    }

    private static void items(CompoundTag tag, SimpleContainer container, HolderLookup.Provider registries) {
        container.clearContent();
        ContainerHelper.loadAllItems(tag, container.getItems(), registries);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // The body first: the health read by the vanilla part is cut to the maximum of the chassis.
        loading = true;
        entityData.set(OWNER, tag.hasUUID("Owner") ? Optional.of(tag.getUUID("Owner")) : Optional.empty());
        entityData.set(WRECK, tag.getBoolean("Wreck"));
        entityData.set(GUARDED, tag.getBoolean("Guarded"));
        // Robots from before the pieces were whole.
        entityData.set(PARTS, tag.contains("Parts", Tag.TAG_ANY_NUMERIC) ? tag.getInt("Parts") & RobotPart.ALL : RobotPart.ALL);
        for (var chassis : RobotChassis.values()) {
            if (chassis.name().equals(tag.getString("Chassis"))) entityData.set(CHASSIS, chassis.ordinal());
        }
        for (var specialty : Specialty.values()) {
            if (specialty.getSerializedName().equals(tag.getString("Specialty"))) specialise(specialty, Math.clamp(tag.getInt("Rank"), 0, Specialty.RANKS));
        }
        following = tag.getBoolean("Following");
        holds = tag.getLong("Holds");
        items(tag.getCompound("Modules"), modules, registryAccess());
        items(tag.getCompound("Fuel"), fuel, registryAccess());
        items(tag.getCompound("Cargo"), cargo, registryAccess());
        pressure = tag.getDouble("Pressure");
        burning = tag.getInt("Burning");
        burnTotal = tag.getInt("BurnTotal");
        safe = tag.contains("Safe", Tag.TAG_LONG) ? BlockPos.of(tag.getLong("Safe")) : null;
        super.readAdditionalSaveData(tag);
        loading = false;
        refit();
        if (tag.contains("Health", Tag.TAG_ANY_NUMERIC)) setHealth(tag.getFloat("Health"));
        entityData.set(FIRE, burning <= 0 ? 0 : Math.max(1, burning * 1000 / Math.max(1, burnTotal)));
    }
}
