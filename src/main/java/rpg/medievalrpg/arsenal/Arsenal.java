package rpg.medievalrpg.arsenal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import rpg.medievalrpg.Medievalrpg;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Registers the weapons: each {@link Kind} in each {@link Make}, those with a name ({@link Relic}), and the metals they are made of. */
public final class Arsenal {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Medievalrpg.MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT = DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Medievalrpg.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> BLEEDING = EFFECTS.register("bleeding", Affliction::bleeding);
    public static final DeferredHolder<MobEffect, MobEffect> CRACKED = EFFECTS.register("cracked", Affliction::cracked);
    public static final DeferredHolder<MobEffect, MobEffect> STUNNED = EFFECTS.register("stunned", Affliction::stunned);

    public static final DeferredHolder<EntityType<?>, EntityType<Thrown>> THROWN = ENTITIES.register("thrown_weapon",
            () -> EntityType.Builder.<Thrown>of(Thrown::new, MobCategory.MISC).sized(0.4F, 0.4F).eyeHeight(0.13F).clientTrackingRange(5).updateInterval(10).build("thrown_weapon"));

    /** Enemies the pupil has brought down. */
    public static final Supplier<DataComponentType<Integer>> KILLS = COMPONENTS.registerComponentType("weapon_kills",
            builder -> builder.persistent(Codec.intRange(0, 1_000_000)).networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredBlock<Block> SILVER_ORE = ore("silver_ore", Blocks.IRON_ORE), DEEPSLATE_SILVER_ORE = ore("deepslate_silver_ore", Blocks.DEEPSLATE_IRON_ORE),
            MITHRIL_ORE = ore("mithril_ore", Blocks.DEEPSLATE_DIAMOND_ORE);
    /** What comes out of the ground or the furnace and is worked at the table, and the blocks to keep it in. */
    private static final List<DeferredItem<Item>> METALS = new ArrayList<>();
    private static final List<DeferredBlock<Block>> STORAGE = new ArrayList<>();
    private static final Map<Kind, Map<Make, DeferredItem<Item>>> WEAPONS = new EnumMap<>(Kind.class);
    private static final List<DeferredItem<Item>> PLAIN = new ArrayList<>();
    private static final Map<Relic, DeferredItem<Item>> RELICS = new EnumMap<>(Relic.class);

    static {
        for (var ore : List.of(SILVER_ORE, DEEPSLATE_SILVER_ORE, MITHRIL_ORE)) ITEMS.registerSimpleBlockItem(ore);
        for (String metal : List.of("raw_silver", "silver_ingot", "bronze_blend", "bronze_ingot", "steel_ingot", "raw_mithril", "mithril_ingot")) METALS.add(ITEMS.registerSimpleItem(metal));
        for (String metal : List.of("silver", "bronze", "steel", "mithril")) {
            var block = BLOCKS.registerSimpleBlock(metal + "_block", BlockBehaviour.Properties.ofFullCopy(metal.equals("mithril") ? Blocks.DIAMOND_BLOCK : Blocks.IRON_BLOCK));
            STORAGE.add(block);
            ITEMS.registerSimpleBlockItem(block);
        }
        for (var make : Make.values()) {
            if (!make.ours()) continue;
            PLAIN.add(ITEMS.registerItem(make.id() + "_sword", properties -> new Weapon.Sword(properties, make)));
            PLAIN.add(ITEMS.registerItem(make.id() + "_axe", properties -> new Weapon.Axe(properties, make)));
        }
        for (var kind : Kind.values()) {
            var made = new EnumMap<Make, DeferredItem<Item>>(Make.class);
            for (var make : Make.values()) {
                if (make != Make.RELIC) made.put(make, ITEMS.registerItem(make.id() + "_" + kind.id(), properties -> create(make == Make.NETHERITE ? properties.fireResistant() : properties, kind, make, null)));
            }
            WEAPONS.put(kind, made);
        }
        for (var relic : Relic.values()) RELICS.put(relic, ITEMS.registerItem(relic.id(), properties -> create(properties, relic.kind, Make.RELIC, relic)));
        LOOT.register("arsenal", () -> ArsenalLoot.CODEC);
    }

    private Arsenal() {}

    private static DeferredBlock<Block> ore(String id, Block like) {
        return BLOCKS.registerBlock(id, properties -> new DropExperienceBlock(ConstantInt.of(0), properties), BlockBehaviour.Properties.ofFullCopy(like));
    }

    private static Item create(Item.Properties properties, Kind kind, Make make, @org.jetbrains.annotations.Nullable Relic relic) {
        if (kind.melee()) return new Weapon(properties, kind, make, relic);
        if (kind.thrown()) return new ThrowingWeapon(properties, kind, make, relic);
        return kind == Kind.HEAVY_CROSSBOW ? new ArsenalCrossbow(properties, make, relic) : new ArsenalBow(properties, kind, make, relic);
    }

    public static Item item(Kind kind, Make make) {
        return WEAPONS.get(kind).get(make).get();
    }

    public static Item item(Relic relic) {
        return RELICS.get(relic).get();
    }

    /** All that is an {@link Armed}. */
    public static List<Item> weapons() {
        var all = new ArrayList<Item>();
        for (var made : WEAPONS.values()) made.values().forEach(item -> all.add(item.get()));
        RELICS.values().forEach(item -> all.add(item.get()));
        return all;
    }

    public static List<Item> items() {
        var all = new ArrayList<Item>();
        for (var ore : List.of(SILVER_ORE, DEEPSLATE_SILVER_ORE, MITHRIL_ORE)) all.add(ore.asItem());
        METALS.forEach(item -> all.add(item.get()));
        STORAGE.forEach(block -> all.add(block.asItem()));
        PLAIN.forEach(item -> all.add(item.get()));
        all.addAll(weapons());
        return all;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        EFFECTS.register(bus);
        COMPONENTS.register(bus);
        LOOT.register(bus);
        Fighting.register();
        RelicPowers.register();
        RelicSources.register();
    }
}
