package rpg.medievalrpg.sea;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** How the guns of a ship are aimed. All those of a side fire at once. */
public final class Gunnery {
    /** How far to each side they can be turned, and how far they carry. */
    static final double ARC = 38, REACH = 90;

    private Gunnery() {}

    /** Whether {@code look} goes out by the left side of {@code ship}. */
    static boolean left(Ship ship, Vec3 look) {
        return Ship.turn(look, -ship.getYRot()).x > 0;
    }

    /** Somebody aboard fires the side they look out by: at the ship that is there, or where they look if there is none. */
    public static boolean fire(LivingEntity by, Ship ship) {
        var look = by.getLookAngle();
        boolean left = left(ship, look);
        var target = target(ship, left, look);
        return target == null ? fire(by, ship, left, null, look) : fire(by, ship, left, target, look);
    }

    /** The nearest ship within what the guns of that side reach, rather one that is where {@code look} goes. */
    @Nullable
    static Ship target(Ship ship, boolean left, Vec3 look) {
        Ship best = null;
        double least = Double.MAX_VALUE;
        for (var other : Ships.all(ship.level())) {
            if (other == ship || !other.solid() || other.sinking() >= 0 || !(ship.pirate() ^ other.pirate()) && !(other.hull() != null && other.hull().owner != null && ship.level().getServer().isPvpAllowed() && !ship.pirate())) continue;
            var way = ship.toLocal(other.position());
            double far = way.horizontalDistance();
            if (far > REACH || left != way.x > 0 || Math.abs(Math.toDegrees(Math.atan2(way.z, Math.abs(way.x)))) > ARC + 200 / Math.max(10, far)) continue;
            var there = other.position().subtract(ship.position()).normalize();
            double score = far * (2 - there.dot(new Vec3(look.x, 0, look.z).normalize()));
            if (score < least) {
                least = score;
                best = other;
            }
        }
        return best;
    }

    static boolean fire(LivingEntity by, Ship ship, boolean left, @Nullable Ship target, Vec3 look) {
        if (!ship.ready(left) || !(ship.level() instanceof ServerLevel level) || ship.hull() == null) return false;
        ship.unload(left, by.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(SeaThings.TRICORNE.get()) && !ship.pirate() ? Ship.LOADS * 3 / 5 : Ship.LOADS);
        var random = level.random;
        for (var gun : ship.shape().plan.guns()) {
            if (gun.left() != left) continue;
            var mouth = ship.toWorld(new Vec3(gun.at().getX() + (left ? 1.3 : -1.3), gun.at().getY() + 0.6, gun.at().getZ()));
            Vec3 way;
            if (target != null) {
                // Somewhere on its side, where it will be by then.
                var plan = target.shape().plan;
                var spot = target.toWorld(new Vec3(0, plan.deck() * 0.5 + random.nextDouble() * 1.5, (random.nextDouble() - 0.5) * plan.length() * 1.3));
                double time = mouth.distanceTo(spot) / Cannonball.SPEED;
                spot = spot.add(Ship.turn(new Vec3(0, 0, target.pace()), target.getYRot()).scale(time));
                time = Math.max(1, mouth.distanceTo(spot) / Cannonball.SPEED);
                way = spot.subtract(mouth).scale(1 / time).add(0, Cannonball.FALLS * (time - 1) / 2, 0);
                double off = ship.pirate() ? 0.05 : 0.02;
                way = way.add(random.nextGaussian() * off, random.nextGaussian() * off, random.nextGaussian() * off);
            } else {
                var out = Ship.turn(look, -ship.getYRot());
                double turn = Mth.clamp(Math.toDegrees(Math.atan2(out.z, Math.abs(out.x))), -ARC, ARC), up = Mth.clamp(Math.toDegrees(Math.asin(out.y)) + 5, 1, 30);
                double flat = Math.cos(Math.toRadians(up));
                way = Ship.turn(new Vec3((left ? 1 : -1) * Math.cos(Math.toRadians(turn)) * flat, Math.sin(Math.toRadians(up)), Math.sin(Math.toRadians(turn)) * flat), ship.getYRot()).scale(Cannonball.SPEED);
            }
            Cannonball.fire(level, ship, by, mouth, way, 8 + 1.5F * ship.hull().better[Hull.BATTERY]);
            var puff = way.normalize();
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, mouth.x, mouth.y, mouth.z, 0, puff.x, puff.y, puff.z, 0.12);
            level.sendParticles(ParticleTypes.POOF, mouth.x + puff.x * 0.6, mouth.y + 0.1, mouth.z + puff.z * 0.6, 9, 0.25, 0.2, 0.25, 0.05);
            level.sendParticles(ParticleTypes.FLAME, mouth.x + puff.x * 0.3, mouth.y, mouth.z + puff.z * 0.3, 5, 0.1, 0.1, 0.1, 0.04);
            level.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 3, 0.75F + random.nextFloat() * 0.2F);
        }
        return true;
    }
}
