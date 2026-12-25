package rpg.medievalrpg.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.player.character.BreedPowers;
import rpg.medievalrpg.registry.ModComponents;

/**
 * What dragon scales are for: on an anvil, some of them leave their element for good in a weapon, that then burns, freezes,
 * poisons or strikes with lightning, or in a chestplate, that keeps that same harm from whoever wears it and gives it back.
 */
public final class DragonGear {
    static final int SCALES = 4, LEVELS = 6;
    private static final float BLOW = 4, BACK = 4;
    /** While its own harm is done, not to do it again for that. */
    private static boolean busy;

    private DragonGear() {}

    @Nullable
    public static DragonKind of(ItemStack stack) {
        return stack.isEmpty() ? null : stack.get(ModComponents.DRAGON_ELEMENT.get());
    }

    static boolean weapon(ItemStack stack) {
        return stack.is(ItemTags.WEAPON_ENCHANTABLE) || stack.is(ItemTags.BOW_ENCHANTABLE) || stack.is(ItemTags.CROSSBOW_ENCHANTABLE) || stack.is(ItemTags.TRIDENT_ENCHANTABLE) || stack.is(ItemTags.MACE_ENCHANTABLE);
    }

    static boolean takes(ItemStack stack) {
        return weapon(stack) || stack.is(ItemTags.CHEST_ARMOR);
    }

    static void onAnvil(AnvilUpdateEvent event) {
        for (var kind : DragonKind.values()) {
            if (!event.getRight().is(Dragons.scale(kind)) || event.getRight().getCount() < SCALES || !takes(event.getLeft()) || of(event.getLeft()) == kind) continue;
            var made = event.getLeft().copyWithCount(1);
            made.set(ModComponents.DRAGON_ELEMENT.get(), kind);
            event.setOutput(made);
            event.setMaterialCost(SCALES);
            event.setCost(LEVELS);
        }
    }

    static void onRepair(net.neoforged.neoforge.event.entity.player.AnvilRepairEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && of(event.getOutput()) != null && of(event.getLeft()) != of(event.getOutput())) Milestones.grant(player, "dragon_gear");
    }

    static void onIncoming(LivingIncomingDamageEvent event) {
        var victim = event.getEntity();
        if (victim.level().isClientSide) return;
        var worn = of(victim.getItemBySlot(EquipmentSlot.CHEST));
        var source = event.getSource();
        if (worn != null && (worn == DragonKind.FIRE && source.is(DamageTypeTags.IS_FIRE) || worn == DragonKind.ICE && source.is(DamageTypeTags.IS_FREEZING)
                || worn == DragonKind.STORM && (source.is(DamageTypeTags.IS_LIGHTNING) || source.is(DamageTypeTags.IS_FALL)))) {
            event.setCanceled(true);
            if (worn == DragonKind.FIRE) victim.clearFire();
            return;
        }
        if (busy || !(source.getEntity() instanceof LivingEntity by) || by == victim) return;
        var with = source.getWeaponItem();
        if (with != null && of(with) != null && weapon(with)) event.setAmount(event.getAmount() + BLOW);
    }

    static void onDamage(LivingDamageEvent.Post event) {
        var victim = event.getEntity();
        var source = event.getSource();
        if (busy || !(victim.level() instanceof ServerLevel level) || !(source.getEntity() instanceof LivingEntity by) || by == victim || event.getNewDamage() <= 0) return;
        busy = true;
        try {
            var with = source.getWeaponItem();
            var element = with == null || !weapon(with) ? null : of(with);
            if (element != null) {
                element.mark(victim, by, BreedPowers.firm(victim) ? 0.5F : 1);
                element.burst(level, victim.position().add(0, victim.getBbHeight() * 0.4, 0), 0.4);
                // Lightning jumps to those beside.
                if (element == DragonKind.STORM && by instanceof ServerPlayer player) {
                    int jumps = 3;
                    for (var enemy : BreedPowers.enemies(player, 12)) {
                        if (enemy == victim || enemy.distanceToSqr(victim) > 4.5 * 4.5 || jumps-- <= 0) continue;
                        BreedPowers.strike(player, enemy, BLOW);
                        for (double k = 0; k < 1; k += 0.1) {
                            var at = victim.getBoundingBox().getCenter().lerp(enemy.getBoundingBox().getCenter(), k);
                            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.02);
                        }
                    }
                    level.playSound(null, victim.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), victim.getSoundSource(), 0.35F, 1.8F);
                }
            }
            var worn = of(victim.getItemBySlot(EquipmentSlot.CHEST));
            // Only those near enough to touch it.
            if (worn != null && source.getDirectEntity() == by && by.distanceToSqr(victim) < 36 && by.isAlive()) {
                by.hurt(victim.damageSources().thorns(victim), BACK);
                worn.mark(by, victim, BreedPowers.firm(by) ? 0.5F : 1);
                worn.burst(level, by.position().add(0, by.getBbHeight() * 0.4, 0), 0.4);
            }
        } finally {
            busy = false;
        }
    }

    static void onEffect(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance() == null) return;
        var worn = of(event.getEntity().getItemBySlot(EquipmentSlot.CHEST));
        if (worn == DragonKind.VENOM && (event.getEffectInstance().is(MobEffects.POISON) || event.getEffectInstance().is(MobEffects.WITHER))
                || worn == DragonKind.ICE && event.getEffectInstance().is(MobEffects.MOVEMENT_SLOWDOWN)) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    public static void onTooltip(ItemTooltipEvent event) {
        var element = of(event.getItemStack());
        if (element == null) return;
        boolean weapon = weapon(event.getItemStack());
        event.getToolTip().add(1, Component.translatable("dragon.medievalrpg.gear." + (weapon ? "weapon." : "chest.") + element.getSerializedName()).withStyle(style -> style.withColor(element.colour)));
        event.getToolTip().add(1, Component.translatable("dragon.medievalrpg.gear").withStyle(ChatFormatting.GOLD));
    }
}
