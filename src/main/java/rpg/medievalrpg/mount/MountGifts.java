package rpg.medievalrpg.mount;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.dragon.DragonKind;
import rpg.medievalrpg.dragon.DragonStage;
import rpg.medievalrpg.dragon.DragonVoice;
import rpg.medievalrpg.player.character.BreedPowers;
import rpg.medievalrpg.player.character.Props;
import rpg.medievalrpg.special.Later;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What each mount does with its key, and what riding it is like besides. */
public final class MountGifts {
    /** How much more its own race and one that has learnt enough do. */
    private static final float OWN = 1.35F, LEARNT = 1.5F;

    private MountGifts() {}

    /** The one {@code player} rides does what only it can; false if they ride none, it must rest or there was nobody to do it to. */
    public static boolean use(ServerPlayer player) {
        if (!(player.getVehicle() instanceof Mount mount) || mount.getControllingPassenger() != player || !mount.isTamed() || !player.isAlive() || player.isSpectator()) return false;
        long left = mount.ready() - player.level().getGameTime();
        if (left > 0 && left <= mount.rest()) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.resting", (left + 19) / 20), true);
            return false;
        }
        if (!act(player, mount)) return false;
        mount.show();
        mount.rest(rest(player, mount));
        mount.grow(player, 3);
        return true;
    }

    static int rest(ServerPlayer player, Mount mount) {
        return Math.round(mount.kind().rest * (mount.grade() >= Mount.TIRELESS ? 0.5F : 1) * (mount.own(player) ? 0.8F : 1));
    }

    static float power(ServerPlayer player, Mount mount) {
        return (mount.own(player) ? OWN : 1) * (mount.grade() >= Mount.STRONGER ? LEARNT : 1);
    }

    private static Vec3 ahead(Mount mount) {
        return Vec3.directionFromRotation(0, mount.getYRot());
    }

    private static boolean act(ServerPlayer player, Mount mount) {
        var power = power(player, mount);
        var world = player.serverLevel();
        return switch (mount.kind()) {
            case WAR_HORSE -> {
                mount.leap(ahead(mount).scale(1.1).add(0, 0.12, 0), 60);
                yield run(player, mount, 1.8F, (int) (28 * power), 10 * power, 1.4, 0.3, 0);
            }
            case BOAR -> run(player, mount, 1.6F, (int) (70 * power), 7 * power, 0.5, 0.65, 0);
            case RHINO -> {
                mount.leap(ahead(mount).scale(0.9).add(0, 0.1, 0), 60);
                yield run(player, mount, 1.9F, (int) (26 * power), 13 * power, 1.7, 0.35, 70);
            }
            case RUNNER_BIRD -> {
                mount.rush(1.75F, (int) (120 * power));
                BreedPowers.show(player, ParticleTypes.CLOUD, mount.position(), 20, 0.6, SoundEvents.PARROT_IMITATE_PHANTOM, 1.3F);
                yield true;
            }
            case STEAM_CAR -> steam(player, mount, (int) (100 * power), power);
            case STAG -> {
                if (!mount.onGround() && !mount.isInWater()) yield false;
                double far = 1.25 + 0.25 * power;
                mount.leap(ahead(mount).scale(far).add(0, 1.05, 0), 200);
                BreedPowers.show(player, ParticleTypes.CHERRY_LEAVES, mount.position().add(0, 0.5, 0), 40, 0.8, SoundEvents.GOAT_LONG_JUMP, 0.9F);
                yield true;
            }
            case GOOSE -> {
                mount.leap(ahead(mount).scale(0.45).add(0, 0.75 + 0.15 * power, 0), 200);
                for (var enemy : BreedPowers.enemies(player, 4)) fling(mount.position(), enemy, 1.2, 0.35);
                BreedPowers.show(player, ParticleTypes.CLOUD, mount.position(), 25, 0.8, SoundEvents.ENDER_DRAGON_FLAP, 1.4F);
                yield true;
            }
            case GOAT -> {
                mount.leap(ahead(mount).scale(0.9).add(0, 0.15, 0), 60);
                Later.in(3, () -> {
                    var front = mount.position().add(ahead(mount).scale(1.8));
                    for (var enemy : BreedPowers.enemies(player, 6)) {
                        if (enemy.position().distanceTo(front) > 3 + enemy.getBbWidth() / 2) continue;
                        BreedPowers.strike(player, enemy, 9 * power);
                        fling(mount.position(), enemy, 2, 0.55);
                        stun(player, enemy, 40);
                        BreedPowers.show(player, ParticleTypes.CRIT, enemy.getBoundingBox().getCenter(), 12, 0.4, SoundEvents.GOAT_RAM_IMPACT, 0.9F);
                    }
                });
                BreedPowers.show(player, ParticleTypes.CLOUD, mount.position(), 10, 0.4, SoundEvents.GOAT_SCREAMING_PREPARE_RAM, 1);
                yield true;
            }
            case SPIDER -> {
                var prey = BreedPowers.aimed(player, 20);
                if (prey == null) yield nobody(player);
                for (double k = 0.1; k < 1; k += 0.08) BreedPowers.show(player, ParticleTypes.ITEM_COBWEB, mount.getEyePosition().lerp(prey.getEyePosition(), k), 2, 0.05, null, 1);
                var caught = new ArrayList<LivingEntity>(List.of(prey));
                for (var enemy : BreedPowers.enemies(player, 26)) if (enemy != prey && enemy.distanceToSqr(prey) < 3 * 3) caught.add(enemy);
                int lasts = (int) (80 * power);
                for (var enemy : caught) {
                    BreedPowers.strike(player, enemy, 5 * power);
                    enemy.addEffect(new MobEffectInstance(MobEffects.POISON, lasts, 1), player);
                    if (BreedPowers.firm(enemy)) continue;
                    enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, lasts, 6), player);
                    var web = Props.block(world, Blocks.COBWEB.defaultBlockState(), enemy.position().add(0, enemy.getBbHeight() / 2, 0), enemy.getBbWidth() + 0.5F, enemy.getBbHeight() + 0.1F);
                    int[] left = {lasts};
                    Later.add(() -> {
                        if (--left[0] > 0 && enemy.isAlive() && !web.isRemoved()) {
                            web.setPos(enemy.position().add(0, enemy.getBbHeight() / 2, 0));
                            return true;
                        }
                        web.discard();
                        return false;
                    });
                }
                BreedPowers.show(player, ParticleTypes.ITEM_COBWEB, prey.getBoundingBox().getCenter(), 30, 0.7, SoundEvents.SPIDER_HURT, 0.6F);
                yield true;
            }
            case DIRE_WOLF -> {
                var prey = BreedPowers.aimed(player, 11);
                if (prey == null) yield nobody(player);
                var way = prey.position().subtract(mount.position());
                double flat = way.horizontalDistance();
                if (flat > 2.5) mount.leap(new Vec3(way.x, 0, way.z).scale(0.2).add(0, 0.3 + Math.max(0, way.y) * 0.1, 0), 60);
                Later.in(flat > 2.5 ? 5 : 1, () -> {
                    if (!prey.isAlive()) return;
                    BreedPowers.strike(player, prey, 11 * power);
                    BreedPowers.show(player, ParticleTypes.DAMAGE_INDICATOR, prey.getBoundingBox().getCenter(), 8, 0.3, SoundEvents.WOLF_GROWL, 0.6F);
                    // It goes on bleeding.
                    int[] left = {100};
                    Later.add(() -> {
                        if (!prey.isAlive() || !player.isAlive()) return false;
                        if (left[0]-- % 20 == 0) {
                            BreedPowers.strike(player, prey, 1.5F * power);
                            BreedPowers.show(player, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), prey.getBoundingBox().getCenter(), 10, 0.2, null, 1);
                        }
                        return left[0] > 0;
                    });
                });
                yield true;
            }
            case MAMMOTH -> {
                double radius = 5.5 + power;
                for (var enemy : BreedPowers.enemies(player, radius)) {
                    BreedPowers.strike(player, enemy, 10 * power);
                    fling(mount.position(), enemy, 0.9, 0.7);
                    stun(player, enemy, 60);
                }
                var ground = ground(mount);
                for (int k = 0; k < 24; k++) {
                    var at = mount.position().add(Vec3.directionFromRotation(0, k * 15).scale(radius * 0.75)).add(0, 0.2, 0);
                    BreedPowers.show(player, new BlockParticleOption(ParticleTypes.BLOCK, ground), at, 8, 0.5, null, 1);
                }
                BreedPowers.show(player, new BlockParticleOption(ParticleTypes.BLOCK, ground), mount.position(), 120, 2.5, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.6F);
                yield true;
            }
            case SPECTRAL_STEED -> {
                int lasts = (int) (110 * power);
                mount.setGhost(true);
                mount.rush(1.4F, lasts);
                for (var mob : world.getEntitiesOfClass(Mob.class, mount.getBoundingBox().inflate(32), mob -> mount.hasPassenger(mob.getTarget()) || mob.getTarget() == mount)) if (!BreedPowers.firm(mob)) mob.setTarget(null);
                int[] left = {lasts};
                Later.add(() -> {
                    if (--left[0] > 0 && mount.ghost() && mount.isAlive()) return true;
                    mount.setGhost(false);
                    return false;
                });
                BreedPowers.show(player, ParticleTypes.SOUL, mount.position().add(0, 1, 0), 40, 0.7, SoundEvents.SOUL_ESCAPE.value(), 0.8F);
                yield true;
            }
            case FIRE_DRAGON, ICE_DRAGON, VENOM_DRAGON, STORM_DRAGON -> breathe(player, mount, mount.kind().element(), power);
            case GIANT_RAT -> smell(player, mount, (int) (18 + 8 * power));
            case CROCODILE -> {
                var prey = BreedPowers.aimed(player, 6);
                if (prey == null) yield nobody(player);
                float each = 4 * power * (mount.isInWater() ? 1.6F : 1);
                boolean held = !BreedPowers.firm(prey) && prey.getBbWidth() < 2.5F;
                int[] left = {20};
                Later.add(() -> {
                    if (!prey.isAlive() || !mount.isAlive() || !mount.hasPassenger(player)) return false;
                    if (held) {
                        var at = mount.position().add(ahead(mount).scale(1.9));
                        prey.teleportTo(at.x, mount.getY() + 0.1, at.z);
                        prey.setDeltaMovement(Vec3.ZERO);
                        prey.hurtMarked = true;
                    }
                    if (left[0]-- % 5 == 0) {
                        BreedPowers.strike(player, prey, each);
                        BreedPowers.show(player, mount.isInWater() ? ParticleTypes.SPLASH : ParticleTypes.CLOUD, prey.position().add(0, 0.4, 0), 20, 0.8, SoundEvents.PLAYER_ATTACK_CRIT, 0.6F);
                    }
                    return left[0] > 0;
                });
                BreedPowers.show(player, ParticleTypes.SPLASH, prey.position(), 20, 0.6, SoundEvents.EVOKER_FANGS_ATTACK, 0.7F);
                yield true;
            }
            case HELLBEAST -> {
                int[] left = {24};
                Later.add(() -> {
                    if (!mount.isAlive() || !mount.hasPassenger(player)) return false;
                    var look = player.getLookAngle();
                    var mouth = mount.position().add(0, mount.getBbHeight() * 0.85, 0).add(ahead(mount).scale(1.3));
                    for (int k = 1; k <= 7; k++) BreedPowers.show(player, ParticleTypes.FLAME, mouth.add(look.scale(k * 1.15)), 3, 0.08 * k, null, 1);
                    if (left[0] % 8 == 0) {
                        for (var enemy : BreedPowers.enemies(player, 10)) {
                            var way = enemy.getBoundingBox().getCenter().subtract(mouth);
                            if (way.length() > 8.5 + enemy.getBbWidth() / 2 || way.normalize().dot(look) < 0.75 && way.length() > 2 || !player.hasLineOfSight(enemy)) continue;
                            BreedPowers.strike(player, enemy, 4 * power);
                            enemy.igniteForSeconds(6);
                        }
                        BreedPowers.show(player, ParticleTypes.LAVA, mouth, 3, 0.1, SoundEvents.BLAZE_SHOOT, 0.7F);
                    }
                    return --left[0] > 0;
                });
                yield true;
            }
        };
    }

    /** Two seconds of the breath of its element wherever the rider looks, in the air as on the ground. */
    private static boolean breathe(ServerPlayer player, Mount mount, DragonKind element, float power) {
        int[] left = {40};
        int stage = mount.stage();
        double range = new int[]{15, 15, 17, 19, 22}[stage], size = mount.size() / DragonStage.size(DragonStage.LAST);
        Later.add(() -> {
            if (!mount.isAlive() || !mount.hasPassenger(player) || !player.isAlive()) return false;
            var look = player.getLookAngle();
            var mouth = mount.position().add(0, 4.2 * size, 0).add(ahead(mount).scale(10 * size));
            // Towards what the rider looks at, and not beside it.
            var way = player.getEyePosition().add(look.scale(range)).subtract(mouth).normalize();
            if (left[0] % 2 == 0) element.breathe(player.serverLevel(), mouth, way, range, 1);
            if (left[0] % 8 == 0) {
                for (var enemy : BreedPowers.enemies(player, range + 5)) {
                    var to = enemy.getBoundingBox().getCenter().subtract(mouth);
                    if (to.length() > range + enemy.getBbWidth() / 2 || to.normalize().dot(way) < 0.86 && to.length() > 3 || !player.hasLineOfSight(enemy)) continue;
                    BreedPowers.strike(player, enemy, (4.6F + 0.4F * stage) * power);
                    element.mark(enemy, player, BreedPowers.firm(enemy) ? 0.5F : 1);
                }
                BreedPowers.show(player, element.spark(), mouth, 4, 0.2, element.sound, element.pitch);
            }
            if (left[0] % 8 == 0) mount.show();
            return --left[0] > 0;
        });
        mount.playSound(DragonVoice.BREATH.of(element, stage), 1 + 0.5F * stage, DragonVoice.BREATH.pitch(stage));
        return true;
    }

    private static boolean nobody(ServerPlayer player) {
        player.displayClientMessage(Component.translatable("mount.medievalrpg.nobody"), true);
        return false;
    }

    private static BlockState ground(Mount mount) {
        var state = mount.getBlockStateOn();
        return state.isAir() ? Blocks.DIRT.defaultBlockState() : state;
    }

    private static void fling(Vec3 from, LivingEntity enemy, double far, double up) {
        if (BreedPowers.firm(enemy)) return;
        var way = enemy.position().subtract(from).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.01 ? Vec3.ZERO : way.normalize().scale(far);
        enemy.setDeltaMovement(way.x, up, way.z);
        enemy.hurtMarked = true;
    }

    private static void stun(ServerPlayer player, LivingEntity enemy, int ticks) {
        if (ticks <= 0 || BreedPowers.firm(enemy)) return;
        enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 6), player);
        enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 3), player);
    }

    /** It runs and hits, once each, all the enemies it meets. */
    private static boolean run(ServerPlayer player, Mount mount, float times, int lasts, float damage, double far, double up, int stun) {
        mount.rush(times, lasts);
        Set<LivingEntity> met = new HashSet<>();
        Later.add(() -> {
            if (!mount.isAlive() || mount.rushing() <= 0 || !mount.hasPassenger(player)) return false;
            meet(player, mount, met, damage, far, up, stun);
            return true;
        });
        BreedPowers.show(player, new BlockParticleOption(ParticleTypes.BLOCK, ground(mount)), mount.position(), 30, 0.7, mount.kind().angry.get(), mount.kind().pitch);
        return true;
    }

    /** All the steam at once: it runs over those in front, and those who chase it are scalded by what it leaves behind. */
    private static boolean steam(ServerPlayer player, Mount mount, int lasts, float power) {
        run(player, mount, 1.7F, lasts, 7 * power, 1.5, 0.35, 20);
        int[] left = {lasts};
        Later.add(() -> {
            if (!mount.isAlive() || mount.rushing() <= 0 || !mount.hasPassenger(player)) return false;
            if (left[0]-- % 4 == 0) {
                var behind = mount.position().subtract(ahead(mount).scale(2)).add(0, 0.6, 0);
                BreedPowers.show(player, ParticleTypes.CAMPFIRE_COSY_SMOKE, behind, 2, 0.3, null, 1);
                BreedPowers.show(player, ParticleTypes.CLOUD, behind, 12, 0.7, left[0] % 20 < 4 ? SoundEvents.FIRE_EXTINGUISH : null, 0.7F);
            }
            if (left[0] % 10 == 0) for (var enemy : BreedPowers.enemies(player, 7)) {
                var way = enemy.position().subtract(mount.position());
                if (way.horizontalDistance() > 5 + enemy.getBbWidth() / 2 || way.multiply(1, 0, 1).normalize().dot(ahead(mount)) > -0.3) continue;
                BreedPowers.strike(player, enemy, 3 * power);
                BreedPowers.show(player, ParticleTypes.CLOUD, enemy.getBoundingBox().getCenter(), 8, 0.3, null, 1);
            }
            return true;
        });
        return true;
    }

    private static void meet(ServerPlayer player, Mount mount, Set<LivingEntity> met, float damage, double far, double up, int stun) {
        var front = mount.getBoundingBox().move(ahead(mount).scale(0.9)).inflate(0.5, 0.3, 0.5);
        for (var enemy : BreedPowers.enemies(player, 7)) {
            if (!enemy.getBoundingBox().intersects(front) || !met.add(enemy)) continue;
            BreedPowers.strike(player, enemy, damage);
            fling(mount.position().subtract(ahead(mount)), enemy, far, up);
            stun(player, enemy, stun);
            BreedPowers.show(player, ParticleTypes.CRIT, enemy.getBoundingBox().getCenter(), 14, 0.5, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7F);
        }
    }

    /** Chests and rich ores near are seen through the walls for a while. */
    private static boolean smell(ServerPlayer player, Mount rat, int radius) {
        var world = player.serverLevel();
        var found = new ArrayList<BlockPos>();
        for (var pos : BlockPos.betweenClosed(rat.blockPosition().offset(-radius, -radius, -radius), rat.blockPosition().offset(radius, radius, radius))) {
            if (!world.isLoaded(pos)) continue;
            var state = world.getBlockState(pos);
            if (!state.isAir() && treasure(state)) found.add(pos.immutable());
        }
        found.sort(Comparator.comparingDouble(pos -> pos.distSqr(rat.blockPosition())));
        var shown = new ArrayList<Display>();
        for (var pos : found.subList(0, Math.min(40, found.size()))) {
            var state = world.getBlockState(pos);
            // Chests are drawn by something else than their model, so a barrel stands for them.
            var seen = Props.block(world, state.is(Tags.Blocks.CHESTS) ? Blocks.BARREL.defaultBlockState() : state, Vec3.atCenterOf(pos), 0.9F, 0.9F);
            var tag = seen.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            tag.putInt("glow_color_override", colour(state));
            seen.load(tag);
            seen.setGlowingTag(true);
            shown.add(seen);
        }
        Later.in(200, () -> shown.forEach(Display::discard));
        player.displayClientMessage(Component.translatable(shown.isEmpty() ? "mount.medievalrpg.smells_nothing" : "mount.medievalrpg.smells", shown.size()), true);
        BreedPowers.show(player, ParticleTypes.WAX_ON, rat.position().add(0, 0.8, 0), 20, 0.8, SoundEvents.FOX_SNIFF, 0.7F);
        return true;
    }

    static boolean treasure(BlockState state) {
        return state.is(Tags.Blocks.CHESTS) || state.is(Tags.Blocks.ORES_DIAMOND) || state.is(Tags.Blocks.ORES_EMERALD) || state.is(Tags.Blocks.ORES_GOLD) || state.is(Tags.Blocks.ORES_NETHERITE_SCRAP) || state.is(Blocks.SPAWNER);
    }

    private static int colour(BlockState state) {
        return state.is(Tags.Blocks.CHESTS) ? 0xE8A030 : state.is(Tags.Blocks.ORES_DIAMOND) ? 0x4AE8E0 : state.is(Tags.Blocks.ORES_EMERALD) ? 0x30E050 : state.is(Tags.Blocks.ORES_GOLD) ? 0xF8E040 : state.is(Blocks.SPAWNER) ? 0xE03030 : 0x9A6A50;
    }

    // ---- what riding is like

    /** Boars and rhinos push aside whoever is in their way, and a rat sees where its rider would not. */
    static void ride(ServerPlayer rider, Mount mount, double gone) {
        var kind = mount.kind();
        if ((kind == MountKind.BOAR || kind == MountKind.RHINO) && gone > 0.15 && mount.rushing() <= 0 && mount.tickCount % 10 == 0) {
            meet(rider, mount, new HashSet<>(), 3 * power(rider, mount), 0.6, 0.25, 0);
        }
        if (mount.tickCount % 20 != 0) return;
        if (kind == MountKind.HELLBEAST || kind == MountKind.FIRE_DRAGON) calmly(rider, MobEffects.FIRE_RESISTANCE, 60);
        if (kind == MountKind.CROCODILE && mount.isInWater()) calmly(rider, MobEffects.WATER_BREATHING, 60);
        // Below ten seconds it flickers.
        if (kind == MountKind.GIANT_RAT) calmly(rider, MobEffects.NIGHT_VISION, 260);
    }

    private static void calmly(ServerPlayer rider, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int ticks) {
        rider.addEffect(new MobEffectInstance(effect, ticks, 0, true, false, true));
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().getVehicle() instanceof Mount mount && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (mount.ghost()) {
                event.setCanceled(true);
                return;
            }
            // Up there few reach.
            if (mount.kind() == MountKind.MAMMOTH) event.setAmount(event.getAmount() * 0.65F);
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer rider) || event.getSource().getDirectEntity() != rider || !(rider.getVehicle() instanceof Mount mount) || !mount.isTamed()) return;
        if (event.getEntity() == mount || biting) return;
        if (mount.kind() == MountKind.WAR_HORSE) event.setAmount(event.getAmount() * (mount.own(rider) ? 1.4F : 1.3F));
        // The wolf bites whatever its rider strikes.
        if (mount.kind() == MountKind.DIRE_WOLF && event.getEntity().level() instanceof ServerLevel && mount.tickCount - mount.bit >= 12 && mount.distanceToSqr(event.getEntity()) < 5 * 5) {
            mount.bit = mount.tickCount;
            var prey = event.getEntity();
            float bite = 4 * power(rider, mount);
            Later.in(2, () -> {
                if (!prey.isAlive() || !rider.isAlive()) return;
                biting = true;
                try {
                    BreedPowers.strike(rider, prey, bite);
                } finally {
                    biting = false;
                }
                mount.show();
                mount.playSound(SoundEvents.WOLF_GROWL, 0.7F, 0.7F);
            });
        }
    }

    /** While the bite of a wolf hurts, not to bite for its own bite. */
    private static boolean biting;
}
