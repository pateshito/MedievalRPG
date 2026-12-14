package rpg.medievalrpg.registry;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredItem;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.item.RebirthScrollItem;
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

    public static CoinPouchItem coinPouch() {
        return COIN_POUCH.get();
    }

    private ModItems() {}

    public static void register(IEventBus bus, MedievalVillagers villagers) {
        var villagerToken = ITEMS.registerItem("medieval_villager_token",
                properties -> new MedievalVillagerToken(properties, villagers), new Item.Properties().stacksTo(1));
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                event.accept(villagerToken);
            }
        });
        ITEMS.register(bus);
        bus.addListener(ModItems::addCreative);
    }

    private static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(REBIRTH_SCROLL);
            event.accept(COPPER);
            event.accept(SILVER);
            event.accept(GOLD);
            event.accept(COIN_POUCH);
        }
    }
}
