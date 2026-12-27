package rpg.medievalrpg.caravan;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.village.Culture;

/**
 * The cart of a caravan. It has no will of its own: its wheels go after the beast in its shafts, at the same distance
 * always, on whatever ground there is. Each side works that out by itself, so that it rolls smoothly.
 */
public final class CaravanCart extends Entity {
    private static final EntityDataAccessor<Integer> BEAST = SynchedEntityData.defineId(CaravanCart.class, EntityDataSerializers.INT), LOAD = SynchedEntityData.defineId(CaravanCart.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> RACE = SynchedEntityData.defineId(CaravanCart.class, EntityDataSerializers.STRING);
    /** From the beast to the axle, and the most things that are seen on it. */
    static final double SHAFTS = 2.6;
    public static final int FULL = 4;
    private static final double SEAT_HIGH = 1.14, SEAT_AHEAD = 0.7;
    @Nullable BlockPos village;
    private double rolled, rolledBefore, creaked;

    public CaravanCart(EntityType<? extends CaravanCart> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(BEAST, -1).define(LOAD, 0).define(RACE, "medievalrpg:human");
    }

    void harness(CaravanBeast beast, ResourceLocation race) {
        entityData.set(BEAST, beast.getId());
        entityData.set(RACE, race.toString());
        behind(beast);
    }

    public ResourceLocation race() {
        var race = ResourceLocation.tryParse(entityData.get(RACE));
        return race == null ? Culture.HUMAN : race;
    }

    /** How many things are seen on it, from none to {@value #FULL}. */
    public int load() {
        return entityData.get(LOAD);
    }

    void load(int much) {
        entityData.set(LOAD, Mth.clamp(much, 0, FULL));
    }

    /** Larger behind the largest beasts. */
    public float size() {
        return beast() instanceof CaravanBeast beast && beast.kind().type().getWidth() > 2 ? 1.35F : 1;
    }

    @Nullable
    private CaravanBeast beast() {
        return level().getEntity(entityData.get(BEAST)) instanceof CaravanBeast beast ? beast : null;
    }

    private double reach() {
        return SHAFTS * size();
    }

    /** Right behind {@code beast}, as if it had come straight. */
    void behind(CaravanBeast beast) {
        var way = Vec3.directionFromRotation(0, beast.yBodyRot);
        var at = beast.position().subtract(way.scale(reach()));
        setYRot(beast.yBodyRot);
        setXRot(0);
        setPos(at.x, floor(at.x, beast.getY(), at.z), at.z);
        setOldPosAndRot();
    }

    @Override
    public void tick() {
        super.tick();
        var beast = beast();
        if (beast != null) trail(beast);
        if (level().isClientSide) roll();
        else if (beast == null && tickCount > 20) discard();
    }

    private void trail(CaravanBeast beast) {
        var way = position().subtract(beast.position()).multiply(1, 0, 1);
        double far = way.length();
        if (far > 9) {
            // The beast has been taken elsewhere.
            behind(beast);
            return;
        }
        way = far < 0.05 ? Vec3.directionFromRotation(0, beast.yBodyRot).scale(-1) : way.scale(1 / far);
        double x = beast.getX() + way.x * reach(), z = beast.getZ() + way.z * reach();
        double y = Mth.lerp(0.35, getY(), floor(x, beast.getY(), z));
        setPos(x, y, z);
        setYRot((float) (Mth.atan2(way.x, -way.z) * Mth.RAD_TO_DEG));
        float slope = (float) (Mth.atan2(beast.getY() - y, reach()) * Mth.RAD_TO_DEG);
        setXRot(Mth.lerp(0.3F, getXRot(), Mth.clamp(-slope, -28, 28)));
        // Whoever sees it turn sees it turn the short way.
        while (getYRot() - yRotO < -180) yRotO -= 360;
        while (getYRot() - yRotO >= 180) yRotO += 360;
    }

    private double floor(double x, double near, double z) {
        var hit = level().clip(new ClipContext(new Vec3(x, near + 1.6, z), new Vec3(x, near - 3, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        return hit.getType() == HitResult.Type.MISS ? near : hit.getLocation().y;
    }

    private void roll() {
        rolledBefore = rolled;
        var gone = new Vec3(getX() - xo, 0, getZ() - zo);
        double ahead = gone.dot(Vec3.directionFromRotation(0, getYRot()));
        if (Math.abs(ahead) > 3) return;
        rolled += ahead;
        if (Math.abs(rolled - creaked) < 1.4) return;
        creaked = rolled;
        level().playLocalSound(getX(), getY(), getZ(), SoundEvents.WOOD_STEP, SoundSource.NEUTRAL, 0.35F, 0.5F + random.nextFloat() * 0.15F, false);
        if (random.nextInt(3) == 0) level().playLocalSound(getX(), getY() + 1, getZ(), SoundEvents.CHAIN_STEP, SoundSource.NEUTRAL, 0.3F, 1.4F + random.nextFloat() * 0.3F, false);
    }

    /** How far its wheels have gone, in blocks. */
    public double rolled(float partial) {
        return Mth.lerp(partial, rolledBefore, rolled);
    }

    /** Where the guard walks: beside it, a little ahead. */
    Vec3 side() {
        var way = Vec3.directionFromRotation(0, getYRot());
        return position().add(way.scale(0.8)).add(way.yRot(-Mth.HALF_PI).scale(1.9 * size()));
    }

    // ---- who drives it

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity one, EntityDimensions size, float scale) {
        return new Vec3(0, SEAT_HIGH * size(), SEAT_AHEAD * size()).yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    @Override
    protected void positionRider(Entity one, MoveFunction move) {
        super.positionRider(one, move);
        if (one instanceof LivingEntity driver) driver.setYBodyRot(getYRot());
    }

    @Override
    protected boolean canAddPassenger(Entity one) {
        return one instanceof Carter && getPassengers().isEmpty();
    }

    // ---- what is done to it

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        return Convoy.ask(this, village, player, hand);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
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

    /** It only heeds what the server says when they no longer agree. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (beast() == null || position().distanceToSqr(x, y, z) > 16) super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
