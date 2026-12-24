package rpg.medievalrpg.special;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.hunter.Hunter;
import rpg.medievalrpg.hunter.HunterState;
import rpg.medievalrpg.hunter.Prey;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** The prey a monster hunter has marked and the oil on their weapon. */
final class Hunt {
    /** Damage more to a marked prey, before what the hunter knows of its kind. */
    private static final double MARKED = 0.1;

    private record Oil(SkillCatalog.Effect effect, double power, long until) {}

    private static final Map<ServerPlayer, Map<LivingEntity, Long>> PREY = new WeakHashMap<>();
    private static final Map<ServerPlayer, Oil> OILS = new WeakHashMap<>();

    private Hunt() {}

    /** Marks {@code targets} instead of those marked before. */
    static void mark(ServerPlayer hunter, List<LivingEntity> targets, double seconds) {
        long until = hunter.level().getGameTime() + (long) (seconds * 20);
        var marked = new HashMap<LivingEntity, Long>();
        for (var target : targets) {
            marked.put(target, until);
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, (int) (seconds * 20), 0, false, false));
            hunter.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT, target.getX(), target.getY(1) + 0.3, target.getZ(), 12, 0.2, 0.2, 0.2, 0.1);
        }
        var before = PREY.put(hunter, marked);
        if (before != null) before.keySet().stream().filter(old -> !marked.containsKey(old)).forEach(old -> old.removeEffect(MobEffects.GLOWING));
        hunter.level().playSound(null, hunter.blockPosition(), SoundEvents.CROSSBOW_LOADING_END.value(), hunter.getSoundSource(), 1, 1.4F);
    }

    static boolean marked(ServerPlayer hunter, LivingEntity target) {
        var marked = PREY.get(hunter);
        return marked != null && marked.getOrDefault(target, 0L) > hunter.level().getGameTime();
    }

    /** One of those marked that is still alive, or null. */
    @Nullable
    static LivingEntity prey(ServerPlayer hunter) {
        var marked = PREY.get(hunter);
        if (marked == null) return null;
        marked.entrySet().removeIf(entry -> !entry.getKey().isAlive() || entry.getKey().isRemoved() || entry.getValue() <= hunter.level().getGameTime());
        return marked.isEmpty() ? null : marked.keySet().iterator().next();
    }

    /** What the hunter has learned of its kind makes the mark count for more: up to 15 %. */
    static double knowledge(ServerPlayer hunter, LivingEntity target) {
        var kind = Prey.of(target.getType());
        if (kind == null || !Hunter.is(hunter)) return 0;
        int kills = Hunter.state(hunter).kills(kind);
        return kills >= HunterState.MASTERED ? 0.15 : kills >= HunterState.UNDERSTOOD ? 0.1 : kills >= HunterState.STUDIED ? 0.05 : 0;
    }

    static double harder(ServerPlayer hunter, LivingEntity target) {
        return marked(hunter, target) ? 1 + MARKED + knowledge(hunter, target) + SkillService.bonus(hunter, "prey_damage") : 1;
    }

    static void oil(ServerPlayer hunter, SkillCatalog.Effect effect, double power) {
        double seconds = effect.value("seconds") * (1 + SkillService.bonus(hunter, "oil_time"));
        OILS.put(hunter, new Oil(effect, power, hunter.level().getGameTime() + (long) (seconds * 20)));
        hunter.serverLevel().sendParticles(ParticleTypes.WAX_ON, hunter.getX(), hunter.getY(0.4), hunter.getZ(), 8, 0.4, 0.4, 0.4, 0.1);
        hunter.level().playSound(null, hunter.blockPosition(), SoundEvents.HONEY_BLOCK_PLACE, hunter.getSoundSource(), 1, 1.2F);
    }

    /** Seconds the oil still lasts, 0 without any. */
    static int oiled(ServerPlayer hunter) {
        var oil = OILS.get(hunter);
        return oil == null ? 0 : (int) Math.max(0, (oil.until() - hunter.level().getGameTime() + 19) / 20);
    }

    /** What the oil adds to a blow of the weapon; it also leaves its poison or its fire. */
    static double oil(ServerPlayer hunter, LivingEntity target) {
        var oil = OILS.get(hunter);
        if (oil == null || oil.until() <= hunter.level().getGameTime()) return 0;
        Blows.affect(oil.effect(), target);
        return oil.power() + (target.getType().is(EntityTypeTags.UNDEAD) ? oil.effect().value("undead_damage") : 0);
    }

    static void forget(ServerPlayer hunter) {
        PREY.remove(hunter);
        OILS.remove(hunter);
    }
}
