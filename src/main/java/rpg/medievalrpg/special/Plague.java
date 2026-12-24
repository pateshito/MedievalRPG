package rpg.medievalrpg.special;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** The plague of the alchemists: it hurts whoever has it every second and jumps to the enemies near them, a little shorter each time. */
final class Plague {
    private static final int SECOND = 20, JUMP = 40;
    private static final double REACH = 3;
    /** Sick of one alchemist at once. */
    private static final int MOST = 48;
    static final DustParticleOptions GREEN = new DustParticleOptions(new Vector3f(0.55F, 0.85F, 0.15F), 1.1F);

    private static final class Sickness {
        final ServerPlayer owner;
        final double damage;
        int left, age;

        Sickness(ServerPlayer owner, double damage, int left) {
            this.owner = owner;
            this.damage = damage;
            this.left = left;
        }
    }

    private static final Map<LivingEntity, Sickness> SICK = new HashMap<>();

    private Plague() {}

    static void infect(ServerPlayer owner, LivingEntity target, double seconds) {
        infect(owner, target, (int) Math.round(seconds * SECOND));
    }

    private static boolean infect(ServerPlayer owner, LivingEntity target, int ticks) {
        var had = SICK.get(target);
        if (had != null && had.owner == owner) {
            had.left = Math.max(had.left, ticks);
            return true;
        }
        if (had != null || SICK.values().stream().filter(sickness -> sickness.owner == owner).count() >= MOST) return false;
        double damage = (1 + 0.06 * SpecialSkills.points(owner, rpg.medievalrpg.player.progression.RpgAttribute.DEXTERITY)) * (1 + SkillService.bonus(owner, "plague_damage"));
        SICK.put(target, new Sickness(owner, damage, ticks));
        return true;
    }

    static boolean sick(LivingEntity target) {
        return SICK.containsKey(target);
    }

    static int sick(ServerPlayer owner) {
        return (int) SICK.values().stream().filter(sickness -> sickness.owner == owner).count();
    }

    /** Bursts in every sick enemy of {@code owner} within {@code range}; false if there is none. */
    static boolean burst(ServerPlayer owner, double range, double damage) {
        var struck = SICK.entrySet().stream().filter(entry -> entry.getValue().owner == owner && entry.getKey().level() == owner.level() && entry.getKey().distanceToSqr(owner) <= range * range)
                .map(Map.Entry::getKey).toList();
        for (var target : struck) {
            Blows.strike(owner, owner, target, damage * (1 + SkillService.bonus(owner, "plague_damage")), true, 0, owner.position());
            owner.serverLevel().sendParticles(ParticleTypes.ITEM_SLIME, target.getX(), target.getY(0.6), target.getZ(), 20, 0.3, 0.4, 0.3, 0.1);
            target.level().playSound(null, target.blockPosition(), SoundEvents.SLIME_BLOCK_BREAK, SoundSource.PLAYERS, 1, 0.7F);
        }
        return !struck.isEmpty();
    }

    static void tick() {
        if (SICK.isEmpty()) return;
        var caught = new HashMap<LivingEntity, Sickness>();
        for (Iterator<Map.Entry<LivingEntity, Sickness>> all = SICK.entrySet().iterator(); all.hasNext(); ) {
            var entry = all.next();
            var target = entry.getKey();
            var sickness = entry.getValue();
            var owner = sickness.owner;
            if (!target.isAlive() || target.isRemoved() || owner.isRemoved() || --sickness.left < 0) {
                all.remove();
                continue;
            }
            sickness.age++;
            var level = owner.serverLevel();
            if (target.level() != level) continue;
            if (sickness.age % 5 == 0) level.sendParticles(GREEN, target.getX(), target.getY(0.6), target.getZ(), 2, target.getBbWidth() / 3, target.getBbHeight() / 4, target.getBbWidth() / 3, 0);
            if (sickness.age % SECOND == 0) Blows.strike(owner, owner, target, sickness.damage, true, 0, target.position());
            double spread = 1 + SkillService.bonus(owner, "plague_spread");
            if (sickness.left > SECOND && sickness.age % (int) (JUMP / spread) == 0) {
                double reach = REACH * spread;
                for (var other : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(reach),
                        near -> near != target && near.distanceToSqr(target) <= reach * reach && Blows.threatens(owner, near) && !SICK.containsKey(near))) {
                    caught.putIfAbsent(other, new Sickness(owner, sickness.damage, sickness.left - SECOND));
                    SpecialSkills.trail(level, GREEN, target.getBoundingBox().getCenter(), other.getBoundingBox().getCenter());
                }
            }
        }
        caught.forEach((target, sickness) -> infect(sickness.owner, target, sickness.left));
    }

    static void clear() {
        SICK.clear();
    }

    /** Forgets what an alchemist that leaves spread. */
    static void forget(UUID owner) {
        SICK.values().removeIf(sickness -> sickness.owner.getUUID().equals(owner));
    }
}
