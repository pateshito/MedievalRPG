package rpg.medievalrpg.special;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;

/** What the creatures, totems, traps and missiles of a player do to others: the kill is always the player's. */
final class Blows {
    private Blows() {}

    /** Whether something that fights by itself for {@code owner} should go for {@code target}: never for who is calm. */
    static boolean threatens(ServerPlayer owner, LivingEntity target) {
        return SkillService.enemy(owner, target) && !(target instanceof NeutralMob && ((Mob) target).getTarget() == null);
    }

    /**
     * Hurts {@code target} with {@code direct} on behalf of {@code owner}. Such blows neither wait for the moment that
     * follows another one nor make the next blow of the player wait.
     */
    static boolean strike(ServerPlayer owner, Entity direct, LivingEntity target, double damage, boolean magic, double knockback, Vec3 from) {
        if (damage <= 0) return false;
        Holder<DamageType> type = owner.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(magic ? DamageTypes.INDIRECT_MAGIC : DamageTypes.PLAYER_ATTACK);
        int before = target.invulnerableTime;
        target.invulnerableTime = 0;
        boolean hurt = target.hurt(new DamageSource(type, direct, owner), (float) damage);
        target.invulnerableTime = before;
        if (hurt && knockback > 0) {
            var away = target.position().subtract(from).multiply(1, 0, 1).normalize();
            target.knockback(knockback, -away.x, -away.z);
        }
        return hurt;
    }

    /** Hurts {@code target} with a skill of {@code owner} whose {@code power} was worked out when it was used, with all that comes with it. */
    static void strike(ServerPlayer owner, Entity direct, LivingEntity target, SkillCatalog.Effect effect, double power, Vec3 from) {
        if (target.getType().is(EntityTypeTags.UNDEAD)) power += effect.value("undead_damage");
        strike(owner, direct, target, power, effect.magical(), effect.value("knockback"), from);
        if (effect.magical()) SkillService.drain(owner, power);
        affect(effect, target);
        if (effect.value("plague") > 0) Plague.infect(owner, target, effect.value("plague"));
    }

    /** The mob effect and the fire of a skill, without its damage. */
    static void affect(SkillCatalog.Effect effect, LivingEntity target) {
        if (effect.value("fire_seconds") > 0) target.igniteForSeconds((float) effect.value("fire_seconds"));
        if (effect.target().isEmpty() || effect.value("effect_seconds") <= 0) return;
        SkillService.mobEffect(effect.target().get()).ifPresent(holder -> target.addEffect(new MobEffectInstance(holder,
                (int) Math.round(effect.value("effect_seconds") * 20), Math.max(0, (int) effect.value("effect_level") - 1), false, true)));
    }
}
