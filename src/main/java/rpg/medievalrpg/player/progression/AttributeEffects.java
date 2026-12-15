package rpg.medievalrpg.player.progression;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Attribute effects that Minecraft has no attribute for: RPG criticals, arrow damage, magic ward (Wisdom), armor above
 * the vanilla limit of 30 and faster natural regeneration (Vitality). Values come from {@link DerivedAttributes}.
 */
public final class AttributeEffects {
    /** Minecraft clamps total armor to this value. */
    static final double ARMOR_LIMIT = 30;
    /** Flat damage removed per hit for each armor point above {@link #ARMOR_LIMIT}. */
    static final double OVERFLOW_ARMOR_REDUCTION = 0.1;
    /** A hit reduced by flat protection still deals at least this much. */
    static final float MINIMUM_HIT = 0.5f;
    private static final int REGEN_INTERVAL = 20;
    /** Vanilla heals 1 health every 80 ticks when well fed: this is that rate per {@link #REGEN_INTERVAL}. */
    private static final float VANILLA_REGEN_PER_INTERVAL = 0.25f;
    private final ProgressionService progression;
    private final Map<ServerPlayer, Float> pendingRegen = new WeakHashMap<>();

    public AttributeEffects(ProgressionService progression) {
        this.progression = progression;
    }

    public void onIncomingDamage(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (source.getEntity() instanceof ServerPlayer attacker && !(attacker instanceof FakePlayer)
                && event.getEntity() != attacker) {
            boolean melee = source.getDirectEntity() == attacker && source.is(DamageTypes.PLAYER_ATTACK);
            boolean arrow = source.getDirectEntity() instanceof AbstractArrow;
            if (melee || arrow) {
                var stats = progression.stats(attacker);
                float amount = event.getAmount();
                if (arrow) {
                    amount = Math.max(0, amount + (float) stats.arrowDamage());
                }
                if (amount > 0 && attacker.getRandom().nextDouble() < stats.criticalChance()) {
                    amount += (float) stats.criticalDamage();
                    attacker.crit(event.getEntity());
                    attacker.level().playSound(null, event.getEntity().blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT,
                            attacker.getSoundSource(), 1, 1);
                }
                event.setAmount(amount);
            }
        }
        if (event.getEntity() instanceof ServerPlayer victim && !(victim instanceof FakePlayer)) {
            float amount = event.getAmount();
            float protection = 0;
            if (isMagic(source)) {
                protection += (float) progression.stats(victim).magicWard();
            }
            if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) {
                protection += (float) (armorOverflow(victim) * OVERFLOW_ARMOR_REDUCTION);
            }
            if (protection != 0 && amount > 0) {
                event.setAmount(reduce(amount, protection));
            }
        }
    }

    /** Applies flat {@code protection} (negative for a penalty) without taking a hit below {@link #MINIMUM_HIT}. */
    static float reduce(float amount, float protection) {
        float reduced = amount - protection;
        return protection > 0 ? Math.max(Math.min(amount, MINIMUM_HIT), reduced) : reduced;
    }

    static boolean isMagic(DamageSource source) {
        return source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.WITHER)
                || source.is(DamageTypes.WITHER_SKULL) || source.is(DamageTypes.DRAGON_BREATH)
                || source.is(DamageTypes.SONIC_BOOM);
    }

    /** Armor points above the vanilla limit, from the unclamped sum of the additive modifiers. */
    private static double armorOverflow(ServerPlayer player) {
        var armor = player.getAttribute(Attributes.ARMOR);
        if (armor == null) {
            return 0;
        }
        double raw = armor.getBaseValue();
        for (var modifier : armor.getModifiers()) {
            if (modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                raw += modifier.amount();
            }
        }
        return Math.max(0, raw - ARMOR_LIMIT);
    }

    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.tickCount % REGEN_INTERVAL != 0) {
            return;
        }
        // Same conditions as vanilla food regeneration: the bonus speeds it up and never replaces it.
        if (!player.isAlive() || !player.isHurt() || player.getFoodData().getFoodLevel() < 18
                || !player.serverLevel().getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION)) {
            pendingRegen.remove(player);
            return;
        }
        double bonus = progression.stats(player).healthRegen();
        if (bonus <= 0) {
            return;
        }
        float pending = pendingRegen.getOrDefault(player, 0f) + (float) (VANILLA_REGEN_PER_INTERVAL * bonus);
        if (pending >= 0.5f) {
            player.heal(pending);
            pending = 0;
        }
        pendingRegen.put(player, pending);
    }
}
