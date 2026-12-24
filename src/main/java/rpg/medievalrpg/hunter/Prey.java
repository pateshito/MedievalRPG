package rpg.medievalrpg.hunter;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** The monsters whose materials and abilities a hunter knows how to use. What each ability does is in {@link HunterPowers}. */
public enum Prey implements StringRepresentable {
    ZOMBIE("tough_hide", 2, 0x5C8A4A, EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER),
    SKELETON("dense_bone", 1, 0xD8D3BE, EntityType.SKELETON, EntityType.STRAY, EntityType.BOGGED),
    SPIDER("chitin", 2, 0x8E2F3A, EntityType.SPIDER, EntityType.CAVE_SPIDER),
    CREEPER("volatile_gland", 3, 0x59C04A, EntityType.CREEPER),
    ENDERMAN("void_membrane", 4, 0xA252D6, EntityType.ENDERMAN),
    BLAZE("living_ember", 3, 0xF0A030, EntityType.BLAZE);

    public static final Codec<Prey> CODEC = StringRepresentable.fromEnum(Prey::values);
    public static final StreamCodec<ByteBuf, Prey> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(Prey::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Prey::ordinal);
    private final String material;
    private final int cost;
    private final int color;
    private final List<EntityType<?>> types;

    Prey(String material, int cost, int color, EntityType<?>... types) {
        this.material = material;
        this.cost = cost;
        this.color = color;
        this.types = List.of(types);
    }

    /** The prey {@code type} counts as, or null if hunters make nothing out of it. */
    @Nullable
    public static Prey of(EntityType<?> type) {
        for (var prey : values()) if (prey.types.contains(type)) return prey;
        return null;
    }

    /** What the kills of {@code type} are counted under: close relatives are a single species. */
    public static String species(EntityType<?> type) {
        var prey = of(type);
        return prey != null ? prey.species() : BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
    }

    public String species() {
        return BuiltInRegistries.ENTITY_TYPE.getKey(type()).toString();
    }

    /** The best known of its kind. */
    public EntityType<?> type() {
        return types.getFirst();
    }

    public String material() {
        return material;
    }

    /** Points its essence takes up. */
    public int cost() {
        return cost;
    }

    public int color() {
        return color;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public MutableComponent title() {
        return Component.translatable("hunter.medievalrpg.prey." + getSerializedName());
    }

    public MutableComponent effect(boolean weapon) {
        return Component.translatable("hunter.medievalrpg.prey." + getSerializedName() + (weapon ? ".weapon" : ".armor"));
    }
}
