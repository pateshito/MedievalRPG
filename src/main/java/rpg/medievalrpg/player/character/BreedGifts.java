package rpg.medievalrpg.player.character;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What each species of the beastfolk is better at, always with something to see or feel. None is worse than another at
 * anything. What they do with their key is in {@link BreedPowers}.
 */
public final class BreedGifts {
    /** How much of the usual distance a fox is seen from, on foot and crouching. */
    static final double FOX_SEEN = 0.5, FOX_HIDDEN = 0.15;
    static final float WOLF_PACK = 1.2F, TIGER_FIRST = 1.35F, LION_WOUNDED = 1.25F, BOAR_CHARGE = 1.35F;
    /** How far the companions of a wolf may be, and for how many ticks it sees whoever it has wounded. */
    private static final double PACK_RANGE = 12;
    private static final int SCENT = 160;
    /** The share of its health a lion must have left, how far its roar reaches and the ticks from one to the next. */
    private static final float WOUNDED = 0.4F;
    private static final double ROAR_RANGE = 6;
    private static final int ROAR_COOLDOWN = 600;
    private static final int BEAR_DAZE = 40;
    private static final double PANTHER_SPEED = 0.2;
    /** Highest light that is still darkness. */
    private static final int DARK = 7;
    /** The night sight of a panther, renewed before the last ten seconds, when it would flicker. */
    private static final int SIGHT = 260, SIGHT_LEFT = 220;
    /** One in so many lockpicks holds when it should have broken, and one in so many enemies leaves something more. */
    private static final int RACCOON_SAVES = 2, RACCOON_FINDS = 3;
    private static final int INTERVAL = 10;
    /** When each lion roared last. */
    private static final Map<UUID, Long> ROARED = new HashMap<>();

    private record Gift(Breed breed, Holder<Attribute> attribute, double amount, Operation operation) {
        ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, breed.getSerializedName() + "_breed_" + attribute.unwrapKey().orElseThrow().location().getPath().replace('.', '_'));
        }
    }

    private static final List<Gift> GIFTS = List.of(
            new Gift(Breed.FOX, Attributes.SNEAKING_SPEED, 0.3, Operation.ADD_VALUE),
            new Gift(Breed.CAT, Attributes.SAFE_FALL_DISTANCE, 8, Operation.ADD_VALUE),
            new Gift(Breed.BEAR, Attributes.ATTACK_KNOCKBACK, 1, Operation.ADD_VALUE),
            new Gift(Breed.BEAR, Attributes.KNOCKBACK_RESISTANCE, 0.5, Operation.ADD_VALUE),
            new Gift(Breed.RABBIT, Attributes.JUMP_STRENGTH, 0.15, Operation.ADD_VALUE),
            new Gift(Breed.RABBIT, Attributes.SAFE_FALL_DISTANCE, 3, Operation.ADD_VALUE));
    private static final Gift PROWL = new Gift(Breed.PANTHER, Attributes.MOVEMENT_SPEED, PANTHER_SPEED, Operation.ADD_MULTIPLIED_BASE);

    private BreedGifts() {}

    /** The species of {@code entity}, or null if it is not a player of the beastfolk. */
    @Nullable
    public static Breed of(@Nullable Entity entity) {
        if (!(entity instanceof ServerPlayer player)) return null;
        var identity = player.getData(ModAttachments.PLAYER_PROFILE).character().orElse(null);
        return identity == null || !identity.race().equals(Breed.RACE) ? null : identity.appearance().breed();
    }

    /** Gives {@code player} the attributes of their species, instead of those they had from another. */
    public static void apply(ServerPlayer player) {
        var breed = of(player);
        for (var gift : GIFTS) set(player, gift, gift.breed() == breed);
        if (breed != PROWL.breed()) prowl(player, false);
    }

    private static void set(ServerPlayer player, Gift gift, boolean has) {
        var attribute = player.getAttribute(gift.attribute());
        if (attribute == null || attribute.hasModifier(gift.id()) == has) return;
        if (has) attribute.addTransientModifier(new AttributeModifier(gift.id(), gift.amount(), gift.operation()));
        else attribute.removeModifier(gift.id());
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().tickCount % INTERVAL == 0 && event.getEntity() instanceof ServerPlayer player && of(player) == Breed.PANTHER) {
            prowl(player, player.level().getMaxLocalRawBrightness(net.minecraft.core.BlockPos.containing(player.getEyePosition())) <= DARK);
        }
    }

    /** In the dark a panther runs and sees; the sight of a potion is left alone. */
    private static void prowl(ServerPlayer player, boolean dark) {
        boolean had = player.getAttribute(PROWL.attribute()).hasModifier(PROWL.id());
        set(player, PROWL, dark);
        var sight = player.getEffect(MobEffects.NIGHT_VISION);
        if (dark && (sight == null || sight.isAmbient() && sight.getDuration() < SIGHT_LEFT)) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, SIGHT, 0, true, false, true));
        } else if (!dark && had && sight != null && sight.isAmbient() && sight.getDuration() <= SIGHT) {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
    }

    public static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (of(event.getEntity()) == Breed.FOX) event.modifyVisibility(event.getEntity().isCrouching() ? FOX_HIDDEN : FOX_SEEN);
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer attacker) || event.getEntity() == attacker || event.getAmount() <= 0) return;
        boolean melee = source.getDirectEntity() == attacker && source.is(DamageTypes.PLAYER_ATTACK);
        if (!melee && !(source.getDirectEntity() instanceof AbstractArrow)) return;
        float times = times(attacker, event.getEntity(), melee);
        if (times != 1) event.setAmount(event.getAmount() * times);
    }

    /** How much harder a blow of {@code attacker} hits {@code target}. */
    static float times(ServerPlayer attacker, LivingEntity target, boolean melee) {
        var breed = of(attacker);
        if (breed == null) return 1;
        return switch (breed) {
            case WOLF -> inPack(attacker, target) ? WOLF_PACK : 1;
            case TIGER -> target.getHealth() >= target.getMaxHealth() ? TIGER_FIRST : 1;
            case LION -> attacker.getHealth() <= attacker.getMaxHealth() * WOUNDED ? LION_WOUNDED : 1;
            case BOAR -> melee && attacker.isSprinting() ? BOAR_CHARGE : 1;
            default -> 1;
        };
    }

    /** What is seen of a blow that landed, and the roar of a lion that has been badly hurt. */
    public static void onDamaged(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0) return;
        var target = event.getEntity();
        if (of(target) == Breed.LION && target.isAlive() && target.getHealth() <= target.getMaxHealth() * WOUNDED) wounded((ServerPlayer) target);
        var source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer attacker) || target == attacker) return;
        boolean melee = source.getDirectEntity() == attacker && source.is(DamageTypes.PLAYER_ATTACK);
        if (!melee && !(source.getDirectEntity() instanceof AbstractArrow)) return;
        var breed = of(attacker);
        if (breed == null) return;
        switch (breed) {
            case WOLF -> target.addEffect(new MobEffectInstance(MobEffects.GLOWING, SCENT, 0, true, false));
            case TIGER -> {
                if (target.getHealth() + event.getNewDamage() >= target.getMaxHealth()) show(target, ParticleTypes.CRIT, SoundEvents.OCELOT_HURT, 0.7F);
            }
            case BEAR -> {
                if (melee) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, BEAR_DAZE, 2), attacker);
            }
            case BOAR -> {
                if (!melee || !attacker.isSprinting()) return;
                var way = attacker.getLookAngle();
                target.knockback(1.2, -way.x, -way.z);
                show(target, ParticleTypes.CLOUD, SoundEvents.RAVAGER_ATTACK, 1.2F);
            }
            default -> {}
        }
    }

    private static void show(LivingEntity target, SimpleParticleType particle, SoundEvent sound, float pitch) {
        if (!(target.level() instanceof ServerLevel level)) return;
        level.sendParticles(particle, target.getX(), target.getY(0.6), target.getZ(), 14, 0.3, 0.3, 0.3, 0.15);
        level.playSound(null, target.blockPosition(), sound, SoundSource.PLAYERS, 0.8F, pitch);
    }

    /** The roar that comes by itself, once in a while. */
    private static void wounded(ServerPlayer lion) {
        long now = lion.level().getGameTime();
        Long last = ROARED.get(lion.getUUID());
        // Another world may have an earlier time.
        if (last != null && now >= last && now - last < ROAR_COOLDOWN) return;
        ROARED.put(lion.getUUID(), now);
        roar(lion);
    }

    /** Throws back and weakens the enemies around a lion. */
    static boolean roar(ServerPlayer lion) {
        for (var enemy : SkillService.enemiesAround(lion, ROAR_RANGE)) {
            enemy.knockback(1.3, lion.getX() - enemy.getX(), lion.getZ() - enemy.getZ());
            enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120), lion);
        }
        var level = lion.serverLevel();
        level.sendParticles(ParticleTypes.SONIC_BOOM, lion.getX(), lion.getEyeY(), lion.getZ(), 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.CLOUD, lion.getX(), lion.getY(0.5), lion.getZ(), 40, 1.5, 0.4, 1.5, 0.2);
        level.playSound(null, lion.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.2F, 1.2F);
        return true;
    }

    /** Creepers run from people who are cats as they do from cats. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Creeper creeper)) return;
        creeper.goalSelector.addGoal(1, new AvoidEntityGoal<>(creeper, Player.class, 8, 1, 1.3, person -> of(person) == Breed.CAT));
    }

    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Creeper && of(event.getNewAboutToBeSetTarget()) == Breed.CAT) event.setCanceled(true);
    }

    /** A raccoon finds one more of something an enemy left, never of what it was carrying. */
    public static void onDrops(LivingDropsEvent event) {
        var victim = event.getEntity();
        if (!(victim instanceof Enemy) || !(event.getSource().getEntity() instanceof ServerPlayer player) || of(player) != Breed.RACCOON
                || player.getRandom().nextInt(RACCOON_FINDS) != 0) return;
        var found = event.getDrops().stream().map(ItemEntity::getItem).filter(stack -> stack.isStackable()
                && !victim.isHolding(held -> ItemStack.isSameItem(held, stack))).toList();
        if (found.isEmpty()) return;
        var more = found.get(player.getRandom().nextInt(found.size())).copyWithCount(1);
        event.getDrops().add(new ItemEntity(victim.level(), victim.getX(), victim.getY(0.5), victim.getZ(), more));
        show(victim, ParticleTypes.HAPPY_VILLAGER, SoundEvents.ITEM_PICKUP, 0.6F);
    }

    /** Whether another player or a creature of their own fights beside {@code wolf}. */
    private static boolean inPack(ServerPlayer wolf, LivingEntity target) {
        return !wolf.level().getEntitiesOfClass(LivingEntity.class, wolf.getBoundingBox().inflate(PACK_RANGE), each -> each != wolf && each != target && each.isAlive()
                && (each instanceof ServerPlayer other ? !other.isSpectator()
                : each instanceof OwnableEntity pet && wolf.getUUID().equals(pet.getOwnerUUID()))).isEmpty();
    }

    /** Whether the lockpick that should break now holds in the hands of {@code player}. */
    public static boolean savesLockpick(ServerPlayer player) {
        return of(player) == Breed.RACCOON && player.getRandom().nextInt(RACCOON_SAVES) == 0;
    }
}
