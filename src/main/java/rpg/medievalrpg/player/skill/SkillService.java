package rpg.medievalrpg.player.skill;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.SkillPackets;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.player.progression.VitalsService;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.special.SpecialSkills;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Uses, equips and toggles skills (DISEÑO_PROGRESION.md, section 6). Everything is checked on the server: the skill
 * must be unlocked and of the player's class, off cooldown and affordable. Damage and healing are fixed numbers:
 * {@code base + per_point × effective points of the skill's stat}, plus the weapon's damage for some techniques.
 */
public final class SkillService {
    private static final int TICKS_PER_SECOND = 20;
    private final ProgressionService progression;
    private final VitalsService vitals;

    public SkillService(ProgressionService progression, VitalsService vitals) {
        this.progression = progression;
        this.vitals = vitals;
    }

    public static SkillCatalog catalog() {
        return SkillCatalog.get();
    }

    public static SkillState state(ServerPlayer player) {
        return player.getData(ModAttachments.SKILLS);
    }

    public static Optional<ResourceLocation> archetype(ServerPlayer player) {
        return player.getData(ModAttachments.PLAYER_PROFILE).character().map(CharacterIdentity::archetype);
    }

    /** A skill the player has unlocked and that belongs to its class. */
    private static Optional<SkillCatalog.Skill> owned(ServerPlayer player, ResourceLocation id) {
        var archetype = archetype(player).orElse(null);
        return catalog().skill(id).filter(skill -> skill.archetype().equals(archetype) && state(player).knows(id));
    }

    // ---- equipping

    public void equip(ServerPlayer player, int slot, Optional<ResourceLocation> skill) {
        if (slot < 0 || slot >= SkillState.SLOTS) return;
        if (skill.isPresent() && owned(player, skill.get()).filter(found -> found.active() && !found.ultimate()).isEmpty()) {
            synchronize(player);
            return;
        }
        player.setData(ModAttachments.SKILLS, state(player).equip(slot, skill));
        synchronize(player);
    }

    public void toggle(ServerPlayer player, ResourceLocation skill, boolean on) {
        if (owned(player, skill).filter(found -> !found.active()).isEmpty()) return;
        player.setData(ModAttachments.SKILLS, state(player).toggle(skill, on));
        applyPassives(player);
        synchronize(player);
    }

    // ---- using

    /** The ultimate skill of the player's class, if the king has taught it. */
    public static Optional<ResourceLocation> ultimate(ServerPlayer player) {
        return archetype(player).flatMap(catalog()::ultimate).map(SkillCatalog.Skill::id).filter(state(player)::knows);
    }

    /** Uses the skill in {@code slot}, or the ultimate for {@link SkillState#ULTIMATE}; returns true if it took effect. */
    public boolean use(ServerPlayer player, int slot) {
        if (!player.isAlive() || player.isSpectator()) return false;
        var chosen = slot == SkillState.ULTIMATE ? ultimate(player) : state(player).slot(slot);
        var skill = chosen.flatMap(id -> owned(player, id)).filter(SkillCatalog.Skill::active).orElse(null);
        if (skill == null) return false;
        long now = player.serverLevel().getGameTime();
        var cooldowns = player.getData(ModAttachments.SKILL_COOLDOWNS);
        long ready = cooldowns.getOrDefault(skill.id(), 0L);
        if (ready > now) {
            tell(player, Component.translatable("skill.medievalrpg.message.cooldown",
                    Component.translatable(skill.translationKey()), String.format(java.util.Locale.ROOT, "%.1f", (ready - now) / 20.0)));
            return false;
        }
        var cost = skill.cost().orElseThrow();
        double amount = cost.amount() * (1 - bonus(player, "cost"));
        if (vitals.current(player).get(cost.resource()) < amount) {
            tell(player, Component.translatable("skill.medievalrpg.message.no_" + cost.resource().name().toLowerCase(java.util.Locale.ROOT)));
            return false;
        }
        if (!perform(player, skill)) {
            if (skill.effect().type().startsWith("robot_")) return false; // The robot tells what is missing.
            var refusal = SpecialSkills.is(skill.effect().type()) ? SpecialSkills.refusal(skill.effect()) : Component.translatable("skill.medievalrpg.message.no_target");
            if (refusal != null) tell(player, refusal);
            return false;
        }
        vitals.spend(player, cost.resource(), amount);
        int duration = cooldownTicks(player, skill);
        cooldowns.put(skill.id(), now + duration);
        synchronize(player);
        rpg.medievalrpg.manual.Manual.done(player, rpg.medievalrpg.manual.FirstStep.SKILL);
        return true;
    }

    public static int cooldownTicks(ServerPlayer player, SkillCatalog.Skill skill) {
        return (int) Math.round(skill.cooldown() * TICKS_PER_SECOND * (1 - bonus(player, "cooldown"))
                * rpg.medievalrpg.npc.NpcGuilds.cooldownFactor(player));
    }

    /** Damage or healing before bonuses: base + per point × effective points, plus weapon damage if asked. */
    public double power(ServerPlayer player, SkillCatalog.Skill skill, String baseKey) {
        return power(player, skill.effect(), baseKey);
    }

    private double power(ServerPlayer player, SkillCatalog.Effect effect, String baseKey) {
        double points = effect.stat().map(stat -> progression.effectivePoints(player, stat)).orElse(0.0);
        return effect.power(baseKey, points, effect.value("weapon") > 0 ? player.getAttributeValue(Attributes.ATTACK_DAMAGE) : 0);
    }

    private double damage(ServerPlayer player, SkillCatalog.Effect effect, LivingEntity target) {
        double value = power(player, effect, "damage");
        if (target.getType().is(EntityTypeTags.UNDEAD)) value += effect.value("undead_damage");
        return value * (1 + bonus(player, effect.magical() ? "spell_damage" : "technique_damage"));
    }

    private boolean perform(ServerPlayer player, SkillCatalog.Skill skill) {
        var effect = skill.effect();
        // An ultimate takes minutes to come back: it is not wasted on an empty field.
        if (skill.ultimate() && (effect.type().equals("cleave") || effect.type().equals("nova"))
                && enemiesAround(player, effect.value("radius")).isEmpty()) return false;
        if (!perform(player, effect)) return false;
        for (var next : skill.extra()) perform(player, next);
        if (skill.ultimate()) flourish(player, Math.max(4, effect.value("radius")));
        return true;
    }

    /** Rings of light that spread from whoever uses an ultimate skill. */
    private static void flourish(ServerPlayer player, double radius) {
        var level = player.serverLevel();
        for (double r = 2; r <= radius; r += 2) {
            int points = (int) Math.min(48, r * 6);
            for (int i = 0; i < points; i++) {
                double angle = i * Math.PI * 2 / points;
                level.sendParticles(i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.FLAME, player.getX() + Math.cos(angle) * r,
                        player.getY() + 0.3, player.getZ() + Math.sin(angle) * r, 1, 0, 0.1, 0, 0.02);
            }
        }
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, player.getX(), player.getY() + 1, player.getZ(), 60, 0.5, 0.8, 0.5, 0.4);
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 1.2F, 0.9F);
    }

    private boolean perform(ServerPlayer player, SkillCatalog.Effect effect) {
        var level = player.serverLevel();
        switch (effect.type()) {
            case "strike" -> {
                var target = lookTarget(player, effect.value("range"));
                if (target == null) return false;
                hit(player, effect, target, effect.value("knockback"));
                sound(player, SoundEvents.PLAYER_ATTACK_STRONG);
                particles(level, ParticleTypes.CRIT, target.position().add(0, target.getBbHeight() / 2, 0), 12, 0.3);
            }
            case "bolt" -> {
                double range = effect.value("range");
                var eye = player.getEyePosition();
                var end = eye.add(player.getLookAngle().scale(range));
                var block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
                var target = lookTarget(player, eye.distanceTo(end));
                if (target != null) end = target.position().add(0, target.getBbHeight() / 2, 0);
                trail(level, effect.magical() ? ParticleTypes.ENCHANT : ParticleTypes.CRIT, eye, end);
                sound(player, effect.magical() ? SoundEvents.EVOKER_CAST_SPELL : SoundEvents.ARROW_SHOOT);
                if (target != null) hit(player, effect, target, effect.value("knockback"));
            }
            case "cleave", "nova" -> {
                for (var target : enemiesAround(player, effect.value("radius"))) {
                    hit(player, effect, target, effect.value("knockback"));
                }
                sound(player, effect.type().equals("cleave") ? SoundEvents.PLAYER_ATTACK_SWEEP : SoundEvents.EVOKER_CAST_SPELL);
                particles(level, effect.type().equals("cleave") ? ParticleTypes.SWEEP_ATTACK : ParticleTypes.WITCH,
                        player.position().add(0, 1, 0), 16, effect.value("radius") / 2);
            }
            case "dash" -> {
                dash(player, effect.value("distance"));
                applyEffect(effect, player);
                sound(player, SoundEvents.ENDERMAN_TELEPORT);
            }
            case "heal" -> {
                double amount = power(player, effect, "heal") * (1 + bonus(player, "healing"));
                for (var ally : allies(player, effect.value("radius"))) {
                    ally.heal((float) amount);
                    particles(level, ParticleTypes.HEART, ally.position().add(0, ally.getBbHeight(), 0), 4, 0.4);
                }
                sound(player, SoundEvents.AMETHYST_BLOCK_CHIME);
            }
            case "buff" -> {
                for (var ally : allies(player, effect.value("radius"))) applyEffect(effect, ally);
                sound(player, SoundEvents.GOAT_HORN_SOUND_VARIANTS.getFirst().value());
                particles(level, ParticleTypes.HAPPY_VILLAGER, player.position().add(0, 1, 0), 16, effect.value("radius") / 2);
            }
            default -> {
                if (SpecialSkills.is(effect.type())) return SpecialSkills.perform(player, effect, power(player, effect, effect.value("heal") > 0 ? "heal" : "damage"));
                return effect.type().startsWith("robot_") && rpg.medievalrpg.robot.RobotSkills.perform(player, effect,
                        power(player, effect, effect.type().equals("robot_repair") ? "heal" : "damage"));
            }
        }
        return true;
    }

    /** While a skill strikes: those blows are not the ones of a swing of the weapon. */
    private static boolean striking;

    public static boolean striking() {
        return striking;
    }

    private void hit(ServerPlayer player, SkillCatalog.Effect effect, LivingEntity target, double knockback) {
        hit(player, effect, target, knockback, 1);
    }

    /** Hurts {@code target} with {@code times} the damage of {@code effect}, and all that comes with it. */
    public void hit(ServerPlayer player, SkillCatalog.Effect effect, LivingEntity target, double knockback, double times) {
        DamageSource source = effect.magical() ? player.damageSources().indirectMagic(player, player)
                : player.damageSources().playerAttack(player);
        double amount = damage(player, effect, target) * times;
        striking = true;
        try {
            target.hurt(source, (float) amount);
        } finally {
            striking = false;
        }
        if (effect.magical()) drain(player, amount);
        if (knockback > 0) {
            var away = target.position().subtract(player.position()).multiply(1, 0, 1).normalize();
            target.knockback(knockback, -away.x, -away.z);
        }
        if (effect.value("fire_seconds") > 0) target.igniteForSeconds((float) effect.value("fire_seconds"));
        applyEffect(effect, target);
        player.setLastHurtMob(target);
    }

    /** Gives back a part of the {@code damage} of a spell to who has learned to drink it. */
    public static void drain(ServerPlayer player, double damage) {
        double share = bonus(player, "drain");
        if (share > 0 && player.isAlive()) player.heal((float) (damage * share));
    }

    private static void applyEffect(SkillCatalog.Effect effect, LivingEntity entity) {
        if (effect.target().isEmpty() || effect.value("effect_seconds") <= 0) return;
        mobEffect(effect.target().get()).ifPresent(holder -> entity.addEffect(new MobEffectInstance(holder,
                (int) Math.round(effect.value("effect_seconds") * TICKS_PER_SECOND),
                Math.max(0, (int) effect.value("effect_level") - 1))));
    }

    public static Optional<Holder.Reference<MobEffect>> mobEffect(String id) {
        var location = ResourceLocation.tryParse(id);
        return location == null ? Optional.empty() : BuiltInRegistries.MOB_EFFECT.getHolder(location);
    }

    /** Moves the player up to {@code distance} blocks along its horizontal look (negative: backwards), stopping at walls. */
    public static void dash(ServerPlayer player, double distance) {
        var look = player.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-6) look = Vec3.directionFromRotation(0, player.getYRot());
        var direction = look.normalize().scale(Math.signum(distance));
        var best = player.position();
        for (double step = 0.5; step <= Math.abs(distance); step += 0.5) {
            var candidate = player.position().add(direction.scale(step));
            var box = player.getBoundingBox().move(candidate.subtract(player.position()));
            if (!player.level().noCollision(player, box)) break;
            best = candidate;
        }
        player.teleportTo(best.x, best.y, best.z);
        player.resetFallDistance();
    }

    /** The living entity the player looks at within {@code range}, not behind a wall; null if none. */
    public static LivingEntity lookTarget(ServerPlayer player, double range) {
        var eye = player.getEyePosition();
        var end = eye.add(player.getLookAngle().scale(range));
        var block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        var area = player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, end, area,
                entity -> entity instanceof LivingEntity living && hostileTo(player, living), 0.3F);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    /** Whether a skill aimed at {@code target} may hurt it: never the caster, its pets or players it cannot attack. */
    public static boolean hostileTo(ServerPlayer player, LivingEntity target) {
        if (target == player || !target.isAlive() || target instanceof ArmorStand || target.isInvulnerable()) return false;
        if (rpg.medievalrpg.party.Parties.friend(player, target)) return false;
        if (target instanceof Player other) return player.canHarmPlayer(other);
        return !(target instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID()));
    }

    /** Whether {@code target} is a monster, or something that is after the player or what fights for them. */
    public static boolean enemy(ServerPlayer player, LivingEntity target) {
        // The people of a stronghold of their own side are no enemies unless they have turned on the player.
        return hostileTo(player, target) && !(target instanceof Player) && !target.isAlliedTo((net.minecraft.world.entity.Entity) player) && (target instanceof Enemy || target instanceof Mob mob && mob.getTarget() != null
                && (mob.getTarget() == player || mob.getTarget() instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID())));
    }

    /** Area skills only hit monsters and creatures that are attacking the player. */
    public static List<LivingEntity> enemiesAround(ServerPlayer player, double radius) {
        Predicate<LivingEntity> enemy = entity -> enemy(player, entity) && entity.distanceToSqr(player) <= radius * radius;
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius), enemy);
    }

    /** The player and, with a radius, the other players around it. */
    private static List<LivingEntity> allies(ServerPlayer player, double radius) {
        var allies = new ArrayList<LivingEntity>();
        allies.add(player);
        if (radius > 0) {
            for (var other : player.level().getEntitiesOfClass(Player.class, player.getBoundingBox().inflate(radius),
                    other -> other != player && other.isAlive() && !other.isSpectator() && other.distanceToSqr(player) <= radius * radius)) {
                allies.add(other);
            }
        }
        return allies;
    }

    private static void sound(ServerPlayer player, SoundEvent sound) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.8F, 1.0F);
    }

    private static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread) {
        level.sendParticles(type, at.x, at.y, at.z, count, spread, spread / 2, spread, 0.05);
    }

    private static void trail(ServerLevel level, ParticleOptions type, Vec3 from, Vec3 to) {
        var step = to.subtract(from);
        int points = (int) Math.max(2, step.length() * 2);
        for (int i = 1; i <= points; i++) {
            var at = from.add(step.scale(i / (double) points));
            level.sendParticles(type, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
    }

    private static void tell(ServerPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }

    // ---- passives

    /** Sum of the {@code bonus} passives of that name the player has on. */
    public static double bonus(ServerPlayer player, String name) {
        var state = state(player);
        if (state.unlocked().isEmpty()) return 0;
        var archetype = archetype(player).orElse(null);
        double total = 0;
        for (var id : state.unlocked()) {
            var skill = catalog().skill(id).orElse(null);
            // Like the attribute passives, a bonus counts only for the player's current class.
            if (skill != null && !skill.active() && skill.effect().type().equals("bonus") && state.enabled(id)
                    && skill.archetype().equals(archetype)
                    && skill.effect().target().filter(name::equals).isPresent()) {
                total += skill.effect().value("amount");
            }
        }
        return Math.min(0.9, total);
    }

    /** How many more {@code name} the passives of the player give. */
    public static int extra(ServerPlayer player, String name) {
        var state = state(player);
        var archetype = archetype(player).orElse(null);
        return (int) catalog().list().stream().filter(skill -> skill.effect().type().equals("extra") && skill.archetype().equals(archetype) && state.enabled(skill.id())
                && skill.effect().target().filter(name::equals).isPresent()).mapToDouble(skill -> skill.effect().value("amount")).sum();
    }

    public static ResourceLocation modifierId(ResourceLocation skill) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "skill/" + skill.getPath());
    }

    /** Adds the modifiers of {@code attribute} passives that are on and removes the others. */
    public void applyPassives(ServerPlayer player) {
        var state = state(player);
        for (var skill : catalog().list()) {
            if (skill.active() || !skill.effect().type().equals("attribute")) continue;
            var attributeId = ResourceLocation.tryParse(skill.effect().target().orElse(""));
            var attribute = attributeId == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).orElse(null);
            var instance = attribute == null ? null : player.getAttribute(attribute);
            if (instance == null) continue;
            var id = modifierId(skill.id());
            boolean on = state.enabled(skill.id()) && archetype(player).filter(skill.archetype()::equals).isPresent();
            if (on && !instance.hasModifier(id)) {
                var operation = skill.effect().value("multiply") > 0 ? AttributeModifier.Operation.ADD_MULTIPLIED_BASE
                        : AttributeModifier.Operation.ADD_VALUE;
                instance.addOrReplacePermanentModifier(new AttributeModifier(id, skill.effect().value("amount"), operation));
            } else if (!on && instance.hasModifier(id)) {
                instance.removeModifier(id);
                if (attribute.is(Attributes.MAX_HEALTH) && player.getHealth() > player.getMaxHealth()) {
                    player.setHealth(player.getMaxHealth());
                }
            }
        }
    }

    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 5) {
            applyPassives(player);
        }
    }

    public void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            double reduction = bonus(player, "damage_taken");
            if (reduction > 0) event.setAmount((float) (event.getAmount() * (1 - reduction)));
        }
        if (event.getSource().getDirectEntity() instanceof AbstractArrow
                && event.getSource().getEntity() instanceof ServerPlayer archer) {
            double bonus = bonus(archer, "arrow_damage");
            if (bonus > 0) event.setAmount((float) (event.getAmount() * (1 + bonus)));
        }
    }

    // ---- client sync

    public void synchronize(ServerPlayer player) {
        if (player instanceof FakePlayer) return;
        PacketDistributor.sendToPlayer(player, snapshot(player));
    }

    public SkillPackets.Snapshot snapshot(ServerPlayer player) {
        var state = state(player);
        var cooldowns = new ArrayList<SkillPackets.Cooldown>();
        long now = player.serverLevel().getGameTime();
        player.getData(ModAttachments.SKILL_COOLDOWNS).forEach((id, ready) -> {
            if (ready > now) {
                int duration = catalog().skill(id).map(skill -> cooldownTicks(player, skill)).orElse((int) (ready - now));
                cooldowns.add(new SkillPackets.Cooldown(id, ready, Math.max(duration, (int) (ready - now))));
            }
        });
        var quests = new ArrayList<SkillPackets.Quest>();
        state.quests().forEach((id, progress) -> quests.add(new SkillPackets.Quest(id, progress.progress(), progress.destination())));
        return new SkillPackets.Snapshot(archetype(player).map(ResourceLocation::toString).orElse(""),
                List.copyOf(state.unlocked()),
                state.slots().stream().map(slot -> slot.map(ResourceLocation::toString).orElse("")).toList(),
                List.copyOf(state.disabled()), cooldowns, quests);
    }
}
