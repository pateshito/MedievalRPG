package rpg.medievalrpg.sea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.gadget.CableHook;
import rpg.medievalrpg.mixin.FlyingTicksAccess;
import rpg.medievalrpg.mixin.ProjectileAccess;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The ships of each world as something to stand on. They move once everybody else has, and take along whoever is on deck:
 * each player is moved by their own game, and everybody else by the server.
 */
public final class Ships {
    private static final Map<Level, List<Ship>> ALL = new ConcurrentHashMap<>();

    private Ships() {}

    static void add(Ship ship) {
        var ships = ALL.computeIfAbsent(ship.level(), key -> new CopyOnWriteArrayList<>());
        if (!ships.contains(ship)) ships.add(ship);
    }

    static void remove(Ship ship) {
        var ships = ALL.get(ship.level());
        if (ships != null && ships.remove(ship) && ships.isEmpty()) ALL.remove(ship.level());
    }

    public static List<Ship> all(Level level) {
        return ALL.getOrDefault(level, List.of());
    }

    public static void onTick(LevelTickEvent.Post event) {
        for (var ship : all(event.getLevel())) if (!ship.isRemoved()) ship.sail();
    }

    /** What is shot or thrown does not go through the planks. */
    public static void onShot(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Projectile shot) || shot.noPhysics || shot instanceof Cannonball || shot instanceof FishingHook || shot instanceof CableHook || !(shot.level() instanceof ServerLevel level)) return;
        Vec3 from = shot.position(), way = shot.getDeltaMovement();
        if (way.lengthSqr() < 1.0E-4) return;
        for (var ship : all(level)) {
            if (!ship.solid() || !ship.near(from, 3 + way.length())) continue;
            var hit = ship.shape().hit(ship.toLocal(from), ship.toLocal(from.add(way)), false);
            if (hit == null) continue;
            // Whoever stands before the planks is hit first.
            var end = ship.toWorld(hit.getLocation());
            var body = ProjectileUtil.getEntityHitResult(level, shot, from, end, shot.getBoundingBox().expandTowards(way).inflate(1), one -> one.isAlive() && one.isPickable() && one != shot.getOwner());
            if (body != null) return;
            // On this side of them.
            var at = end.subtract(way.normalize().scale(0.15));
            shot.setPos(at);
            event.setCanceled(true);
            if (shot instanceof AbstractArrow arrow) {
                level.playSound(null, at.x, at.y, at.z, SoundEvents.ARROW_HIT, SoundSource.PLAYERS, 1, 1.1F);
                if (arrow.pickup == AbstractArrow.Pickup.ALLOWED) level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, arrow.getPickupItemStackOrigin().copy(), 0, 0.1, 0));
                arrow.discard();
            } else ((ProjectileAccess) shot).medievalrpg$strike(new BlockHitResult(at, Direction.getNearest(way.reverse()), BlockPos.containing(at), false));
            return;
        }
    }

    /** The ship {@code entity} is on, or null. */
    @Nullable
    public static Ship under(Entity entity) {
        if (entity.getVehicle() instanceof Ship ship) return ship;
        for (var ship : all(entity.level())) if (ship.carries(entity)) return ship;
        return null;
    }

    /** Whether {@code player} is on a ship that is on its way. */
    public static boolean sailing(net.minecraft.server.level.ServerPlayer player) {
        var ship = under(player);
        return ship != null && Math.abs(ship.pace()) > 0.05F;
    }

    /** What is left of a movement of {@code entity} once the ships near it have stopped it. */
    public static Vec3 collide(Entity entity, Vec3 way) {
        var ships = ALL.get(entity.level());
        // Whoever plays has already been stopped by the ship as they see it.
        if (ships == null || entity instanceof ServerPlayer || entity instanceof Ship || entity.isPassenger()) return way;
        for (var ship : ships) if (ship.solid() && ship.near(entity.position(), 2 + way.length())) way = ship.collide(entity, way);
        return way;
    }

    /** Whether the deck of a ship is under {@code box}, moved from where {@code entity} is. */
    public static boolean holds(Entity entity, double dx, double dz, double down) {
        for (var ship : all(entity.level())) if (ship.solid() && ship.near(entity.position(), 3)) {
            var local = ship.toLocal(entity.position().add(dx, 0, dz));
            var box = ShipShape.box(entity, local);
            if (ship.shape().touches(new AABB(box.minX, box.minY - down - 1.0E-5, box.minZ, box.maxX, box.minY, box.maxZ))) return true;
        }
        return false;
    }

    public static boolean climbs(LivingEntity entity) {
        if (entity.isPassenger()) return false;
        for (var ship : all(entity.level())) if (ship.solid() && ship.near(entity.position(), 2) && ship.shape().climbs(ship.toLocal(entity.position()))) return true;
        return false;
    }

    /** Where each player stands on the ship they are on, as their own game tells: they would be seen behind it otherwise. */
    private static final Map<Integer, Stood> STOOD = new ConcurrentHashMap<>();

    private static final class Stood {
        final int ship;
        Vec3 at, seen;
        long when;

        Stood(int ship, Vec3 at) {
            this.ship = ship;
            this.at = seen = at;
        }
    }

    /** On the client: somebody else is at {@code at} on a ship. */
    public static void stood(int player, int ship, Vec3 at, long now) {
        var known = STOOD.get(player);
        if (known == null || known.ship != ship || known.seen.distanceToSqr(at) > 16) STOOD.put(player, known = new Stood(ship, at));
        known.at = at;
        known.when = now;
    }

    public static void forget() {
        STOOD.clear();
    }

    /** Puts somebody seen from another game where they stand. */
    static void place(Ship ship, Entity entity) {
        var known = STOOD.get(entity.getId());
        if (known == null || known.ship != ship.getId() || entity.isPassenger()) return;
        if (entity.level().getGameTime() - known.when > 15) {
            STOOD.remove(entity.getId());
            return;
        }
        known.seen = known.seen.lerp(known.at, 0.5);
        entity.setPos(ship.toWorld(known.seen));
    }

    /** What a ship moved {@code entity} by in the last tick, for the games that see it, or null. */
    @Nullable
    public static Vec3 carried(LivingEntity entity) {
        if (!entity.level().isClientSide || !ALL.containsKey(entity.level()) || entity instanceof Player player && player.isLocalPlayer()) return null;
        var ship = under(entity);
        return ship == null ? null : ship.moved(entity.position());
    }

    /** Moves {@code entity} as its ship has moved. */
    static void shift(Entity entity, Vec3 by, float turned) {
        if (entity instanceof ServerPlayer player) {
            // Nobody is thrown out for flying who stands on a deck.
            if (player.connection != null) ((FlyingTicksAccess) player.connection).medievalrpg$setAboveGroundTicks(0);
            return;
        }
        entity.setPos(entity.position().add(by));
        if (entity.level().isClientSide) return;
        entity.setYRot(entity.getYRot() + turned);
        if (entity instanceof LivingEntity living) {
            living.yBodyRot += turned;
            living.yHeadRot += turned;
        }
    }
}
