package rpg.medievalrpg.rune;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.item.Unusable;
import rpg.medievalrpg.player.training.ProfessionPerks;

import java.util.ArrayList;
import java.util.List;

/** What runes do for whoever has the thing they are engraved in. */
final class RunePowers {
    static final float FURY = 0.08F, STONE = 0.03F, HEARTH = 0.12F, THIRST = 0.06F, THIRST_MOST = 2, THUNDER_DAMAGE = 4;
    static final double THUNDER_CHANCE = 0.12, THUNDER_REACH = 4, MOUNTAIN = 0.1, HASTE = 0.2, SEAM = 0.15, OATH_HEALTH = 0.3;
    private static final int THUNDER_TARGETS = 3, OATH_INTERVAL = 2_400;
    /** The game time at which the oath of a player can be kept again; saved with the player. */
    private static final String SWORN = "medievalrpg:oath_ready";
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** While a thunder rune hurts somebody: that must not set off the runes again. */
    private static boolean striking;

    private RunePowers() {}

    private static List<Rune> working(ItemStack stack) {
        return Unusable.is(stack) ? List.of() : RuneSmith.runes(stack);
    }

    /** How many pieces of the armour {@code wearer} has on have {@code rune}. */
    private static int worn(LivingEntity wearer, Rune rune) {
        int count = 0;
        for (var slot : ARMOR) if (working(wearer.getItemBySlot(slot)).contains(rune)) count++;
        return count;
    }

    /** The runes of the weapon behind {@code source}: that in the hand for a blow, or the one that shot an arrow. */
    private static List<Rune> weapon(ServerPlayer player, DamageSource source) {
        if (striking) return List.of();
        if (source.getDirectEntity() instanceof AbstractArrow arrow) return arrow.getWeaponItem() == null ? List.of() : working(arrow.getWeaponItem());
        return source.getDirectEntity() == player && source.is(DamageTypes.PLAYER_ATTACK) ? working(rpg.medievalrpg.special.Dance.striking(player)) : List.of();
    }

    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (source.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer) && player != event.getEntity()
                && weapon(player, source).contains(Rune.FURY)) event.setAmount(event.getAmount() * (1 + FURY));
        if (!(event.getEntity() instanceof ServerPlayer wearer) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        int stone = worn(wearer, Rune.STONE), hearth = source.is(DamageTypeTags.IS_FIRE) ? worn(wearer, Rune.HEARTH) : 0;
        if (stone + hearth > 0) event.setAmount(event.getAmount() * (1 - STONE * stone) * (1 - HEARTH * hearth));
    }

    static void onDamage(LivingDamageEvent.Post event) {
        var target = event.getEntity();
        if (event.getNewDamage() <= 0) return;
        if (event.getSource().getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer) && player != target) {
            var runes = weapon(player, event.getSource());
            if (runes.contains(Rune.FROST)) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), player);
            if (runes.contains(Rune.EMBER)) target.igniteForSeconds(3);
            if (runes.contains(Rune.THIRST)) player.heal(Math.min(THIRST_MOST, event.getNewDamage() * THIRST));
            if (runes.contains(Rune.THUNDER) && player.getRandom().nextDouble() < THUNDER_CHANCE) thunder(player, target);
        }
        if (target instanceof ServerPlayer wearer && wearer.isAlive() && wearer.getHealth() < wearer.getMaxHealth() * OATH_HEALTH) keepOath(wearer);
    }

    /** A spark that jumps to the monsters around the one that was hit. */
    static void thunder(ServerPlayer player, LivingEntity target) {
        var level = player.serverLevel();
        var near = level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(THUNDER_REACH),
                other -> other instanceof Enemy && other.isAlive() && other != target);
        striking = true;
        try {
            for (var other : near.subList(0, Math.min(THUNDER_TARGETS, near.size()))) {
                other.hurt(level.damageSources().indirectMagic(player, player), THUNDER_DAMAGE);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, other.getX(), other.getY(0.6), other.getZ(), 14, 0.3, 0.5, 0.3, 0.1);
            }
        } finally {
            striking = false;
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY(0.6), target.getZ(), 14, 0.3, 0.5, 0.3, 0.1);
        level.playSound(null, target.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.35F, 1.6F);
    }

    private static void keepOath(ServerPlayer wearer) {
        long now = wearer.serverLevel().getServer().overworld().getGameTime();
        if (worn(wearer, Rune.OATH) == 0 || wearer.getPersistentData().getLong(SWORN) > now) return;
        wearer.getPersistentData().putLong(SWORN, now + OATH_INTERVAL);
        wearer.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1));
        wearer.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 0));
        wearer.level().playSound(null, wearer.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5F, 1.5F);
    }

    /** What shows as an attribute of the thing itself. */
    static void onAttributes(ItemAttributeModifierEvent event) {
        var runes = RuneSmith.runes(event.getItemStack());
        if (runes.isEmpty()) return;
        if (runes.contains(Rune.MOUNTAIN) && event.getItemStack().getItem() instanceof ArmorItem piece) {
            event.addModifier(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(id("rune_mountain." + piece.getType().getName()), MOUNTAIN,
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.bySlot(piece.getEquipmentSlot()));
        }
        if (runes.contains(Rune.HASTE)) {
            event.addModifier(Attributes.BLOCK_BREAK_SPEED, new AttributeModifier(id("rune_haste"), HASTE, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                    EquipmentSlotGroup.MAINHAND);
        }
    }

    /** More of what an ore gives, but never the ore itself, which could be mined again. */
    static void onOre(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer player) || player instanceof FakePlayer || player.isCreative() || !event.getState().is(Tags.Blocks.ORES)
                || !working(event.getTool()).contains(Rune.SEAM) || ProfessionPerks.placed(event)) return;
        var ore = event.getState().getBlock().asItem();
        var extra = new ArrayList<ItemEntity>();
        for (var drop : event.getDrops()) {
            if (drop.getItem().is(ore) || drop.getItem().is(RuneItems.RUNESTONE.get()) || player.getRandom().nextDouble() >= SEAM) continue;
            var copy = new ItemEntity(event.getLevel(), drop.getX(), drop.getY(), drop.getZ(), drop.getItem().copy());
            copy.setDefaultPickUpDelay();
            extra.add(copy);
        }
        event.getDrops().addAll(extra);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }
}
