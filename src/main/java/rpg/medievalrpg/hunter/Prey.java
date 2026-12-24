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
import rpg.medievalrpg.stronghold.Faction;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.stronghold.Strongholds;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** The monsters whose materials and abilities a hunter knows how to use. What each ability does is in {@link HunterPowers}. */
public enum Prey implements StringRepresentable {
    ZOMBIE("tough_hide", 2, 0x5C8A4A, EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER),
    SKELETON("dense_bone", 1, 0xD8D3BE, EntityType.SKELETON, EntityType.STRAY, EntityType.BOGGED),
    SPIDER("chitin", 2, 0x8E2F3A, EntityType.SPIDER, EntityType.CAVE_SPIDER),
    CREEPER("volatile_gland", 3, 0x59C04A, EntityType.CREEPER),
    ENDERMAN("void_membrane", 4, 0xA252D6, EntityType.ENDERMAN),
    BLAZE("living_ember", 3, 0xF0A030, EntityType.BLAZE),
    SLIME("viscous_core", 2, 0x7ACB5C, EntityType.SLIME, EntityType.MAGMA_CUBE),
    WITCH("cursed_lock", 2, 0x9A5AA8, EntityType.WITCH),
    PHANTOM("night_wing", 3, 0x6A7FD0, EntityType.PHANTOM),
    GUARDIAN("prismatic_spine", 3, 0x4FB8A6, EntityType.GUARDIAN, EntityType.ELDER_GUARDIAN),
    WITHER_SKELETON("withered_bone", 3, 0x5A5A66, EntityType.WITHER_SKELETON),
    TROLL("troll_sinew", 4, 0xA8765A, () -> Strongholds.type(Faction.TROLL)),
    /** Any of the lords of the evil peoples, and their king. */
    LORD("tyrant_seal", 5, 0xC8303A, true, () -> lords()),
    WITHER("star_shard", 5, 0x6E8FC8, true, () -> List.of(EntityType.WITHER)),
    DRAGON("dragon_heart", 6, 0xC040B8, true, () -> List.of(EntityType.ENDER_DRAGON));

    public static final Codec<Prey> CODEC = StringRepresentable.fromEnum(Prey::values);
    public static final StreamCodec<ByteBuf, Prey> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(Prey::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Prey::ordinal);
    private final String material;
    private final int cost;
    private final int color;
    /** Bosses are few: each teaches as much as many of the others. */
    private final boolean boss;
    /** Asked for when needed: the types of the mod are not there yet when this is loaded. */
    private final Supplier<List<EntityType<?>>> types;

    Prey(String material, int cost, int color, EntityType<?>... types) {
        this(material, cost, color, List.of(types));
    }

    Prey(String material, int cost, int color, Supplier<EntityType<?>> type) {
        this.material = material;
        this.cost = cost;
        this.color = color;
        this.boss = false;
        this.types = () -> List.of(type.get());
    }

    Prey(String material, int cost, int color, boolean boss, Supplier<List<EntityType<?>>> types) {
        this.material = material;
        this.cost = cost;
        this.color = color;
        this.boss = boss;
        this.types = types;
    }

    Prey(String material, int cost, int color, List<EntityType<?>> types) {
        this.material = material;
        this.cost = cost;
        this.color = color;
        this.boss = false;
        this.types = () -> types;
    }

    private static List<EntityType<?>> lords() {
        var all = new java.util.ArrayList<EntityType<?>>();
        for (var kind : LordKind.values()) all.add(Strongholds.lord(kind));
        return all;
    }

    /** The prey {@code type} counts as, or null if hunters make nothing out of it. */
    @Nullable
    public static Prey of(EntityType<?> type) {
        for (var prey : values()) if (prey.types.get().contains(type)) return prey;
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
        return types.get().getFirst();
    }

    public String material() {
        return material;
    }

    public boolean boss() {
        return boss;
    }

    /** Kills that open its ability, its mixes, and mastery over it. */
    public int studied() {
        return boss ? 1 : HunterState.STUDIED;
    }

    public int understood() {
        return boss ? 2 : HunterState.UNDERSTOOD;
    }

    public int mastered() {
        return boss ? 3 : HunterState.MASTERED;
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
