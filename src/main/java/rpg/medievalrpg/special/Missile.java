package rpg.medievalrpg.special;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.Locale;

/** What alchemists and colossi throw: flasks, bombs and rocks that burst where they land. They break nothing. */
public final class Missile extends ThrowableItemProjectile {
    public enum Kind {
        FLASK(0, 1.15F), FIRE_FLASK(0, 1.15F), ACID_FLASK(0, 1.15F), BOMB(0, 1.05F), ROCK(0.75F, 1.15F), BOULDER(2, 0.95F);

        /** Size in blocks of a rock, 0 for what is drawn as an item. */
        public final float size;
        final float speed;

        Kind(float size, float speed) {
            this.size = size;
            this.speed = speed;
        }

        @Nullable
        static Kind of(String id) {
            for (var kind : values()) if (kind.name().toLowerCase(Locale.ROOT).equals(id)) return kind;
            return null;
        }

        boolean stone() {
            return size > 0;
        }
    }

    private static final int LIFE = 200;
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Missile.class, EntityDataSerializers.INT);
    private SkillCatalog.Effect effect;
    private double power;

    public Missile(EntityType<? extends Missile> type, Level level) {
        super(type, level);
    }

    private Missile(ServerPlayer thrower, Kind kind, SkillCatalog.Effect effect, double power) {
        super(Specials.MISSILE.get(), thrower, thrower.level());
        this.effect = effect;
        this.power = power;
        entityData.set(KIND, kind.ordinal());
        setItem(kind.stone() ? rock(thrower) : new ItemStack(switch (kind) {
            case FIRE_FLASK -> Items.FIRE_CHARGE;
            case ACID_FLASK -> Items.EXPERIENCE_BOTTLE;
            case BOMB -> Items.TNT;
            default -> Specials.PLAGUE_FLASK.get();
        }));
    }

    /** Throws what {@code effect} says where {@code thrower} looks, or lets it fall around them. */
    static void volley(ServerPlayer thrower, Kind kind, SkillCatalog.Effect effect, double power) {
        int shots = (int) Math.max(1, effect.value("shots"));
        power *= 1 + SkillService.bonus(thrower, "throw_damage");
        var random = thrower.getRandom();
        for (int i = 0; i < shots; i++) {
            var missile = new Missile(thrower, kind, effect, power);
            if (effect.value("ring") > 0) {
                double angle = Math.PI * 2 * i / shots;
                missile.setPos(thrower.getX() + Math.cos(angle) * 5, thrower.getY() + 9 + random.nextDouble() * 5, thrower.getZ() + Math.sin(angle) * 5);
                missile.setDeltaMovement(0, -0.4, 0);
            } else {
                float spread = shots == 1 ? 0 : (i - (shots - 1) / 2F) * 9;
                missile.shootFromRotation(thrower, thrower.getXRot() - 4 + (shots == 1 ? 0 : random.nextFloat() * 6 - 3), thrower.getYRot() + spread, 0, kind.speed, shots == 1 ? 0.5F : 2);
            }
            thrower.level().addFreshEntity(missile);
        }
        thrower.level().playSound(null, thrower.blockPosition(), kind.stone() ? SoundEvents.STONE_BREAK : SoundEvents.WITCH_THROW, thrower.getSoundSource(), 1, kind.stone() ? 0.6F : 0.9F);
    }

    /** A piece of whatever they stand on, if it is something as hard as a rock. */
    private static ItemStack rock(ServerPlayer thrower) {
        var under = thrower.getBlockStateOn();
        boolean good = under.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE) && under.isCollisionShapeFullBlock(thrower.level(), thrower.getOnPos()) && under.getBlock().asItem() instanceof BlockItem;
        return new ItemStack(good ? under.getBlock() : Blocks.COBBLESTONE);
    }

    public Kind kind() {
        return Kind.values()[Math.clamp(entityData.get(KIND), 0, Kind.values().length - 1)];
    }

    /** What a rock is made of. */
    public BlockState stone() {
        return getItem().getItem() instanceof BlockItem block ? block.getBlock().defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(KIND, 0);
    }

    @Override
    protected Item getDefaultItem() {
        return Items.COBBLESTONE;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.045;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && tickCount > LIFE) discard();
        if (level().isClientSide() && kind() == Kind.FLASK) level().addParticle(Plague.GREEN, getX(), getY(), getZ(), 0, 0, 0);
        if (level().isClientSide() && kind() == Kind.FIRE_FLASK) level().addParticle(ParticleTypes.SMALL_FLAME, getX(), getY(), getZ(), 0, 0, 0);
    }

    /** It flies over those on the side of the thrower. */
    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && !(target instanceof Missile) && !(getOwner() instanceof ServerPlayer thrower && target instanceof LivingEntity living && !SkillService.hostileTo(thrower, living));
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) return;
        if (effect != null && getOwner() instanceof ServerPlayer thrower && thrower.level() == level) {
            var direct = hit instanceof EntityHitResult struck ? struck.getEntity() : null;
            var at = direct == null ? hit.getLocation() : direct.getBoundingBox().getCenter();
            double radius = effect.value("radius");
            // Whoever it hits, if it can be hurt at all, and the enemies around.
            for (var target : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius + 1), target -> target == direct ? SkillService.hostileTo(thrower, target)
                    : SkillService.enemy(thrower, target) && target.getBoundingBox().distanceToSqr(at) <= radius * radius)) {
                Blows.strike(thrower, this, target, effect, target == direct ? power : power * 0.8, at);
            }
            show(level, radius);
        }
        discard();
    }

    private void show(ServerLevel level, double radius) {
        var kind = kind();
        double spread = radius / 3;
        if (kind.stone()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, stone()), getX(), getY() + 0.2, getZ(), kind == Kind.BOULDER ? 160 : 50, spread, 0.3, spread, 0.2);
            level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.2, getZ(), kind == Kind.BOULDER ? 24 : 8, spread, 0.2, spread, 0.05);
            level.playSound(null, blockPosition(), kind == Kind.BOULDER ? SoundEvents.GENERIC_EXPLODE.value() : SoundEvents.DEEPSLATE_BREAK, getSoundSource(), 1, 0.6F);
            return;
        }
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, getItem()), getX(), getY(), getZ(), 10, 0.1, 0.1, 0.1, 0.12);
        switch (kind) {
            case FLASK -> level.sendParticles(Plague.GREEN, getX(), getY() + 0.3, getZ(), 50, spread, 0.4, spread, 0);
            case ACID_FLASK -> level.sendParticles(ParticleTypes.ITEM_SLIME, getX(), getY() + 0.3, getZ(), 50, spread, 0.3, spread, 0.1);
            default -> {
                level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.3, getZ(), 40, spread, 0.3, spread, 0.05);
                if (kind == Kind.BOMB) level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.3, getZ(), 2, spread / 2, 0.2, spread / 2, 0);
            }
        }
        level.playSound(null, blockPosition(), kind == Kind.BOMB ? SoundEvents.GENERIC_EXPLODE.value() : SoundEvents.SPLASH_POTION_BREAK, getSoundSource(), 0.9F, 1);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
