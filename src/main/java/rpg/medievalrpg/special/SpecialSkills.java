package rpg.medievalrpg.special;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** The kinds of skill only the special classes have. {@link SkillService} checks and charges them like any other. */
public final class SpecialSkills {
    private static final Set<String> TYPES = Set.of("raise", "minion_buff", "minion_heal", "minion_burst", "minion_strike", "beast_call", "beast_pack", "throw", "grab", "quake",
            "place", "trigger", "mark", "oil", "flurry", "finisher", "lunge");
    /** Those whose power is healing or strength given to somebody, which the bonuses to damage do not touch. */
    private static final Set<String> NOT_DAMAGE = Set.of("raise", "minion_heal", "oil");
    /** How far runes and clouds are set. */
    private static final double SET_REACH = 14;

    private SpecialSkills() {}

    public static boolean is(String type) {
        return TYPES.contains(type);
    }

    /** Why {@code effect} is unusable, or null if it is fine or not one of these. */
    @Nullable
    public static String problem(SkillCatalog.Effect effect) {
        String type = effect.type();
        if (!is(type)) return null;
        var kind = effect.kind().orElse("");
        switch (type) {
            case "throw" -> {
                if (Missile.Kind.of(kind) == null) return "unknown thing to throw " + kind;
                if (effect.value("radius") <= 0) return "throw needs a radius";
            }
            case "place" -> {
                if (FixtureKind.of(kind) == null) return "unknown thing to set " + kind;
                if (effect.value("radius") <= 0 || effect.value("seconds") <= 0) return "place needs a radius and seconds";
            }
            case "trigger" -> {
                if (!Set.of("plague", "rune", "totem").contains(kind)) return "unknown thing to set off " + kind;
            }
            case "raise", "beast_pack" -> {
                if (effect.value("count") < 1 || effect.value("seconds") <= 0) return type + " needs a count and seconds";
            }
            case "minion_buff" -> {
                if (effect.target().isEmpty() || effect.value("effect_seconds") <= 0) return "minion_buff needs a mob effect";
            }
            case "minion_burst", "finisher" -> {
                if (effect.value("radius") <= 0) return type + " needs a radius";
            }
            case "minion_strike", "grab", "flurry" -> {
                if (effect.value("range") <= 0) return type + " needs a range";
            }
            case "quake", "lunge" -> {
                if (effect.value("distance") <= 0) return type + " needs a distance";
            }
            case "mark" -> {
                if (effect.value("range") <= 0 && effect.value("radius") <= 0 || effect.value("seconds") <= 0) return "mark needs a range or a radius, and seconds";
            }
            case "oil" -> {
                if (effect.value("seconds") <= 0) return "oil needs seconds";
            }
            default -> {}
        }
        boolean powered = effect.value("damage") > 0 || effect.value("heal") > 0;
        return powered && effect.stat().isEmpty() && !type.equals("beast_pack") ? type + " needs a stat" : null;
    }

    /** What to say when {@code effect} could do nothing, or null if it has already been said. */
    @Nullable
    public static Component refusal(SkillCatalog.Effect effect) {
        return switch (effect.type()) {
            case "beast_call" -> null;
            case "raise" -> say("no_corpses");
            case "minion_buff", "minion_heal", "minion_burst" -> say("no_minions");
            case "minion_strike" -> say("no_beast_target");
            case "place" -> say("no_floor");
            case "trigger" -> say("no_" + effect.kind().orElse(""));
            default -> say("no_target");
        };
    }

    private static Component say(String what) {
        return Component.translatable("skill.medievalrpg.message." + what);
    }

    /** {@code power} is the damage or the healing before the bonuses of the passives. */
    public static boolean perform(ServerPlayer player, SkillCatalog.Effect effect, double power) {
        var level = player.serverLevel();
        if (!NOT_DAMAGE.contains(effect.type())) power *= 1 + SkillService.bonus(player, effect.magical() ? "spell_damage" : "technique_damage");
        switch (effect.type()) {
            case "raise" -> {
                return Graves.raise(player, effect, power);
            }
            case "minion_buff" -> {
                var minions = Minion.of(player);
                for (var minion : minions) {
                    Blows.affect(effect, minion);
                    level.sendParticles(ParticleTypes.ANGRY_VILLAGER, minion.getX(), minion.getY(1), minion.getZ(), 4, 0.3, 0.2, 0.3, 0);
                }
                return !minions.isEmpty();
            }
            case "minion_heal" -> {
                var minions = Minion.of(player);
                for (var minion : minions) {
                    minion.heal((float) (power * (1 + SkillService.bonus(player, "healing")) + minion.getMaxHealth() * effect.value("share")));
                    level.sendParticles(ParticleTypes.HEART, minion.getX(), minion.getY(1), minion.getZ(), 5, 0.4, 0.2, 0.4, 0);
                }
                if (!minions.isEmpty()) sound(player, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F);
                return !minions.isEmpty();
            }
            case "minion_burst" -> {
                return burst(player, effect, power);
            }
            case "minion_strike" -> {
                var beast = Beasts.of(player);
                var target = beast == null ? null : enemyLooked(player, effect.value("range"));
                if (target == null) return false;
                beast.leap(target);
                double blow = power;
                Later.add(new Later.Task() {
                    private int left = 30;

                    @Override
                    public boolean tick() {
                        if (!beast.isAlive() || !target.isAlive() || target.level() != beast.level() || --left < 0) return false;
                        if (beast.distanceToSqr(target) > Math.pow(2.2 + target.getBbWidth(), 2)) {
                            // Whatever jumps short runs the rest.
                            if (beast.onGround()) beast.getNavigation().moveTo(target, 1.6);
                            return true;
                        }
                        Blows.strike(player, beast, target, effect, blow * (1 + SkillService.bonus(player, "minion_damage")), beast.position());
                        beast.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 14, 0.3, 0.3, 0.3, 0.2);
                        return false;
                    }
                });
            }
            case "beast_call" -> {
                return Beasts.call(player);
            }
            case "beast_pack" -> {
                return Beasts.pack(player, (int) effect.value("count"), (int) (effect.value("seconds") * 20), effect.value("damage"));
            }
            case "throw" -> {
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
                Missile.volley(player, Missile.Kind.of(effect.kind().orElseThrow()), effect, power);
            }
            case "grab" -> {
                return grab(player, effect, power);
            }
            case "quake" -> quake(player, effect, power);
            case "place" -> {
                return place(player, effect, power);
            }
            case "trigger" -> {
                return trigger(player, effect, power);
            }
            case "mark" -> {
                List<LivingEntity> prey;
                if (effect.value("radius") > 0) {
                    prey = SkillService.enemiesAround(player, effect.value("radius"));
                } else {
                    var looked = enemyLooked(player, effect.value("range"));
                    prey = looked == null ? List.of() : List.of(looked);
                }
                if (prey.isEmpty()) return false;
                Hunt.mark(player, prey, effect.value("seconds"));
            }
            case "oil" -> Hunt.oil(player, effect, power);
            case "flurry" -> {
                var target = enemyLooked(player, effect.value("range"));
                if (target == null) return false;
                int[] left = {(int) Math.max(1, effect.value("hits")), 0};
                double reach = Math.pow(effect.value("range") + 2 + target.getBbWidth(), 2);
                Later.add(() -> {
                    if (left[1]-- > 0) return true;
                    if (!player.isAlive() || !target.isAlive() || target.level() != player.level() || target.distanceToSqr(player) > reach) return false;
                    left[1] = 2;
                    player.swing(left[0] % 2 == 0 ? net.minecraft.world.InteractionHand.MAIN_HAND : net.minecraft.world.InteractionHand.OFF_HAND, true);
                    cut(player, effect, target, 1);
                    sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4F);
                    return --left[0] > 0;
                });
            }
            case "finisher" -> {
                var around = SkillService.enemiesAround(player, effect.value("radius"));
                if (around.isEmpty()) return false;
                double times = Dance.finish(player, (int) effect.value("steps"));
                for (var target : around) cut(player, effect, target, times);
                double radius = effect.value("radius");
                int points = (int) (radius * 5);
                for (int i = 0; i < points; i++) {
                    double angle = Math.PI * 2 * i / points;
                    level.sendParticles(i % 3 == 0 ? ParticleTypes.SWEEP_ATTACK : ParticleTypes.END_ROD, player.getX() + Math.cos(angle) * radius * 0.7, player.getY(0.5),
                            player.getZ() + Math.sin(angle) * radius * 0.7, 1, 0, 0, 0, 0.01);
                }
                sound(player, SoundEvents.PLAYER_ATTACK_CRIT, 0.8F);
            }
            case "lunge" -> lunge(player, effect);
            default -> {
                return false;
            }
        }
        return true;
    }

    // ---- each kind

    /** The risen burst: each hurts whoever is near it. */
    private static boolean burst(ServerPlayer player, SkillCatalog.Effect effect, double power) {
        var risen = List.copyOf(Graves.risen(player));
        double radius = effect.value("radius");
        for (var minion : risen) {
            for (var target : player.level().getEntitiesOfClass(LivingEntity.class, minion.getBoundingBox().inflate(radius), target -> SkillService.enemy(player, target)
                    && target.distanceToSqr(minion) <= radius * radius)) {
                Blows.strike(player, minion, target, effect, power, minion.position());
            }
            player.serverLevel().sendParticles(ParticleTypes.EXPLOSION, minion.getX(), minion.getY(0.5), minion.getZ(), 2, 0.4, 0.4, 0.4, 0);
            player.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.BONE_BLOCK.defaultBlockState()), minion.getX(), minion.getY(0.5), minion.getZ(), 40, 0.4, 0.5, 0.4, 0.2);
            minion.playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 1.3F);
            minion.crumble();
        }
        return !risen.isEmpty();
    }

    /** Lifts the enemy they look at and throws it that way; it hurts those it lands on. What cannot be lifted only gets the blow. */
    private static boolean grab(ServerPlayer player, SkillCatalog.Effect effect, double power) {
        var target = enemyLooked(player, effect.value("range"));
        if (target == null) return false;
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        sound(player, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7F);
        double held = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE) == null ? 0 : target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        if (held >= 0.9 || target instanceof rpg.medievalrpg.stronghold.Lord) {
            Blows.strike(player, player, target, effect, power, player.position());
            return true;
        }
        if (target.isPassenger()) target.stopRiding();
        var look = player.getLookAngle();
        target.setDeltaMovement(look.x * 1.15, Math.max(0.45, look.y * 0.9 + 0.45), look.z * 1.15);
        target.hurtMarked = true;
        target.hasImpulse = true;
        int[] flown = {0};
        Later.add(() -> {
            if (!target.isAlive() || target.level() != player.level() || player.isRemoved()) return false;
            flown[0]++;
            if (flown[0] < 5 || flown[0] < 50 && !target.onGround() && !target.horizontalCollision && !target.isInWater()) return true;
            var level = player.serverLevel();
            double radius = effect.value("radius");
            for (var near : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(radius), near -> near == target || SkillService.enemy(player, near) && near.distanceToSqr(target) <= radius * radius)) {
                Blows.strike(player, player, near, effect, near == target ? power : power * 0.7, target.position());
            }
            target.resetFallDistance();
            dust(level, target.position(), 40, radius / 3);
            level.playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND, player.getSoundSource(), 1, 0.8F);
            return false;
        });
        return true;
    }

    /** A wave that runs along the ground away from the player and lifts whoever it finds, once each. */
    private static void quake(ServerPlayer player, SkillCatalog.Effect effect, double power) {
        var way = Vec3.directionFromRotation(0, player.getYRot());
        var level = player.serverLevel();
        var struck = new HashSet<Entity>();
        double[] at = {player.getX(), player.getY(), player.getZ(), 0};
        sound(player, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.7F);
        Later.add(() -> {
            if (player.level() != level) return false;
            for (int i = 0; i < 2; i++) {
                if (++at[3] > effect.value("distance")) return false;
                at[0] += way.x;
                at[2] += way.z;
                var floor = Fixture.floor(level, new Vec3(at[0], at[1] + 1, at[2]));
                // It goes up one step and down slopes, but neither climbs walls nor crosses chasms.
                if (floor == null || floor.y - at[1] > 1.3 || at[1] - floor.y > 4) return false;
                at[1] = floor.y;
                dust(level, floor, 14, 0.7);
                for (var target : level.getEntitiesOfClass(LivingEntity.class, new AABB(floor, floor).inflate(1.7, 1.6, 1.7), near -> SkillService.enemy(player, near) && !struck.contains(near))) {
                    struck.add(target);
                    Blows.strike(player, player, target, effect, power, floor.subtract(way));
                    target.push(0, 0.42, 0);
                    target.hurtMarked = true;
                }
            }
            level.playSound(null, at[0], at[1], at[2], SoundEvents.ROOTED_DIRT_BREAK, player.getSoundSource(), 1, 0.6F);
            return true;
        });
    }

    /** Sets a rune or a cloud where they look, and a totem or a trap before their feet. */
    private static boolean place(ServerPlayer player, SkillCatalog.Effect effect, double power) {
        var kind = FixtureKind.of(effect.kind().orElseThrow());
        var level = player.serverLevel();
        int ring = (int) effect.value("ring");
        if (ring > 0) {
            boolean any = false;
            for (int i = 0; i < ring; i++) {
                double angle = Math.toRadians(player.getYRot()) + Math.PI * 2 * i / ring, away = kind.family == FixtureKind.Family.TOTEM ? 3 : 6;
                var at = Fixture.floor(level, player.position().add(Math.cos(angle) * away, 1, Math.sin(angle) * away));
                if (at == null) continue;
                Fixture.set(player, kind, effect, power, at);
                any = true;
            }
            return any;
        }
        Vec3 at;
        boolean far = kind.family == FixtureKind.Family.RUNE && !kind.kind || kind.family == FixtureKind.Family.CLOUD;
        if (effect.value("free") > 0 || kind.family == FixtureKind.Family.RUNE && kind.kind) {
            at = player.position();
        } else if (far) {
            var eye = player.getEyePosition();
            var end = eye.add(player.getLookAngle().scale(SET_REACH));
            var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            var enemy = enemyLooked(player, SET_REACH);
            at = enemy != null ? enemy.position() : hit.getType() == HitResult.Type.MISS ? end : hit.getLocation().subtract(player.getLookAngle().scale(0.2));
        } else {
            at = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(1.6));
            // Not inside the wall they are looking at.
            if (level.clip(new ClipContext(player.getEyePosition(), at.add(0, 0.8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) at = player.position();
        }
        var floor = Fixture.floor(level, at);
        if (floor == null && far) floor = Fixture.floor(level, player.position());
        if (floor == null) return false;
        Fixture.set(player, kind, effect, power, floor);
        return true;
    }

    private static boolean trigger(ServerPlayer player, SkillCatalog.Effect effect, double power) {
        switch (effect.kind().orElseThrow()) {
            case "plague" -> {
                return Plague.burst(player, effect.value("range"), power);
            }
            case "rune" -> {
                var runes = Fixture.of(player, FixtureKind.Family.RUNE);
                runes.forEach(rune -> rune.shatter(effect, power));
                return !runes.isEmpty();
            }
            default -> {
                var totems = Fixture.of(player, FixtureKind.Family.TOTEM);
                totems.forEach(totem -> totem.pulse((int) Math.max(1, effect.value("pulses"))));
                return !totems.isEmpty();
            }
        }
    }

    /** Runs ahead and strikes everybody on the way. */
    private static void lunge(ServerPlayer player, SkillCatalog.Effect effect) {
        var from = player.position();
        SkillService.dash(player, effect.value("distance"));
        var to = player.position();
        var level = player.serverLevel();
        var middle = new Vec3(0, player.getBbHeight() / 2, 0);
        for (var target : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(2, 2, 2), target -> SkillService.enemy(player, target) && crossed(target, from.add(middle), to.add(middle)))) {
            cut(player, effect, target, 1);
        }
        trail(level, ParticleTypes.END_ROD, from.add(middle), to.add(middle));
        sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F);
    }

    private static boolean crossed(LivingEntity target, Vec3 from, Vec3 to) {
        var box = target.getBoundingBox().inflate(1.1);
        return box.contains(from) || box.contains(to) || box.clip(from, to).isPresent();
    }

    /** A blow of the player's own hand, which does not wait for the one before. */
    private static void cut(ServerPlayer player, SkillCatalog.Effect effect, LivingEntity target, double times) {
        target.invulnerableTime = 0;
        Medievalrpg.skills().hit(player, effect, target, effect.value("knockback"), times);
    }

    // ---- shared by the others

    static double points(ServerPlayer player, RpgAttribute attribute) {
        return Medievalrpg.progression().effectivePoints(player, attribute);
    }

    /** Whether the good things {@code owner} sets in the ground are for {@code target} too. */
    static boolean friend(ServerPlayer owner, LivingEntity target) {
        if (!target.isAlive()) return false;
        if (target instanceof Player other) return !other.isSpectator();
        if (target instanceof OwnableEntity pet && pet.getOwnerUUID() != null) {
            return pet.getOwnerUUID().equals(owner.getUUID()) || target instanceof Minion;
        }
        return false;
    }

    /** The enemy they look at: one that can be hurt by a skill. */
    @Nullable
    static LivingEntity enemyLooked(ServerPlayer player, double range) {
        return SkillService.lookTarget(player, range);
    }

    /** Whoever they look at within {@code range} that is as {@code wanted}, or null. */
    @Nullable
    static LivingEntity looked(ServerPlayer player, double range, Predicate<LivingEntity> wanted) {
        var eye = player.getEyePosition();
        var end = eye.add(player.getLookAngle().scale(range));
        var block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, end, player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                entity -> entity != player && entity instanceof LivingEntity living && living.isAlive() && wanted.test(living), 0.3F);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    /** Like {@link #looked}, but also takes what they look at only almost: small animals are hard to point at. */
    @Nullable
    static LivingEntity nearlyLooked(ServerPlayer player, double range, Predicate<LivingEntity> wanted) {
        var exact = looked(player, range, wanted);
        if (exact != null) return exact;
        var eye = player.getEyePosition();
        var look = player.getLookAngle();
        LivingEntity best = null;
        double closest = Math.cos(Math.toRadians(22));
        for (var near : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range), near -> near != player && near.isAlive() && wanted.test(near) && player.hasLineOfSight(near))) {
            double straight = near.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
            if (straight <= closest) continue;
            closest = straight;
            best = near;
        }
        return best;
    }

    static boolean clear(ServerLevel level, Vec3 from, LivingEntity target) {
        return level.clip(new ClipContext(from, target.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target)).getType() == HitResult.Type.MISS;
    }

    static void spark(ServerLevel level, Vec3 from, Vec3 to) {
        trail(level, ParticleTypes.ELECTRIC_SPARK, from, to);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 12, 0.2, 0.3, 0.2, 0.2);
    }

    static void trail(ServerLevel level, ParticleOptions what, Vec3 from, Vec3 to) {
        int points = (int) Math.max(2, from.distanceTo(to) * 4);
        for (int i = 1; i <= points; i++) {
            var at = from.lerp(to, i / (double) points);
            level.sendParticles(what, at.x, at.y, at.z, 1, 0.04, 0.04, 0.04, 0);
        }
    }

    /** Bits of the ground under {@code at}. */
    private static void dust(ServerLevel level, Vec3 at, int count, double spread) {
        var state = level.getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - 0.3, at.z));
        if (state.isAir()) state = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y + 0.2, at.z, count, spread, 0.3, spread, 0.15);
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float pitch) {
        player.level().playSound(null, player.blockPosition(), sound, player.getSoundSource(), 1, pitch);
    }
}
