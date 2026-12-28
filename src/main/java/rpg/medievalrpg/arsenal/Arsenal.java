package rpg.medievalrpg.arsenal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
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
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Medievalrpg.MODID);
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

    /** The table where they are made, and their parts: a head for each sort and metal, a fitting for each metal, and what they are held by. */
    public static final DeferredBlock<WeaponTableBlock> TABLE = BLOCKS.registerBlock("weapon_table", WeaponTableBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion());
    private static final DeferredItem<BlockItem> TABLE_ITEM = ITEMS.registerSimpleBlockItem(TABLE);
    public static final DeferredHolder<MenuType<?>, MenuType<WeaponTableMenu>> TABLE_MENU = MENUS.register("weapon_table", () -> new MenuType<>(WeaponTableMenu::new, FeatureFlags.VANILLA_SET));
    public static final DeferredItem<Item> GRIP = ITEMS.registerSimpleItem("weapon_grip"), SHAFT = ITEMS.registerSimpleItem("weapon_shaft"), BOWSTRING = ITEMS.registerSimpleItem("bowstring");
    private static final Map<Make, DeferredItem<Item>> FITTINGS = new EnumMap<>(Make.class);
    private static final Map<Kind, Map<Make, DeferredItem<Item>>> HEADS = new EnumMap<>(Kind.class);

    static {
        for (var make : Make.values()) if (Forging.parts(make)) FITTINGS.put(make, ITEMS.registerSimpleItem(make.id() + "_fitting"));
        for (var kind : Kind.values()) {
            var heads = new EnumMap<Make, DeferredItem<Item>>(Make.class);
            for (var make : FITTINGS.keySet()) if (kind.comesIn(make)) heads.put(make, ITEMS.registerSimpleItem(make.id() + "_" + kind.id() + "_head"));
            HEADS.put(kind, heads);
        }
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
                if (kind.comesIn(make)) made.put(make, ITEMS.registerItem(make.id() + "_" + kind.id(), properties -> create(make == Make.NETHERITE ? properties.fireResistant() : properties, kind, make, null)));
            }
            WEAPONS.put(kind, made);
        }
        // Those that once were made of less: who has one finds it of the least they are made of now.
        for (var kind : Kind.values()) for (var make : Make.values()) {
            if (make == Make.RELIC || kind.comesIn(make)) continue;
            for (String part : List.of("", "_head")) ITEMS.addAlias(id(make.id() + "_" + kind.id() + part), id(Kind.LEAST.id() + "_" + kind.id() + part));
        }
        for (var relic : Relic.values()) RELICS.put(relic, ITEMS.registerItem(relic.id(), properties -> create(properties, relic.kind, Make.RELIC, relic)));
        LOOT.register("arsenal", () -> ArsenalLoot.CODEC);
    }

    private Arsenal() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static DeferredBlock<Block> ore(String id, Block like) {
        return BLOCKS.registerBlock(id, properties -> new DropExperienceBlock(ConstantInt.of(0), properties), BlockBehaviour.Properties.ofFullCopy(like));
    }

    private static Item create(Item.Properties properties, Kind kind, Make make, @org.jetbrains.annotations.Nullable Relic relic) {
        if (kind.melee()) return new Weapon(properties, kind, make, relic);
        if (kind.thrown()) return new ThrowingWeapon(properties, kind, make, relic);
        return kind == Kind.HEAVY_CROSSBOW ? new ArsenalCrossbow(properties, make, relic) : new ArsenalBow(properties, kind, make, relic);
    }

    /** Only of what {@link Kind#comesIn} says. */
    public static Item item(Kind kind, Make make) {
        return WEAPONS.get(kind).get(make).get();
    }

    /** The blade, head or limbs of a weapon. Only of what {@link Forging#parts} and {@link Kind#comesIn} say. */
    public static Item head(Kind kind, Make make) {
        return HEADS.get(kind).get(make).get();
    }

    public static Item fitting(Make make) {
        return FITTINGS.get(make).get();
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
        all.add(TABLE_ITEM.get());
        for (var part : List.of(GRIP, SHAFT, BOWSTRING)) all.add(part.get());
        FITTINGS.values().forEach(item -> all.add(item.get()));
        for (var heads : HEADS.values()) heads.values().forEach(item -> all.add(item.get()));
        return all;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        EFFECTS.register(bus);
        COMPONENTS.register(bus);
        LOOT.register(bus);
        MENUS.register(bus);
        Fighting.register();
        RelicPowers.register();
        RelicSources.register();
    }
}
