package rpg.medievalrpg.stronghold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.king.King;
import rpg.medievalrpg.player.wardrobe.Wardrobe;
import rpg.medievalrpg.stronghold.Faction.Role;

/**
 * The lord of one of the evil peoples. Who they are is told by their {@link LordKind} and how they fight by their
 * {@link Fight}; what all share is here. At two thirds and at one third of their strength they stop for a moment, nothing
 * hurts them, their people come and new moves begin. They grow with the number of those who face them, never go far from
 * their hall and are whole again if left alone.
 */
public final class Lord extends Renegade {
    private static final EntityDataAccessor<Boolean> CHARGING = SynchedEntityData.defineId(Lord.class, EntityDataSerializers.BOOLEAN);
    /** How far from their seat they follow anybody, and from how far they can be hurt. */
    static final int LEASH = 30, FAR = 32;
    private static final int REST_TICKS = 200, SHIFT_TICKS = 50;
    private final LordKind kind;
    private final ServerBossEvent bar;
    /** Whether they have already seen whoever comes for them. */
    private boolean roused;
    private final Fight fight;
    private int phase = 1, crowd = 1, rest, shifting;

    public Lord(EntityType<? extends Lord> type, Level level, LordKind kind) {
        super(type, level, kind.faction);
        this.kind = kind;
        // It gets dark around all of them, but for the Corrector: his page stays white.
        bar = (ServerBossEvent) new ServerBossEvent(getType().getDescription(), kind.bar, BossEvent.BossBarOverlay.NOTCHED_6).setDarkenScreen(kind != LordKind.CORRECTOR);
        fight = kind.fight(this);
        if (!level.isClientSide) {
            takeUp(Role.WARLORD);
            harden();
            setHealth(getMaxHealth());
        }
    }

    public static AttributeSupplier.Builder attributes(LordKind kind) {
        return Renegade.attributes(kind.faction).add(Attributes.MAX_HEALTH, kind.health).add(Attributes.ATTACK_DAMAGE, kind.damage)
                .add(Attributes.ARMOR, kind.armour).add(Attributes.ARMOR_TOUGHNESS, 6).add(Attributes.MOVEMENT_SPEED, kind.speed).add(Attributes.SCALE, kind.scale)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_KNOCKBACK, 1).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.FOLLOW_RANGE, 36)
                .add(Attributes.SAFE_FALL_DISTANCE, 40);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CHARGING, false);
    }

    @Override
    public ResourceLocation race() {
        return kind.race();
    }

    @Override
    public boolean free() {
        return kind.alone();
    }

    public LordKind kind() {
        return kind;
    }

    public int phase() {
        return phase;
    }

    Fight fight() {
        return fight;
    }

    /** Begins the most vivid move of theirs against {@code target}, for pictures. */
    public void rehearse(LivingEntity target) {
        phase = 3;
        setHealth(getMaxHealth() * 0.3F);
        setTarget(target);
        fight.begin(fight.moves().getLast(), target);
    }

    /** Whether a blow is on its way: they raise their weapon. */
    public boolean charging() {
        return entityData.get(CHARGING);
    }

    void charge(boolean charging) {
        entityData.set(CHARGING, charging);
    }

    void strike() {
        charge(false);
        swing(InteractionHand.MAIN_HAND, true);
    }

    /** In a duel with one of his own he holds back. */
    float strength() {
        return (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * (King.busy(this) ? 0.55F : 1);
    }

    /** Their own strength: that of their people and role is for others. */
    private void harden() {
        base(Attributes.MAX_HEALTH, kind.health * (1 + 0.6 * (crowd - 1)));
        base(Attributes.ATTACK_DAMAGE, kind.damage * (phase == 3 ? 1.25 : 1));
        base(Attributes.MOVEMENT_SPEED, kind.speed * (phase == 3 ? 1.15 : 1));
        base(Attributes.ARMOR, kind.armour);
        base(Attributes.SCALE, kind.scale);
        xpReward = 500;
        setItemSlot(EquipmentSlot.MAINHAND, kind.arm());
        setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    /** Whether {@code victim} is somebody to fight. */
    boolean fights(LivingEntity victim) {
        return victim.isAlive() && victim != this && !isAlliedTo(victim) && !(victim instanceof rpg.medievalrpg.story.Blot) && !(victim instanceof Player player && (player.isCreative() || player.isSpectator()));
    }

    /** Whether {@code at} is not too far from their seat. */
    boolean within(Vec3 at) {
        return !hasRestriction() || getRestrictCenter().distToCenterSqr(at) < LEASH * LEASH;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        var level = (ServerLevel) level();
        bar.setProgress(getHealth() / getMaxHealth());
        if (tickCount % 20 == 0) bar.setName(getDisplayName());
        fight.smoulder(level);
        if (!within(position())) {
            goHome(level);
            return;
        }
        if (shifting > 0) {
            shift(level);
            return;
        }
        var target = getTarget();
        if (target != null && (!target.isAlive() || !within(target.position()))) {
            setTarget(null);
            target = null;
        }
        if (target == null) {
            if (fight.busy()) fight.stop();
            if (++rest > REST_TICKS && rest % 10 == 0) recover();
            if (rest > REST_TICKS) roused = false;
            return;
        }
        rest = 0;
        if (!roused) {
            roused = true;
            // The founders have already been announced by the altar that called them, and a duel by its trumpets.
            if (!kind.alone() && !King.busy(this)) playSound(rpg.medievalrpg.sound.ModSounds.BOSS_APPEAR.get(), 3, 1);
            shout(3);
        }
        boolean duel = King.busy(this);
        if (tickCount % 40 == 0 && !duel) count(level);
        if (phase < 3 && !duel && getHealth() < getMaxHealth() * (3 - phase) / 3F) {
            fight.stop();
            phase++;
            shifting = SHIFT_TICKS;
            return;
        }
        fight.tick(level, target, phase);
    }

    /** The duel is over: he is as if nothing had happened. */
    public void calm() {
        fight.stop();
        fight.clean();
        setTarget(null);
    }

    /** They stand and roar while their people come. */
    private void shift(ServerLevel level) {
        getNavigation().stop();
        setDeltaMovement(0, getDeltaMovement().y, 0);
        if (shifting == SHIFT_TICKS) {
            float health = getHealth();
            harden();
            setHealth(health);
            charge(true);
            shout(4);
            for (var player : bar.getPlayers()) {
                player.displayClientMessage(Component.translatable("entity.medievalrpg." + kind.id() + ".phase_" + phase).withStyle(ChatFormatting.RED), true);
            }
            for (var victim : fight.foes(level, position(), 7, 4)) {
                var away = victim.position().subtract(position()).multiply(1, 0, 1).normalize();
                victim.push(away.x * 1.4, 0.5, away.z * 1.4);
                victim.hurtMarked = true;
            }
        }
        fight.ring(level, ParticleTypes.SOUL_FIRE_FLAME, position(), 1.5 + (SHIFT_TICKS - shifting) * 0.12);
        if (--shifting == 0) {
            charge(false);
            fight.shift(level, phase);
        }
    }

    /** Each in their own voice: those who have no throat left, and the women, wail. */
    private void shout(float volume) {
        if (kind == LordKind.CORRECTOR) {
            // He never raises his voice.
            playSound(SoundEvents.BOOK_PAGE_TURN, volume, 0.5F);
            return;
        }
        boolean wails = kind.female || kind.founder() || kind == LordKind.LICH;
        playSound((wails ? rpg.medievalrpg.sound.ModSounds.WAIL : rpg.medievalrpg.sound.ModSounds.ROAR).get(), volume, (float) Math.clamp(1.75 - kind.scale * 0.5, 0.75, 1.3));
    }

    /** Whether they and {@code player} are at blows. */
    public boolean fights(ServerPlayer player) {
        return isAlive() && getTarget() != null && !isAlliedTo(player);
    }

    private void recover() {
        if (getHealth() < getMaxHealth()) {
            heal(getMaxHealth() / 50);
        } else if (phase > 1 || crowd > 1) {
            phase = 1;
            crowd = 1;
            fight.clean();
            harden();
            setHealth(getMaxHealth());
        }
    }

    /** They are stronger the more there are against them, but never weaker for those who fall. */
    private void count(ServerLevel level) {
        int now = Math.clamp(level.getPlayers(player -> !player.isCreative() && !player.isSpectator() && player.distanceToSqr(this) < 40 * 40).size(), 1, 8);
        if (now <= crowd) return;
        float share = getHealth() / getMaxHealth();
        crowd = now;
        harden();
        setHealth(getMaxHealth() * share);
    }

    private void goHome(ServerLevel level) {
        var post = getRestrictCenter();
        setTarget(null);
        fight.stop();
        getNavigation().stop();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY(0.5), getZ(), 40, 0.6, 1, 0.6, 0.02);
        teleportTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
    }

    /** While a move is on they strike only with it. */
    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        return !fight.busy() && shifting == 0 && super.isWithinMeleeAttackRange(target);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel level) || !dead) return;
        fight.stop();
        if (kind == LordKind.DARK_KING) DarkThrone.fell(level, this);
        var winner = source.getEntity() instanceof ServerPlayer player ? player : null;
        var message = winner == null ? Component.translatable("entity.medievalrpg.lord.fell", getDisplayName())
                : Component.translatable("entity.medievalrpg.lord.slain", winner.getDisplayName(), getDisplayName());
        // What happens in the story of one is nobody else's business.
        if (kind != LordKind.CORRECTOR) level.getServer().getPlayerList().broadcastSystemMessage(message.withStyle(ChatFormatting.GOLD), false);
        level.playSound(null, blockPosition(), rpg.medievalrpg.sound.ModSounds.BOSS_FALL.get(), getSoundSource(), 4, 1);
        // Whoever is anywhere on the page has come for the Corrector.
        double reach = kind == LordKind.CORRECTOR ? 96 : 48;
        for (var player : level.getPlayers(player -> player.isAlive() && !player.isSpectator() && player.distanceToSqr(this) < reach * reach)) reward(player, player == winner);
        for (var guard : level.getEntitiesOfClass(Renegade.class, getBoundingBox().inflate(40), fight.own())) guard.pass(1);
        bar.removeAllPlayers();
    }

    /** All those who were there may dress like them; who did not strike the last blow gets a piece of their armour besides what falls. */
    private void reward(ServerPlayer player, boolean last) {
        var pieces = LordArmor.of(kind);
        Wardrobe.award(player, pieces);
        Wardrobe.change(player, wardrobe -> wardrobe.unlock(Wardrobe.key(kind.arm()).orElseThrow()));
        if (kind.founder()) GuildHalls.beaten(player, kind.guild);
        if (kind == LordKind.CORRECTOR) rpg.medievalrpg.story.Story.corrected(player);
        if (last) return;
        var share = new ItemStack(pieces.get(random.nextInt(pieces.size())));
        if (!player.getInventory().add(share)) player.drop(share, false);
    }

    /** No single blow counts for more than a fifth of their strength, and those from far away hardly count. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (shifting > 0) return false;
        amount = fight.wound(source, amount);
        if (amount <= 0) return false;
        if (source.getEntity() != null && source.getEntity().distanceToSqr(this) > FAR * FAR) amount /= 10;
        return super.hurt(source, Math.min(amount, (float) kind.health / 5));
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return !effect.is(MobEffects.MOVEMENT_SLOWDOWN) && !effect.is(MobEffects.WEAKNESS) && !effect.is(MobEffects.LEVITATION) && super.canBeAffected(effect);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return switch (kind) {
            case SMUGGLER_QUEEN -> SoundEvents.FOX_AMBIENT;
            case FORGE_MASTER -> SoundEvents.PIGLIN_BRUTE_AMBIENT;
            case LOST_ARCHMAGE -> SoundEvents.EVOKER_AMBIENT;
            case CORRECTOR -> SoundEvents.VILLAGER_WORK_CARTOGRAPHER;
            default -> super.getAmbientSound();
        };
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return switch (kind) {
            case SMUGGLER_QUEEN -> SoundEvents.FOX_HURT;
            case FORGE_MASTER -> SoundEvents.PIGLIN_BRUTE_HURT;
            case LOST_ARCHMAGE -> SoundEvents.EVOKER_HURT;
            case CORRECTOR -> SoundEvents.ILLUSIONER_HURT;
            default -> super.getHurtSound(source);
        };
    }

    /** Only the troll burns. */
    @Override
    public boolean fireImmune() {
        return faction() != Faction.TROLL;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return !fight.busy() && super.isPushable();
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (isAlive() && !isAlliedTo(player)) bar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bar.removePlayer(player);
    }

    @Override
    public boolean female() {
        return kind.female;
    }

    @Override
    public void nameAfter(net.minecraft.util.RandomSource random) {
        call(faction().name(random));
    }

    void call(String name) {
        setCustomName(Component.translatable("entity.medievalrpg." + kind.id() + ".named", name));
    }

    /** Their own name, without the title. */
    public String called() {
        return getCustomName() != null && getCustomName().getContents() instanceof TranslatableContents title && title.getArgs().length > 0 ? String.valueOf(title.getArgs()[0]) : "";
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return ResourceKey.create(Registries.LOOT_TABLE, kind.loot());
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Nullable
    @Override
    public ItemStack getPickResult() {
        return new ItemStack(Strongholds.egg(kind));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", phase);
        tag.putInt("Crowd", crowd);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // The warlord of older worlds counted how many times he had called his guards.
        phase = Math.clamp(tag.contains("Phase") ? tag.getInt("Phase") : tag.getInt("Calls") + 1, 1, 3);
        crowd = Math.clamp(tag.getInt("Crowd"), 1, 8);
        takeUp(Role.WARLORD);
        harden();
        setHealth(tag.contains("Health") ? Math.min(tag.getFloat("Health"), getMaxHealth()) : getMaxHealth());
        // A move cut short by leaving the world leaves nothing behind.
        setNoGravity(false);
        setInvisible(false);
        bar.setName(getDisplayName());
    }
}
