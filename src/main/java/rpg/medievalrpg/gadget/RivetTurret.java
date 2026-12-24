package rpg.medievalrpg.gadget;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.item.Unusable;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.robot.ScrapShot;
import rpg.medievalrpg.robot.Specialty;
import rpg.medievalrpg.robot.WrenchItem;

import java.util.Optional;
import java.util.UUID;

/**
 * Shoots rivets by itself at the enemies of its gnome, on scrap and coal. Only the last one that each gnome set up or
 * touched works, and only while they are in the same world. Out of health it falls apart into its item, unusable until it
 * is mended.
 */
public final class RivetTurret extends Mob implements OwnableEntity {
    public static final int HEALTH = 24;
    private static final double RANGE = 12;
    private static final double DAMAGE = 3;
    private static final int INTERVAL = 25;
    private static final int MOST_SCRAP = 64;
    /** Shots in a piece of coal, and the coal that fits. */
    private static final int COAL = 24;
    private static final int MOST_COAL = 8;
    private static final float MENDS = 4;
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(RivetTurret.class, EntityDataSerializers.OPTIONAL_UUID);
    /** What it was before being set up, with its name and whatever else it had. */
    private ItemStack item = ItemStack.EMPTY;
    private int scrap;
    private int steam;
    private int cooldown;
    @Nullable
    private LivingEntity aimed;

    public RivetTurret(EntityType<? extends RivetTurret> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        // The one of a creature would turn its head back.
        lookControl = new net.minecraft.world.entity.ai.control.LookControl(this) {
            @Override
            public void tick() {}
        };
    }

    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.ARMOR, 6).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    /** Before it is put in the world: who it belongs to and the item it comes from. */
    void setUp(ServerPlayer owner, ItemStack from) {
        item = from;
        entityData.set(OWNER, Optional.of(owner.getUUID()));
        yBodyRot = yBodyRotO = yHeadRot = yHeadRotO = getYRot();
        setHealth(Math.max(1, getMaxHealth() * (1 - from.getDamageValue() / (float) from.getMaxDamage())));
        if (from.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) setCustomName(from.getHoverName());
        choose(owner);
    }

    private void choose(ServerPlayer owner) {
        owner.setData(ModAttachments.TURRET, Optional.of(getUUID()));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
    }

    @Override
    @Nullable
    public UUID getOwnerUUID() {
        return entityData.get(OWNER).orElse(null);
    }

    public int scrap() {
        return scrap;
    }

    public int steam() {
        return steam;
    }

    // ---- shooting

    /** The gnome it works for now, or null if it does not. */
    @Nullable
    private ServerPlayer gnome(ServerLevel level) {
        var owner = getOwnerUUID() == null ? null : level.getServer().getPlayerList().getPlayer(getOwnerUUID());
        return owner != null && owner.level() == level && owner.getData(ModAttachments.TURRET).filter(getUUID()::equals).isPresent() && Gnomes.is(owner) ? owner : null;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) return;
        if (cooldown > 0) cooldown--;
        if (scrap <= 0 || steam <= 0) {
            aimed = null;
            return;
        }
        if (tickCount % 40 == 0) level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1.05, getZ(), 1, 0.05, 0, 0.05, 0.01);
        if (aimed != null && (!aimed.isAlive() || aimed.distanceToSqr(this) > RANGE * RANGE)) aimed = null;
        if (tickCount % 5 == 0) {
            var gnome = gnome(level);
            aimed = gnome == null ? null : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(RANGE),
                            target -> target.distanceToSqr(this) < RANGE * RANGE && Steam.threatens(gnome, target) && hasLineOfSight(target)).stream()
                    .min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (aimed != null && cooldown <= 0) shoot(level, gnome, aimed);
        }
        if (aimed != null) aim(aimed);
    }

    private Vec3 way(LivingEntity target) {
        return target.getBoundingBox().getCenter().subtract(getEyePosition());
    }

    private void aim(LivingEntity target) {
        var way = way(target);
        yHeadRot = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
        setXRot((float) -(Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG));
    }

    private void shoot(ServerLevel level, ServerPlayer gnome, LivingEntity target) {
        aim(target);
        scrap--;
        steam--;
        cooldown = Specialty.INVENTION.rank(gnome) >= 2 ? (int) (INTERVAL * Specialty.TURRET_PACE) : INTERVAL;
        var way = way(target);
        var from = getEyePosition().add(way.normalize().scale(0.6));
        var shot = new ScrapShot(level, gnome, (float) Gnomes.craft(gnome, DAMAGE));
        shot.setPos(from);
        // A little higher the farther it is, for the fall of the rivet.
        shot.shoot(way.x, way.y + way.lengthSqr() * 0.0025, way.z, 2, 1);
        level.addFreshEntity(shot);
        // Whoever was calm goes for what is shooting at them.
        if (target instanceof Mob mob && mob.getTarget() == null) mob.setTarget(this);
        level.sendParticles(ParticleTypes.CLOUD, from.x, from.y, from.z, 3, 0.05, 0.05, 0.05, 0.02);
        playSound(SoundEvents.DISPENSER_LAUNCH, 0.6F, 1.6F);
    }

    // ---- serving it

    /** What it has left. */
    Component load() {
        return Component.translatable("gadget.medievalrpg.turret_load", scrap, (steam + COAL - 1) / COAL, Math.round(getHealth()), HEALTH);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer user)) return InteractionResult.PASS;
        if (Gadgets.refuses(user)) return InteractionResult.CONSUME;
        if (!user.getUUID().equals(getOwnerUUID())) {
            user.displayClientMessage(Component.translatable("gadget.medievalrpg.not_yours"), true);
            return InteractionResult.CONSUME;
        }
        if (user.isSecondaryUseActive()) {
            takeApart(user);
            return InteractionResult.CONSUME;
        }
        choose(user);
        var stack = user.getItemInHand(hand);
        if (stack.is(Robots.SCRAP.get())) {
            int more = Math.min(MOST_SCRAP - scrap, stack.getCount());
            scrap += more;
            if (more > 0) playSound(SoundEvents.CHAIN_PLACE, 0.8F, 1.2F);
            stack.consume(more, user);
        } else if (stack.is(ItemTags.COALS)) {
            int more = Math.min(MOST_COAL - (steam + COAL - 1) / COAL, stack.getCount());
            steam += more * COAL;
            if (more > 0) playSound(SoundEvents.GRAVEL_PLACE, 0.8F, 0.8F);
            stack.consume(more, user);
        } else if (stack.getItem() instanceof WrenchItem wrench && getHealth() < getMaxHealth() && !user.getCooldowns().isOnCooldown(wrench)) {
            if (!user.hasInfiniteMaterials() && !rpg.medievalrpg.robot.SteamRobot.takeScrap(user.getInventory())) {
                user.displayClientMessage(Component.translatable("robot.medievalrpg.no_scrap"), true);
                return InteractionResult.CONSUME;
            }
            heal(MENDS);
            user.getCooldowns().addCooldown(wrench, 8);
            playSound(SoundEvents.ANVIL_USE, 0.4F, 1.6F);
        }
        user.displayClientMessage(load(), true);
        return InteractionResult.SUCCESS;
    }

    /** Its item, as worn as it is, followed by what it was loaded with. */
    private java.util.List<ItemStack> parts() {
        var all = new java.util.ArrayList<ItemStack>();
        var self = item.isEmpty() ? new ItemStack(Gadgets.RIVET_TURRET.get()) : item.copy();
        if (getHealth() <= 0) Unusable.mark(self, null);
        else self.setDamageValue(Math.min(self.getMaxDamage() - 1, Math.round(self.getMaxDamage() * (1 - getHealth() / getMaxHealth()))));
        all.add(self);
        if (scrap > 0) all.add(new ItemStack(Robots.SCRAP.get(), scrap));
        // A piece already in the fire is lost.
        if (steam >= COAL) all.add(new ItemStack(Items.COAL, steam / COAL));
        return all;
    }

    private void takeApart(ServerPlayer user) {
        parts().forEach(user.getInventory()::placeItemBackInInventory);
        playSound(SoundEvents.CHAIN_BREAK, 0.8F, 1.1F);
        discard();
    }

    // ---- damage

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (source.is(DamageTypeTags.IS_DROWNING)) return true;
        if (source.getEntity() instanceof Player attacker) {
            if (attacker.getUUID().equals(getOwnerUUID())) return true;
            if (getOwner() instanceof Player owner && !attacker.canHarmPlayer(owner)) return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public void die(DamageSource source) {
        if (!(level() instanceof ServerLevel level) || isRemoved()) return;
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            parts().forEach(this::spawnAtLocation);
            level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.6, getZ(), 1, 0, 0, 0, 0);
            playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 1.7F);
            if (getOwner() instanceof ServerPlayer owner) owner.displayClientMessage(Component.translatable("gadget.medievalrpg.turret_broken"), true);
        }
        discard();
    }

    /** Nobody can go down for it: it goes back to its gnome, if they are playing. */
    @Override
    protected void onBelowWorld() {
        if (level() instanceof ServerLevel level && getOwnerUUID() != null && level.getServer().getPlayerList().getPlayer(getOwnerUUID()) instanceof ServerPlayer owner) {
            parts().forEach(owner.getInventory()::placeItemBackInInventory);
        }
        discard();
    }

    // ---- a machine, not a creature

    /** It stands as it was set up and only turns its head. */
    @Override
    protected float tickHeadTurn(float yaw, float speed) {
        yBodyRot = getYRot();
        return speed;
    }

    @Override
    protected void registerGoals() {}

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    @Nullable
    public ItemStack getPickResult() {
        return new ItemStack(Gadgets.RIVET_TURRET.get());
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (getOwnerUUID() != null) tag.putUUID("Owner", getOwnerUUID());
        if (!item.isEmpty()) tag.put("Item", item.save(registryAccess()));
        tag.putInt("Scrap", scrap);
        tag.putInt("Steam", steam);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(OWNER, tag.hasUUID("Owner") ? Optional.of(tag.getUUID("Owner")) : Optional.empty());
        item = ItemStack.parseOptional(registryAccess(), tag.getCompound("Item"));
        scrap = Mth.clamp(tag.getInt("Scrap"), 0, MOST_SCRAP);
        steam = Mth.clamp(tag.getInt("Steam"), 0, MOST_COAL * COAL);
    }
}
