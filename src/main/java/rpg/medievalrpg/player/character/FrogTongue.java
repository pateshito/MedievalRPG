package rpg.medievalrpg.player.character;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.networking.BreedPackets;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The tongue of the frogs: it brings what it catches, or the frog to it if it weighs too much. */
public final class FrogTongue {
    static final double REACH = 12;
    static final int COOLDOWN = 50;
    private static final int MISSED = 12;
    private static final float DAMAGE = 2;
    /** How near the middle of the view a thing on the ground must be. */
    private static final double AIM = 0.7;
    /** Who is heavier than this pulls the frog instead. */
    private static final double HEAVY_WIDTH = 1.35, HEAVY_RESISTANCE = 0.7;
    /** When each frog may use it again. */
    private static final Map<UUID, Long> READY = new HashMap<>();

    private FrogTongue() {}

    /** Shoots the tongue where {@code frog} looks; what it caught, or null. */
    public static Entity use(ServerPlayer frog) {
        if (BreedGifts.of(frog) != Breed.FROG || !frog.isAlive() || frog.isSpectator()) return null;
        long now = frog.level().getGameTime(), ready = READY.getOrDefault(frog.getUUID(), 0L);
        // Another world may have an earlier time.
        if (ready > now && ready - now <= COOLDOWN) return null;
        var caught = aim(frog);
        if (caught instanceof ItemEntity item) {
            item.setNoPickUpDelay();
            pull(item, frog.position().subtract(item.position()), 0.13);
        } else if (caught instanceof LivingEntity target) {
            if (target.hurt(frog.damageSources().playerAttack(frog), DAMAGE)) {
                // The blow that follows must not wait.
                target.invulnerableTime = 0;
                var way = target.position().subtract(frog.position());
                if (!heavy(target)) {
                    target.stopRiding();
                    pull(target, shorter(way.scale(-1)), 0.16);
                } else if (!frog.isPassenger()) {
                    pull(frog, shorter(way), 0.16);
                    frog.resetFallDistance();
                }
            } else {
                caught = null;
            }
        }
        READY.put(frog.getUUID(), now + (caught == null ? MISSED : COOLDOWN));
        var end = caught == null ? wall(frog) : caught.getBoundingBox().getCenter();
        BreedPackets.show(frog, caught, end);
        frog.level().playSound(null, frog.blockPosition(), caught == null ? SoundEvents.FROG_TONGUE : SoundEvents.FROG_EAT, frog.getSoundSource(), 1.2F, 1);
        return caught;
    }

    private static boolean heavy(LivingEntity target) {
        return target.getBbWidth() > HEAVY_WIDTH || target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= HEAVY_RESISTANCE;
    }

    /** Until they are beside each other, not one inside the other. */
    private static Vec3 shorter(Vec3 way) {
        double length = way.length();
        return length < 2 ? Vec3.ZERO : way.scale((length - 1.5) / length);
    }

    private static void pull(Entity who, Vec3 way, double strength) {
        who.setDeltaMovement(way.x * strength, Math.min(1, 0.25 + Math.max(0, way.y) * 0.13), way.z * strength);
        who.hasImpulse = true;
        who.hurtMarked = true;
    }

    /** Where the look of {@code frog} ends. */
    private static Vec3 wall(ServerPlayer frog) {
        var eye = frog.getEyePosition();
        return frog.level().clip(new ClipContext(eye, eye.add(frog.getLookAngle().scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, frog)).getLocation();
    }

    private static Entity aim(ServerPlayer frog) {
        var eye = frog.getEyePosition();
        var target = SkillService.lookTarget(frog, REACH);
        if (target != null && !(target instanceof Player || target instanceof Animal || SkillService.enemy(frog, target))) target = null;
        double nearest = target == null ? Double.MAX_VALUE : target.distanceToSqr(eye);
        Entity best = target;
        var look = frog.getLookAngle();
        double length = wall(frog).distanceTo(eye) + AIM;
        for (var item : frog.level().getEntitiesOfClass(ItemEntity.class, new AABB(eye, eye.add(look.scale(length))).inflate(AIM), item -> !item.hasPickUpDelay())) {
            var middle = item.getBoundingBox().getCenter();
            double along = middle.subtract(eye).dot(look), distance = middle.distanceToSqr(eye);
            if (along > 0 && along <= length && distance < nearest && eye.add(look.scale(along)).distanceTo(middle) <= AIM && frog.hasLineOfSight(item)) {
                best = item;
                nearest = distance;
            }
        }
        return best;
    }
}
