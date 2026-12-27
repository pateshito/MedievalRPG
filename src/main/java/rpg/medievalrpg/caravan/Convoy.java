package rpg.medievalrpg.caravan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.mount.MountKind;
import rpg.medievalrpg.npc.Conquest;
import rpg.medievalrpg.npc.NpcCaravans;

/**
 * A caravan as it is seen: a beast in the shafts of a cart, whoever drives it and a guard. It walks to where it is told
 * by stretches, going round what it finds; where there is no way it goes on a little farther, and after a few of those
 * it gives up. Where it is on its journey is up to the village that sent it.
 */
public final class Convoy {
    public enum Step { WALKING, THERE, LOST }

    /** How far ahead each stretch ends, and the ways it tries, in blocks to one side of the straight one. */
    private static final int STRETCH = 20;
    private static final int[] ASIDE = {0, 7, -7, 14, -14};
    /** Ticks without coming nearer after which it goes on farther ahead: fewer if nobody is close. */
    private static final int STUCK = 260, UNSEEN = 100;
    private static final int LEAPS = 3;

    private final ServerLevel level;
    private final CaravanBeast beast;
    private final CaravanCart cart;
    private final Carter driver, guard;
    @Nullable private BlockPos goal;
    private double nearest;
    private long since, planned;
    private int leaps;

    private Convoy(ServerLevel level, CaravanBeast beast, CaravanCart cart, Carter driver, Carter guard) {
        this.level = level;
        this.beast = beast;
        this.cart = cart;
        this.driver = driver;
        this.guard = guard;
    }

    /** That of {@code village}, whose people are of {@code race}, with the beast at {@code at}; null if it cannot be there. */
    @Nullable
    public static Convoy form(ServerLevel level, BlockPos village, ResourceLocation race, BlockPos at, float yaw) {
        var beast = CaravanThings.BEAST.get().create(level);
        var cart = CaravanThings.CART.get().create(level);
        var driver = CaravanThings.CARTER.get().create(level);
        var guard = CaravanThings.CARTER.get().create(level);
        if (beast == null || cart == null || driver == null || guard == null) return null;
        beast.village = cart.village = driver.village = guard.village = village.immutable();
        var kind = MountKind.of(race);
        beast.kind(kind == null ? MountKind.WAR_HORSE : kind);
        beast.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        beast.setYBodyRot(yaw);
        beast.setYHeadRot(yaw);
        if (!level.addFreshEntity(beast)) return null;
        cart.harness(beast, race);
        driver.dress(race, false);
        guard.dress(race, true);
        driver.cart = guard.cart = cart;
        var side = stand(level, cart.side());
        driver.moveTo(cart.getX(), cart.getY() + 1, cart.getZ(), yaw, 0);
        guard.moveTo(side.x, side.y, side.z, yaw, 0);
        level.addFreshEntity(cart);
        level.addFreshEntity(driver);
        level.addFreshEntity(guard);
        driver.startRiding(cart, true);
        return new Convoy(level, beast, cart, driver, guard);
    }

    /** All of it is still there and awake. */
    public boolean whole() {
        return beast.isAlive() && !cart.isRemoved() && level.getEntity(beast.getId()) == beast && level.isPositionEntityTicking(beast.blockPosition());
    }

    public void disband() {
        for (var one : new Entity[]{driver, guard, cart, beast}) if (!one.isRemoved()) one.discard();
    }

    public Vec3 position() {
        return beast.position();
    }

    /** How much is seen on the cart. */
    public void load(int much) {
        cart.load(much);
    }

    /** They stay where they are. */
    public void rest() {
        beast.getNavigation().stop();
        goal = null;
    }

    /** They busy themselves with the goods. */
    public void busy() {
        var random = level.getRandom();
        if (random.nextInt(3) > 0) return;
        level.playSound(null, cart, random.nextBoolean() ? SoundEvents.BARREL_CLOSE : SoundEvents.BUNDLE_INSERT, cart.getSoundSource(), 0.5F, 0.8F + random.nextFloat() * 0.3F);
        level.sendParticles(ParticleTypes.POOF, cart.getX(), cart.getY() + 1.2, cart.getZ(), 2, 0.4, 0.2, 0.4, 0.01);
        guard.swing(InteractionHand.OFF_HAND, true);
    }

    /** Goes on towards {@code to}, until it is {@code reach} blocks from it. To be called every few ticks. */
    public Step go(BlockPos to, double reach) {
        long now = level.getGameTime();
        double far = flat(beast.position(), Vec3.atBottomCenterOf(to));
        if (far <= reach) {
            rest();
            return Step.THERE;
        }
        if (!to.equals(goal)) {
            goal = to.immutable();
            nearest = far;
            since = now;
            planned = 0;
            leaps = 0;
        }
        if (far < nearest - 1) {
            nearest = far;
            since = now;
        }
        if (now - since > (watched() ? STUCK : UNSEEN)) {
            if (++leaps > LEAPS || !leap(to, far)) return Step.LOST;
            nearest = flat(beast.position(), Vec3.atBottomCenterOf(to));
            since = now;
            planned = 0;
        }
        if (beast.getNavigation().isDone() || now - planned > 160) {
            planned = now;
            plan(to, far);
        }
        return Step.WALKING;
    }

    private void plan(BlockPos to, double far) {
        var ahead = Vec3.atBottomCenterOf(to).subtract(beast.position()).multiply(1, 0, 1).normalize();
        var across = new Vec3(-ahead.z, 0, ahead.x);
        net.minecraft.world.level.pathfinder.Path best = null;
        double left = far - 2;
        for (int aside : ASIDE) {
            BlockPos next;
            if (far <= STRETCH + 6) {
                if (aside != 0) break;
                next = to;
            } else {
                var at = beast.position().add(ahead.scale(STRETCH)).add(across.scale(aside));
                next = surface(level, BlockPos.containing(at));
                if (next == null) continue;
            }
            var path = beast.getNavigation().createPath(next, 1);
            if (path == null || path.getEndNode() == null) continue;
            double rest = flat(Vec3.atBottomCenterOf(path.getEndNode().asBlockPos()), Vec3.atBottomCenterOf(to));
            if (path.canReach() && rest < far - 2) {
                best = path;
                break;
            }
            if (rest < left) {
                best = path;
                left = rest;
            }
        }
        if (best != null) beast.getNavigation().moveTo(best, 1);
    }

    /** On the other side of what does not let it by. */
    private boolean leap(BlockPos to, double far) {
        var ahead = Vec3.atBottomCenterOf(to).subtract(beast.position()).multiply(1, 0, 1).normalize();
        for (double on = 8; on <= Math.min(40, far); on += 4) {
            var at = land(level, BlockPos.containing(beast.position().add(ahead.scale(on))), 4);
            if (at == null) continue;
            dust();
            beast.getNavigation().stop();
            float yaw = (float) (net.minecraft.util.Mth.atan2(-ahead.x, ahead.z) * net.minecraft.util.Mth.RAD_TO_DEG);
            beast.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            beast.setYRot(yaw);
            beast.setYBodyRot(yaw);
            cart.behind(beast);
            var side = stand(level, cart.side());
            guard.teleportTo(side.x, side.y, side.z);
            dust();
            return true;
        }
        return false;
    }

    private void dust() {
        level.sendParticles(ParticleTypes.CLOUD, cart.getX(), cart.getY() + 0.6, cart.getZ(), 16, 1, 0.5, 1, 0.02);
    }

    private boolean watched() {
        for (var player : level.players()) if (!player.isSpectator() && player.distanceToSqr(beast) < 28 * 28) return true;
        return false;
    }

    private static double flat(Vec3 a, Vec3 b) {
        return a.subtract(b).horizontalDistance();
    }

    // ---- the ground

    /** The ground of a column under the open sky, or null if it is water, somebody's roof or not there. */
    @Nullable
    public static BlockPos surface(ServerLevel level, BlockPos column) {
        if (!level.isPositionEntityTicking(column)) return null;
        var at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        var under = level.getBlockState(at.below());
        return at.getY() <= level.getMinBuildHeight() + 1 || !under.getFluidState().isEmpty() || Conquest.built(under) ? null : at;
    }

    /** The nearest place to {@code column} where the beast fits on the ground, no farther than {@code reach}; null if there is none. */
    @Nullable
    public static BlockPos land(ServerLevel level, BlockPos column, int reach) {
        for (int ring = 0; ring <= reach; ring++) for (int x = -ring; x <= ring; x++) for (int z = -ring; z <= ring; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) != ring) continue;
            var at = surface(level, column.offset(x, 0, z));
            if (at != null && level.noCollision(CaravanThings.BEAST.get().getSpawnAABB(at.getX() + 0.5, at.getY(), at.getZ() + 0.5).deflate(0.05))) return at;
        }
        return null;
    }

    /** {@code at} or right by it, on the ground. */
    static Vec3 stand(Level level, Vec3 at) {
        var pos = BlockPos.containing(at);
        for (int up : new int[]{0, 1, -1, 2, -2}) {
            var spot = pos.above(up);
            if (!level.getBlockState(spot.below()).getCollisionShape(level, spot.below()).isEmpty() && level.noCollision(new AABB(at.x - 0.3, spot.getY(), at.z - 0.3, at.x + 0.3, spot.getY() + 1.9, at.z + 0.3))) return new Vec3(at.x, spot.getY(), at.z);
        }
        return at;
    }

    // ---- talking to them

    static InteractionResult ask(Entity one, @Nullable BlockPos village, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server && village != null) {
            if (one instanceof LivingEntity body && one instanceof Carter) {
                body.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                body.playSound(SoundEvents.VILLAGER_AMBIENT, 0.8F, ((Carter) one).female() ? 1.2F : 0.85F);
            }
            NpcCaravans.tell(server, village);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }
}
