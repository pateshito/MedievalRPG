package rpg.medievalrpg.arsenal;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.item.Unusable;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.special.Dance;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** What each sort of weapon and each metal does as it strikes. Only the blows a player gives with the hand set it off, not those that follow from them. */
public final class Fighting {
    static final double SILVER = 1.35, BACKSTAB = 2, RESTED = 1.5, CHARGE = 1.4;
    /** Ticks without striking after which the katana is ready, and those a stunned one cannot be stunned again. */
    static final int READY = 60, STEADY = 100;
    private static final double SWEEP = 0.6, REAP = 0.5, FULL = 0.9, BLOCKED = 0.4;
    static final ResourceKey<DamageType> BLEEDING = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "bleeding"));

    /** A blow of a player on its way. */
    static final class Swing {
        final LivingEntity target;
        final float strength;
        final boolean sprinting, rested;
        final long when;

        Swing(LivingEntity target, float strength, boolean sprinting, boolean rested, long when) {
            this.target = target;
            this.strength = strength;
            this.sprinting = sprinting;
            this.rested = rested;
            this.when = when;
        }

        boolean full() {
            return strength > FULL;
        }
    }

    private static final Map<Player, Swing> SWINGS = new WeakHashMap<>();
    private static final Map<Player, Long> STRUCK = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> STUNNED = new WeakHashMap<>();
    private static final Map<LivingEntity, ServerPlayer> CUT_BY = new WeakHashMap<>();
    /** While a weapon does more than its blow: that sets off nothing else. */
    private static boolean nested;
    @Nullable
    private static Boolean betterCombat;

    private Fighting() {}

    static void register() {
        var game = NeoForge.EVENT_BUS;
        game.addListener(EventPriority.LOWEST, Fighting::onAttack);
        game.addListener(Fighting::onIncoming);
        // Before what the accessories do with the same blow, that would be taken for it.
        game.addListener(EventPriority.HIGH, Fighting::onHurt);
        game.addListener(EventPriority.LOW, Fighting::onKill);
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            SWINGS.remove(event.getEntity());
            STRUCK.remove(event.getEntity());
        });
    }

    /** Better Combat gives each weapon an arc of its own, and then ours would count twice. */
    public static boolean betterCombat() {
        if (betterCombat == null) betterCombat = ModList.get().isLoaded("bettercombat");
        return betterCombat;
    }

    // ---- the blow

    private static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var hit = event.getTarget() instanceof PartEntity<?> part ? part.getParent() : event.getTarget();
        if (!(hit instanceof LivingEntity target)) return;
        long now = player.level().getGameTime();
        Long last = STRUCK.get(player);
        SWINGS.put(player, new Swing(target, player.getAttackStrengthScale(0.5F), player.isSprinting(), last == null || now - last >= READY, now));
    }

    /** The weapon a player hits with, also from afar; empty for anything else. */
    static ItemStack weapon(DamageSource source) {
        if (source.getDirectEntity() instanceof AbstractArrow arrow) {
            var weapon = arrow.getWeaponItem();
            return weapon == null ? ItemStack.EMPTY : weapon;
        }
        if (source.getEntity() == null || source.getEntity() != source.getDirectEntity() || !source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK)) return ItemStack.EMPTY;
        var weapon = source.getEntity() instanceof Player player ? Dance.striking(player) : source.getEntity() instanceof LivingEntity holder ? holder.getMainHandItem() : ItemStack.EMPTY;
        return Unusable.is(weapon) ? ItemStack.EMPTY : weapon;
    }

    @Nullable
    private static Swing swing(DamageSource source, LivingEntity target) {
        if (nested || SkillService.striking() || !(source.getEntity() instanceof ServerPlayer player) || source.getDirectEntity() != player || !source.is(DamageTypes.PLAYER_ATTACK)) return null;
        var swing = SWINGS.get(player);
        return swing != null && swing.target == target && swing.when == player.level().getGameTime() ? swing : null;
    }

    /** The special blow of a weapon of two hands asks for both. */
    private static boolean free(Player player, Kind kind) {
        return !kind.twoHanded || player.getOffhandItem().isEmpty();
    }

    private static void onIncoming(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        var target = event.getEntity();
        if (source.getDirectEntity() instanceof Mob mob && source.getEntity() == mob && mob.hasEffect(Arsenal.STUNNED) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
            return;
        }
        var weapon = weapon(source);
        if (Make.of(weapon) == Make.SILVER && target.getType().is(EntityTypeTags.UNDEAD)) event.setAmount((float) (event.getAmount() * SILVER));
        if (!nested && source.getEntity() instanceof ServerPlayer player && Armed.relic(weapon) != null && (swing(source, target) != null || source.getDirectEntity() instanceof AbstractArrow)) {
            var relic = Armed.relic(weapon);
            event.setAmount((float) ((event.getAmount() + RelicPowers.more(relic, weapon)) * RelicPowers.times(player, relic, target)));
        }
        var swing = swing(source, target);
        var kind = Armed.kind(weapon);
        if (swing != null && kind != null) {
            var player = (ServerPlayer) source.getEntity();
            double times = !free(player, kind) ? 1 : switch (kind) {
                case DAGGER -> behind(player, target) ? BACKSTAB : 1;
                case KATANA -> swing.rested && swing.full() ? RESTED : 1;
                case SPEAR -> player.isPassenger() || target.isPassenger() || target.isVehicle() ? CHARGE : 1;
                default -> 1;
            };
            if (times > 1) {
                event.setAmount((float) (event.getAmount() * times));
                particles(player, ParticleTypes.CRIT, target.getBoundingBox().getCenter(), 14, 0.3);
                sound(target, SoundEvents.PLAYER_ATTACK_CRIT, 0.8F, kind == Kind.DAGGER ? 1.5F : 1.2F);
            }
            if (kind == Kind.RAPIER) event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> reduction * 0.5F);
        }
        if (target instanceof ServerPlayer holder) parry(event, holder, source);
    }

    /** The staff stops more than half of what comes from the front. */
    private static void parry(LivingIncomingDamageEvent event, ServerPlayer holder, DamageSource source) {
        if (!holder.isUsingItem() || Armed.kind(holder.getUseItem()) != Kind.QUARTERSTAFF || Unusable.is(holder.getUseItem()) || source.is(DamageTypeTags.BYPASSES_SHIELD) || source.getSourcePosition() == null) return;
        var from = source.getSourcePosition().subtract(holder.position()).multiply(1, 0, 1).normalize();
        if (from.dot(Vec3.directionFromRotation(0, holder.getYHeadRot())) <= 0) return;
        event.setAmount((float) (event.getAmount() * BLOCKED));
        holder.getUseItem().hurtAndBreak(1, holder, LivingEntity.getSlotForHand(holder.getUsedItemHand()));
        sound(holder, SoundEvents.SHIELD_BLOCK, 0.7F, 1.4F);
    }

    static boolean behind(LivingEntity attacker, LivingEntity target) {
        var way = target.position().subtract(attacker.position()).multiply(1, 0, 1).normalize();
        return way.dot(Vec3.directionFromRotation(0, target.getYHeadRot())) > 0.45;
    }

    private static void onHurt(LivingDamageEvent.Post event) {
        var source = event.getSource();
        var target = event.getEntity();
        if (target instanceof ServerPlayer holder && !nested && event.getNewDamage() > 0) RelicPowers.wounded(holder, source);
        if (nested || !(source.getEntity() instanceof ServerPlayer player) || player == target) return;
        var weapon = weapon(source);
        var relic = Armed.relic(weapon);
        if (source.getDirectEntity() instanceof AbstractArrow arrow) {
            if (relic != null && !(arrow instanceof Thrown)) RelicPowers.shot(player, relic, target, event.getNewDamage());
            return;
        }
        var swing = swing(source, target);
        if (swing == null) return;
        SWINGS.remove(player);
        STRUCK.put(player, player.level().getGameTime());
        var kind = Armed.kind(weapon);
        if (kind == null || player instanceof FakePlayer) return;
        nested = true;
        try {
            if (free(player, kind)) special(player, kind, target, swing);
            if (relic != null) RelicPowers.landed(player, relic, target, swing, event.getNewDamage());
        } finally {
            nested = false;
        }
    }

    private static void special(ServerPlayer player, Kind kind, LivingEntity target, Swing swing) {
        switch (kind) {
            case SCIMITAR -> bleed(player, target, 100, 1);
            case BATTLEAXE -> {
                var had = target.getEffect(Arsenal.CRACKED);
                affect(player, target, Arsenal.CRACKED, 120, had == null ? 0 : Math.min(2, had.getAmplifier() + 1));
            }
            case WARHAMMER -> {
                if (swing.full()) stun(player, target, 20);
            }
            case HALBERD -> dismount(target);
            default -> {}
        }
        if (!kind.wide() || betterCombat() || !swing.full()) return;
        // An arc in front of whoever strikes; the scythe goes all the way round.
        double reach = player.entityInteractionRange() + 0.5, damage = blow(player) * (kind == Kind.SCYTHE ? REAP : SWEEP);
        var look = Vec3.directionFromRotation(0, player.getYRot());
        for (var other : enemies(player, player.position(), reach + 0.5)) {
            var way = other.position().subtract(player.position()).multiply(1, 0, 1);
            if (other == target || kind != Kind.SCYTHE && way.normalize().dot(look) < 0.35 || !player.hasLineOfSight(other)) continue;
            strike(player, other, damage, 0.3);
            if (kind == Kind.HALBERD) dismount(other);
        }
        player.sweepAttack();
        sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9F, kind == Kind.SCYTHE ? 0.8F : 0.6F);
    }

    /** What a full blow of the hand is worth. */
    static double blow(ServerPlayer player) {
        return player.getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    private static void onKill(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player) || player == event.getEntity()) return;
        CUT_BY.remove(event.getEntity());
        var relic = Armed.relic(weapon(event.getSource()));
        if (relic == null || player instanceof FakePlayer) return;
        boolean before = nested;
        nested = true;
        try {
            RelicPowers.killed(player, relic, event.getEntity(), weapon(event.getSource()));
        } finally {
            nested = before;
        }
    }

    // ---- what follows from a blow

    /** Whether something that goes beyond the one struck may reach {@code target}: never who is calm. */
    static boolean enemy(ServerPlayer player, LivingEntity target) {
        return SkillService.enemy(player, target) && !(target instanceof NeutralMob && ((Mob) target).getTarget() == null);
    }

    static List<LivingEntity> enemies(ServerPlayer player, Vec3 at, double radius) {
        return player.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius), target -> target.isAlive() && target.distanceToSqr(at) <= radius * radius && enemy(player, target));
    }

    /** Hurts somebody on behalf of the player, also right after a blow, without setting anything else off. */
    static boolean strike(ServerPlayer player, LivingEntity target, double damage, double knockback) {
        return strike(player, target, damage, knockback, DamageTypes.PLAYER_ATTACK);
    }

    static boolean strike(ServerPlayer player, LivingEntity target, double damage, double knockback, ResourceKey<DamageType> type) {
        if (damage <= 0 || !target.isAlive()) return false;
        boolean before = nested;
        int waits = target.invulnerableTime;
        nested = true;
        try {
            target.invulnerableTime = 0;
            Holder<DamageType> holder = player.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type);
            boolean hurt = target.hurt(type == BLEEDING ? new DamageSource(holder, null, player) : new DamageSource(holder, player, player), (float) damage);
            if (hurt && knockback > 0) {
                var away = target.position().subtract(player.position()).multiply(1, 0, 1).normalize();
                target.knockback(knockback, -away.x, -away.z);
            }
            return hurt;
        } finally {
            target.invulnerableTime = waits;
            nested = before;
        }
    }

    static void affect(ServerPlayer player, LivingEntity target, Holder<MobEffect> effect, int ticks, int level) {
        target.addEffect(new MobEffectInstance(effect, ticks, level, false, true), player);
    }

    static void bleed(ServerPlayer player, LivingEntity target, int ticks, int most) {
        var had = target.getEffect(Arsenal.BLEEDING);
        CUT_BY.put(target, player);
        affect(player, target, Arsenal.BLEEDING, ticks, had == null ? 0 : Math.min(most, had.getAmplifier() + 1));
    }

    /** One drop of the wound: the kill is of whoever opened it. */
    static void drop(LivingEntity who, int level) {
        var cutter = CUT_BY.get(who);
        if (cutter != null && !cutter.hasDisconnected() && cutter.level() == who.level()) strike(cutter, who, 1 + level, 0, BLEEDING);
        else {
            int waits = who.invulnerableTime;
            who.invulnerableTime = 0;
            who.hurt(who.damageSources().source(BLEEDING), 1 + level);
            who.invulnerableTime = waits;
        }
        if (who.level() instanceof net.minecraft.server.level.ServerLevel level2) {
            level2.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), who.getX(), who.getY(0.6), who.getZ(), 6, 0.2, 0.2, 0.2, 0.05);
        }
    }

    /** The great ones cannot be stopped, nor can anybody be twice in a row. */
    static boolean stun(ServerPlayer player, LivingEntity target, int ticks) {
        long now = target.level().getGameTime();
        Long until = STUNNED.get(target);
        if (great(target) || until != null && now < until) return false;
        STUNNED.put(target, now + ticks + STEADY);
        affect(player, target, Arsenal.STUNNED, ticks, target instanceof Player ? 0 : 1);
        if (target instanceof Mob mob) mob.getNavigation().stop();
        particles(player, ParticleTypes.ENCHANTED_HIT, target.getEyePosition().add(0, 0.4, 0), 10, 0.25);
        sound(target, SoundEvents.ANVIL_LAND, 0.35F, 1.4F);
        return true;
    }

    static boolean great(LivingEntity target) {
        return target.getType().is(Tags.EntityTypes.BOSSES) || target instanceof rpg.medievalrpg.stronghold.Lord || target instanceof rpg.medievalrpg.dragon.Dragon
                || target instanceof net.minecraft.world.entity.npc.Villager villager && rpg.medievalrpg.king.King.is(villager);
    }

    private static void dismount(LivingEntity target) {
        if (great(target)) return;
        var rider = target.isPassenger() ? target : target.getFirstPassenger() instanceof LivingEntity on ? on : null;
        if (rider == null || !(rider.getVehicle() instanceof LivingEntity)) return;
        rider.stopRiding();
        rider.push(0, 0.25, 0);
        sound(rider, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
    }

    static void particles(ServerPlayer player, ParticleOptions what, Vec3 at, int count, double spread) {
        player.serverLevel().sendParticles(what, at.x, at.y, at.z, count, spread, spread, spread, 0.03);
    }

    static void sound(LivingEntity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }
}
