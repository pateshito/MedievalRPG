package rpg.medievalrpg.player.character;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The great leap of the rabbits: forwards, and with a kick for the first enemy they come upon, off which they bounce. */
public final class RabbitLeap {
    static final int COOLDOWN = 80;
    private static final double FORWARDS = 1.4, UPWARDS = 0.55, BOUNCE = 0.55;
    private static final float KICK = 5;
    private static final double THROW = 1.2, REACH = 0.7;
    /** The ticks before it can have landed, and the most a leap lasts. */
    private static final int RISING = 5, LONGEST = 40;
    /** When each rabbit may leap again, and when those in the air left the ground. */
    private static final Map<UUID, Long> READY = new HashMap<>(), LEAPING = new HashMap<>();

    private RabbitLeap() {}

    /** Whether {@code rabbit} leapt where it looks. */
    public static boolean use(ServerPlayer rabbit) {
        if (BreedGifts.of(rabbit) != Breed.RABBIT || !rabbit.isAlive() || rabbit.isSpectator() || rabbit.isPassenger() || !rabbit.onGround()) return false;
        long now = rabbit.level().getGameTime(), ready = READY.getOrDefault(rabbit.getUUID(), 0L);
        // Another world may have an earlier time.
        if (ready > now && ready - now <= COOLDOWN) return false;
        READY.put(rabbit.getUUID(), now + COOLDOWN);
        LEAPING.put(rabbit.getUUID(), now);
        push(rabbit, ahead(rabbit).scale(FORWARDS), UPWARDS);
        rabbit.serverLevel().sendParticles(ParticleTypes.CLOUD, rabbit.getX(), rabbit.getY(), rabbit.getZ(), 12, 0.3, 0.05, 0.3, 0.05);
        rabbit.level().playSound(null, rabbit.blockPosition(), SoundEvents.RABBIT_JUMP, rabbit.getSoundSource(), 1.5F, 0.8F);
        return true;
    }

    private static Vec3 ahead(ServerPlayer rabbit) {
        return Vec3.directionFromRotation(0, rabbit.getYRot());
    }

    private static void push(ServerPlayer rabbit, Vec3 way, double up) {
        rabbit.setDeltaMovement(way.x, up, way.z);
        rabbit.hasImpulse = true;
        rabbit.hurtMarked = true;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (LEAPING.isEmpty() || !(event.getEntity() instanceof ServerPlayer rabbit)) return;
        Long since = LEAPING.get(rabbit.getUUID());
        if (since == null) return;
        long age = rabbit.level().getGameTime() - since;
        if (age < 0 || age > LONGEST || !rabbit.isAlive() || age > RISING && rabbit.onGround()) {
            LEAPING.remove(rabbit.getUUID());
            return;
        }
        var body = rabbit.getBoundingBox().inflate(REACH);
        for (var enemy : SkillService.enemiesAround(rabbit, 5)) {
            if (!enemy.getBoundingBox().intersects(body) || calm(enemy)) continue;
            LEAPING.remove(rabbit.getUUID());
            kick(rabbit, enemy);
            return;
        }
    }

    private static boolean calm(LivingEntity enemy) {
        return enemy instanceof NeutralMob && ((Mob) enemy).getTarget() == null;
    }

    private static void kick(ServerPlayer rabbit, LivingEntity enemy) {
        if (!enemy.hurt(rabbit.damageSources().playerAttack(rabbit), KICK)) return;
        // The blow that follows must not wait.
        enemy.invulnerableTime = 0;
        var way = ahead(rabbit);
        enemy.knockback(THROW, -way.x, -way.z);
        push(rabbit, way.scale(-0.25), BOUNCE);
        rabbit.resetFallDistance();
        rabbit.serverLevel().sendParticles(ParticleTypes.CRIT, enemy.getX(), enemy.getY(0.7), enemy.getZ(), 16, 0.3, 0.3, 0.3, 0.2);
        rabbit.level().playSound(null, enemy.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, rabbit.getSoundSource(), 1.2F, 0.9F);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LEAPING.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player) BreedPowers.onLogout(player);
    }
}
