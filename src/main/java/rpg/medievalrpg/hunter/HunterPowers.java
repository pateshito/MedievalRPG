package rpg.medievalrpg.hunter;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.robot.RobotArms;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** What hunting gear does in a fight: its improvements for anybody, its essences and their mixes only for humans. */
public final class HunterPowers {
    static final int BLAST_INTERVAL = 80, STEP_INTERVAL = 120, DODGE_INTERVAL = 160, CHEAT_INTERVAL = 12_000, HEAVY_INTERVAL = 120, RAY_INTERVAL = 60;
    private static final double SHARD_CHANCE = 0.25, SHARD_REACH = 6, DODGE_CHANCE = 0.15, BLAST_RADIUS = 3, SPREAD = 3, BOLT_REACH = 24;
    private static final float SHARD_DAMAGE = 3, BLAST_DAMAGE = 4;
    private static final double MASTERY = 0.1, QUAKE = 3.5;
    private static final float SPINES = 2, RAY_DAMAGE = 4;
    /** The essences of the bosses. */
    static final int SKULL_INTERVAL = 100, BREATH_INTERVAL = 160, GUST_INTERVAL = 200;
    private static final float EXECUTION = 0.35F, SKULL_DAMAGE = 6, BREATH_DAMAGE = 2;
    private static final double SKULL_RADIUS = 3.5, BREATH_RADIUS = 2.5, GUST_RADIUS = 5;
    private static final int BREATH_LASTS = 80;
    /** A cloud of breath where a blow landed, or over {@code follows}. */
    private record Breath(Vec3 at, @Nullable LivingEntity follows, long until) {}

    private static final Map<ServerPlayer, List<Breath>> BREATHS = new WeakHashMap<>();
    /** Blows in a row that count, and ticks unhurt before the wounds of a troll begin to close. */
    private static final int STREAK = 5, REST = 100;
    /** The game time at which a human can cheat death again; kept with the player, also after dying. */
    private static final String CHEATED = "medievalrpg:cheat_death_ready";

    private enum Timer { BLAST, STEP, DODGE, HEAVY, RAY, SKULL, BREATH, GUST }

    private static final Map<ServerPlayer, EnumMap<Timer, Long>> READY = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> ASLEEP = new WeakHashMap<>();
    /** Blows in a row on the same enemy, for the essence of a slime. */
    private record Streak(int target, int blows, long until) {}
    /** A ray on its way to {@code target}, that lands at {@code at}. */
    private record Ray(LivingEntity target, long at, boolean jumps) {}

    private static final Map<ServerPlayer, Streak> STREAKS = new WeakHashMap<>();
    private static final Map<ServerPlayer, List<Ray>> RAYS = new WeakHashMap<>();
    /** Until when the blow after a teleport hits harder. */
    private static final Map<ServerPlayer, Long> DIVING = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> LAST_HURT = new WeakHashMap<>();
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
            var weapon = striking ? null : weapon(hunter, source);
            if (weapon != null) event.setAmount(event.getAmount() * harder(hunter, weapon, target));
            var known = Hunter.is(hunter) ? Prey.of(target.getType()) : null;
            if (known != null && Hunter.state(hunter).kills(known) >= known.mastered()) {
                event.setAmount((float) (event.getAmount() * (1 + MASTERY)));
            }
        }
        if (!(target instanceof ServerPlayer wearer) || wearer instanceof FakePlayer || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var loadout = Hunter.loadout(wearer, ItemStack.EMPTY);
        var armor = loadout.armor();
        if (armor.isEmpty()) return;
        if (armor.contains(Prey.PHANTOM) && source.is(DamageTypeTags.IS_FALL)) {
            event.setCanceled(true);
            return;
        }
        if (armor.contains(Prey.ENDERMAN) && source.getEntity() instanceof LivingEntity attacker && attacker != wearer
                && wearer.getRandom().nextDouble() < DODGE_CHANCE && dodge(wearer, loadout)) {
            event.setCanceled(true);
            return;
        }
        if (armor.contains(Prey.WITHER) && source.is(DamageTypeTags.IS_PROJECTILE) && wearer.getHealth() < wearer.getMaxHealth() / 2) {
            particles(wearer, ParticleTypes.SMOKE, wearer.position().add(0, 1, 0), 10, 0.4);
            event.setCanceled(true);
            return;
        }
        if (armor.contains(Prey.LORD)) event.setAmount(event.getAmount() * 0.85F);
        if (armor.contains(Prey.SKELETON) && source.is(DamageTypeTags.IS_PROJECTILE)) event.setAmount(event.getAmount() * 0.8F);
        if (armor.contains(Prey.CREEPER) && source.is(DamageTypeTags.IS_EXPLOSION)) event.setAmount(event.getAmount() * 0.6F);
        if (armor.contains(Prey.BLAZE) && source.is(DamageTypeTags.IS_FIRE)) event.setAmount(event.getAmount() * 0.5F);
        if (armor.contains(Prey.WITCH) && source.is(Tags.DamageTypes.IS_MAGIC)) event.setAmount(event.getAmount() * 0.6F);
    }

    /** The hunting weapon behind {@code source}, or null if it was something else. A staff strikes by itself. */
    @Nullable
    private static ItemStack weapon(ServerPlayer hunter, DamageSource source) {
        if (source.getDirectEntity() == hunter && source.is(DamageTypes.PLAYER_ATTACK)) {
            var held = rpg.medievalrpg.special.Dance.striking(hunter);
            return held.getItem() instanceof HunterGear.Sword ? held : null;
        }
        return source.getDirectEntity() instanceof AbstractArrow arrow && arrow.getWeaponItem() != null
                && arrow.getWeaponItem().getItem() instanceof HunterGear.Bow ? arrow.getWeaponItem() : null;
    }

    /** How many times harder {@code weapon} hits {@code target} because of its essences. */
    static float harder(ServerPlayer hunter, ItemStack weapon, LivingEntity target) {
        var loadout = Hunter.loadout(hunter, weapon);
        var essences = loadout.weapon();
        if (essences.isEmpty()) return 1;
        long now = hunter.level().getGameTime();
        float more = 1;
        // A blow that will not get through, so soon after another, must not spend anything.
        boolean lands = target.invulnerableTime <= 10;
        if (lands && essences.contains(Prey.TROLL) && ready(hunter, Timer.HEAVY, HEAVY_INTERVAL)) more += 0.5F;
        if (essences.contains(Prey.PHANTOM) && !hunter.onGround() && !hunter.isPassenger() && !hunter.isInWater() && !hunter.onClimbable()) more += 0.3F;
        if (essences.contains(Prey.SLIME)) {
            var streak = STREAKS.get(hunter);
            if (streak != null && streak.target() == target.getId() && streak.until() >= now) more += 0.06F * Math.min(STREAK, streak.blows());
        }
        if (essences.contains(Prey.LORD) && target.getHealth() < target.getMaxHealth() * 0.4F) more += EXECUTION;
        if (loadout.weaponMixes().contains(Mix.TAR) && target.isOnFire()) more += 0.25F;
        if (lands && loadout.weaponMixes().contains(Mix.DIVE)) {
            Long until = DIVING.remove(hunter);
            if (until != null && until >= now) more += 0.5F;
        }
        return more;
    }

    /** Poison and wither do nothing to whoever wears the essence of a wither skeleton. */
    static void onEffect(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof ServerPlayer wearer && event.getEffectInstance() != null
                && (event.getEffectInstance().is(MobEffects.POISON) || event.getEffectInstance().is(MobEffects.WITHER))
                && Hunter.loadout(wearer, ItemStack.EMPTY).armor().contains(Prey.WITHER_SKELETON)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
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
            if (loadout.armorMixes().contains(Mix.DIVE)) {
                wearer.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, false, false, true));
                wearer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, false, true));
            }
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
        if (event.getNewDamage() <= 0) return;
        if (event.getEntity() instanceof ServerPlayer hurt) LAST_HURT.put(hurt, hurt.level().getGameTime());
        if (striking) return;
        var source = event.getSource();
        if (source.getEntity() instanceof ServerPlayer hunter && !(hunter instanceof FakePlayer) && hunter != event.getEntity()) {
            var weapon = weapon(hunter, source);
            if (weapon != null) strike(hunter, weapon, event.getEntity(), event.getNewDamage());
        }
        if (event.getEntity() instanceof ServerPlayer wearer && source.getDirectEntity() instanceof LivingEntity attacker && attacker != wearer) {
            answer(wearer, attacker);
        }
    }

    /** What the armour of {@code wearer} does to {@code attacker}, who has just hit it up close. */
    static void answer(ServerPlayer wearer, LivingEntity attacker) {
        var loadout = Hunter.loadout(wearer, ItemStack.EMPTY);
        var armor = loadout.armor();
        var mixes = loadout.armorMixes();
        if (armor.isEmpty()) return;
        if (armor.contains(Prey.DRAGON) && ready(wearer, Timer.GUST, GUST_INTERVAL)) gust(wearer, mixes.contains(Mix.STORM_WINGS));
        if (mixes.contains(Mix.BLACK_STAR)) attacker.igniteForSeconds(5);
        if (mixes.contains(Mix.TERROR)) attacker.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1), wearer);
        if (mixes.contains(Mix.BURNING_VENOM)) venom(wearer, attacker, true);
        if (mixes.contains(Mix.BINDING_SHARDS)) bind(wearer, attacker, 40);
        if (mixes.contains(Mix.PLAGUE)) {
            attacker.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 0), wearer);
            attacker.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0), wearer);
        }
        if (armor.contains(Prey.GUARDIAN)) {
            hurt(wearer, attacker, SPINES);
            if (mixes.contains(Mix.ABYSSAL_STORM)) for (var other : enemies(wearer, wearer.position(), SPREAD, attacker)) hurt(wearer, other, SPINES);
            wearer.level().playSound(null, wearer.blockPosition(), SoundEvents.THORNS_HIT, SoundSource.PLAYERS, 0.4F, 1);
        }
        if (armor.contains(Prey.SLIME)) {
            shove(wearer.position(), attacker, mixes.contains(Mix.AVALANCHE) ? 2 : 1);
            particles(wearer, ParticleTypes.ITEM_SLIME, wearer.position().add(0, 1, 0), 10, 0.4);
            wearer.level().playSound(null, wearer.blockPosition(), SoundEvents.SLIME_BLOCK_FALL, SoundSource.PLAYERS, 0.7F, 1);
            if (mixes.contains(Mix.TAR)) attacker.igniteForSeconds(4);
            if (mixes.contains(Mix.AVALANCHE)) bind(wearer, attacker, 30);
        }
    }

    /** The wings of a dragon open: everybody around is thrown back, and with {@code lifts} its owner is taken up into the air. */
    private static void gust(ServerPlayer wearer, boolean lifts) {
        for (var other : enemies(wearer, wearer.position(), GUST_RADIUS, null)) shove(wearer.position(), other, 1.6);
        particles(wearer, ParticleTypes.CLOUD, wearer.position().add(0, 0.6, 0), 40, 1);
        wearer.level().playSound(null, wearer.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1, 1);
        if (!lifts || wearer.isPassenger()) return;
        wearer.setDeltaMovement(wearer.getDeltaMovement().x, 0.9, wearer.getDeltaMovement().z);
        wearer.hurtMarked = true;
        wearer.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, false, false, true));
    }

    /** A black skull bursts on {@code target}; with {@code burns} it sets fire to whoever it reaches. */
    private static void skull(ServerPlayer hunter, LivingEntity target, boolean burns) {
        var at = target.getBoundingBox().getCenter();
        trail(hunter, ParticleTypes.SMOKE, hunter.getEyePosition().add(0, -0.3, 0), at);
        for (var other : enemies(hunter, at, SKULL_RADIUS, null)) {
            hurt(hunter, other, SKULL_DAMAGE);
            other.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1), hunter);
            if (burns) other.igniteForSeconds(5);
        }
        particles(hunter, ParticleTypes.EXPLOSION, at, 3, 0.6);
        particles(hunter, ParticleTypes.SOUL_FIRE_FLAME, at, 24, 0.8);
        hunter.level().playSound(null, target.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.7F, 1.1F);
    }

    /** The clouds of breath, twice a second. */
    private static void breaths(ServerPlayer hunter) {
        var clouds = BREATHS.get(hunter);
        if (clouds == null || clouds.isEmpty()) return;
        long now = hunter.level().getGameTime();
        clouds.removeIf(cloud -> cloud.until() <= now || cloud.until() - now > BREATH_LASTS);
        for (var cloud : clouds) {
            var at = cloud.follows() != null && cloud.follows().isAlive() && cloud.follows().level() == hunter.level() ? cloud.follows().position() : cloud.at();
            hunter.serverLevel().sendParticles(ParticleTypes.DRAGON_BREATH, at.x, at.y + 0.2, at.z, 14, BREATH_RADIUS / 2, 0.1, BREATH_RADIUS / 2, 0.01);
            if (hunter.tickCount % 10 == 0) for (var other : enemies(hunter, at, BREATH_RADIUS, null)) hurt(hunter, other, BREATH_DAMAGE);
        }
    }

    private static void shove(Vec3 from, LivingEntity target, double strength) {
        target.knockback(strength, from.x - target.getX(), from.z - target.getZ());
        target.hurtMarked = true;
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
        if (essences.contains(Prey.WITHER_SKELETON)) target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 0), hunter);
        if (essences.contains(Prey.WITCH)) {
            target.addEffect(new MobEffectInstance(hunter.getRandom().nextBoolean() ? MobEffects.WEAKNESS : MobEffects.MOVEMENT_SLOWDOWN, 80, 0), hunter);
        }
        long now = hunter.level().getGameTime();
        if (essences.contains(Prey.SLIME)) {
            var streak = STREAKS.get(hunter);
            boolean same = streak != null && streak.target() == target.getId() && streak.until() >= now;
            STREAKS.put(hunter, new Streak(target.getId(), same ? streak.blows() + 1 : 1, now + 100));
        }
        // The heavy blow was spent when its damage was worked out, in this same tick.
        if (essences.contains(Prey.TROLL) && READY.containsKey(hunter) && READY.get(hunter).getOrDefault(Timer.HEAVY, 0L) == now + HEAVY_INTERVAL) {
            heavy(hunter, target, mixes);
        }
        if (essences.contains(Prey.GUARDIAN) && ready(hunter, Timer.RAY, RAY_INTERVAL)) {
            RAYS.computeIfAbsent(hunter, any -> new ArrayList<>()).add(new Ray(target, now + 20, mixes.contains(Mix.ABYSSAL_STORM)));
            hunter.level().playSound(null, target.blockPosition(), SoundEvents.GUARDIAN_ATTACK, SoundSource.PLAYERS, 0.5F, 1.8F);
        }
        if (essences.contains(Prey.WITHER) && ready(hunter, Timer.SKULL, SKULL_INTERVAL)) skull(hunter, target, mixes.contains(Mix.BLACK_STAR));
        if (essences.contains(Prey.DRAGON) && ready(hunter, Timer.BREATH, BREATH_INTERVAL)) {
            BREATHS.computeIfAbsent(hunter, any -> new ArrayList<>()).add(new Breath(target.position(), mixes.contains(Mix.STORM_WINGS) ? target : null, now + BREATH_LASTS));
            hunter.level().playSound(null, target.blockPosition(), SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.PLAYERS, 0.5F, 1.2F);
        }
        for (var essence : essences) {
            hunter.serverLevel().sendParticles(dust(essence), target.getX(), target.getY(0.6), target.getZ(), 4, 0.25, 0.3, 0.25, 0);
        }
        if (essences.contains(Prey.ENDERMAN) && hunter.isShiftKeyDown() && step(hunter, target, mixes.contains(Mix.PARTING_GIFT)) && mixes.contains(Mix.DIVE)) {
            DIVING.put(hunter, now + 60);
        }
    }

    private static void heavy(ServerPlayer hunter, LivingEntity target, Set<Mix> mixes) {
        shove(hunter.position(), target, 1.4);
        hunter.level().playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 0.8F, 0.9F);
        particles(hunter, ParticleTypes.CRIT, target.getBoundingBox().getCenter(), 14, 0.4);
        if (mixes.contains(Mix.COLOSSUS)) hunter.heal(3);
        if (!mixes.contains(Mix.AVALANCHE)) return;
        for (var other : enemies(hunter, target.position(), QUAKE, target)) {
            hurt(hunter, other, 3);
            shove(target.position(), other, 1);
        }
        hunter.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, target.getBlockStateOn().isAir()
                ? Blocks.DIRT.defaultBlockState() : target.getBlockStateOn()), target.getX(), target.getY() + 0.1, target.getZ(), 60, 1.6, 0.1, 1.6, 0.1);
    }

    /** The rays whose time has come. */
    private static void rays(ServerPlayer hunter) {
        var rays = RAYS.get(hunter);
        if (rays == null || rays.isEmpty()) return;
        long now = hunter.level().getGameTime();
        for (var ray : List.copyOf(rays)) {
            if (ray.at() > now) continue;
            rays.remove(ray);
            var target = ray.target();
            if (!target.isAlive() || target.level() != hunter.level() || target.distanceToSqr(hunter) > 48 * 48) continue;
            var from = hunter.getEyePosition().add(0, -0.4, 0);
            land(hunter, from, target);
            if (!ray.jumps()) continue;
            var center = target.getBoundingBox().getCenter();
            enemies(hunter, center, SHARD_REACH, target).stream().sorted(Comparator.comparingDouble(other -> other.distanceToSqr(target))).limit(2)
                    .forEach(other -> land(hunter, center, other));
        }
    }

    private static void land(ServerPlayer hunter, Vec3 from, LivingEntity target) {
        trail(hunter, dust(Prey.GUARDIAN), from, target.getBoundingBox().getCenter());
        hurt(hunter, target, RAY_DAMAGE);
    }

    /** The ailments of whoever dies to a weapon with the plague go on to the enemies around. */
    static void spread(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer hunter) || hunter instanceof FakePlayer || hunter == event.getEntity()) return;
        var weapon = event.getSource().getDirectEntity() instanceof AbstractArrow arrow ? arrow.getWeaponItem() : rpg.medievalrpg.special.Dance.striking(hunter);
        if (weapon == null) return;
        var dead = event.getEntity();
        var mixes = Hunter.loadout(hunter, weapon).weaponMixes();
        if (mixes.contains(Mix.TERROR)) {
            for (var other : enemies(hunter, dead.position(), SPREAD * 2, dead)) {
                other.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1), hunter);
                other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 1), hunter);
            }
            particles(hunter, ParticleTypes.SCULK_SOUL, dead.position().add(0, 1, 0), 16, 0.6);
        }
        if (!mixes.contains(Mix.PLAGUE)) return;
        // One blow may be enough, before the weapon has given it any.
        var ailments = new ArrayList<>(List.of(new MobEffectInstance(MobEffects.WITHER, 100, 0), new MobEffectInstance(MobEffects.WEAKNESS, 100, 0)));
        for (var effect : dead.getActiveEffects()) {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL && !effect.isInfiniteDuration()) ailments.add(effect);
        }
        for (var other : enemies(hunter, dead.position(), SPREAD + 1, dead)) {
            for (var ailment : ailments) other.addEffect(new MobEffectInstance(ailment), hunter);
            trail(hunter, dust(Prey.WITCH), dead.getBoundingBox().getCenter(), other.getBoundingBox().getCenter());
        }
    }

    private static ParticleOptions dust(Prey prey) {
        return new DustParticleOptions(Vec3.fromRGB24(prey.color()).toVector3f(), 1);
    }

    private static void venom(ServerPlayer hunter, LivingEntity target, boolean fire) {
        target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), hunter);
        if (fire) target.igniteForSeconds(3);
    }

    private static void bind(ServerPlayer hunter, LivingEntity target, int ticks) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 4), hunter);
    }

    /** A splinter of bone flies from {@code target} to the enemy closest to it. */
    private static void shard(ServerPlayer hunter, LivingEntity target, boolean binds) {
        var from = target.getBoundingBox().getCenter();
        enemies(hunter, from, SHARD_REACH, target).stream().filter(target::hasLineOfSight)
                .min(Comparator.comparingDouble(other -> other.distanceToSqr(target))).ifPresent(other -> {
                    trail(hunter, ParticleTypes.CRIT, from, other.getBoundingBox().getCenter());
                    hunter.level().playSound(null, other.blockPosition(), SoundEvents.SKELETON_HURT, SoundSource.PLAYERS, 0.6F, 1.6F);
                    hurt(hunter, other, SHARD_DAMAGE);
                    if (binds) bind(hunter, other, 40);
                });
    }

    /** A blast that hurts the enemies around {@code at}, but no blocks, nor {@code spared}, who has already been hit. */
    static void blast(ServerPlayer hunter, Vec3 at, @Nullable LivingEntity spared, boolean feeds) {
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
        kept.putLong(CHEATED, now + (loadout.armorMixes().contains(Mix.COLOSSUS) ? CHEAT_INTERVAL / 2 : CHEAT_INTERVAL));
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
        // The bolt has the colours of what the staff holds.
        var essences = HunterGear.of(staff).essences();
        var start = eye.add(caster.getLookAngle()).add(0, -0.3, 0);
        if (essences.isEmpty()) trail(caster, ParticleTypes.ENCHANTED_HIT, start, end);
        for (var essence : essences) trail(caster, dust(essence), start, end);
        if (hit == null || !(hit.getEntity() instanceof LivingEntity target)) return;
        double damage = (HunterGear.Staff.DAMAGE + HunterGear.of(staff).improvements().size() + Medievalrpg.progression().stats(caster).magicalDamage())
                * (1 + SkillService.bonus(caster, "spell_damage"));
        float before = target.getHealth() + target.getAbsorptionAmount();
        if (strikeWith(caster, target, (float) Math.max(0.5, damage * harder(caster, staff, target)))) strike(caster, staff, target, Math.max(0, before - target.getHealth() - target.getAbsorptionAmount()));
    }

    /** What an essence does on its own: it hurts even somebody hit a moment ago, and takes nothing from the next blow. */
    private static void hurt(ServerPlayer hunter, LivingEntity target, float damage) {
        int safe = target.invulnerableTime;
        target.invulnerableTime = 0;
        strikeWith(hunter, target, damage);
        target.invulnerableTime = safe;
    }

    /** Magic in the name of {@code hunter}, which sets off no essences. */
    private static boolean strikeWith(ServerPlayer hunter, LivingEntity target, float damage) {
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
    private static List<LivingEntity> enemies(ServerPlayer hunter, Vec3 at, double radius, @Nullable LivingEntity except) {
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

    /** What works little by little, and a warning when the gear holds more than its owner can handle. */
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        rays(player);
        breaths(player);
        if (player.tickCount % 20 != 0) return;
        var loadout = Hunter.loadout(player, player.getMainHandItem());
        if (loadout.armor().contains(Prey.GUARDIAN)) player.setAirSupply(player.getMaxAirSupply());
        if (loadout.armor().contains(Prey.TROLL) && player.tickCount % 40 == 0 && player.isAlive()
                && player.level().getGameTime() - LAST_HURT.getOrDefault(player, -1000L) > REST) player.heal(1);
        int asleep = loadout.asleep();
        Integer before = ASLEEP.put(player, asleep);
        if (asleep > 0 && (before == null || asleep > before)) {
            player.displayClientMessage(Component.translatable("hunter.medievalrpg.asleep", asleep, Hunter.state(player).points()).withStyle(ChatFormatting.YELLOW), true);
        }
    }
}
