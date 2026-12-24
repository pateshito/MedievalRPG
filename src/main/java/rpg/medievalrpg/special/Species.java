package rpg.medievalrpg.special;

import com.mojang.serialization.Codec;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.Supplier;

/** The animals a beast master can bond with. {@code scale}: how much larger than a wild one it is once it fights. */
public enum Species implements StringRepresentable {
    WOLF(EntityType.WOLF, 18, 3, 0.36, 1.1F, () -> SoundEvents.WOLF_GROWL),
    BEAR(EntityType.POLAR_BEAR, 32, 4.5, 0.29, 0.85F, () -> SoundEvents.POLAR_BEAR_WARNING),
    BOAR(EntityType.HOGLIN, 28, 4, 0.32, 0.8F, () -> SoundEvents.HOGLIN_ANGRY),
    PANTHER(EntityType.OCELOT, 16, 3.5, 0.4, 1.7F, () -> SoundEvents.OCELOT_HURT),
    FOX(EntityType.FOX, 14, 3, 0.4, 1.3F, () -> SoundEvents.FOX_AGGRO),
    GOAT(EntityType.GOAT, 20, 3.5, 0.33, 1, () -> SoundEvents.GOAT_SCREAMING_AMBIENT),
    PANDA(EntityType.PANDA, 34, 4, 0.27, 0.95F, () -> SoundEvents.PANDA_AGGRESSIVE_AMBIENT),
    SPIDER(EntityType.SPIDER, 18, 3.5, 0.36, 1, () -> SoundEvents.SPIDER_AMBIENT),
    TOAD(EntityType.FROG, 26, 4, 0.33, 2.6F, () -> SoundEvents.FROG_AMBIENT),
    SALAMANDER(EntityType.AXOLOTL, 22, 4, 0.34, 2.2F, () -> SoundEvents.AXOLOTL_ATTACK),
    TURTLE(EntityType.TURTLE, 38, 3.5, 0.25, 1, () -> SoundEvents.TURTLE_AMBIENT_LAND);

    public static final Codec<Species> CODEC = StringRepresentable.fromEnum(Species::values);
    public final EntityType<?> type;
    final double health, damage, speed;
    final float scale;
    final Supplier<SoundEvent> voice;

    Species(EntityType<?> type, double health, double damage, double speed, float scale, Supplier<SoundEvent> voice) {
        this.type = type;
        this.health = health;
        this.damage = damage;
        this.speed = speed;
        this.scale = scale;
        this.voice = voice;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** That of a wild animal, or null if it cannot be a companion. */
    @Nullable
    static Species of(EntityType<?> type) {
        for (var species : values()) if (species.type == type) return species;
        return null;
    }
}
