package rpg.medievalrpg.story;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Somebody who was crossed out: a body of ink without a face, that wants the book back. */
public final class Blot extends Monster {
    /** Whose bodies they had, all of them flat enough of face for the stroke over it. */
    public static final List<String> RACES = List.of("human", "elf", "dwarf", "goblin", "orc", "gnome");

    @Nullable
    private Mob master;

    public Blot(EntityType<? extends Blot> type, Level level) {
        super(type, level);
        xpReward = 6;
    }

    static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 16).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.STEP_HEIGHT, 1);
    }

    /** As strong as whoever they come for: somebody of {@code level}. */
    public void match(int level) {
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(14 + level * 1.3);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(2.5 + level * 0.16);
        setHealth(getMaxHealth());
    }

    /** They are the Corrector's: gone when he is, and they leave nothing. */
    public void follow(Mob master) {
        this.master = master;
        xpReward = 0;
    }

    @Override
    protected boolean shouldDropLoot() {
        return master == null && super.shouldDropLoot();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 20 == 0 && (master != null ? !master.isAlive() : Margin.in(level()))) discard();
    }

    /** The race whose body they had: the same on every computer. */
    public String race() {
        return RACES.get((int) Math.floorMod(getUUID().getMostSignificantBits(), (long) RACES.size()));
    }

    public boolean female() {
        return (getUUID().getLeastSignificantBits() & 1) == 0;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide && random.nextInt(4) == 0) {
            level().addParticle(ParticleTypes.SQUID_INK, getRandomX(0.4), getRandomY(), getRandomZ(0.4), 0, -0.03, 0);
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && target instanceof LivingEntity victim) victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0), this);
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY(0.5), getZ(), 40, 0.3, 0.6, 0.3, 0.08);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SQUID_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SLIME_HURT_SMALL;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SQUID_SQUIRT;
    }
}
