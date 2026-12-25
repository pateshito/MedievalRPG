package rpg.medievalrpg.stronghold;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.registry.ModItems;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** What the weapon of a lord does once every few seconds to whoever it hits, besides the wound. Only monsters around are touched. */
final class BossPowers {
    private static final int REST_TICKS = 120;
    private static final Map<Player, Long> LAST = new WeakHashMap<>();

    private BossPowers() {}

    static void strike(LivingDamageEvent.Post event) {
        var source = event.getSource();
        if (!(source.getEntity() instanceof Player player) || source.getDirectEntity() != player || event.getNewDamage() <= 0
                || !(event.getEntity().level() instanceof ServerLevel level)) return;
        var weapon = BossWeapon.of(rpg.medievalrpg.special.Dance.striking(player));
        if (weapon == null || !weapon.lord()) return;
        long now = level.getGameTime();
        if (now - LAST.getOrDefault(player, -1000L) < REST_TICKS) return;
        LAST.put(player, now);
        var victim = event.getEntity();
        switch (weapon) {
            case WORLDRENDER -> around(level, player, victim, 4, 6, ParticleTypes.CRIT, other -> other.push(0, 0.5, 0));
            case SHORTFUSE -> {
                level.sendParticles(ParticleTypes.EXPLOSION, victim.getX(), victim.getY(0.5), victim.getZ(), 3, 0.6, 0.4, 0.6, 0);
                level.playSound(null, victim.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), player.getSoundSource(), 0.8F, 1.3F);
                around(level, player, victim, 3.5, 7, ParticleTypes.FLAME, other -> {});
            }
            case ECLIPSE -> {
                victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1), player);
                victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0), player);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1));
            }
            case AVALANCHE -> around(level, player, victim, 3, 4, ParticleTypes.CLOUD, other -> other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 5), player));
            case REAPER -> {
                Renegade.trail(level, ParticleTypes.SOUL, victim.getEyePosition(), player.getEyePosition());
                player.heal(Math.min(6, event.getNewDamage() * 0.5F));
            }
            case PLAGUEFANG -> around(level, player, victim, 3, 1, ParticleTypes.ITEM_SLIME, other -> other.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 1), player));
            case STORMTIDE -> {
                var bolt = EntityType.LIGHTNING_BOLT.create(level);
                if (bolt != null) {
                    bolt.moveTo(victim.position());
                    bolt.setVisualOnly(true);
                    level.addFreshEntity(bolt);
                }
                around(level, player, victim, 2.5, 8, ParticleTypes.ELECTRIC_SPARK, other -> {});
            }
            case EMBERFALL -> around(level, player, victim, 4, 4, ParticleTypes.FLAME, other -> other.igniteForSeconds(5));
            case KINGSBANE -> {
                Renegade.trail(level, ParticleTypes.WITCH, victim.getEyePosition(), player.getEyePosition());
                around(level, player, victim, 4, 8, ParticleTypes.WITCH, other -> other.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1), player));
                player.heal(3);
            }
            case LAST_LESSON -> {
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY(0.6), victim.getZ(), 6, 1, 0.4, 1, 0);
                around(level, player, victim, 3.5, Math.max(4, event.getNewDamage() * 0.6F), ParticleTypes.CRIT, other -> {});
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120, 1));
                level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, player.getSoundSource(), 1, 1.3F);
            }
            case FAIR_SHARE -> {
                if (victim instanceof Enemy) {
                    victim.spawnAtLocation(new ItemStack(ModItems.coin(Currency.COPPER), 3 + player.getRandom().nextInt(6)));
                    if (player.getRandom().nextInt(5) == 0) victim.spawnAtLocation(ModItems.coin(Currency.SILVER));
                }
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1));
                level.playSound(null, victim.blockPosition(), SoundEvents.CHAIN_BREAK, player.getSoundSource(), 1, 1.7F);
            }
            case FIRST_HAMMER -> {
                level.playSound(null, victim.blockPosition(), SoundEvents.ANVIL_LAND, player.getSoundSource(), 0.8F, 0.7F);
                around(level, player, victim, 4, 6, ParticleTypes.LAVA, other -> {
                    other.igniteForSeconds(5);
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3), player);
                });
            }
            case FIXED_STAR -> {
                level.playSound(null, victim.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, player.getSoundSource(), 2, 0.7F);
                level.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(10), other -> other != victim && other != player && other instanceof Enemy && other.isAlive() && victim.hasLineOfSight(other))
                        .stream().sorted(java.util.Comparator.comparingDouble(victim::distanceToSqr)).limit(5).forEach(other -> {
                            Renegade.trail(level, ParticleTypes.END_ROD, victim.getEyePosition(), other.getEyePosition());
                            other.hurt(level.damageSources().indirectMagic(player, player), 9);
                        });
            }
            // Crossed out: for a while it can neither walk nor harm anybody.
            case RED_QUILL -> {
                level.playSound(null, victim.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, player.getSoundSource(), 1.6F, 0.7F);
                around(level, player, victim, 2.5, 5, ParticleTypes.SQUID_INK, other -> {
                    other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 9), player);
                    other.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 9), player);
                });
            }
            default -> {}
        }
    }

    /** Hurts the victim and the monsters by it with magic, which is no blow and so does not start this again. */
    private static void around(ServerLevel level, Player player, LivingEntity victim, double reach, float damage, ParticleOptions look, Consumer<LivingEntity> more) {
        level.sendParticles(look, victim.getX(), victim.getY() + 0.4, victim.getZ(), (int) (reach * 14), reach / 2, 0.3, reach / 2, 0.05);
        for (var other : level.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(reach), other -> other == victim || other instanceof Enemy)) {
            if (!other.isAlive() || other == player) continue;
            if (other != victim) other.hurt(level.damageSources().indirectMagic(player, player), damage);
            more.accept(other);
        }
    }

    /** Whoever dresses like the king of bombs is used to them. */
    static void soften(LivingIncomingDamageEvent event) {
        if (event.getSource().is(DamageTypeTags.IS_EXPLOSION) && LordArmor.worn(event.getEntity()) == LordKind.BOMB_KING) event.setAmount(event.getAmount() * 0.3F);
    }
}
