package rpg.medievalrpg.caravan;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Those who go with a caravan: whoever drives it, up on the cart, and the guard who walks beside it. */
public final class Carter extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> GUARDS = SynchedEntityData.defineId(Carter.class, EntityDataSerializers.BOOLEAN), FEMALE = SynchedEntityData.defineId(Carter.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> RACE = SynchedEntityData.defineId(Carter.class, EntityDataSerializers.STRING);
    /** How far from its cart the guard goes after somebody, and from where it catches up at once. */
    private static final double CHASE = 14, LOST = 24;
    @Nullable BlockPos village;
    @Nullable CaravanCart cart;

    public Carter(EntityType<? extends Carter> type, Level level) {
        super(type, level);
    }

    static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.STEP_HEIGHT, 1).add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    void dress(ResourceLocation race, boolean guards) {
        entityData.set(RACE, race.toString());
        entityData.set(GUARDS, guards);
        entityData.set(FEMALE, random.nextBoolean());
        if (guards) setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(GUARDS, false).define(FEMALE, false).define(RACE, "medievalrpg:human");
    }

    public boolean guards() {
        return entityData.get(GUARDS);
    }

    public boolean female() {
        return entityData.get(FEMALE);
    }

    public ResourceLocation race() {
        var race = ResourceLocation.tryParse(entityData.get(RACE));
        return race == null ? rpg.medievalrpg.village.Culture.HUMAN : race;
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("entity.medievalrpg.carter" + (guards() ? ".guard" : ""));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.3, true));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 7, 0.4F));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
                foe -> guards() && cart != null && foe.distanceToSqr(cart) < CHASE * CHASE && (foe.getType().is(EntityTypeTags.UNDEAD) || foe instanceof Spider)));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (cart == null || cart.isRemoved() || isPassenger() || !guards() || tickCount % 5 != 0) return;
        double far = distanceToSqr(cart);
        if (far > LOST * LOST) {
            setTarget(null);
            var at = Convoy.stand(cart.level(), cart.side());
            getNavigation().stop();
            teleportTo(at.x, at.y, at.z);
            return;
        }
        if (getTarget() != null) {
            if (far > CHASE * CHASE) setTarget(null);
            return;
        }
        var side = cart.side();
        double off = side.subtract(position()).horizontalDistance();
        if (off > 1.2) getNavigation().moveTo(side.x, side.y, side.z, off > 4 ? 1.35 : 1);
        else if (getNavigation().isDone()) setYBodyRot(cart.getYRot());
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return Convoy.ask(this, village, player, hand);
    }

    @Override
    protected void checkFallDamage(double y, boolean ground, BlockState state, BlockPos pos) {
        resetFallDistance();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurt(source, amount);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity other) {}

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return vehicle instanceof CaravanCart;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }
}
