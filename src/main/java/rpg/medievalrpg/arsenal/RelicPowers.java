package rpg.medievalrpg.arsenal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Unit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.dragon.Dragon;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.item.Unusable;
import rpg.medievalrpg.party.Parties;
import rpg.medievalrpg.player.progression.Vitals;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.special.Later;

import java.util.HashSet;
import java.util.Map;
import java.util.WeakHashMap;

import static rpg.medievalrpg.arsenal.Fighting.*;

/** What each {@link Relic} does on top of what its sort does. None takes anything away from whoever carries it. */
public final class RelicPowers {
    /** Enemies the pupil has to bring down for each lesson, and the most it learns. */
    public static final int LESSON = 20, LESSONS = 12;
    private static final double LEARNS = 0.5;
    private static final int SOULS = 5, FOURTH = 4, HIDDEN = 100, POCKETS = 5;
    private static final double MANA = 5;
    private static final String PICKED = "medievalrpg:pocket_picked";

    /** What is remembered of each player while they play. */
    private static final class Memory {
        /** Until when the next blow comes out of the shadows. */
        long shadow = Long.MIN_VALUE;
        int ice, steam, souls;
    }

    private static final Map<Player, Memory> MEMORIES = new WeakHashMap<>();

    private RelicPowers() {}

    private static Memory memory(Player player) {
        return MEMORIES.computeIfAbsent(player, any -> new Memory());
    }

    static void register() {
        var game = NeoForge.EVENT_BUS;
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> MEMORIES.remove(event.getEntity()));
        // Whoever falls with the star in the hand comes down like it.
        game.addListener((LivingFallEvent event) -> {
            if (event.getEntity() instanceof Player player && holds(player, Relic.FALLEN_STAR)) event.setCanceled(true);
        });
        // It makes its arrows out of nothing; nobody can pick them up.
        game.addListener(EventPriority.LOW, (LivingGetProjectileEvent event) -> {
            if (!event.getProjectileItemStack().isEmpty() || Armed.relic(event.getProjectileWeaponItemStack()) != Relic.MARROW_BOW || Unusable.is(event.getProjectileWeaponItemStack())) return;
            var bone = new ItemStack(Items.ARROW);
            bone.set(DataComponents.INTANGIBLE_PROJECTILE, Unit.INSTANCE);
            event.setProjectileItemStack(bone);
        });
        game.addListener(EventPriority.LOWEST, (ProjectileImpactEvent event) -> {
            if (!event.isCanceled() && event.getProjectile() instanceof AbstractArrow arrow && !(arrow instanceof Thrown) && event.getRayTraceResult().getType() != HitResult.Type.MISS) strikes(arrow, event.getRayTraceResult().getLocation());
        });
    }

    private static boolean holds(Player player, Relic relic) {
        return Armed.relic(player.getMainHandItem()) == relic && !Unusable.is(player.getMainHandItem());
    }

    // ---- how hard

    /** What the pupil has learned adds to its blow. */
    static double more(Relic relic, ItemStack stack) {
        return relic == Relic.PUPIL ? learned(stack) * LEARNS : 0;
    }

    static double times(ServerPlayer player, Relic relic, LivingEntity target) {
        var level = player.serverLevel();
        return switch (relic) {
            case SHADOWSTEP -> memory(player).shadow >= level.getGameTime() ? 2 : 1;
            case SWORDFISH -> target.isInWaterOrRain() ? 1.6 : 1;
            case HELLBRAND -> target.isOnFire() ? 1.3 : 1;
            case DAWNBLADE -> level.isDay() && level.dimensionType().hasSkyLight() ? 1.4 : 1;
            case OATHKEEPER -> 1 + Math.min(0.5, 0.1 * friends(player));
            case DRAGONBANE -> target instanceof Dragon || target instanceof EnderDragon ? 2 : target.getMaxHealth() >= 60 || target.getBbHeight() >= 2.6 ? 1.35 : 1;
            case SKULLSPLITTER -> 1 + 0.8 * (1 - Math.min(1, player.getHealth() / player.getMaxHealth()));
            case FALLEN_STAR -> 1 + Math.min(2, 0.2 * Math.max(0, player.fallDistance - 1));
            case CORAL_SPEAR -> player.isInWaterOrRain() ? 1.5 : 1;
            case LIBERATOR -> target.getHealth() > player.getHealth() ? 1.4 : 1;
            case HARVEST_MOON -> level.isNight() || !level.dimensionType().hasSkyLight() ? 1.35 : 1;
            case TIDE_BOW -> target.isInWaterOrRain() ? 1.4 : 1;
            default -> 1;
        };
    }

    /** Who stands by the player: their party, their animals and the people of the village. */
    private static int friends(ServerPlayer player) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(12), other -> other != player && other.isAlive()
                && (other instanceof Villager || Parties.friend(player, other) || other instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID()))).size();
    }

    // ---- what follows

    static void landed(ServerPlayer player, Relic relic, LivingEntity target, Swing swing, float damage) {
        var memory = memory(player);
        var level = player.serverLevel();
        var middle = target.getBoundingBox().getCenter();
        switch (relic) {
            case WIDOW_KISS -> {
                var had = target.getEffect(MobEffects.POISON);
                affect(player, target, MobEffects.POISON, 120, had == null ? 0 : Math.min(3, had.getAmplifier() + 1));
                particles(player, ParticleTypes.WITCH, middle, 6, 0.3);
            }
            case PILFERER -> {
                int picked = target.getPersistentData().getInt(PICKED);
                if (!(target instanceof Player) && enemy(player, target) && picked < POCKETS && player.getRandom().nextInt(2) == 0) {
                    target.getPersistentData().putInt(PICKED, picked + 1);
                    target.spawnAtLocation(new ItemStack(ModItems.coin(Currency.COPPER), 2 + player.getRandom().nextInt(4)));
                    sound(target, SoundEvents.CHAIN_PLACE, 0.8F, 1.8F);
                }
            }
            case SHADOWSTEP -> {
                if (memory.shadow >= level.getGameTime()) particles(player, ParticleTypes.LARGE_SMOKE, middle, 16, 0.3);
                memory.shadow = Long.MIN_VALUE;
                player.removeEffect(MobEffects.INVISIBILITY);
            }
            case PLAGUE_NEEDLE -> affect(player, target, MobEffects.POISON, 100, 1);
            case ECHO_BLADE -> {
                double again = blow(player) * swing.strength * 0.5;
                Later.in(20, () -> {
                    if (!target.isAlive() || player.hasDisconnected() || target.level() != player.level()) return;
                    strike(player, target, again, 0);
                    particles(player, ParticleTypes.SCULK_SOUL, target.getBoundingBox().getCenter(), 10, 0.3);
                    sound(target, SoundEvents.WARDEN_ATTACK_IMPACT, 0.5F, 1.7F);
                });
            }
            case HELLBRAND -> {
                target.igniteForSeconds(5);
                particles(player, ParticleTypes.FLAME, middle, 12, 0.3);
            }
            case DAWNBLADE -> {
                if (target.getType().is(EntityTypeTags.UNDEAD)) target.igniteForSeconds(6);
                particles(player, ParticleTypes.END_ROD, middle, 5, 0.3);
            }
            case BLOOD_OATH -> {
                if (player.getHealth() < player.getMaxHealth()) {
                    player.heal(Math.min(4, damage * 0.15F));
                    particles(player, ParticleTypes.HEART, player.position().add(0, player.getBbHeight() + 0.1, 0), 1, 0.2);
                }
            }
            case GLACIER -> {
                affect(player, target, MobEffects.MOVEMENT_SLOWDOWN, 60, 1);
                particles(player, ParticleTypes.SNOWFLAKE, middle, 14, 0.4);
                if (++memory.ice >= FOURTH) {
                    memory.ice = 0;
                    target.setTicksFrozen(target.getTicksRequiredToFreeze() + 80);
                    stun(player, target, 40);
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()), middle.x, middle.y, middle.z, 40, 0.4, 0.6, 0.4, 0.1);
                    sound(target, SoundEvents.GLASS_BREAK, 0.9F, 0.8F);
                }
            }
            case GALLOWS_AXE -> {
                if (target.isAlive() && target.getHealth() < target.getMaxHealth() * 0.2F && !great(target) && !(target instanceof Player)) {
                    strike(player, target, target.getMaxHealth() * 20, 0);
                    sound(target, SoundEvents.ANVIL_LAND, 0.5F, 0.7F);
                }
            }
            case MOUNTAIN_HEART -> {
                if (!swing.full()) return;
                ring(player, target.position(), 3.5, blow(player) * 0.45, 0.35);
                sound(target, SoundEvents.MACE_SMASH_GROUND, 0.8F, 0.8F);
            }
            case TREE_TRUNK -> {
                if (!swing.full() || great(target)) return;
                double less = 1 - target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
                target.push(0, 0.75 * less, 0);
                target.hurtMarked = true;
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LOG.defaultBlockState()), middle.x, target.getY(), middle.z, 25, 0.4, 0.1, 0.4, 0.1);
            }
            case TROLL_FEMUR -> player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, false, false, true));
            case FALLEN_STAR -> {
                target.igniteForSeconds(4);
                if (player.fallDistance > 1.5) {
                    particles(player, ParticleTypes.LAVA, middle, 14, 0.4);
                    ring(player, target.position(), 3, blow(player) * 0.4, 0.3);
                    sound(target, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.9F, 1);
                }
                player.resetFallDistance();
            }
            case FANG_SPEAR -> {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, false, true));
                if (swing.sprinting) bleed(player, target, 120, 2);
            }
            case CORAL_SPEAR -> {
                pull(player, target, 0.7);
                particles(player, ParticleTypes.SPLASH, middle, 20, 0.4);
            }
            case FORGOTTEN_SPEAR -> {
                var from = player.getEyePosition();
                var look = player.getLookAngle();
                for (double step = 1; step <= 7; step += 0.5) particles(player, ParticleTypes.ENCHANT, from.add(look.scale(step)), 2, 0.1);
                for (var other : enemies(player, from.add(look.scale(3.5)), 5)) {
                    if (other != target && nearLine(from, look, 7, other, 0.9)) strike(player, other, blow(player) * 0.7, 0.2);
                }
            }
            case STEAM_HALBERD -> {
                if (++memory.steam < FOURTH) return;
                memory.steam = 0;
                particles(player, ParticleTypes.CAMPFIRE_COSY_SMOKE, middle, 24, 0.7);
                sound(target, SoundEvents.FIRE_EXTINGUISH, 1, 0.7F);
                ring(player, target.position(), 3.5, 7, 0.9);
            }
            case SOUL_SCYTHE -> {
                if (memory.souls < SOULS) return;
                memory.souls = 0;
                int left = SOULS;
                sound(player, SoundEvents.SOUL_ESCAPE.value(), 1.5F, 0.7F);
                for (var other : enemies(player, player.position(), 9)) {
                    if (left-- == 0) break;
                    line(level, ParticleTypes.SOUL_FIRE_FLAME, player.getEyePosition().subtract(0, 0.4, 0), other.getBoundingBox().getCenter(), 0.4);
                    strike(player, other, 8, 0, DamageTypes.INDIRECT_MAGIC);
                }
                player.heal(4);
            }
            case ARCHMAGE_STAFF -> {
                Medievalrpg.vitals().restore(player, Vitals.Resource.MANA, MANA);
                particles(player, ParticleTypes.ENCHANTED_HIT, middle, 8, 0.3);
            }
            case BLAZE_STAFF -> target.igniteForSeconds(3);
            default -> {}
        }
    }

    /** Hurts the enemies around {@code at} and throws them up a little. */
    private static void ring(ServerPlayer player, Vec3 at, double radius, double damage, double up) {
        var under = player.level().getBlockState(BlockPos.containing(at).below());
        if (!under.isAir()) player.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under), at.x, at.y + 0.1, at.z, 50, radius / 2, 0.1, radius / 2, 0.2);
        for (var other : enemies(player, at, radius)) {
            strike(player, other, damage, 0.4);
            if (!great(other)) other.push(0, up, 0);
        }
    }

    private static void pull(ServerPlayer player, LivingEntity target, double force) {
        if (great(target)) return;
        var way = player.position().subtract(target.position());
        if (way.length() < 2) return;
        double less = 1 - target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
        target.setDeltaMovement(way.normalize().scale(Math.min(force, way.length() * 0.25) * less).add(0, 0.25 * less, 0));
        target.hurtMarked = true;
    }

    private static boolean nearLine(Vec3 from, Vec3 look, double length, LivingEntity who, double width) {
        var to = who.getBoundingBox().getCenter().subtract(from);
        double along = to.dot(look);
        return along > 0 && along < length + 0.5 && to.subtract(look.scale(along)).length() < width + who.getBbWidth() / 2;
    }

    private static void line(ServerLevel level, SimpleParticleType what, Vec3 from, Vec3 to, double every) {
        var way = to.subtract(from);
        for (double at = 0; at < way.length(); at += every) {
            var here = from.add(way.normalize().scale(at));
            level.sendParticles(what, here.x, here.y, here.z, 1, 0.03, 0.03, 0.03, 0);
        }
    }

    // ---- when somebody falls

    static void killed(ServerPlayer player, Relic relic, LivingEntity fallen, ItemStack weapon) {
        if (!(fallen instanceof Enemy) && !(fallen instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == player)) return;
        var level = player.serverLevel();
        var middle = fallen.getBoundingBox().getCenter();
        switch (relic) {
            case PLAGUE_NEEDLE -> {
                particles(player, ParticleTypes.ITEM_SLIME, middle, 30, 0.8);
                for (var other : enemies(player, fallen.position(), 5)) if (other != fallen) affect(player, other, MobEffects.POISON, 120, 1);
            }
            case LEAFBLADE -> {
                player.heal(4);
                particles(player, ParticleTypes.CHERRY_LEAVES, middle, 20, 0.5);
                var at = fallen.blockPosition();
                if (level.getBlockState(at).isAir() && level.getBlockState(at.below()).is(BlockTags.DIRT) && level.mayInteract(player, at)) {
                    level.setBlock(at, flower(player.getRandom().nextInt(4)).defaultBlockState(), Block.UPDATE_ALL);
                }
            }
            case PUPIL -> {
                int before = learned(weapon);
                // The stack that struck is the one in the hand: what a blow leaves is written on it.
                weapon.set(Arsenal.KILLS.get(), Math.min(LESSON * LESSONS, weapon.getOrDefault(Arsenal.KILLS.get(), 0) + 1));
                if (learned(weapon) > before) {
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("item.medievalrpg.pupil.lesson", weapon.getHoverName()).withStyle(net.minecraft.ChatFormatting.GOLD), true);
                    player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.8F);
                }
            }
            case GILDED_CLEAVER -> {
                fallen.spawnAtLocation(new ItemStack(Items.GOLD_NUGGET, 2 + player.getRandom().nextInt(5)));
                sound(fallen, SoundEvents.CHAIN_PLACE, 0.8F, 1.5F);
            }
            case SOUL_SCYTHE -> {
                var memory = memory(player);
                if (memory.souls < SOULS) memory.souls++;
                line(level, ParticleTypes.SOUL, middle, player.getEyePosition().subtract(0, 0.5, 0), 0.6);
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("item.medievalrpg.soul_scythe.souls", memory.souls, SOULS).withStyle(net.minecraft.ChatFormatting.AQUA), true);
            }
            case HARVEST_MOON -> {
                Item[] crop = {Items.BREAD, Items.APPLE, Items.BAKED_POTATO, Items.PUMPKIN_PIE};
                if (player.getRandom().nextInt(2) == 0) fallen.spawnAtLocation(new ItemStack(crop[player.getRandom().nextInt(crop.length)]));
                player.getFoodData().eat(1, 0.5F);
            }
            default -> {}
        }
    }

    private static Block flower(int which) {
        return switch (which) {
            case 0 -> Blocks.CORNFLOWER;
            case 1 -> Blocks.LILY_OF_THE_VALLEY;
            case 2 -> Blocks.AZURE_BLUET;
            default -> Blocks.POPPY;
        };
    }

    /** Lessons the pupil has learned. */
    public static int learned(ItemStack stack) {
        return stack.getOrDefault(Arsenal.KILLS.get(), 0) / LESSON;
    }

    static int lessons(ItemStack stack) {
        return LESSONS;
    }

    // ---- while it is in the hand

    static void held(ServerPlayer player, Relic relic, ItemStack stack) {
        if (Unusable.is(stack) || player.tickCount % 10 != 0) return;
        if (relic == Relic.SWORDFISH && player.isInWater()) player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 30, 0, true, false, true));
    }

    /** Somebody has hurt whoever holds the staff of thorns. */
    static void wounded(ServerPlayer holder, DamageSource source) {
        if (!holds(holder, Relic.THORN_STAFF) || !(source.getEntity() instanceof LivingEntity attacker) || attacker == holder || source.getDirectEntity() != attacker) return;
        attacker.hurt(holder.damageSources().thorns(holder), 4);
        if (!great(attacker)) affect(holder, attacker, MobEffects.MOVEMENT_SLOWDOWN, 40, 5);
        holder.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SWEET_BERRY_BUSH.defaultBlockState()), attacker.getX(), attacker.getY(0.2), attacker.getZ(), 25, 0.3, 0.3, 0.3, 0.05);
        sound(attacker, SoundEvents.SWEET_BERRY_BUSH_PLACE, 1, 0.7F);
    }

    // ---- when it is used

    /** What it does with the other button; false if it could not and need not rest. */
    static boolean use(ServerPlayer player, Relic relic, ItemStack stack) {
        if (Unusable.is(stack)) return false;
        var level = player.serverLevel();
        switch (relic) {
            case SHADOWSTEP -> {
                memory(player).shadow = level.getGameTime() + HIDDEN;
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, HIDDEN, 0, false, false, true));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, HIDDEN, 1, false, false, true));
                particles(player, ParticleTypes.LARGE_SMOKE, player.position().add(0, 0.9, 0), 30, 0.4);
                sound(player, SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.7F, 1.3F);
            }
            case ENDER_FANG -> {
                var target = SkillService.lookTarget(player, 14);
                if (target == null || great(target) && target.getBbWidth() > 3) return false;
                var behind = target.position().subtract(Vec3.directionFromRotation(0, target.getYHeadRot()).scale(target.getBbWidth() / 2 + 1));
                if (!level.noCollision(player, player.getBoundingBox().move(behind.subtract(player.position())))) {
                    behind = target.position().add(player.position().subtract(target.position()).multiply(1, 0, 1).normalize().scale(target.getBbWidth() / 2 + 1));
                    if (!level.noCollision(player, player.getBoundingBox().move(behind.subtract(player.position())))) return false;
                }
                particles(player, ParticleTypes.PORTAL, player.position().add(0, 1, 0), 40, 0.4);
                var way = target.getEyePosition().subtract(behind.add(0, player.getEyeHeight(), 0));
                float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
                player.teleportTo(level, behind.x, behind.y, behind.z, yaw, pitch);
                player.resetFallDistance();
                sound(player, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.3F);
            }
            case DRAGONFANG -> breath(player);
            case GALE_GLAIVE -> gale(player);
            case BLAZE_STAFF -> {
                for (int i = 0; i < 3; i++) Later.in(1 + 4 * i, () -> {
                    if (player.isAlive() && !player.hasDisconnected()) flame(player);
                });
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** A line of fire along the ground, that burns nothing but enemies. */
    private static void breath(ServerPlayer player) {
        var level = player.serverLevel();
        var from = player.getEyePosition().subtract(0, 0.3, 0);
        var look = player.getLookAngle();
        sound(player, SoundEvents.ENDER_DRAGON_SHOOT, 0.6F, 1.4F);
        var burnt = new HashSet<LivingEntity>();
        int[] step = {0};
        Later.add(() -> {
            for (int i = 0; i < 2; i++) {
                double far = 1 + step[0]++ * 0.8;
                var at = from.add(look.scale(far));
                if (far > 11 || level.getBlockState(BlockPos.containing(at)).isSolidRender(level, BlockPos.containing(at)) || player.hasDisconnected()) return false;
                level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 14, 0.35, 0.35, 0.35, 0.04);
                for (var other : enemies(player, at, 2)) {
                    if (!burnt.add(other)) continue;
                    strike(player, other, 9, 0.2);
                    other.igniteForSeconds(5);
                }
            }
            return true;
        });
    }

    /** Carried by the wind through whoever is in the way. */
    private static void gale(ServerPlayer player) {
        var look = player.getLookAngle();
        player.setDeltaMovement(look.scale(1.7).add(0, player.onGround() ? 0.25 : 0.1, 0));
        player.hurtMarked = true;
        player.resetFallDistance();
        sound(player, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.9F, 1.2F);
        var hit = new HashSet<LivingEntity>();
        int[] left = {10};
        Later.add(() -> {
            if (player.hasDisconnected() || !player.isAlive()) return false;
            particles(player, ParticleTypes.CLOUD, player.position().add(0, 0.8, 0), 4, 0.3);
            player.resetFallDistance();
            for (var other : enemies(player, player.position().add(0, 0.9, 0), 2.4)) {
                if (hit.add(other)) strike(player, other, blow(player) * 0.8, 0.8);
            }
            return --left[0] > 0;
        });
    }

    /** One of the three flames of the blaze: it burns whoever it hits and no block. */
    private static void flame(ServerPlayer player) {
        var level = player.serverLevel();
        var look = player.getLookAngle();
        var at = new Vec3[]{player.getEyePosition().add(look.scale(0.8))};
        int[] left = {24};
        sound(player, SoundEvents.BLAZE_SHOOT, 0.5F, 1.4F);
        Later.add(() -> {
            if (player.hasDisconnected()) return false;
            var next = at[0].add(look.scale(1.3));
            var wall = level.clip(new ClipContext(at[0], next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
            line(level, ParticleTypes.FLAME, at[0], wall.getLocation(), 0.35);
            for (var other : enemies(player, next, 2)) {
                if (!nearLine(at[0].subtract(look.scale(0.5)), look, 1.8, other, 0.4)) continue;
                strike(player, other, 7, 0.2, DamageTypes.INDIRECT_MAGIC);
                other.igniteForSeconds(5);
                return false;
            }
            at[0] = next;
            return wall.getType() == HitResult.Type.MISS && --left[0] > 0;
        });
    }

    // ---- from afar

    /** An arrow has just left a bow with a name. */
    static void loosed(AbstractArrow arrow, Relic relic) {
        if (!(arrow.level() instanceof ServerLevel level) || !(arrow.getOwner() instanceof ServerPlayer player)) return;
        if (relic == Relic.MOONBOW) {
            Later.add(() -> {
                if (arrow.isRemoved() || arrow.tickCount > 100 || arrow.getDeltaMovement().lengthSqr() < 0.2 || player.hasDisconnected()) return false;
                seek(level, player, arrow);
                return true;
            });
        } else if (relic == Relic.TIDE_BOW) {
            Later.add(() -> {
                if (arrow.isRemoved() || arrow.tickCount > 100 || arrow.getDeltaMovement().lengthSqr() < 0.05) return false;
                // What the water has just taken from it is given back.
                if (arrow.isInWater()) arrow.setDeltaMovement(arrow.getDeltaMovement().scale(0.98 / 0.6));
                return true;
            });
        }
    }

    /** The arrows of the moon bend towards the enemy that is nearest to their way. */
    private static void seek(ServerLevel level, ServerPlayer player, AbstractArrow arrow) {
        var way = arrow.getDeltaMovement();
        LivingEntity best = null;
        double least = 0.8;
        for (var other : enemies(player, arrow.position().add(way.normalize().scale(6)), 8)) {
            var to = other.getBoundingBox().getCenter().subtract(arrow.position());
            double straight = to.normalize().dot(way.normalize());
            if (straight > least && player.hasLineOfSight(other)) {
                least = straight;
                best = other;
            }
        }
        level.sendParticles(ParticleTypes.END_ROD, arrow.getX(), arrow.getY(), arrow.getZ(), 1, 0, 0, 0, 0);
        if (best == null) return;
        var to = best.getBoundingBox().getCenter().subtract(arrow.position()).normalize();
        arrow.setDeltaMovement(way.normalize().scale(0.65).add(to.scale(0.35)).normalize().scale(way.length()));
        arrow.hasImpulse = true;
    }

    static void shot(ServerPlayer player, Relic relic, LivingEntity target, float damage) {
        if (relic == Relic.MOONBOW) particles(player, ParticleTypes.END_ROD, target.getBoundingBox().getCenter(), 10, 0.3);
        if (relic == Relic.MARROW_BOW) affect(player, target, MobEffects.MOVEMENT_SLOWDOWN, 60, 1);
    }

    /** Where an arrow ends, in somebody or in a wall. */
    private static void strikes(AbstractArrow arrow, Vec3 at) {
        if (!(arrow.level() instanceof ServerLevel level) || !(arrow.getOwner() instanceof ServerPlayer player) || arrow.getWeaponItem() == null) return;
        var relic = Armed.relic(arrow.getWeaponItem());
        if (relic == Relic.SIEGE_CROSSBOW) {
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 4, 0.8, 0.8, 0.8, 0);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 20, 0.8, 0.8, 0.8, 0.02);
            level.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.9F, 1.1F);
            for (var other : enemies(player, at, 3.5)) strike(player, other, 9, 0.8);
        } else if (relic == Relic.FAIR_BOW) {
            level.sendParticles(ParticleTypes.FIREWORK, at.x, at.y, at.z, 60, 0.2, 0.2, 0.2, 0.22);
            level.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            level.playSound(null, BlockPos.containing(at), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 1.2F, 1.1F);
            for (var other : enemies(player, at, 3)) strike(player, other, 5, 0.3);
        }
    }

    static void thrownAt(ServerPlayer player, Relic relic, LivingEntity target, Projectile thrown) {
        var level = player.serverLevel();
        switch (relic) {
            case VENOM_FANG -> {
                var at = target.position();
                sound(target, SoundEvents.LLAMA_SPIT, 1, 0.7F);
                int[] left = {6};
                Later.add(() -> {
                    if (player.hasDisconnected()) return false;
                    if (level.getGameTime() % 10 != 0) return true;
                    level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y + 0.6, at.z, 30, 1.3, 0.5, 1.3, 0.02);
                    level.sendParticles(ParticleTypes.WITCH, at.x, at.y + 0.6, at.z, 14, 1.3, 0.5, 1.3, 0.02);
                    for (var other : enemies(player, at, 3.2)) affect(player, other, MobEffects.POISON, 100, 1);
                    return --left[0] > 0;
                });
            }
            case STORMCALLER -> {
                var struck = new HashSet<LivingEntity>();
                struck.add(target);
                var last = target;
                bolt(level, target);
                for (int i = 0; i < 4; i++) {
                    LivingEntity next = null;
                    for (var other : enemies(player, last.position(), 6)) if (!struck.contains(other) && (next == null || other.distanceToSqr(last) < next.distanceToSqr(last))) next = other;
                    if (next == null) break;
                    struck.add(next);
                    line(level, ParticleTypes.ELECTRIC_SPARK, last.getBoundingBox().getCenter(), next.getBoundingBox().getCenter(), 0.25);
                    strike(player, next, 7, 0);
                    last = next;
                }
            }
            case HARPOON -> {
                pull(player, target, 1.5);
                line(level, ParticleTypes.FISHING, player.getEyePosition().subtract(0, 0.5, 0), target.getBoundingBox().getCenter(), 0.4);
                sound(target, SoundEvents.FISHING_BOBBER_RETRIEVE, 1, 0.6F);
            }
            default -> {}
        }
    }

    private static void bolt(ServerLevel level, LivingEntity target) {
        var bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.moveTo(target.position());
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
    }
}
