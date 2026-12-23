package rpg.medievalrpg.registry;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredItem;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.item.RebirthScrollItem;
import rpg.medievalrpg.item.WhetstoneItem;
import rpg.medievalrpg.item.RepairKitItem;
import rpg.medievalrpg.item.FieldRationItem;
import rpg.medievalrpg.item.TravelersCloakItem;
import rpg.medievalrpg.item.MenuItem;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import rpg.medievalrpg.item.MedievalCoinItem;
import rpg.medievalrpg.item.CoinPouchItem;
import rpg.medievalrpg.item.MedievalVillagerToken;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.economy.Currency;

public final class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredItem<RebirthScrollItem> REBIRTH_SCROLL = ITEMS.registerItem("scroll_of_rebirth", RebirthScrollItem::new,
            new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));

    private static final DeferredItem<MedievalCoinItem> COPPER = registerCoin("copper_coin", Currency.COPPER);
    private static final DeferredItem<MedievalCoinItem> SILVER = registerCoin("silver_coin", Currency.SILVER);
    private static final DeferredItem<MedievalCoinItem> GOLD = registerCoin("gold_coin", Currency.GOLD);
    private static final DeferredItem<CoinPouchItem> COIN_POUCH =
            ITEMS.registerItem("coin_pouch", CoinPouchItem::new, new Item.Properties().stacksTo(1));

    private static final DeferredItem<rpg.medievalrpg.item.ManualItem> MANUAL = ITEMS.registerItem("adventurers_manual",
            rpg.medievalrpg.item.ManualItem::new, new Item.Properties().stacksTo(1));
    private static final DeferredItem<rpg.medievalrpg.item.LockpickItem> LOCKPICK = ITEMS.registerItem("lockpick",
            rpg.medievalrpg.item.LockpickItem::new, new Item.Properties().stacksTo(16));
    private static final DeferredItem<WhetstoneItem> WHETSTONE = ITEMS.registerItem("whetstone", WhetstoneItem::new,
            new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    private static final DeferredItem<RepairKitItem> REPAIR_KIT = ITEMS.registerItem("repair_kit", RepairKitItem::new,
            new Item.Properties().stacksTo(8).rarity(Rarity.UNCOMMON));
    private static final DeferredItem<ItemNameBlockItem> IMPROVED_WHEAT_SEEDS = ITEMS.registerItem("improved_wheat_seeds",
            properties -> new ItemNameBlockItem(ModBlocks.IMPROVED_WHEAT.get(), properties), new Item.Properties().rarity(Rarity.UNCOMMON));
    private static final DeferredItem<FieldRationItem> FIELD_RATION = ITEMS.registerItem("field_ration", FieldRationItem::new,
            new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)
                    .food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.6F).alwaysEdible().build()));
    private static final DeferredItem<TravelersCloakItem> TRAVELERS_CLOAK = ITEMS.registerItem("travelers_cloak",
            TravelersCloakItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    private static final DeferredItem<MenuItem> HEARTY_STEW = ITEMS.registerItem("hearty_stew",
            properties -> new MenuItem(properties, false), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)
                    .food(new FoodProperties.Builder().nutrition(10).saturationModifier(1.0F).usingConvertsTo(Items.BOWL)
                            .effect(() -> new MobEffectInstance(MobEffects.REGENERATION, 200, 0), 1.0F).build()));
    private static final DeferredItem<MenuItem> HONEY_MEAD = ITEMS.registerItem("honey_mead",
            properties -> new MenuItem(properties, true), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)
                    .food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.3F).alwaysEdible()
                            .usingConvertsTo(Items.GLASS_BOTTLE)
                            .effect(() -> new MobEffectInstance(MobEffects.ABSORPTION, 2_400, 0), 1.0F)
                            .effect(() -> new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2_400, 0), 1.0F).build()));

    private static DeferredItem<MedievalCoinItem> registerCoin(String id, Currency currency) {
        return ITEMS.registerItem(id, properties -> new MedievalCoinItem(properties, currency));
    }

    public static MedievalCoinItem coin(Currency currency) {
        return switch (currency) {
            case COPPER -> COPPER.get();
            case SILVER -> SILVER.get();
            case GOLD -> GOLD.get();
        };
    }

    public static Item improvedWheatSeeds() {
        return IMPROVED_WHEAT_SEEDS.get();
    }

    public static TravelersCloakItem travelersCloak() {
        return TRAVELERS_CLOAK.get();
    }

    public static Item item(String path) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path));
    }

    private static final DeferredItem<rpg.medievalrpg.item.ErrandItem> ERRAND_PARCEL = ITEMS.registerItem("errand_parcel",
            rpg.medievalrpg.item.ErrandItem::new, new Item.Properties().stacksTo(1).fireResistant());
    private static final DeferredItem<rpg.medievalrpg.item.ErrandItem> LOST_KEEPSAKE = ITEMS.registerItem("lost_keepsake",
            rpg.medievalrpg.item.ErrandItem::new, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.UNCOMMON));

    public static Item heartyStew() {
        return HEARTY_STEW.get();
    }

    public static Item errandParcel() {
        return ERRAND_PARCEL.get();
    }

    public static Item lostKeepsake() {
        return LOST_KEEPSAKE.get();
    }

    public static Item lockpick() {
        return LOCKPICK.get();
    }

    public static Item manual() {
        return MANUAL.get();
    }

    public static CoinPouchItem coinPouch() {
        return COIN_POUCH.get();
    }

    private static final DeferredItem<net.minecraft.world.item.BlockItem> GUILD_BOARD =
            ITEMS.registerSimpleBlockItem("guild_board", ModBlocks.GUILD_BOARD);

    private ModItems() {}

    public static void register(IEventBus bus, MedievalVillagers villagers) {
        var villagerToken = ITEMS.registerItem("medieval_villager_token",
                properties -> new MedievalVillagerToken(properties, villagers), new Item.Properties().stacksTo(1));
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                event.accept(villagerToken);
                // No plain villager can come into the world, so its egg would do nothing.
                event.remove(new ItemStack(Items.VILLAGER_SPAWN_EGG), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            }
        });
        ITEMS.register(bus);
        bus.addListener(ModItems::addCreative);
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(MANUAL);
            event.accept(REBIRTH_SCROLL);
            event.accept(COPPER);
            event.accept(SILVER);
            event.accept(GOLD);
            event.accept(COIN_POUCH);
            event.accept(WHETSTONE);
            event.accept(REPAIR_KIT);
            event.accept(LOCKPICK);
        } else if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            event.accept(FIELD_RATION);
            event.accept(HEARTY_STEW);
            event.accept(HONEY_MEAD);
        } else if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            event.accept(IMPROVED_WHEAT_SEEDS);
        } else if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(GUILD_BOARD);
        } else if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(TRAVELERS_CLOAK);
        }
    }
}
