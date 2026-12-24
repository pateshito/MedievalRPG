package rpg.medievalrpg.player.character;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.List;

/** What each species of the beastfolk is a little better at. None is worse than another at anything. */
public final class BreedGifts {
    /** How much of the usual distance a fox is seen from. */
    static final double FOX_SEEN = 0.8;
    static final float WOLF_PACK = 1.1F, TIGER_FIRST = 1.15F, LION_WOUNDED = 1.15F, BOAR_CHARGE = 1.15F;
    /** How far the companions of a wolf may be, and the share of its health a lion must have left. */
    private static final double PACK_RANGE = 12;
    private static final float WOUNDED = 0.4F;
    private static final double PANTHER_SPEED = 0.1;
    /** Highest light that is still darkness. */
    private static final int DARK = 7;
    /** One in so many lockpicks holds when it should have broken. */
    private static final int RACCOON_SAVES = 3;
    private static final int INTERVAL = 10;

    private record Gift(Breed breed, Holder<Attribute> attribute, double amount, Operation operation) {
        ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "breed_" + attribute.unwrapKey().orElseThrow().location().getPath().replace('.', '_'));
        }
    }

    private static final List<Gift> GIFTS = List.of(
            new Gift(Breed.CAT, Attributes.SAFE_FALL_DISTANCE, 4, Operation.ADD_VALUE),
            new Gift(Breed.BEAR, Attributes.ATTACK_KNOCKBACK, 0.5, Operation.ADD_VALUE),
            new Gift(Breed.RABBIT, Attributes.JUMP_STRENGTH, 0.06, Operation.ADD_VALUE),
            new Gift(Breed.FROG, Attributes.OXYGEN_BONUS, 1, Operation.ADD_VALUE),
            new Gift(Breed.FROG, NeoForgeMod.SWIM_SPEED, 0.2, Operation.ADD_MULTIPLIED_BASE));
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
        if (breed != PROWL.breed()) set(player, PROWL, false);
    }

    private static void set(ServerPlayer player, Gift gift, boolean has) {
        var attribute = player.getAttribute(gift.attribute());
        if (attribute == null || attribute.hasModifier(gift.id()) == has) return;
        if (has) attribute.addTransientModifier(new AttributeModifier(gift.id(), gift.amount(), gift.operation()));
        else attribute.removeModifier(gift.id());
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity().tickCount % INTERVAL == 0 && event.getEntity() instanceof ServerPlayer player && of(player) == Breed.PANTHER) {
            set(player, PROWL, player.level().getMaxLocalRawBrightness(net.minecraft.core.BlockPos.containing(player.getEyePosition())) <= DARK);
        }
    }

    public static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (of(event.getEntity()) == Breed.FOX) event.modifyVisibility(FOX_SEEN);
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
