package rpg.medievalrpg.player.character;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.common.Tags;
import rpg.medievalrpg.king.King;
import rpg.medievalrpg.networking.BreedPackets;
import rpg.medievalrpg.party.Parties;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.Lord;
import rpg.medievalrpg.stronghold.Renegade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The key of the powers, and what each species of the beastfolk does with it; the other races are in {@link RacePowers}. The tongue of the frogs is in {@link FrogTongue} and the leap of the rabbits in
 * {@link RabbitLeap}; the rest are here.
 */
public final class BreedPowers {
    static final int FOX_REST = 400, WOLF_REST = 600, CAT_REST = 600, TIGER_REST = 160, LION_REST = 600, PANTHER_REST = 160, BEAR_REST = 200, BOAR_REST = 160, RACCOON_REST = 160;
    private static final float POUNCE = 6, DASH = 5, SLAM = 6, CHARGE = 6;
    private static final double POUNCE_REACH = 10, DASH_REACH = 8, SLAM_RADIUS = 4.5, STEAL_REACH = 5, HOWL_RADIUS = 14, PURR_RADIUS = 7;
    private static final int CHARGE_LASTS = 14, POUNCE_LASTS = 25;
    /** On an enemy that has already been robbed. */
    private static final String ROBBED = "medievalrpg:robbed";
    /** Until when somebody rests, and how long the whole of it is. */
    private record Rest(long until, int whole) {}

    private static final Map<UUID, Rest> READY = new HashMap<>();

    /** A tiger in the air towards its prey, or a boar on its way, with those it has already run over. */
    private record Rush(long since, LivingEntity prey, Set<Integer> hit) {}

    private static final Map<UUID, Rush> RUSHES = new HashMap<>();

    private BreedPowers() {}

    /** Uses what the species of {@code player} has; false if it has nothing, must rest or there was nobody to use it on. */
    public static boolean use(ServerPlayer player) {
        var identity = player.getData(ModAttachments.PLAYER_PROFILE).character().orElse(null);
        if (identity == null || !player.isAlive() || player.isSpectator()) return false;
        // What is going on already comes before anything new.
        if (RacePowers.again(player)) return true;
        var breed = BreedGifts.of(player);
        var power = breed == null ? RacePower.of(identity.race()) : null;
        if (breed == null && power == null) return false;
        if (breed == Breed.FROG) {
            boolean out = FrogTongue.use(player) != null;
            if (out) rested(player, FrogTongue.COOLDOWN, FrogTongue.COOLDOWN);
            return out;
        }
        if (breed == Breed.RABBIT) {
            boolean leapt = RabbitLeap.use(player);
            if (leapt) rested(player, RabbitLeap.COOLDOWN, RabbitLeap.COOLDOWN);
            return leapt;
        }
        int rest = power == null ? rest(breed) : power.rest;
        int left = left(player);
        if (left > 0) {
            player.displayClientMessage(Component.translatable("breed.medievalrpg.resting", (left + 19) / 20), true);
            rested(player, left, READY.get(player.getUUID()).whole);
            return false;
        }
        boolean done = power == null ? act(player, breed) : RacePowers.use(player, power);
        if (done) {
            READY.put(player.getUUID(), new Rest(player.level().getGameTime() + rest, rest));
            rested(player, rest, rest);
        }
        return done;
    }

    private static int left(ServerPlayer player) {
        var rest = READY.get(player.getUUID());
        if (rest == null) return 0;
        long left = rest.until - player.level().getGameTime();
        // Somebody may have set the time of the world back.
        return left > rest.whole ? 0 : (int) Math.max(0, left);
    }

    /** Whoever comes back goes on resting. */
    public static void onLogin(ServerPlayer player) {
        int left = left(player);
        if (left > 0) rested(player, left, READY.get(player.getUUID()).whole);
        else READY.remove(player.getUUID());
    }

    static void onLogout(ServerPlayer player) {
        RUSHES.remove(player.getUUID());
        if (left(player) == 0) READY.remove(player.getUUID());
    }

    static void onStopped() {
        READY.clear();
        RUSHES.clear();
    }

    /** Whether {@code one} is too much for anybody to move, hold, change or mislead: kings, lords and the great monsters. */
    public static boolean firm(LivingEntity one) {
        return one instanceof Lord || one instanceof rpg.medievalrpg.dragon.Dragon || one instanceof Villager villager && King.is(villager) || one.getType().is(Tags.EntityTypes.BOSSES);
    }

    /** Tells the player's own screen how long they must rest. */
    private static void rested(ServerPlayer player, int left, int rest) {
        BreedPackets.rest(player, left, rest);
    }

    private static boolean act(ServerPlayer player, Breed breed) {
        return switch (breed) {
            case FOX -> vanish(player);
            case WOLF -> howl(player);
            case CAT -> purr(player);
            case TIGER -> pounce(player);
            case LION -> BreedGifts.roar(player);
            case PANTHER -> dash(player);
            case BEAR -> slam(player);
            case BOAR -> charge(player);
            case RACCOON -> steal(player);
            default -> false;
        };
    }

    /** How much more than at first the powers of {@code player} do: what they learn makes them stronger too. */
    static float strength(ServerPlayer player) {
        return 1 + 0.02F * Math.max(0, ProgressionService.level(player) - 1);
    }

    static int rest(Breed breed) {
        return switch (breed) {
            case FOX -> FOX_REST;
            case WOLF -> WOLF_REST;
            case CAT -> CAT_REST;
            case TIGER -> TIGER_REST;
            case LION -> LION_REST;
            case PANTHER -> PANTHER_REST;
            case BEAR -> BEAR_REST;
            case BOAR -> BOAR_REST;
            case RACCOON -> RACCOON_REST;
            default -> 0;
        };
    }

    /** The fox is gone: whoever was after it loses it. */
    private static boolean vanish(ServerPlayer fox) {
        for (var mob : fox.level().getEntitiesOfClass(Mob.class, fox.getBoundingBox().inflate(24), mob -> mob.getTarget() == fox && !firm(mob))) {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
            mob.getNavigation().stop();
        }
        fox.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 100, 0, false, false, true));
        fox.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 1, false, false, true));
        show(fox, ParticleTypes.CAMPFIRE_COSY_SMOKE, fox.position().add(0, 0.8, 0), 18, 0.4, SoundEvents.FOX_TELEPORT, 1);
        return true;
    }

    private static boolean howl(ServerPlayer wolf) {
        for (var ally : allies(wolf, HOWL_RADIUS)) {
            ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 0), wolf);
            ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 0), wolf);
            show(wolf, ParticleTypes.NOTE, ally.position().add(0, ally.getBbHeight() + 0.3, 0), 4, 0.3, null, 1);
        }
        show(wolf, ParticleTypes.CLOUD, wolf.getEyePosition().add(wolf.getLookAngle().scale(0.6)), 8, 0.2, SoundEvents.WOLF_HOWL, 1);
        return true;
    }

    private static boolean purr(ServerPlayer cat) {
        for (var ally : allies(cat, PURR_RADIUS)) {
            ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 1), cat);
            show(cat, ParticleTypes.HEART, ally.position().add(0, ally.getBbHeight(), 0), 5, 0.4, null, 1);
        }
        show(cat, ParticleTypes.HEART, cat.getEyePosition(), 3, 0.3, SoundEvents.CAT_PURR, 1);
        cat.level().playSound(null, cat.blockPosition(), SoundEvents.CAT_PURREOW, SoundSource.PLAYERS, 1, 0.9F);
        return true;
    }

    /** Leaps at whoever it looks at, up to where its claws reach. */
    private static boolean pounce(ServerPlayer tiger) {
        var prey = aimed(tiger, POUNCE_REACH);
        if (prey == null || tiger.isPassenger() || calm(tiger, prey)) return false;
        var way = prey.position().subtract(tiger.position());
        double flat = way.horizontalDistance();
        push(tiger, new Vec3(way.x, 0, way.z).scale(flat < 0.1 ? 0 : 0.19), 0.36 + Math.max(0, way.y) * 0.1);
        RUSHES.put(tiger.getUUID(), new Rush(tiger.level().getGameTime(), prey, new HashSet<>()));
        show(tiger, ParticleTypes.CLOUD, tiger.position(), 8, 0.3, SoundEvents.OCELOT_HURT, 0.6F);
        return true;
    }

    /** From one shadow to another, with a claw for each enemy on the way. */
    private static boolean dash(ServerPlayer panther) {
        if (panther.isPassenger()) return false;
        var from = panther.position();
        var ahead = Vec3.directionFromRotation(0, panther.getYRot());
        Vec3 to = null;
        for (double far = 1; far <= DASH_REACH; far += 0.5) {
            Vec3 free = null;
            for (double up : new double[]{0, 1, -1}) {
                var there = (to == null ? from : new Vec3(from.x, to.y, from.z)).add(ahead.x * far, up, ahead.z * far);
                if (panther.level().noCollision(panther, panther.getBoundingBox().move(there.subtract(from)))
                        && !panther.level().noCollision(panther, panther.getBoundingBox().move(there.subtract(from)).expandTowards(0, -1.1, 0))) {
                    free = there;
                    break;
                }
            }
            if (free == null) break;
            to = free;
        }
        if (to == null || to.distanceTo(from) < 1.5) return false;
        var eye = panther.getEyePosition();
        if (panther.level().clip(new ClipContext(eye, eye.add(to.subtract(from)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, panther)).getType()
                != net.minecraft.world.phys.HitResult.Type.MISS) return false;
        var path = panther.getBoundingBox().minmax(panther.getBoundingBox().move(to.subtract(from))).inflate(0.6);
        for (var enemy : enemies(panther, DASH_REACH + 2)) {
            var middle = enemy.position().subtract(from);
            double along = middle.x * ahead.x + middle.z * ahead.z;
            if (enemy.getBoundingBox().intersects(path) && middle.subtract(ahead.x * along, middle.y, ahead.z * along).horizontalDistance() < 1.2 + enemy.getBbWidth() / 2) {
                strike(panther, enemy, DASH);
                show(panther, ParticleTypes.SWEEP_ATTACK, enemy.getBoundingBox().getCenter(), 1, 0, null, 1);
            }
        }
        for (double at = 0; at <= 1; at += 0.1) show(panther, ParticleTypes.LARGE_SMOKE, from.lerp(to, at).add(0, 0.8, 0), 4, 0.2, null, 1);
        panther.teleportTo(panther.serverLevel(), to.x, to.y, to.z, panther.getYRot(), panther.getXRot());
        panther.resetFallDistance();
        show(panther, ParticleTypes.LARGE_SMOKE, to, 4, 0.2, SoundEvents.PHANTOM_SWOOP, 1.4F);
        return true;
    }

    /** Both paws on the ground. */
    private static boolean slam(ServerPlayer bear) {
        if (!bear.onGround() || bear.isPassenger()) return false;
        for (var enemy : enemies(bear, SLAM_RADIUS)) {
            strike(bear, enemy, SLAM);
            enemy.knockback(0.8, bear.getX() - enemy.getX(), bear.getZ() - enemy.getZ());
            enemy.setDeltaMovement(enemy.getDeltaMovement().x, 0.5, enemy.getDeltaMovement().z);
            enemy.hurtMarked = true;
            enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2), bear);
        }
        var ground = bear.getBlockStateOn();
        show(bear, new BlockParticleOption(ParticleTypes.BLOCK, ground.isAir() ? Blocks.DIRT.defaultBlockState() : ground), bear.position().add(0, 0.1, 0), 90, 1.8, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.9F);
        bear.swing(InteractionHand.MAIN_HAND, true);
        return true;
    }

    private static boolean charge(ServerPlayer boar) {
        if (!boar.onGround() || boar.isPassenger()) return false;
        push(boar, Vec3.directionFromRotation(0, boar.getYRot()).scale(1.7), 0.18);
        RUSHES.put(boar.getUUID(), new Rush(boar.level().getGameTime(), null, new HashSet<>()));
        show(boar, ParticleTypes.CLOUD, boar.position(), 16, 0.3, SoundEvents.HOGLIN_ANGRY, 0.9F);
        return true;
    }

    /** Takes what an enemy holds or, from those that hold nothing, some of what they would leave; from each only once. */
    private static boolean steal(ServerPlayer raccoon) {
        var victim = SkillService.lookTarget(raccoon, STEAL_REACH);
        if (!(victim instanceof Mob mob) || !(victim instanceof Enemy) || calm(raccoon, victim)) return false;
        if (mob.getPersistentData().getBoolean(ROBBED)) {
            raccoon.displayClientMessage(Component.translatable("breed.medievalrpg.robbed"), true);
            return false;
        }
        var loot = new ArrayList<ItemStack>();
        // The soldiers and their lords hold on to their weapons.
        if (!(mob instanceof Renegade || firm(mob)) && !mob.getMainHandItem().isEmpty()) {
            loot.add(mob.getMainHandItem().copy());
            mob.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        } else if (!(mob instanceof Lord)) {
            var params = new LootParams.Builder(raccoon.serverLevel()).withParameter(LootContextParams.THIS_ENTITY, mob).withParameter(LootContextParams.ORIGIN, mob.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, raccoon.damageSources().playerAttack(raccoon)).withOptionalParameter(LootContextParams.ATTACKING_ENTITY, raccoon)
                    .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, raccoon).withLuck(raccoon.getLuck()).create(LootContextParamSets.ENTITY);
            var table = raccoon.getServer().reloadableRegistries().getLootTable(mob.getLootTable());
            for (int attempt = 0; attempt < 4 && loot.isEmpty(); attempt++) table.getRandomItems(params, stack -> {
                if (loot.isEmpty() && !stack.isEmpty()) loot.add(stack);
            });
        }
        mob.getPersistentData().putBoolean(ROBBED, true);
        mob.setTarget(raccoon);
        raccoon.swing(InteractionHand.MAIN_HAND, true);
        for (var stack : loot) {
            raccoon.displayClientMessage(Component.translatable("breed.medievalrpg.stole", stack.getHoverName(), stack.getCount()), true);
            raccoon.getInventory().placeItemBackInInventory(stack);
        }
        if (loot.isEmpty()) raccoon.displayClientMessage(Component.translatable("breed.medievalrpg.empty_pockets"), true);
        show(raccoon, loot.isEmpty() ? ParticleTypes.SMOKE : ParticleTypes.HAPPY_VILLAGER, mob.getBoundingBox().getCenter(), 10, 0.4, SoundEvents.ITEM_PICKUP, 0.7F);
        return true;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (RUSHES.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var rush = RUSHES.get(player.getUUID());
        if (rush == null) return;
        long age = player.level().getGameTime() - rush.since();
        boolean pounces = rush.prey() != null;
        if (age < 0 || age > (pounces ? POUNCE_LASTS : CHARGE_LASTS) || !player.isAlive() || pounces && (!rush.prey().isAlive() || age > 8 && player.onGround())) {
            RUSHES.remove(player.getUUID());
            return;
        }
        if (pounces) {
            if (!rush.prey().getBoundingBox().intersects(player.getBoundingBox().inflate(1))) return;
            RUSHES.remove(player.getUUID());
            strike(player, rush.prey(), POUNCE);
            rush.prey().addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 5), player);
            push(player, Vec3.ZERO, 0.1);
            show(player, ParticleTypes.SWEEP_ATTACK, rush.prey().getBoundingBox().getCenter(), 2, 0.3, SoundEvents.PLAYER_ATTACK_CRIT, 0.8F);
            return;
        }
        var ahead = Vec3.directionFromRotation(0, player.getYRot());
        for (var enemy : enemies(player, 5)) {
            if (rush.hit().contains(enemy.getId()) || !enemy.getBoundingBox().intersects(player.getBoundingBox().inflate(0.9))) continue;
            rush.hit().add(enemy.getId());
            strike(player, enemy, CHARGE);
            enemy.knockback(1.5, -ahead.x, -ahead.z);
            show(player, ParticleTypes.CRIT, enemy.getBoundingBox().getCenter(), 12, 0.3, SoundEvents.RAVAGER_ATTACK, 1.2F);
        }
    }

    /** As if they had never used it. */
    public static void forget(ServerPlayer player) {
        READY.remove(player.getUUID());
        RUSHES.remove(player.getUUID());
    }

    public static void strike(ServerPlayer player, LivingEntity enemy, float damage) {
        enemy.invulnerableTime = 0;
        enemy.hurt(player.damageSources().playerAttack(player), damage * strength(player));
        // The blow that follows must not wait.
        enemy.invulnerableTime = 0;
    }

    static void push(ServerPlayer player, Vec3 way, double up) {
        player.setDeltaMovement(way.x, up, way.z);
        player.hasImpulse = true;
        player.hurtMarked = true;
    }

    /** Whether {@code target} is minding its own business, or somebody of a village. */
    public static boolean calm(ServerPlayer player, LivingEntity target) {
        return !(target instanceof net.minecraft.world.entity.player.Player) && (!SkillService.enemy(player, target) || target instanceof NeutralMob && ((Mob) target).getTarget() == null);
    }

    /** The enemy {@code player} looks at, whoever of their own may be standing between; or null. */
    public static LivingEntity aimed(ServerPlayer player, double range) {
        return SkillService.lookTarget(player, range, one -> !calm(player, one));
    }

    public static List<LivingEntity> enemies(ServerPlayer player, double radius) {
        return SkillService.enemiesAround(player, radius).stream().filter(enemy -> !calm(player, enemy)).toList();
    }

    /** The player, those of its side and its own creatures. */
    static List<LivingEntity> allies(ServerPlayer player, double radius) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius), each -> each == player || each.isAlive()
                && (each instanceof ServerPlayer other ? !other.isSpectator() && (Sides.of(other) == Sides.of(player) || Parties.together(player, other))
                : each instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID()) || rpg.medievalrpg.npc.Kinfolk.is(each) && rpg.medievalrpg.npc.Families.related(player, each)));
    }

    public static void show(ServerPlayer player, ParticleOptions particle, Vec3 at, int count, double spread, SoundEvent sound, float pitch) {
        player.serverLevel().sendParticles(particle, at.x, at.y, at.z, count, spread, spread / 2, spread, 0.03);
        if (sound != null) player.level().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, 1, pitch);
    }
}
