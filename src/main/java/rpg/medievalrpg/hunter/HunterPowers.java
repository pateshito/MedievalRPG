package rpg.medievalrpg.hunter;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.robot.RobotArms;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** What hunting gear does in a fight: its improvements for anybody, its essences and their mixes only for humans. */
public final class HunterPowers {
    static final int BLAST_INTERVAL = 80, STEP_INTERVAL = 120, DODGE_INTERVAL = 160, CHEAT_INTERVAL = 12_000;
    private static final double SHARD_CHANCE = 0.25, SHARD_REACH = 6, DODGE_CHANCE = 0.15, BLAST_RADIUS = 3, SPREAD = 3, BOLT_REACH = 24;
    private static final float SHARD_DAMAGE = 3, BLAST_DAMAGE = 4;
    private static final double MASTERY = 0.1;
    /** The game time at which a human can cheat death again; kept with the player, also after dying. */
    private static final String CHEATED = "medievalrpg:cheat_death_ready";

    private enum Timer { BLAST, STEP, DODGE }

    private static final Map<ServerPlayer, EnumMap<Timer, Long>> READY = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> ASLEEP = new WeakHashMap<>();
    /** While an essence or a staff hurts somebody: that must not set off the essences again. */
    private static boolean striking;

    private HunterPowers() {}

    /** Whether what is hurting somebody right now is an essence or a hunter's staff. */
    public static boolean striking() {
        return striking;
    }

    /** Whether the armour of {@code player} climbs walls. Known on both sides. */
    public static boolean climbs(Player player) {
        return player.isAlive() && !player.isSpectator() && Hunter.loadout(player, ItemStack.EMPTY).armor().contains(Prey.SPIDER);
    }

    private static boolean ready(ServerPlayer player, Timer timer, int interval) {
        var timers = READY.computeIfAbsent(player, any -> new EnumMap<>(Timer.class));
        long now = player.level().getGameTime();
        if (timers.getOrDefault(timer, 0L) > now) return false;
        timers.put(timer, now + interval);
        return true;
    }

    // ---- damage on its way

    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        var target = event.getEntity();
        if (source.getEntity() instanceof ServerPlayer hunter && hunter != target && !(hunter instanceof FakePlayer)) {
            if (source.getDirectEntity() instanceof AbstractArrow arrow && arrow.getWeaponItem() != null && arrow.getWeaponItem().getItem() instanceof HunterGear.Bow) {
                event.setAmount(event.getAmount() + HunterGear.of(arrow.getWeaponItem()).improvements().size());
            }
            if (Hunter.is(hunter) && Prey.of(target.getType()) != null && Hunter.state(hunter).kills(Prey.of(target.getType())) >= HunterState.MASTERED) {
                event.setAmount((float) (event.getAmount() * (1 + MASTERY)));
            }
        }
        if (!(target instanceof ServerPlayer wearer) || wearer instanceof FakePlayer || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var loadout = Hunter.loadout(wearer, ItemStack.EMPTY);
        var armor = loadout.armor();
        if (armor.isEmpty()) return;
        if (armor.contains(Prey.ENDERMAN) && source.getEntity() instanceof LivingEntity attacker && attacker != wearer
                && wearer.getRandom().nextDouble() < DODGE_CHANCE && dodge(wearer, loadout)) {
            event.setCanceled(true);
            return;
        }
        if (armor.contains(Prey.SKELETON) && source.is(DamageTypeTags.IS_PROJECTILE)) event.setAmount(event.getAmount() * 0.8F);
        if (armor.contains(Prey.CREEPER) && source.is(DamageTypeTags.IS_EXPLOSION)) event.setAmount(event.getAmount() * 0.6F);
        if (armor.contains(Prey.BLAZE) && source.is(DamageTypeTags.IS_FIRE)) event.setAmount(event.getAmount() * 0.5F);
    }

    /** Vanishes to somewhere close by. Whether there was a place and it was time. */
    static boolean dodge(ServerPlayer wearer, Hunter.Loadout loadout) {
        if (READY.getOrDefault(wearer, new EnumMap<>(Timer.class)).getOrDefault(Timer.DODGE, 0L) > wearer.level().getGameTime() || wearer.isPassenger()) return false;
        var from = wearer.position();
        var random = wearer.getRandom();
        for (int attempt = 0; attempt < 12; attempt++) {
            double x = from.x + (random.nextDouble() - 0.5) * 10, z = from.z + (random.nextDouble() - 0.5) * 10;
            // Never off a cliff.
            if (Math.hypot(x - from.x, z - from.z) < 2.5 || wearer.level().noCollision(wearer, wearer.getBoundingBox().move(x - from.x, 0, z - from.z).expandTowards(0, -4, 0))
                    || !wearer.randomTeleport(x, from.y + random.nextInt(3), z, false)) continue;
            ready(wearer, Timer.DODGE, DODGE_INTERVAL);
            vanished(wearer, from, loadout.armorMixes().contains(Mix.PARTING_GIFT));
            return true;
        }
        return false;
    }

    private static void vanished(ServerPlayer player, Vec3 from, boolean gift) {
        player.resetFallDistance();
        particles(player, ParticleTypes.PORTAL, from.add(0, 1, 0), 30, 0.4);
        player.level().playSound(null, from.x, from.y, from.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.2F);
        if (gift) blast(player, from.add(0, 1, 0), null, false);
    }

    // ---- damage already done

    static void onDamage(LivingDamageEvent.Post event) {
        if (striking || event.getNewDamage() <= 0) return;
        var source = event.getSource();
        if (source.getEntity() instanceof ServerPlayer hunter && !(hunter instanceof FakePlayer) && hunter != event.getEntity()) {
            ItemStack weapon = null;
            if (source.getDirectEntity() == hunter && source.is(DamageTypes.PLAYER_ATTACK)) {
                weapon = hunter.getMainHandItem().getItem() instanceof HunterGear.Sword ? hunter.getMainHandItem() : null;
            } else if (source.getDirectEntity() instanceof AbstractArrow arrow) {
                weapon = arrow.getWeaponItem();
            }
            if (weapon != null) strike(hunter, weapon, event.getEntity(), event.getNewDamage());
        }
        if (event.getEntity() instanceof ServerPlayer wearer && source.getDirectEntity() instanceof LivingEntity attacker && attacker != wearer) {
            var mixes = Hunter.loadout(wearer, ItemStack.EMPTY).armorMixes();
            if (mixes.contains(Mix.BURNING_VENOM)) venom(wearer, attacker, true);
            if (mixes.contains(Mix.BINDING_SHARDS)) bind(wearer, attacker);
        }
    }

    /** What the essences in {@code weapon} do to {@code target}, just hurt by it. */
    static void strike(ServerPlayer hunter, ItemStack weapon, LivingEntity target, float damage) {
        var loadout = Hunter.loadout(hunter, weapon);
        var essences = loadout.weapon();
        var mixes = loadout.weaponMixes();
        if (essences.isEmpty()) return;
        if (essences.contains(Prey.ZOMBIE)) hunter.heal(Math.min(2, damage * 0.08F));
        if (essences.contains(Prey.SPIDER)) venom(hunter, target, false);
        if (essences.contains(Prey.BLAZE)) target.igniteForSeconds(4);
        if (mixes.contains(Mix.BURNING_VENOM)) {
            for (var other : enemies(hunter, target.position(), SPREAD, target)) venom(hunter, other, true);
        }
        if (essences.contains(Prey.SKELETON) && hunter.getRandom().nextDouble() < SHARD_CHANCE) shard(hunter, target, mixes.contains(Mix.BINDING_SHARDS));
        if (essences.contains(Prey.CREEPER) && ready(hunter, Timer.BLAST, BLAST_INTERVAL)) {
            blast(hunter, target.getBoundingBox().getCenter(), target, mixes.contains(Mix.LAST_WORD));
        }
        if (essences.contains(Prey.ENDERMAN) && hunter.isShiftKeyDown()) step(hunter, target, mixes.contains(Mix.PARTING_GIFT));
    }

    private static void venom(ServerPlayer hunter, LivingEntity target, boolean fire) {
        target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), hunter);
        if (fire) target.igniteForSeconds(3);
    }

    private static void bind(ServerPlayer hunter, LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 4), hunter);
    }

    /** A splinter of bone flies from {@code target} to the enemy closest to it. */
    private static void shard(ServerPlayer hunter, LivingEntity target, boolean binds) {
        var from = target.getBoundingBox().getCenter();
        enemies(hunter, from, SHARD_REACH, target).stream().filter(target::hasLineOfSight)
                .min(Comparator.comparingDouble(other -> other.distanceToSqr(target))).ifPresent(other -> {
                    trail(hunter, ParticleTypes.CRIT, from, other.getBoundingBox().getCenter());
                    hunter.level().playSound(null, other.blockPosition(), SoundEvents.SKELETON_HURT, SoundSource.PLAYERS, 0.6F, 1.6F);
                    hurt(hunter, other, SHARD_DAMAGE);
                    if (binds) bind(hunter, other);
                });
    }

    /** A blast that hurts the enemies around {@code at}, but no blocks, nor {@code spared}, who has already been hit. */
    static void blast(ServerPlayer hunter, Vec3 at, @org.jetbrains.annotations.Nullable LivingEntity spared, boolean feeds) {
        int caught = 0;
        for (var other : enemies(hunter, at, BLAST_RADIUS, spared)) {
            if (hunter.level().clip(new ClipContext(at, other.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, hunter))
                    .getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
            hurt(hunter, other, BLAST_DAMAGE);
            caught++;
        }
        if (feeds) hunter.heal(1 + Math.min(3, caught));
        particles(hunter, ParticleTypes.EXPLOSION, at, 2, 0.4);
        hunter.level().playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6F, 1.4F);
    }

    /** Appears behind {@code target}, or beside it if there is no room there. */
    static boolean step(ServerPlayer hunter, LivingEntity target, boolean gift) {
        if (hunter.isPassenger() || target.level() != hunter.level() || !target.isAlive()) return false;
        var from = hunter.position();
        double away = target.getBbWidth() / 2 + hunter.getBbWidth() / 2 + 0.6;
        for (int turn : new int[]{180, 135, 225, 90, 270}) {
            var side = Vec3.directionFromRotation(0, target.getYRot() + turn).scale(away);
            for (double up : new double[]{0, 1, -1}) {
                var to = target.position().add(side.x, up, side.z);
                var box = hunter.getBoundingBox().move(to.subtract(from));
                if (!hunter.level().noCollision(hunter, box) || hunter.level().noCollision(hunter, box.expandTowards(0, -1.2, 0))) continue;
                if (!ready(hunter, Timer.STEP, STEP_INTERVAL)) return false;
                var look = target.getBoundingBox().getCenter().subtract(to.add(0, hunter.getEyeHeight(), 0));
                float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)), pitch = (float) Math.toDegrees(-Math.atan2(look.y, look.horizontalDistance()));
                hunter.teleportTo(hunter.serverLevel(), to.x, to.y, to.z, yaw, pitch);
                vanished(hunter, from, gift);
                return true;
            }
        }
        return false;
    }

    /** Whoever wears the essence of a zombie does not die the first time. */
    static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer wearer) || wearer instanceof FakePlayer || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var loadout = Hunter.loadout(wearer, ItemStack.EMPTY);
        if (!loadout.armor().contains(Prey.ZOMBIE)) return;
        var kept = wearer.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        long now = wearer.getServer().overworld().getGameTime();
        if (kept.getLong(CHEATED) > now) return;
        kept.putLong(CHEATED, now + CHEAT_INTERVAL);
        wearer.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        event.setCanceled(true);
        wearer.setHealth(Math.min(6, wearer.getMaxHealth()));
        wearer.clearFire();
        wearer.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 3));
        wearer.displayClientMessage(Component.translatable("hunter.medievalrpg.cheated").withStyle(ChatFormatting.GOLD), true);
        particles(wearer, ParticleTypes.TOTEM_OF_UNDYING, wearer.position().add(0, 1, 0), 40, 0.5);
        wearer.level().playSound(null, wearer.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.PLAYERS, 0.6F, 1.2F);
        if (loadout.armorMixes().contains(Mix.LAST_WORD)) blast(wearer, wearer.getBoundingBox().getCenter(), null, true);
    }

    /** The bolt of a staff: straight, up to the first block. */
    static void bolt(ServerPlayer caster, ItemStack staff) {
        var eye = caster.getEyePosition();
        var end = eye.add(caster.getLookAngle().scale(BOLT_REACH));
        var wall = caster.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        end = wall.getLocation();
        var hit = ProjectileUtil.getEntityHitResult(caster.level(), caster, eye, end, new AABB(eye, end).inflate(1),
                entity -> entity instanceof LivingEntity living && entity.isPickable() && RobotArms.mayHurt(caster, living), 0.3F);
        if (hit != null) end = hit.getEntity().getBoundingBox().getCenter();
        trail(caster, ParticleTypes.ENCHANTED_HIT, eye.add(caster.getLookAngle()).add(0, -0.3, 0), end);
        if (hit == null || !(hit.getEntity() instanceof LivingEntity target)) return;
        double damage = (HunterGear.Staff.DAMAGE + HunterGear.of(staff).improvements().size() + Medievalrpg.progression().stats(caster).magicalDamage())
                * (1 + SkillService.bonus(caster, "spell_damage"));
        float before = target.getHealth() + target.getAbsorptionAmount();
        if (hurt(caster, target, (float) Math.max(0.5, damage))) strike(caster, staff, target, Math.max(0, before - target.getHealth() - target.getAbsorptionAmount()));
    }

    /** Magic in the name of {@code hunter}, which sets off no essences. */
    private static boolean hurt(ServerPlayer hunter, LivingEntity target, float damage) {
        boolean before = striking;
        striking = true;
        try {
            DamageSource source = hunter.damageSources().indirectMagic(hunter, hunter);
            boolean hurt = target.hurt(source, damage);
            if (hurt) hunter.setLastHurtMob(target);
            return hurt;
        } finally {
            striking = before;
        }
    }

    /** The enemies of {@code hunter} within {@code radius}, but not those who are minding their own business. */
    private static List<LivingEntity> enemies(ServerPlayer hunter, Vec3 at, double radius, @org.jetbrains.annotations.Nullable LivingEntity except) {
        return hunter.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius), other -> other != except
                && other.getBoundingBox().distanceToSqr(at) <= radius * radius && RobotArms.isEnemy(hunter, other)
                && !(other instanceof NeutralMob && ((Mob) other).getTarget() == null));
    }

    private static void particles(ServerPlayer player, ParticleOptions particle, Vec3 at, int count, double spread) {
        player.serverLevel().sendParticles(particle, at.x, at.y, at.z, count, spread, spread, spread, 0.05);
    }

    private static void trail(ServerPlayer player, ParticleOptions particle, Vec3 from, Vec3 to) {
        int steps = (int) Math.min(60, from.distanceTo(to) * 3);
        for (int i = 0; i <= steps; i++) {
            var at = from.lerp(to, i / (double) Math.max(1, steps));
            player.serverLevel().sendParticles(particle, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
    }

    /** Says so when the gear holds more than its owner can handle. */
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || player.tickCount % 20 != 0) return;
        int asleep = Hunter.loadout(player, player.getMainHandItem()).asleep();
        Integer before = ASLEEP.put(player, asleep);
        if (asleep > 0 && (before == null || asleep > before)) {
            player.displayClientMessage(Component.translatable("hunter.medievalrpg.asleep", asleep, Hunter.state(player).points()).withStyle(ChatFormatting.YELLOW), true);
        }
    }
}
