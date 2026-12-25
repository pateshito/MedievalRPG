package rpg.medievalrpg.sea;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.mixin.FlyingTicksAccess;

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

    /** The ship {@code entity} is on, or null. */
    @Nullable
    public static Ship under(Entity entity) {
        if (entity.getVehicle() instanceof Ship ship) return ship;
        for (var ship : all(entity.level())) if (ship.carries(entity)) return ship;
        return null;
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
