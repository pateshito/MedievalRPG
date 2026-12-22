package rpg.medievalrpg.stronghold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.stronghold.Faction.Role;

/**
 * The lord of a great fortress, an orc the four peoples obey. He shakes the ground after a warning, leaps on those who
 * keep away and calls guards of every people when he is at two thirds and at one third of his strength; from then on he is
 * faster and hits harder. He never goes far from his hall, and heals if nobody fights him.
 */
public final class Warlord extends Renegade {
    static final double HEALTH = 450, DAMAGE = 15, SPEED = 0.29;
    /** How far from his seat he follows anybody. */
    private static final int LEASH = 30;
    private static final int SLAM_TICKS = 110, WARNING = 22, LEAP_TICKS = 130, REST_TICKS = 200;
    private static final double SLAM_REACH = 6;
    private final ServerBossEvent bar = (ServerBossEvent) new ServerBossEvent(Component.translatable("entity.medievalrpg.warlord"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6).setDarkenScreen(true);
    /** How many times he has called for help. */
    private int calls;
    private int slam = SLAM_TICKS, leap = LEAP_TICKS, warning, rest;
    private boolean leaping;

    public Warlord(EntityType<? extends Warlord> type, Level level) {
        super(type, level, Faction.ORC);
        if (!level.isClientSide) {
            takeUp(Role.WARLORD);
            harden();
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return Renegade.attributes(Faction.ORC).add(Attributes.MAX_HEALTH, HEALTH).add(Attributes.ATTACK_DAMAGE, DAMAGE)
                .add(Attributes.ARMOR, 14).add(Attributes.ARMOR_TOUGHNESS, 6).add(Attributes.MOVEMENT_SPEED, SPEED).add(Attributes.SCALE, 1.5)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_KNOCKBACK, 1).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.FOLLOW_RANGE, 36)
                .add(Attributes.SAFE_FALL_DISTANCE, 20);
    }

    /** His own strength: that of his people and role is for others. */
    private void harden() {
        base(Attributes.MAX_HEALTH, HEALTH);
        base(Attributes.ATTACK_DAMAGE, calls > 1 ? DAMAGE * 1.3 : DAMAGE);
        base(Attributes.MOVEMENT_SPEED, calls > 1 ? SPEED * 1.2 : SPEED);
        base(Attributes.ARMOR, 14);
        base(Attributes.SCALE, 1.5);
        xpReward = 500;
        setHealth(getMaxHealth());
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        var level = (ServerLevel) level();
        bar.setProgress(getHealth() / getMaxHealth());
        if (tickCount % 20 == 0) bar.setName(getDisplayName());
        if (hasRestriction() && getRestrictCenter().distToCenterSqr(position()) > LEASH * LEASH) {
            goHome(level);
            return;
        }
        var target = getTarget();
        if (target == null || !target.isAlive()) {
            warning = 0;
            if (++rest > REST_TICKS && rest % 10 == 0 && getHealth() < getMaxHealth()) heal(6);
            return;
        }
        rest = 0;
        if (hasRestriction() && getRestrictCenter().distToCenterSqr(target.position()) > LEASH * LEASH) setTarget(null);
        if (getHealth() < getMaxHealth() * (calls == 0 ? 2 / 3F : 1 / 3F) && calls < 2) call(level);
        if (leaping) {
            if (onGround() && leap < LEAP_TICKS - 6) {
                leaping = false;
                shake(level);
            }
        } else if (warning > 0) {
            getNavigation().stop();
            setDeltaMovement(0, getDeltaMovement().y, 0);
            ring(level);
            if (--warning == 0) shake(level);
        } else if (--slam <= 0 && distanceToSqr(target) < SLAM_REACH * SLAM_REACH) {
            slam = calls > 1 ? SLAM_TICKS * 2 / 3 : SLAM_TICKS;
            warning = WARNING;
            playSound(SoundEvents.RAVAGER_ROAR, 2, 0.7F);
        }
        double far = distanceToSqr(target);
        if (--leap <= 0 && warning == 0 && onGround() && far > 6 * 6 && far < 18 * 18 && hasLineOfSight(target)) {
            leap = LEAP_TICKS;
            leaping = true;
            var way = target.position().subtract(position());
            setDeltaMovement(new Vec3(way.x * 0.13, 0.55 + Math.max(0, way.y) * 0.08, way.z * 0.13));
            hasImpulse = true;
            playSound(SoundEvents.GOAT_LONG_JUMP, 2, 0.5F);
        }
    }

    /** The circle his blow will reach, for those who want to leave it. */
    private void ring(ServerLevel level) {
        for (int k = 0; k < 24; k++) {
            double angle = k * Math.PI / 12;
            level.sendParticles(ParticleTypes.FLAME, getX() + Math.cos(angle) * SLAM_REACH, getY() + 0.15, getZ() + Math.sin(angle) * SLAM_REACH, 1, 0, 0, 0, 0);
        }
    }

    private void shake(ServerLevel level) {
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACKSTONE.defaultBlockState()), getX(), getY() + 0.2, getZ(), 160, SLAM_REACH / 2, 0.2, SLAM_REACH / 2, 0.3);
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.5, getZ(), 6, 2, 0.2, 2, 0);
        playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, 0.7F);
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.8F;
        for (var victim : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SLAM_REACH, 2, SLAM_REACH),
                victim -> victim.isAlive() && !isAlliedTo(victim) && distanceToSqr(victim) < SLAM_REACH * SLAM_REACH)) {
            if (!victim.hurt(damageSources().mobAttack(this), damage)) continue;
            var away = victim.position().subtract(position()).multiply(1, 0, 1).normalize();
            victim.push(away.x * 0.9, 0.5, away.z * 0.9);
            victim.hurtMarked = true;
        }
    }

    /** Guards of the four peoples come through the doors of the hall. */
    private void call(ServerLevel level) {
        calls++;
        float health = getHealth();
        harden();
        setHealth(health);
        playSound(SoundEvents.RAID_HORN.value(), 6, 0.8F);
        for (var player : bar.getPlayers()) player.displayClientMessage(Component.translatable("entity.medievalrpg.warlord.call_" + calls).withStyle(ChatFormatting.RED), true);
        for (var faction : Faction.values()) {
            if (faction == Faction.TROLL && calls == 1) continue;
            for (int tries = 0; tries < 12; tries++) {
                double angle = random.nextDouble() * Math.PI * 2, far = 5 + random.nextInt(6);
                var pos = BlockPos.containing(getX() + Math.cos(angle) * far, getY() + 0.5, getZ() + Math.sin(angle) * far);
                var type = Strongholds.type(faction);
                if (level.getBlockState(pos.below()).isAir() || !level.noCollision(type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) continue;
                var guard = type.create(level);
                if (guard == null) break;
                guard.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360, 0);
                guard.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null);
                guard.takeUp(faction == Faction.GOBLIN ? Role.SOLDIER : Role.GUARD);
                guard.setTarget(getTarget());
                level.addFreshEntity(guard);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, guard.getX(), guard.getY(0.5), guard.getZ(), 20, 0.4, 0.8, 0.4, 0.02);
                break;
            }
        }
    }

    private void goHome(ServerLevel level) {
        var post = getRestrictCenter();
        setTarget(null);
        getNavigation().stop();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY(0.5), getZ(), 40, 0.6, 1, 0.6, 0.02);
        teleportTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
        leaping = false;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel level) || !dead) return;
        var winner = source.getEntity() instanceof ServerPlayer player ? player : null;
        var message = winner == null ? Component.translatable("entity.medievalrpg.warlord.fell", getDisplayName())
                : Component.translatable("entity.medievalrpg.warlord.slain", winner.getDisplayName(), getDisplayName());
        level.getServer().getPlayerList().broadcastSystemMessage(message.withStyle(ChatFormatting.GOLD), false);
        level.playSound(null, blockPosition(), SoundEvents.WITHER_DEATH, getSoundSource(), 2, 0.8F);
        bar.removeAllPlayers();
    }

    /** No single blow, however well prepared, counts for more than a fifth of his strength. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? amount : Math.min(amount, (float) HEALTH / 5));
    }

    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        return !effect.is(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN) && !effect.is(net.minecraft.world.effect.MobEffects.WEAKNESS) && super.canBeAffected(effect);
    }

    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        return false;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (isAlive()) bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    @Override
    public boolean female() {
        return false;
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "entities/warlord"));
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Calls", calls);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        calls = tag.getInt("Calls");
        float health = tag.contains("Health") ? tag.getFloat("Health") : (float) HEALTH;
        takeUp(Role.WARLORD);
        harden();
        setHealth(health);
        bar.setName(getDisplayName());
    }
}
