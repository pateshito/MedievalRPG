package rpg.medievalrpg.economy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shops by NPC role. Prices are whole copper units. An NPC sells only what is in its real inventory and buys only up
 * to {@code limit} units, while it has capital and space.
 */
public record TradeCatalog(int schemaVersion, Map<String, Shop> shops) {
    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_LIMIT = 512;

    public record Offer(ResourceLocation item, long price, int limit) {
        static final Codec<Offer> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Offer::item),
                Codec.LONG.fieldOf("price").forGetter(Offer::price),
                Codec.INT.optionalFieldOf("limit", 0).forGetter(Offer::limit)
        ).apply(instance, Offer::new));

        public Item resolve() {
            return BuiltInRegistries.ITEM.get(item);
        }
    }

    public record Stock(ResourceLocation item, int count) {
        static final Codec<Stock> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Stock::item),
                Codec.intRange(1, 64).fieldOf("count").forGetter(Stock::count)
        ).apply(instance, Stock::new));
    }

    public record Shop(long startingCapital, List<Offer> sells, List<Offer> buys, List<Stock> startingStock) {
        static final Codec<Shop> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("starting_capital").forGetter(Shop::startingCapital),
                Offer.CODEC.listOf().fieldOf("sells").forGetter(Shop::sells),
                Offer.CODEC.listOf().fieldOf("buys").forGetter(Shop::buys),
                Stock.CODEC.listOf().optionalFieldOf("starting_stock", List.of()).forGetter(Shop::startingStock)
        ).apply(instance, Shop::new));
    }

    public static final Codec<TradeCatalog> CODEC = RecordCodecBuilder.<TradeCatalog>create(instance -> instance.group(
            Codec.INT.fieldOf("schema_version").forGetter(TradeCatalog::schemaVersion),
            Codec.unboundedMap(Codec.STRING, Shop.CODEC).fieldOf("shops").forGetter(TradeCatalog::shops)
    ).apply(instance, TradeCatalog::new)).validate(TradeCatalog::validate);

    public static final TradeCatalog DEFAULT = new TradeCatalog(SCHEMA_VERSION, Map.of(
            "smithy", new Shop(500,
                    List.of(offer("iron_pickaxe", 250, 0)),
                    List.of(offer("iron_ingot", 20, 24), offer("coal", 5, 16)),
                    List.of(stock("iron_pickaxe", 1), stock("iron_ingot", 6), stock("coal", 2))),
            "farm", new Shop(100,
                    List.of(offer("wheat", 2, 0)),
                    List.of(),
                    List.of(stock("wheat", 8))),
            "market", new Shop(300,
                    List.of(offer("medievalrpg:coin_pouch", 100, 0)),
                    List.of(offer("leather", 8, 16), offer("string", 3, 32)),
                    List.of(stock("medievalrpg:coin_pouch", 2)))));

    private static Offer offer(String item, long price, int limit) {
        return new Offer(ResourceLocation.parse(item), price, limit);
    }

    private static Stock stock(String item, int count) {
        return new Stock(ResourceLocation.parse(item), count);
    }

    private static DataResult<TradeCatalog> validate(TradeCatalog catalog) {
        if (catalog.schemaVersion != SCHEMA_VERSION) {
            return DataResult.error(() -> "schema_version must be " + SCHEMA_VERSION);
        }
        for (var entry : catalog.shops.entrySet()) {
            var shop = entry.getValue();
            String role = entry.getKey();
            if (shop.startingCapital < 0 || shop.startingCapital > Currency.MAX_BALANCE) {
                return DataResult.error(() -> role + ": starting_capital out of range");
            }
            if (shop.sells.size() > 8 || shop.buys.size() > 8) {
                return DataResult.error(() -> role + ": at most 8 offers per list");
            }
            var sellPrices = new HashMap<ResourceLocation, Long>();
            for (var offer : shop.sells) {
                if (offer.price < 1 || offer.price > Currency.MAX_BALANCE || sellPrices.put(offer.item, offer.price) != null) {
                    return DataResult.error(() -> role + ": invalid or repeated sale of " + offer.item);
                }
            }
            var buyItems = new HashMap<ResourceLocation, Long>();
            for (var offer : shop.buys) {
                if (offer.price < 1 || offer.price > Currency.MAX_BALANCE || offer.limit < 1 || offer.limit > MAX_LIMIT
                        || buyItems.put(offer.item, offer.price) != null) {
                    return DataResult.error(() -> role + ": invalid or repeated purchase of " + offer.item);
                }
                Long sale = sellPrices.get(offer.item);
                if (sale != null && offer.price > sale) {
                    // Buying above the sale price would let a player resell the same item for unlimited profit.
                    return DataResult.error(() -> role + ": buys " + offer.item + " above its sale price");
                }
            }
        }
        return DataResult.success(catalog);
    }

    /** Item existence can only be checked once the registries are frozen. */
    public DataResult<TradeCatalog> validateItems() {
        for (var entry : shops.entrySet()) {
            var shop = entry.getValue();
            for (var list : List.of(shop.sells, shop.buys)) {
                for (var offer : list) {
                    if (!BuiltInRegistries.ITEM.containsKey(offer.item)) {
                        return DataResult.error(() -> entry.getKey() + ": unknown item " + offer.item);
                    }
                }
            }
            for (var stock : shop.startingStock) {
                if (!BuiltInRegistries.ITEM.containsKey(stock.item)) {
                    return DataResult.error(() -> entry.getKey() + ": unknown item " + stock.item);
                }
            }
        }
        return DataResult.success(this);
    }
}
