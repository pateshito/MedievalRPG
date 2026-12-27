package rpg.medievalrpg.accessory;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.mixin.FlyingTicksAccess;
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.robot.RobotArms;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import static rpg.medievalrpg.accessory.Trinket.*;

/** What each {@link Trinket} does while it is worn, for whoever wears it. None takes anything away. */
public final class TrinketPowers {
    private record Grant(Trinket trinket, Holder<Attribute> attribute, double amount, Operation operation) {}

    private static final List<Grant> GRANTS = List.of(
            new Grant(MINER_RING, Attributes.BLOCK_BREAK_SPEED, 0.4, Operation.ADD_MULTIPLIED_BASE),
            new Grant(GLADIATOR_BRACELET, Attributes.ATTACK_SPEED, 0.25, Operation.ADD_MULTIPLIED_BASE),
            new Grant(BUILDER_GLOVES, Attributes.BLOCK_INTERACTION_RANGE, 2, Operation.ADD_VALUE),
            new Grant(CHAMPION_BELT, Attributes.MAX_HEALTH, 8, Operation.ADD_VALUE),
            new Grant(GIANT_RING, Attributes.SAFE_FALL_DISTANCE, 3, Operation.ADD_VALUE),
            new Grant(FUR_MANTLE, Attributes.KNOCKBACK_RESISTANCE, 0.6, Operation.ADD_VALUE),
            new Grant(RUNNER_SASH, Attributes.STEP_HEIGHT, 0.5, Operation.ADD_VALUE),
            new Grant(SCAFFOLD_HARNESS, Attributes.SAFE_FALL_DISTANCE, 9, Operation.ADD_VALUE),
            new Grant(CAPTAIN_COAT, NeoForgeMod.SWIM_SPEED, 1, Operation.ADD_MULTIPLIED_BASE),
            new Grant(MILITIA_TABARD, Attributes.MAX_ABSORPTION, 4, Operation.ADD_VALUE));
    private static final ResourceLocation RIDER = id("rider_belt");

    /** Ticks unhurt before what mends by itself starts to. */
    private static final int REST = 100, SHIELD_REST = 200;
    public static final int RELIC_INTERVAL = 12_000;
    private static final int CRACKER_INTERVAL = 60, SILK_INTERVAL = 80, REVEALED = 60;
    /** The game time at which the relic works again; kept with the player, also after dying. */
    private static final String RELIC_READY = "medievalrpg:relic_ready";
    /** The blow of the bracelet that calls the storm. */
    private static final int STORM_BLOW = 5;

    /** What is remembered of each player while they play. */
    private static final class Memory {
        long hurt = Long.MIN_VALUE / 2, struck = Long.MIN_VALUE / 2, cracker, silk;
        int blows;
        boolean leapt;
        float exhaustion;
        @Nullable
        LivingEntity steed;
        final List<Wound> wounds = new ArrayList<>();
    }

    /** An enemy that bleeds, and how many times more. */
    private static final class Wound {
        final LivingEntity who;
        int left;

        Wound(LivingEntity who, int left) {
            this.who = who;
            this.left = left;
        }
    }

    private static final Map<Player, Memory> MEMORIES = new WeakHashMap<>();
    /** While an accessory hurts somebody: that must not set off the others. */
    private static boolean striking;

    private TrinketPowers() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "accessory/" + path);
    }

    private static Memory memory(Player player) {
        return MEMORIES.computeIfAbsent(player, any -> new Memory());
    }

    /** What {@code who} wears, if it is a player to whom it does anything. */
    private static Set<Trinket> worn(@Nullable Object who) {
        return who instanceof ServerPlayer player && !(player instanceof FakePlayer) && player.isAlive() && !player.isSpectator()
                ? Trinkets.worn(player) : EnumSet.noneOf(Trinket.class);
    }

    static void register() {
        var game = NeoForge.EVENT_BUS;
        game.addListener(TrinketPowers::tick);
        game.addListener(TrinketPowers::onIncoming);
        game.addListener(TrinketPowers::onHurt);
        game.addListener(EventPriority.LOW, TrinketPowers::onDeath);
        game.addListener(TrinketPowers::onKill);
        game.addListener(TrinketPowers::onDrops);
        game.addListener(TrinketPowers::onEffect);
        game.addListener(TrinketPowers::onFall);
        game.addListener(TrinketPowers::onTarget);
        game.addListener(TrinketPowers::onArrow);
        game.addListener(TrinketPowers::onDraw);
        game.addListener(TrinketPowers::onUsed);
        game.addListener(TrinketPowers::onDug);
        game.addListener(TrinketPowers::onHarvest);
        game.addListener((ItemFishedEvent event) -> {
            if (!worn(event.getEntity()).contains(FISHER_RING)) return;
            for (var fish : event.getDrops()) ItemHandlerHelper.giveItemToPlayer(event.getEntity(), fish.copy());
        });
        game.addListener((PlayerXpEvent.XpChange event) -> {
            if (event.getAmount() > 0 && worn(event.getEntity()).contains(MONOCLE)) event.setAmount((int) Math.ceil(event.getAmount() * 1.5));
        });
        game.addListener((BabyEntitySpawnEvent event) -> twin(event));
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            var memory = MEMORIES.remove(event.getEntity());
            if (memory != null) unspur(memory);
        });
    }

    // ---- what goes on by itself

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        var worn = worn(player);
        var memory = memory(player);
        if (player.tickCount % 5 == 0) {
            for (var grant : GRANTS) change(player, grant.attribute(), id(grant.trinket().id()), worn.contains(grant.trinket()) ? grant.amount() : 0, grant.operation());
        }
        spur(player, memory, worn.contains(RIDER_BELT));
        if (player.onGround()) memory.leapt = false;
        bleed(player, memory);
        if (worn.isEmpty()) return;
        var level = player.serverLevel();
        long unhurt = level.getGameTime() - memory.hurt;
        int age = player.tickCount;
        if (worn.contains(HEALING_PENDANT) && age % 40 == 0 && unhurt > REST) heal(player, 1);
        if (worn.contains(TROLL_HIDE) && age % 30 == 0 && player.getHealth() < player.getMaxHealth() / 2 && !player.isOnFire()) heal(player, 1);
        if (worn.contains(TIDE_CONCH) && age % 40 == 0 && player.isInWaterOrRain()) heal(player, 1);
        if (worn.contains(MILITIA_TABARD) && age % 40 == 0 && unhurt > SHIELD_REST && player.getAbsorptionAmount() < 4) {
            player.setAbsorptionAmount(Math.min(4, player.getAbsorptionAmount() + 1));
        }
        if (worn.contains(EVERFLAME_PENDANT) && player.isOnFire()) player.clearFire();
        if (worn.contains(FUR_MANTLE)) player.setTicksFrozen(0);
        if (worn.contains(PEARL_NECKLACE) && player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) {
            player.setAirSupply(player.getMaxAirSupply());
            if (age % 20 == 0) quietly(player, MobEffects.CONDUIT_POWER, 60);
        }
        if (worn.contains(MOON_AMULET) && age % 20 == 0 && level.getMaxLocalRawBrightness(BlockPos.containing(player.getEyePosition())) < 8) {
            quietly(player, MobEffects.NIGHT_VISION, 320); // It flickers under ten seconds.
        }
        if (worn.contains(NIGHT_CLOAK) && player.isShiftKeyDown() && level.getGameTime() - memory.struck > REVEALED) {
            if (!player.hasEffect(MobEffects.INVISIBILITY)) particles(player, ParticleTypes.SMOKE, player.position().add(0, 0.9, 0), 14, 0.4);
            if (age % 5 == 0 || !player.hasEffect(MobEffects.INVISIBILITY)) quietly(player, MobEffects.INVISIBILITY, 12);
        }
        if (worn.contains(RUNNER_SASH)) {
            // Running does not make one hungry.
            var food = player.getFoodData();
            if (player.isSprinting() && food.getExhaustionLevel() > memory.exhaustion) food.setExhaustion(memory.exhaustion);
            memory.exhaustion = food.getExhaustionLevel();
        }
        if (worn.contains(POCKET_MAGNET) && age % 2 == 0 && !player.isShiftKeyDown()) attract(player);
        if (worn.contains(GLIDING_CAPE)) glide(player);
        if (worn.contains(FORGE_APRON) && age % 100 == 0) {
            for (var slot : EquipmentSlot.values()) {
                var gear = player.getItemBySlot(slot);
                if (gear.isDamaged()) gear.setDamageValue(gear.getDamageValue() - 3);
            }
        }
        if (age % 20 != 0) return;
        if (worn.contains(EXPLORER_HAT)) glitter(player);
        if (worn.contains(STRAW_HAT)) grow(player);
        if (worn.contains(FLOWER_CROWN)) charm(player);
        if (worn.contains(SUN_AMULET)) {
            for (var undead : enemies(player, player.position(), 6)) {
                if (undead.getType().is(EntityTypeTags.UNDEAD)) undead.igniteForSeconds(3);
            }
        }
        if (worn.contains(FALLEN_CROWN)) {
            for (var enemy : enemies(player, player.position(), 7)) {
                enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 0), player);
                enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0), player);
            }
        }
    }

    private static void change(LivingEntity who, Holder<Attribute> attribute, ResourceLocation id, double amount, Operation operation) {
        var instance = who.getAttribute(attribute);
        if (instance == null || instance.hasModifier(id) == (amount != 0)) return;
        if (amount == 0) instance.removeModifier(id);
        else instance.addTransientModifier(new AttributeModifier(id, amount, operation));
    }

    /** What the player rides goes a quarter faster, until they get off or take the belt off. */
    private static void spur(ServerPlayer player, Memory memory, boolean belt) {
        var steed = belt && player.getVehicle() instanceof LivingEntity ridden && ridden.getControllingPassenger() == player ? ridden : null;
        if (steed == memory.steed) return;
        unspur(memory);
        memory.steed = steed;
        if (steed != null) change(steed, Attributes.MOVEMENT_SPEED, RIDER, 0.25, Operation.ADD_MULTIPLIED_BASE);
    }

    private static void unspur(Memory memory) {
        if (memory.steed != null) change(memory.steed, Attributes.MOVEMENT_SPEED, RIDER, 0, Operation.ADD_MULTIPLIED_BASE);
        memory.steed = null;
    }

    private static void heal(ServerPlayer player, float amount) {
        if (player.getHealth() >= player.getMaxHealth()) return;
        player.heal(amount);
        particles(player, ParticleTypes.HEART, player.position().add(0, player.getBbHeight() + 0.1, 0), 1, 0.2);
    }

    /** An effect without swirls around, that somebody looking at the icons still sees. */
    private static void quietly(ServerPlayer player, Holder<net.minecraft.world.effect.MobEffect> effect, int ticks) {
        player.addEffect(new MobEffectInstance(effect, ticks, 0, true, false, true));
    }

    private static void particles(ServerPlayer player, ParticleOptions what, Vec3 at, int count, double spread) {
        player.serverLevel().sendParticles(what, at.x, at.y, at.z, count, spread, spread, spread, 0.02);
    }

    private static List<LivingEntity> enemies(ServerPlayer player, Vec3 at, double radius) {
        return player.level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(radius),
                target -> target.isAlive() && target.distanceToSqr(at) < radius * radius && RobotArms.isEnemy(player, target));
    }

    private static void attract(ServerPlayer player) {
        var to = player.position().add(0, 0.3, 0);
        for (var item : player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(6), item -> !item.hasPickUpDelay())) {
            var way = to.subtract(item.position());
            if (way.lengthSqr() < 0.5) continue;
            item.setDeltaMovement(item.getDeltaMovement().scale(0.7).add(way.normalize().scale(0.14)));
            item.hasImpulse = true;
        }
    }

    /** The chests around glitter, through the walls, only for whoever wears the hat. */
    private static void glitter(ServerPlayer player) {
        var level = player.serverLevel();
        var here = player.blockPosition();
        int seen = 0;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            var chunk = level.getChunkSource().getChunkNow((here.getX() >> 4) + x, (here.getZ() >> 4) + z);
            if (chunk == null) continue;
            for (var each : chunk.getBlockEntities().values()) {
                if (!(each instanceof RandomizableContainerBlockEntity box) || !(each instanceof ChestBlockEntity) && box.getLootTable() == null
                        || !each.getBlockPos().closerThan(here, 16) || seen++ > 24) continue;
                var at = each.getBlockPos().getCenter();
                level.sendParticles(player, ParticleTypes.WAX_ON, true, at.x, at.y + 0.6, at.z, 5, 0.3, 0.3, 0.3, 0.5);
                // A thread of light shows the way to it.
                var from = player.getEyePosition().add(at.subtract(player.getEyePosition()).normalize().scale(1.6));
                level.sendParticles(player, ParticleTypes.END_ROD, true, from.x, from.y - 0.3, from.z, 1, 0.05, 0.05, 0.05, 0);
            }
        }
    }

    private static void grow(ServerPlayer player) {
        var level = player.serverLevel();
        var random = player.getRandom();
        for (int i = 0; i < 12; i++) {
            var at = player.blockPosition().offset(random.nextInt(11) - 5, random.nextInt(3) - 1, random.nextInt(11) - 5);
            var state = level.getBlockState(at);
            if (!(state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) && !(state.getBlock() instanceof StemBlock)) continue;
            for (int j = 0; j < 4; j++) if (level.getBlockState(at).is(state.getBlock())) level.getBlockState(at).randomTick(level, at, random);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 3, 0.3, 0.2, 0.3, 0);
        }
    }

    /** The animals come along and the bees are calm. */
    private static void charm(ServerPlayer player) {
        for (var animal : player.level().getEntitiesOfClass(Animal.class, player.getBoundingBox().inflate(9),
                animal -> animal.isAlive() && !animal.isLeashed() && !animal.isPassenger() && !animal.isVehicle() && !(animal instanceof Enemy) && animal.getTarget() == null
                        && !(animal instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isInSittingPose()))) {
            if (animal.distanceToSqr(player) > 9) animal.getNavigation().moveTo(player, 1.1);
        }
        for (var bee : player.level().getEntitiesOfClass(Bee.class, player.getBoundingBox().inflate(12), bee -> bee.getTarget() == player)) {
            bee.stopBeingAngry();
            bee.setTarget(null);
        }
        particles(player, ParticleTypes.CHERRY_LEAVES, player.position().add(0, player.getBbHeight() + 0.2, 0), 2, 0.4);
    }

    private static void twin(BabyEntitySpawnEvent event) {
        if (!(event.getCausedByPlayer() instanceof ServerPlayer player) || !worn(player).contains(FLOWER_CROWN) || event.getChild() == null
                || !(event.getParentA() instanceof Animal animal) || !(event.getParentB() instanceof net.minecraft.world.entity.AgeableMob other)) return;
        // Only the animals of the farm: the mounts and the dragons have a family of their own.
        if (!BuiltIn.vanilla(animal.getType())) return;
        var second = animal.getBreedOffspring(player.serverLevel(), other);
        if (second == null) return;
        second.setBaby(true);
        second.moveTo(animal.getX(), animal.getY(), animal.getZ(), 0, 0);
        player.serverLevel().addFreshEntityWithPassengers(second);
    }

    private static final class BuiltIn {
        static boolean vanilla(EntityType<?> type) {
            return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals("minecraft");
        }
    }

    // ---- in the air

    private static boolean airborne(ServerPlayer player) {
        return !player.onGround() && !player.isInWater() && !player.isPassenger() && !player.getAbilities().flying && !player.isFallFlying() && !player.onClimbable();
    }

    /** The second jump of the feather: the client jumps, and here the fall is forgotten. Once until the ground is touched. */
    static void leap(ServerPlayer player) {
        var memory = memory(player);
        if (memory.leapt || !airborne(player) || !worn(player).contains(CLOUD_FEATHER)) return;
        memory.leapt = true;
        player.resetFallDistance();
        ((FlyingTicksAccess) player.connection).medievalrpg$setAboveGroundTicks(0);
        particles(player, ParticleTypes.CLOUD, player.position(), 16, 0.3);
        player.level().playSound(null, player.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.4F, 1.5F);
    }

    /** The client holds the fall back with the jump key; a slow one hurts nobody. */
    private static void glide(ServerPlayer player) {
        double down = player.getKnownMovement().y;
        if (!airborne(player) || down >= 0 || down < -0.3 || player.fallDistance < 1) return;
        player.resetFallDistance();
        ((FlyingTicksAccess) player.connection).medievalrpg$setAboveGroundTicks(0);
        if (player.tickCount % 4 == 0) particles(player, ParticleTypes.CLOUD, player.position().add(0, 0.4, 0), 1, 0.2);
    }

    private static void onFall(LivingFallEvent event) {
        if (event.getDistance() < 3 || !worn(event.getEntity()).contains(GIANT_RING)) return;
        var player = (ServerPlayer) event.getEntity();
        var level = player.serverLevel();
        var under = level.getBlockState(player.getOnPos());
        if (!under.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, under), player.getX(), player.getY() + 0.1, player.getZ(), 70, 1.6, 0.1, 1.6, 0.2);
        level.playSound(null, player.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 0.8F, 0.8F);
        double damage = Math.min(12, 3 + event.getDistance());
        for (var enemy : enemies(player, player.position(), 4)) {
            strike(player, enemy, damage, 1);
            enemy.push(0, 0.4, 0);
        }
    }

    // ---- fighting

    /** Hurts somebody without setting off the other accessories, also right after a blow. */
    private static void strike(ServerPlayer player, LivingEntity target, double damage, double knockback) {
        boolean before = striking;
        striking = true;
        try {
            target.invulnerableTime = 0;
            RobotArms.strike(player, player, target, damage, knockback);
        } finally {
            striking = before;
        }
    }

    private static void onIncoming(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (!striking && source.getEntity() instanceof ServerPlayer player && player != event.getEntity()) {
            var worn = worn(player);
            if (!worn.isEmpty()) {
                float amount = event.getAmount();
                if (worn.contains(BOXING_GLOVES) && source.getDirectEntity() == player && source.is(DamageTypes.PLAYER_ATTACK) && player.getMainHandItem().isEmpty()) amount += 6;
                double more = 1;
                if (worn.contains(BONE_TROPHY)) more += 0.5 * (1 - player.getHealth() / player.getMaxHealth());
                if (worn.contains(TIDE_CONCH) && player.isInWaterOrRain()) more += 0.3;
                if (worn.contains(WAR_CAPE)) more += Math.min(0.36, 0.06 * enemies(player, player.position(), 8).size());
                event.setAmount((float) (amount * more));
            }
        }
        if (!(event.getEntity() instanceof ServerPlayer wearer) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var worn = worn(wearer);
        if (worn.contains(EVERFLAME_PENDANT) && source.is(DamageTypeTags.IS_FIRE) || worn.contains(FUR_MANTLE) && source.is(DamageTypeTags.IS_FREEZING)) event.setCanceled(true);
    }

    private static void onHurt(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0) return;
        var source = event.getSource();
        var target = event.getEntity();
        if (target instanceof ServerPlayer wearer) hurt(wearer, source.getEntity() instanceof LivingEntity attacker ? attacker : null, source.getDirectEntity() == source.getEntity());
        if (striking || !(source.getEntity() instanceof ServerPlayer player) || player == target) return;
        var memory = memory(player);
        memory.struck = player.level().getGameTime();
        var worn = worn(player);
        if (worn.isEmpty()) return;
        if (worn.contains(NIGHT_CLOAK)) player.removeEffect(MobEffects.INVISIBILITY);
        if (worn.contains(VENOM_RING)) target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1), player);
        if (source.getDirectEntity() != player || !source.is(DamageTypes.PLAYER_ATTACK)) return;
        // Only the blows given by hand.
        if (worn.contains(BLOOD_RING)) heal(player, Math.min(2, event.getNewDamage() * 0.15F));
        if (!target.isAlive()) return;
        if (worn.contains(EMBER_RING)) target.igniteForSeconds(4);
        if (worn.contains(FROST_RING)) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), player);
            target.setTicksFrozen(Math.max(target.getTicksFrozen(), 100));
            particles(player, ParticleTypes.SNOWFLAKE, target.getBoundingBox().getCenter(), 8, 0.3);
        }
        if (worn.contains(CLAW_BRACELET)) {
            memory.wounds.removeIf(wound -> wound.who == target);
            memory.wounds.add(new Wound(target, 4));
        }
        long now = player.level().getGameTime();
        if (worn.contains(SILK_GLOVES) && now >= memory.silk) {
            memory.silk = now + SILK_INTERVAL;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 9), player);
            player.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBWEB.defaultBlockState()), target.getX(), target.getY(0.4), target.getZ(),
                    30, 0.3, 0.4, 0.3, 0.05);
            player.level().playSound(null, target.blockPosition(), SoundEvents.COBWEB_PLACE, SoundSource.PLAYERS, 1, 0.8F);
        }
        if (worn.contains(STORM_BRACELET) && ++memory.blows >= STORM_BLOW) {
            memory.blows = 0;
            storm(player, target);
        }
    }

    private static void storm(ServerPlayer player, LivingEntity target) {
        var struck = new ArrayList<LivingEntity>(List.of(target));
        enemies(player, target.position(), 5).stream().filter(enemy -> enemy != target).limit(2).forEach(struck::add);
        for (var each : struck) {
            var bolt = EntityType.LIGHTNING_BOLT.create(player.serverLevel());
            if (bolt != null) {
                bolt.moveTo(each.position());
                bolt.setVisualOnly(true);
                player.serverLevel().addFreshEntity(bolt);
            }
            strike(player, each, 6, 0);
        }
    }

    private static void bleed(ServerPlayer player, Memory memory) {
        if (memory.wounds.isEmpty() || player.tickCount % 20 != 0) return;
        for (var wound : List.copyOf(memory.wounds)) {
            if (wound.who.isAlive() && wound.who.level() == player.level()) {
                strike(player, wound.who, 1.5, 0);
                player.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), wound.who.getX(), wound.who.getY(0.6),
                        wound.who.getZ(), 10, 0.2, 0.2, 0.2, 0.05);
            } else wound.left = 0;
            wound.left--;
        }
        memory.wounds.removeIf(wound -> wound.left <= 0);
    }

    private static void hurt(ServerPlayer wearer, @Nullable LivingEntity attacker, boolean byHand) {
        var memory = memory(wearer);
        long now = wearer.level().getGameTime();
        memory.hurt = now;
        var worn = worn(wearer);
        if (attacker == null || attacker == wearer || worn.isEmpty()) return;
        if (worn.contains(SPIKED_BRACELET) && byHand) attacker.hurt(wearer.damageSources().thorns(wearer), 3);
        if (worn.contains(GOBLIN_FIRECRACKER) && now >= memory.cracker && wearer.getRandom().nextInt(3) == 0) {
            memory.cracker = now + CRACKER_INTERVAL;
            firecracker(wearer);
        }
    }

    /** It bursts in the face of the enemies, and breaks nothing. */
    static void firecracker(ServerPlayer wearer) {
        var at = wearer.getBoundingBox().getCenter();
        for (var enemy : enemies(wearer, at, 3.5)) strike(wearer, enemy, 6, 1.2);
        particles(wearer, ParticleTypes.EXPLOSION, at, 2, 0.5);
        particles(wearer, ParticleTypes.FLAME, at, 30, 0.6);
        wearer.level().playSound(null, wearer.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.8F, 1.5F);
    }

    /** The relic takes a deadly blow, once in a while. */
    private static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || player instanceof FakePlayer
                || !Trinkets.worn(player).contains(CHAMPION_RELIC)) return;
        var kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        long now = player.level().getGameTime();
        if (kept.getLong(RELIC_READY) > now) return;
        kept.putLong(RELIC_READY, now + RELIC_INTERVAL);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        event.setCanceled(true);
        player.setHealth(player.getMaxHealth() / 2);
        player.clearFire();
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 3));
        player.getCooldowns().addCooldown(Trinkets.item(CHAMPION_RELIC), RELIC_INTERVAL);
        player.displayClientMessage(Component.translatable("accessory.medievalrpg.relic").withStyle(net.minecraft.ChatFormatting.GOLD), true);
        particles(player, ParticleTypes.TOTEM_OF_UNDYING, player.position().add(0, 1, 0), 50, 0.5);
        player.level().playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7F, 1.2F);
    }

    private static void onKill(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Enemy) || event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        var worn = worn(player);
        var fallen = event.getEntity();
        if (worn.contains(TOOTH_NECKLACE)) player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 160, 0));
        if (worn.contains(FESTIVAL_BRACELET)) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 1));
            particles(player, ParticleTypes.FIREWORK, fallen.getBoundingBox().getCenter(), 40, 0.3);
            player.level().playSound(null, fallen.blockPosition(), SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 0.8F, 1.2F);
        }
        if (worn.contains(LUCKY_COIN) && player.getRandom().nextBoolean()) {
            fallen.spawnAtLocation(new ItemStack(ModItems.coin(Currency.COPPER), 2 + player.getRandom().nextInt(5)));
        }
    }

    /** One monster in three leaves twice as much. What there is only one of, like the arms of a lord, never doubles. */
    private static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Enemy) || !(event.getSource().getEntity() instanceof ServerPlayer player)
                || !worn(player).contains(RABBIT_CHARM) || player.getRandom().nextInt(3) != 0) return;
        var more = new ArrayList<ItemEntity>();
        for (var drop : event.getDrops()) {
            if (drop.getItem().getMaxStackSize() == 1) continue;
            more.add(new ItemEntity(drop.level(), drop.getX(), drop.getY(), drop.getZ(), drop.getItem().copy()));
        }
        event.getDrops().addAll(more);
        if (!more.isEmpty()) particles(player, ParticleTypes.HAPPY_VILLAGER, event.getEntity().getBoundingBox().getCenter(), 8, 0.3);
    }

    private static void onEffect(MobEffectEvent.Applicable event) {
        var effect = event.getEffectInstance();
        if (effect == null || !(event.getEntity() instanceof ServerPlayer wearer)) return;
        if ((effect.is(MobEffects.POISON) || effect.is(MobEffects.WITHER) || effect.is(MobEffects.HUNGER) || effect.is(MobEffects.CONFUSION) || effect.is(MobEffects.BLINDNESS))
                && worn(wearer).contains(PLAGUE_MASK)) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    /** The undead take whoever carries the lantern for one of theirs, until they are struck. The great ones are not fooled. */
    private static void onTarget(LivingChangeTargetEvent event) {
        if (!(event.getNewAboutToBeSetTarget() instanceof ServerPlayer player) || !(event.getEntity() instanceof Mob mob) || !mob.getType().is(EntityTypeTags.UNDEAD)
                || mob.getMaxHealth() > 100 || mob.getLastHurtByMob() == player || !worn(player).contains(SOUL_LANTERN)) return;
        event.setCanceled(true);
    }

    // ---- bows

    private static void onArrow(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractArrow arrow) || !(arrow.getOwner() instanceof ServerPlayer player)) return;
        var worn = worn(player);
        if (worn.contains(FEATHERED_CAP)) arrow.setDeltaMovement(arrow.getDeltaMovement().scale(1.3));
        if (worn.contains(LEAF_BROOCH) && arrow.pickup == AbstractArrow.Pickup.ALLOWED && !(arrow instanceof net.minecraft.world.entity.projectile.ThrownTrident)
                && player.getRandom().nextBoolean()) {
            // It is given back when it leaves the bow, and so cannot be picked up as well.
            arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            var back = arrow.getPickupItemStackOrigin().copy();
            if (!back.isEmpty() && !player.getInventory().add(back)) player.drop(back, false);
            particles(player, ParticleTypes.CHERRY_LEAVES, player.getEyePosition(), 3, 0.3);
        }
    }

    /** Known on both sides, so that the bow is seen to be drawn sooner. */
    private static void onDraw(LivingEntityUseItemEvent.Tick event) {
        if (event.getEntity() instanceof Player player && event.getItem().getItem() instanceof BowItem && event.getDuration() % 2 == 0 && Trinkets.wears(player, ARCHER_BRACER)) {
            event.setDuration(event.getDuration() - 1);
        }
    }

    // ---- food, potions, digging and the harvest

    private static void onUsed(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var used = event.getItem();
        var food = used.getFoodProperties(player);
        if (food != null && worn(player).contains(INNKEEPER_SPOON)) {
            player.getFoodData().eat(Math.max(1, food.nutrition() / 2), food.nutrition() > 0 ? food.saturation() / food.nutrition() / 2 : 0);
        }
        var potion = used.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (potion == null || !(used.getItem() instanceof PotionItem) || !worn(player).contains(POTION_BELT)) return;
        for (var effect : potion.getAllEffects()) {
            if (effect.getEffect().value().isInstantenous() || !effect.getEffect().value().isBeneficial()) continue;
            player.addEffect(new MobEffectInstance(effect.getEffect(), effect.mapDuration(ticks -> ticks * 3 / 2), effect.getAmplifier(), effect.isAmbient(), effect.isVisible(),
                    effect.showIcon()));
        }
    }

    /** The belt of runes finds twice as much in one ore out of two, and the gloves smelt it. */
    private static void onDug(BlockDropsEvent event) {
        if (!event.getState().is(Tags.Blocks.ORES)) return;
        var worn = worn(event.getBreaker());
        boolean twice = worn.contains(RUNE_BELT) && event.getLevel().getRandom().nextBoolean(), smelts = worn.contains(MOLTEN_GLOVES);
        if (!twice && !smelts) return;
        for (var drop : List.copyOf(event.getDrops())) {
            var stack = drop.getItem();
            // An ore taken whole would never run out.
            if (stack.is(event.getState().getBlock().asItem())) continue;
            if (twice) stack.setCount(Math.min(stack.getMaxStackSize(), stack.getCount() * 2));
            if (smelts) {
                var level = event.getLevel();
                level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(stack), level).ifPresent(recipe -> {
                    var smelted = recipe.value().assemble(new SingleRecipeInput(stack), level.registryAccess());
                    if (smelted.isEmpty()) return;
                    drop.setItem(smelted.copyWithCount(Math.min(smelted.getMaxStackSize(), smelted.getCount() * stack.getCount())));
                    level.sendParticles(ParticleTypes.FLAME, drop.getX(), drop.getY(), drop.getZ(), 6, 0.2, 0.2, 0.2, 0.01);
                });
            } else drop.setItem(stack);
        }
    }

    /** A ripe crop is gathered with a touch and sown again with a seed of its own. */
    private static void onHarvest(PlayerInteractEvent.RightClickBlock event) {
        var state = event.getLevel().getBlockState(event.getPos());
        if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state) || !Trinkets.wears(event.getEntity(), GARDENER_GLOVES)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.mayInteract(player.level(), event.getPos())) return;
        var level = player.serverLevel();
        boolean sown = false;
        var seed = crop.getCloneItemStack(level, event.getPos(), state).getItem();
        for (var drop : net.minecraft.world.level.block.Block.getDrops(state, level, event.getPos(), null, player, player.getMainHandItem())) {
            if (!sown && drop.is(seed)) {
                drop.shrink(1);
                sown = true;
            }
            if (!drop.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, event.getPos(), drop);
        }
        level.setBlockAndUpdate(event.getPos(), sown ? crop.getStateForAge(0) : Blocks.AIR.defaultBlockState());
        level.playSound(null, event.getPos(), SoundEvents.CROP_BREAK, SoundSource.BLOCKS, 1, 1);
    }

    // ---- what other parts of the mod ask

    /** How much of the price of a shop {@code player} pays. */
    public static double price(ServerPlayer player) {
        return worn(player).contains(SIGNET_RING) ? 0.85 : 1;
    }

    /** How long the skills of {@code player} take to come back, of their usual time. */
    public static double cooldown(ServerPlayer player) {
        return worn(player).contains(HOURGLASS) ? 0.8 : 1;
    }

    /** What an errand paid with {@code copper} gives {@code player} on top. */
    public static long errandBonus(ServerPlayer player, long copper) {
        return worn(player).contains(GUILD_MEDAL) ? copper / 2 : 0;
    }

    /** The experience of the character that {@code player} gets out of {@code amount}. */
    public static int experience(ServerPlayer player, int amount) {
        return amount > 0 && worn(player).contains(MONOCLE) ? (int) Math.ceil(amount * 1.25) : amount;
    }

    /** Forgets when the relic was last used. For the tests. */
    public static void forget(ServerPlayer player) {
        MEMORIES.remove(player);
        player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).remove(RELIC_READY);
    }
}
