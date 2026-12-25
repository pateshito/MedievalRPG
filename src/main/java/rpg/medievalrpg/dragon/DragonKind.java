package rpg.medievalrpg.dragon;

import com.mojang.serialization.Codec;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.mount.MountKind;

import java.util.Locale;

/** The four peoples of dragons, one for each element: what their breath looks like and does. */
public enum DragonKind implements StringRepresentable {
    FIRE(0xE8602A, SoundEvents.BLAZE_SHOOT, 0.6F), ICE(0x9AD8F8, SoundEvents.PLAYER_HURT_FREEZE, 0.6F), VENOM(0x9AC83A, SoundEvents.BREWING_STAND_BREW, 0.6F), STORM(0xF8E070, SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.4F);

    public static final Codec<DragonKind> CODEC = StringRepresentable.fromEnum(DragonKind::values);
    public final int colour;
    public final SoundEvent sound;
    public final float pitch;

    DragonKind(int colour, SoundEvent sound, float pitch) {
        this.colour = colour;
        this.sound = sound;
        this.pitch = pitch;
    }

    /** That of its body and of its things: fire_dragon. */
    public String id() {
        return name().toLowerCase(Locale.ROOT) + "_dragon";
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public MountKind mount() {
        return switch (this) {
            case FIRE -> MountKind.FIRE_DRAGON;
            case ICE -> MountKind.ICE_DRAGON;
            case VENOM -> MountKind.VENOM_DRAGON;
            case STORM -> MountKind.STORM_DRAGON;
        };
    }

    public ParticleOptions spark() {
        return switch (this) {
            case FIRE -> ParticleTypes.FLAME;
            case ICE -> ParticleTypes.SNOWFLAKE;
            case VENOM -> new DustParticleOptions(Vec3.fromRGB24(colour).toVector3f(), 1.7F);
            case STORM -> ParticleTypes.ELECTRIC_SPARK;
        };
    }

    private ParticleOptions smoke() {
        return switch (this) {
            case FIRE -> ParticleTypes.LARGE_SMOKE;
            case ICE -> ParticleTypes.CLOUD;
            case VENOM -> ParticleTypes.SNEEZE;
            case STORM -> ParticleTypes.END_ROD;
        };
    }

    /** One moment of its breath, from {@code mouth} towards {@code way} as far as {@code range}; {@code wide} is how much it opens. */
    public void breathe(ServerLevel level, Vec3 mouth, Vec3 way, double range, double wide) {
        for (double far = 0.6; far < range; far += 0.9) {
            var at = mouth.add(way.scale(far));
            double open = 0.08 + far * 0.13 * wide;
            level.sendParticles(spark(), at.x, at.y, at.z, 3, open, open, open, 0.02);
            if (level.random.nextInt(4) == 0) level.sendParticles(smoke(), at.x, at.y, at.z, 1, open, open, open, 0.01);
        }
    }

    /** Where something of its element falls. */
    void burst(ServerLevel level, Vec3 at, double radius) {
        level.sendParticles(spark(), at.x, at.y + 0.4, at.z, (int) (40 * radius), radius / 2, 0.5, radius / 2, this == STORM ? 0.4 : 0.08);
        level.sendParticles(smoke(), at.x, at.y + 0.6, at.z, (int) (8 * radius), radius / 2, 0.4, radius / 2, 0.03);
    }

    /** What it leaves on whoever it touches, besides the wound. Nobody in a village may die of it. */
    public void mark(LivingEntity victim, @Nullable LivingEntity by, float times) {
        if (victim instanceof Villager) return;
        switch (this) {
            case FIRE -> victim.igniteForSeconds(5 * times);
            case ICE -> {
                victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, (int) (70 * times), 2), by);
                if (victim.canFreeze()) victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), (int) (220 * times)));
            }
            case VENOM -> victim.addEffect(new MobEffectInstance(MobEffects.POISON, (int) (110 * times), 1), by);
            case STORM -> {
                victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, (int) (70 * times), 0), by);
                victim.setDeltaMovement(victim.getDeltaMovement().multiply(0.2, 1, 0.2));
                victim.hurtMarked = true;
            }
        }
    }
}
