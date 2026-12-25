package rpg.medievalrpg.sea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.stronghold.ShipPlans;

import java.util.UUID;

/**
 * A ship under sail. It is no block of the world: its hull is a drawing ({@link ShipShape}) that moves and turns with it,
 * solid to whoever walks on it. It moves after everybody else, in {@link #sail}, and takes along those on its deck.
 */
public final class Ship extends Entity {
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MOST = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEADING = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> SINKING = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.INT);
    /** Ticks until the guns of each side are loaded: the left one, and the right one over it. */
    private static final EntityDataAccessor<Integer> LOADING = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.INT);
    /** The ship it holds on to with its hooks, or 0. */
    private static final EntityDataAccessor<Integer> HOOKED = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.INT);
    /** How long it takes to go under, and to load the guns. */
    public static final int SINKS = 200, LOADS = 80;
    /** Ticks somebody who leaves the helm is kept by it, until the server and their game agree on where that is. */
    private static final int LEAVES = 3;

    /** What it is; on the client, nothing. */
    @Nullable private Hull hull;
    @Nullable UUID known;
    int body;
    /** Who sails it if it is a pirate's. */
    @Nullable Pirates.Crew crew;

    private float speed, rudder, backs;
    /** Ticks it still feels the hooks of another. */
    int dragged;
    /** Whether whoever has the wheel without holding it wants to go back. */
    boolean astern;
    private boolean pressed;
    private int alone, thud, held;
    private float holds;
    private final int[] loads = new int[2];

    private int steps, leaving;
    private Vec3 goal = Vec3.ZERO, before = Vec3.ZERO;
    private float turned;
    /** What everybody aboard was moved by last, for whoever wants to know how fast they really walk. */
    private float turnedLast;

    public Ship(EntityType<? extends Ship> type, Level level) {
        super(type, level);
        blocksBuilding = false;
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(LOOK, 0).define(HEALTH, 1F).define(MOST, 1F).define(HEADING, 0F).define(SINKING, -1).define(LOADING, 0).define(HOOKED, 0);
    }

    // ---- what it is

    public void become(Hull hull) {
        this.hull = hull;
        known = hull.id;
        body = hull.body;
        refresh();
    }

    @Nullable
    public Hull hull() {
        return hull;
    }

    /** Shows what has changed of it. */
    public void refresh() {
        if (hull == null) return;
        int look = hull.kind.ordinal() | hull.better[Hull.BATTERY] << 2 | hull.cloth.getId() << 4 | (hull.owner == null ? 1 : 0) << 8 | sails() << 9;
        entityData.set(LOOK, look);
        entityData.set(HEALTH, hull.health);
        entityData.set(MOST, hull.most());
        setCustomName(crew != null ? crew.title() : hull.name.isEmpty() ? null : Component.literal(hull.name));
        hull.changed.run();
    }

    public ShipKind kind() {
        return ShipKind.byId(entityData.get(LOOK) & 3);
    }

    public boolean pirate() {
        return (entityData.get(LOOK) >> 8 & 1) == 1;
    }

    public DyeColor cloth() {
        return DyeColor.byId(entityData.get(LOOK) >> 4 & 15);
    }

    /** How much of its sails is out, from 0 to 3. */
    public int sails() {
        return entityData.get(LOOK) >> 9 & 3;
    }

    public void setSails(int sails) {
        int old = entityData.get(LOOK), to = Mth.clamp(sails, 0, 3);
        if ((old >> 9 & 3) == to) return;
        entityData.set(LOOK, old & ~(3 << 9) | to << 9);
        playSound(SoundEvents.WOOL_PLACE, 2, 0.6F);
        playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 2, 0.5F);
    }

    public ShipPlans.Look look() {
        return new ShipPlans.Look(kind(), entityData.get(LOOK) >> 2 & 3, sails(), cloth(), pirate());
    }

    public ShipShape shape() {
        // What is solid does not depend on the sails: the same shape serves with all of them out.
        return ShipShape.of(new ShipPlans.Look(kind(), entityData.get(LOOK) >> 2 & 3, 3, DyeColor.WHITE, pirate()));
    }

    public float health() {
        return entityData.get(HEALTH);
    }

    public float most() {
        return entityData.get(MOST);
    }

    /** Ticks since it began to go under, or -1. */
    public int sinking() {
        return entityData.get(SINKING);
    }

    /** From 0, just fired, to 1. */
    public float loaded(boolean left) {
        int wait = left ? entityData.get(LOADING) & 0xFFFF : entityData.get(LOADING) >> 16;
        return 1 - Math.min(1, wait / (float) LOADS);
    }

    /** The ship it has its hooks on, or null. */
    @Nullable
    public Ship hooked() {
        int id = entityData.get(HOOKED);
        return id != 0 && level().getEntity(id) instanceof Ship ship ? ship : null;
    }

    void hook(@Nullable Ship other) {
        entityData.set(HOOKED, other == null ? 0 : other.getId());
    }

    /** Blocks it moves ahead in a tick. */
    public float pace() {
        return speed;
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("ship.medievalrpg.kind." + kind().getSerializedName());
    }

    // ---- its own measures

    public static Vec3 turn(Vec3 way, float yaw) {
        double sin = Math.sin(yaw * Mth.DEG_TO_RAD), cos = Math.cos(yaw * Mth.DEG_TO_RAD);
        return new Vec3(way.x * cos - way.z * sin, way.y, way.x * sin + way.z * cos);
    }

    public Vec3 toLocal(Vec3 at) {
        return turn(at.subtract(position()), -getYRot());
    }

    public Vec3 toWorld(Vec3 local) {
        return turn(local, getYRot()).add(position());
    }

    public boolean solid() {
        return !isRemoved() && sinking() < SINKS / 2;
    }

    boolean near(Vec3 at, double margin) {
        var plan = shape().plan;
        double reach = plan.length() + 8 + margin, x = at.x - getX(), z = at.z - getZ();
        return x * x + z * z < reach * reach && at.y > getY() - plan.draught() - 3 - margin && at.y < getY() + plan.top() + 4 + margin;
    }

    /** Whether it takes {@code entity} along. */
    public boolean carries(Entity entity) {
        if (!solid() || entity.isPassenger() || entity instanceof Ship || !near(entity.position(), 1)) return false;
        if (entity instanceof Player player && (player.getAbilities().flying || player.isSpectator())) return false;
        var local = toLocal(entity.position());
        // The server sees whoever plays a little behind the ship.
        if (shape().over(local, entity instanceof ServerPlayer ? 2 : 0.3)) return true;
        var box = ShipShape.box(entity, local);
        return shape().touches(new AABB(box.minX, box.minY - 0.1, box.minZ, box.maxX, box.minY, box.maxZ));
    }

    Vec3 collide(Entity entity, Vec3 way) {
        var local = turn(way, -getYRot());
        var left = shape().collide(ShipShape.box(entity, toLocal(entity.position())), local, entity.maxUpStep(), entity.onGround());
        if (left == local || left.equals(local)) return way;
        if (left.x == local.x && left.z == local.z) return new Vec3(way.x, left.y, way.z);
        return turn(left, getYRot());
    }

    // ---- the way it goes

    void turnTo(float yaw) {
        setYRot(yaw);
        yRotO = yaw;
        entityData.set(HEADING, yaw);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        goal = new Vec3(x, y, z);
        this.steps = 3;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (HEADING.equals(key) && level().isClientSide && firstTick) {
            setYRot(entityData.get(HEADING));
            yRotO = getYRot();
        }
    }

    @Override
    public void tick() {
        // It does nothing of what other things do: neither burn, nor fall, nor wade.
        firstTick = false;
        if (level().isClientSide || hull == null) return;
        if (sinking() >= 0) return;
        for (int side = 0; side < 2; side++) if (loads[side] > 0) loads[side]--;
        entityData.set(LOADING, loads[0] | loads[1] << 16);
        if (tickCount % 20 == 0) {
            hull.last = blockPosition();
            if (crew == null && sails() > 0) {
                alone = level().getEntitiesOfClass(ServerPlayer.class, new AABB(position(), position()).inflate(40), player -> Ships.under(player) == this).isEmpty() ? alone + 1 : 0;
                // Nobody left aboard: it waits for them.
                if (alone > 3) setSails(0);
            }
            if (hull.health < hull.most() * 0.5F) smoke();
        }
    }

    private void smoke() {
        var level = (ServerLevel) level();
        for (var gun : shape().plan.guns()) if (random.nextInt(3) == 0) {
            var at = toWorld(Vec3.atLowerCornerOf(gun.at()));
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + 0.5, at.z, 2, 0.6, 0.3, 0.6, 0.01);
            if (hull.health < hull.most() * 0.25F) level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.4, at.z, 6, 0.6, 0.2, 0.6, 0.01);
        }
    }

    /** Moves it, once everybody else has moved, and everybody on it along with it. */
    void sail() {
        before = position();
        float from = getYRot();
        if (level().isClientSide) follow();
        else if (sinking() >= 0) sink();
        else if (hull != null) steer();
        if (isRemoved()) return;
        turned = turnedLast = Mth.wrapDegrees(getYRot() - from);
        carry(from);
        for (var rider : getPassengers()) positionRider(rider);
        if (!level().isClientSide) entityData.set(HEADING, getYRot());
    }

    private void follow() {
        yRotO = getYRot();
        if (steps > 0) {
            setPos(position().add(goal.subtract(position()).scale(1.0 / steps)));
            setYRot(getYRot() + Mth.wrapDegrees(entityData.get(HEADING) - getYRot()) / steps);
            steps--;
        } else setYRot(getYRot() + Mth.wrapDegrees(entityData.get(HEADING) - getYRot()) / 3);
        speed = (float) turn(position().subtract(before), -getYRot()).z;
        yRotO = getYRot() - Mth.wrapDegrees(getYRot() - yRotO);
        if (speed > 0.06F && sinking() < 0) foam();
        if (pirate() && sinking() < 0 && tickCount % 2 == 0) mist();
    }

    /** A cold mist goes with those who fly the black flag. */
    private void mist() {
        var plan = shape().plan;
        double z = (random.nextDouble() - 0.5) * plan.length() * 2.6, x = (random.nextBoolean() ? 1 : -1) * (plan.beam() + 1 + random.nextDouble() * 4);
        var at = toWorld(new Vec3(x, 0.2 + random.nextDouble() * 0.8, z));
        level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, at.x, at.y, at.z, (random.nextDouble() - 0.5) * 0.02, 0.002, (random.nextDouble() - 0.5) * 0.02);
        if (random.nextInt(12) == 0 && !plan.crew().isEmpty()) {
            var spot = toWorld(Vec3.atLowerCornerOf(plan.crew().get(random.nextInt(plan.crew().size()))));
            level().addParticle(ParticleTypes.SOUL, true, spot.x, spot.y + 1, spot.z, 0, 0.03, 0);
        }
    }

    /** The water it parts and leaves behind. */
    private void foam() {
        var plan = shape().plan;
        for (int k = 0; k < 1 + speed * 14; k++) {
            boolean bow = random.nextInt(3) > 0;
            int side = random.nextBoolean() ? 1 : -1;
            double z = bow ? plan.length() - 1 - random.nextDouble() * 4 : -plan.length() - random.nextDouble() * 2;
            double x = bow ? side * (shape().side(z) + 0.2) : (random.nextDouble() - 0.5) * plan.beam() * 1.4;
            var at = toWorld(new Vec3(x, 0, z));
            var way = turn(new Vec3(side * (bow ? 0.16 : 0.04), 0.1 + speed * 0.2, bow ? 0.1 : -0.1), getYRot());
            level().addParticle(ParticleTypes.SPLASH, at.x, at.y + 0.05, at.z, way.x, way.y, way.z);
            if (k % 3 == 0) level().addParticle(ParticleTypes.CLOUD, true, at.x, at.y + 0.02, at.z, way.x * 0.3, 0.005, way.z * 0.3);
        }
    }

    private void steer() {
        float wheel = 0;
        boolean back = false;
        if (getFirstPassenger() instanceof LivingEntity helm) {
            wheel = -Mth.sign(helm.xxa) * (Math.abs(helm.xxa) > 0.1F ? 1 : 0);
            float push = helm.zza;
            if (Math.abs(push) < 0.1F) pressed = false;
            else if (!pressed) {
                pressed = true;
                // Each press takes one more of the sails out or in.
                if (push > 0 || sails() > 0) {
                    setSails(sails() + (push > 0 ? 1 : -1));
                    backs = 0;
                } else backs = 1;
            }
            back = push < 0 && sails() == 0 && backs > 0;
        } else pressed = false;
        if (crew != null) {
            wheel = crew.wheel(this);
            // Made fast to another, it goes where that one goes.
            if (isRemoved() || crew.fast(this)) return;
        }
        else if (held > 0 && wheel == 0) {
            held--;
            wheel = holds;
        }
        float wanted = back || astern ? -0.09F : hull.speed() * sails() / 3F;
        if (dragged > 0) {
            dragged--;
            wanted *= 0.25F;
        }
        speed += Mth.clamp(wanted - speed, -0.012F, 0.007F);
        rudder += Mth.clamp(wheel - rudder, -0.08F, 0.08F);
        if (Math.abs(rudder) < 0.01F && wheel == 0) rudder = 0;
        float yaw = getYRot() + rudder * kind().turn * (0.4F + 0.6F * Math.min(1, Math.abs(speed) / 0.25F));
        var ahead = turn(new Vec3(0, 0, speed), yaw);
        double y = floats();
        if (thud > 0) thud--;
        apart();
        if (Math.abs(speed) < 1.0E-4F && yaw == getYRot() && y == getY()) return;
        int now = -1;
        // All of it, or only turning, or only going on.
        var ways = new Object[][]{{position().add(ahead), yaw}, {position(), yaw}, {position().add(turn(new Vec3(0, 0, speed), getYRot())), getYRot()}};
        for (int k = 0; k < ways.length; k++) {
            var at = (Vec3) ways[k][0];
            float to = (Float) ways[k][1];
            int stops = aground(at, to);
            if (stops > 0) {
                if (now < 0) now = aground(position(), getYRot());
                if (stops > now || now == 0) continue;
            }
            if (k > 0 && at.equals(position()) && Math.abs(speed) > 0.05F) bump();
            setPos(at.x, y, at.z);
            setYRot(to);
            return;
        }
        bump();
        rudder = 0;
        setPos(getX(), y, getZ());
    }

    /** Two ships are never in one another: they slide off each other's sides. */
    private void apart() {
        for (var other : Ships.all(level())) {
            if (other == this || !other.solid() || hooked() == other || other.hooked() == this || other.position().distanceToSqr(position()) > 45 * 45) continue;
            boolean touch = false;
            for (var one : shape().skin) if (one.getY() == 0 && other.shape().inside(other.toLocal(toWorld(Vec3.atLowerCornerOf(one)).add(0, other.getY() - getY(), 0)))) {
                touch = true;
                break;
            }
            if (!touch) continue;
            var at = other.toLocal(position());
            var away = position().add(turn(new Vec3(at.x < 0 ? -0.1 : 0.1, 0, at.z < 0 ? -0.03 : 0.03), other.getYRot()));
            if (blocked(away, getYRot()) <= blocked(position(), getYRot())) setPos(away);
        }
    }

    /** Holds its wheel for a while, as if somebody did. */
    public void turnFor(int ticks, float wheel) {
        held = ticks;
        holds = wheel;
    }

    private void bump() {
        if (Math.abs(speed) > 0.12F && thud == 0) {
            playSound(SoundEvents.WOODEN_DOOR_CLOSE, 2, 0.4F);
            playSound(SoundEvents.SHIELD_BLOCK, 2, 0.4F);
            thud = 30;
        }
        speed *= 0.3F;
        // Whoever steers has to take the sails out again.
        if (crew == null && sails() > 0) setSails(0);
    }

    /** The height it has to be at: on the water, or falling to it. */
    private double floats() {
        var pos = new BlockPos.MutableBlockPos();
        int from = Mth.floor(getY() + 0.5);
        for (int y = from + 4; y >= from - 5; y--) {
            pos.set(getX(), y, getZ());
            if (!level().getFluidState(pos).is(FluidTags.WATER)) continue;
            double gap = y + 1 - getY();
            return Math.abs(gap) < 0.02 ? y + 1 : getY() + Mth.clamp(gap * 0.2, -0.4, 0.2);
        }
        pos.set(getX(), getY() - shape().plan.draught() - 1.1, getZ());
        return level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty() ? getY() - 0.4 : getY();
    }

    /** Whether it floats at a place without touching anything. */
    boolean fits(Vec3 at, float yaw) {
        return aground(at, yaw) == 0;
    }

    /** How many pieces of its hull would be inside land at a place. */
    private int blocked(Vec3 at, float yaw) {
        int stops = 0;
        double sin = Math.sin(yaw * Mth.DEG_TO_RAD), cos = Math.cos(yaw * Mth.DEG_TO_RAD);
        var pos = new BlockPos.MutableBlockPos();
        long last = Long.MAX_VALUE;
        for (var one : shape().skin) {
            pos.set(Mth.floor(at.x + one.getX() * cos - one.getZ() * sin), Mth.floor(at.y + one.getY() + 0.3), Mth.floor(at.z + one.getX() * sin + one.getZ() * cos));
            if (pos.asLong() == last) continue;
            last = pos.asLong();
            if (!level().isLoaded(pos)) return 10_000;
            var state = level().getBlockState(pos);
            if (state.isAir() || state.is(Blocks.WATER)) continue;
            if (state.is(Blocks.LILY_PAD) || state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE)) {
                // Thin ice gives way.
                level().destroyBlock(pos, false);
                if (!state.is(Blocks.LILY_PAD)) level().setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
                continue;
            }
            if (!state.getCollisionShape(level(), pos).isEmpty()) stops++;
        }
        return stops;
    }

    /** How many pieces of its hull would be inside something at a place. */
    private int aground(Vec3 at, float yaw) {
        int stops = blocked(at, yaw);
        if (stops >= 10_000) return stops;
        double sin = Math.sin(yaw * Mth.DEG_TO_RAD), cos = Math.cos(yaw * Mth.DEG_TO_RAD);
        for (var other : Ships.all(level())) {
            if (hooked() == other || other.hooked() == this) continue;
            if (other == this || !other.solid() || other.position().distanceToSqr(at) > 60 * 60) continue;
            for (var one : shape().skin) if (one.getY() == 0) {
                var place = other.toLocal(new Vec3(at.x + one.getX() * cos - one.getZ() * sin, other.getY(), at.z + one.getX() * sin + one.getZ() * cos));
                if (other.shape().inside(place)) stops++;
            }
        }
        return stops;
    }

    /** Whoever is on deck goes with it. */
    private void carry(float from) {
        var reach = shape().plan.length() + 9.0;
        var box = new AABB(before.x - reach, before.y - 4, before.z - reach, before.x + reach, before.y + shape().plan.top() + 4, before.z + reach);
        for (var entity : level().getEntities(this, box, one -> !one.isPassenger() && !(one instanceof Ship) && !(one instanceof HangingEntity) && !one.noPhysics)) {
            // Where it stood with the ship as it was.
            var local = turn(entity.position().subtract(before), -from);
            boolean mine = entity instanceof Player player && player.isLocalPlayer();
            if (mine && leaving > 0) {
                leaving--;
                entity.setPos(toWorld(stand()));
                continue;
            }
            if (level().isClientSide && entity instanceof LivingEntity && !mine) {
                Ships.place(this, entity);
                continue;
            }
            if (shape().inside(local)) {
                out(entity, local);
                continue;
            }
            var now = position();
            float yaw = getYRot();
            setPosRaw(before.x, before.y, before.z);
            setYRot(from);
            boolean aboard = carries(entity);
            setPosRaw(now.x, now.y, now.z);
            setYRot(yaw);
            if (aboard) Ships.shift(entity, toWorld(local).subtract(entity.position()), turned);
        }
    }

    /** Nobody can be inside the hull: up to the deck, or out into the water. */
    private void out(Entity entity, Vec3 local) {
        if (entity instanceof ServerPlayer) return;
        int deck = shape().plan.deck() + 1;
        double side = shape().side(local.z) + entity.getBbWidth() / 2 + 0.05;
        entity.setPos(toWorld(local.y > deck - 1.3 || Math.abs(local.x) < side - 1.2 && !entity.isInWater() ? new Vec3(local.x, deck + 0.01, local.z) : new Vec3(local.x < 0 ? -side : side, local.y, local.z)));
    }

    /** What the ship moved somebody at {@code at} by the last time. */
    Vec3 moved(Vec3 at) {
        var local = turn(at.subtract(position()), -turnedLast);
        return at.subtract(before).subtract(local);
    }

    // ---- guns, blows and the bottom

    /** How long the guns take: whoever wears the hat of a captain hurries the hands along. */
    void unload(boolean left, int ticks) {
        loads[left ? 0 : 1] = ticks;
        entityData.set(LOADING, loads[0] | loads[1] << 16);
    }

    boolean ready(boolean left) {
        return sinking() < 0 && loads[left ? 0 : 1] == 0;
    }

    /** Takes {@code much} from it. */
    public void harm(float much, @Nullable Entity by) {
        if (hull == null || sinking() >= 0) return;
        hull.health = Math.max(0, hull.health - much);
        if (crew != null) crew.hurt(this, by);
        refresh();
        if (hull.health <= 0) founder();
    }

    public void mend(float much) {
        if (hull == null || sinking() >= 0) return;
        hull.health = Math.min(hull.most(), hull.health + much);
        refresh();
    }

    /** It begins to go under. */
    void founder() {
        if (sinking() >= 0) return;
        setSails(0);
        entityData.set(SINKING, 0);
        ejectPassengers();
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 4, 0.6F);
        if (hull != null && hull.owner != null) {
            hull.sunk = true;
            hull.health = 0;
            hull.changed.run();
            if (level().getServer().getPlayerList().getPlayer(hull.owner) instanceof ServerPlayer owner) owner.sendSystemMessage(Component.translatable("ship.medievalrpg.sunk", getDisplayName()).withStyle(net.minecraft.ChatFormatting.RED));
        }
        if (crew != null) crew.founders(this);
    }

    private void sink() {
        int time = sinking() + 1;
        entityData.set(SINKING, time);
        speed *= 0.96F;
        var way = turn(new Vec3(0, 0, speed), getYRot());
        setPos(getX() + way.x, getY() - 0.01 - time * 0.0006, getZ() + way.z);
        var level = (ServerLevel) level();
        var plan = shape().plan;
        var at = toWorld(new Vec3((random.nextDouble() - 0.5) * plan.beam() * 2, plan.deck() + 1, (random.nextDouble() - 0.5) * plan.length() * 2));
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y, at.z, 2, 0.5, 0.3, 0.5, 0.02);
        level.sendParticles(ParticleTypes.SPLASH, at.x, before.y + time * 0.01 + 0.1, at.z, 10, 1.5, 0.1, 1.5, 0.1);
        level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, at.x, at.y - 2, at.z, 6, 1, 0.5, 1, 0.1);
        if (time % 25 == 1) level.playSound(null, blockPosition(), SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 3, 0.4F);
        if (time < SINKS) return;
        if (hull != null && hull.owner != null) Fleet.get(level.getServer()).putAway(hull);
        else discard();
    }

    /** Its box says nothing of how large it is: blows reach it by way of its planks. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    // ---- who steers

    /** Where whoever steers stands, in its own measures. */
    Vec3 stand() {
        var helm = shape().plan.helm();
        return new Vec3(helm.getX(), helm.getY(), helm.getZ() - 0.95);
    }

    @Override
    protected void positionRider(Entity rider, MoveFunction move) {
        var at = toWorld(stand());
        move.accept(rider, at.x, at.y, at.z);
        if (!(rider instanceof Player) && rider instanceof LivingEntity living) {
            living.setYRot(getYRot());
            living.setYBodyRot(getYRot());
        }
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    protected boolean canAddPassenger(Entity rider) {
        return getPassengers().isEmpty() && sinking() < 0;
    }

    @Override
    protected void removePassenger(Entity rider) {
        super.removePassenger(rider);
        if (rider instanceof Player player && player.isLocalPlayer()) leaving = LEAVES;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        return toWorld(stand());
    }

    /** The server steers: nobody's game may move it on its own. */
    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return null;
    }

    // ---- the rest

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        Ships.add(this);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        Ships.remove(this);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        double reach = kind() == ShipKind.GALLEON ? 25 : 18;
        return new AABB(getX() - reach, getY() - 6, getZ() - reach, getX() + reach, getY() + 34, getZ() + reach);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256 * 256;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    /** Nothing explodes or pushes it away. */
    @Override
    public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return known != null && crew == null && !pirate() && super.shouldBeSaved();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (known != null) tag.putUUID("Ship", known);
        tag.putInt("Body", body);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        known = tag.hasUUID("Ship") ? tag.getUUID("Ship") : null;
        body = tag.getInt("Body");
        entityData.set(HEADING, getYRot());
    }
}
