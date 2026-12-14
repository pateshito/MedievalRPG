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
    public static final int SCHEMA_VERSION = 2;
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

        public Item resolve() {
            return BuiltInRegistries.ITEM.get(item);
        }
    }

    /** Work done at the resident's station: consumes the inputs from its inventory and stores the output. */
    public record Recipe(List<Stock> inputs, Stock output, int ticks, int maxStock) {
        static final Codec<Recipe> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Stock.CODEC.listOf().fieldOf("inputs").forGetter(Recipe::inputs),
                Stock.CODEC.fieldOf("output").forGetter(Recipe::output),
                Codec.intRange(20, 24_000).fieldOf("ticks").forGetter(Recipe::ticks),
                Codec.intRange(1, 64).optionalFieldOf("max_stock", 8).forGetter(Recipe::maxStock)
        ).apply(instance, Recipe::new));
    }

    public record Shop(long startingCapital, List<Offer> sells, List<Offer> buys, List<Stock> startingStock,
                       List<Recipe> production) {
        static final Codec<Shop> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("starting_capital").forGetter(Shop::startingCapital),
                Offer.CODEC.listOf().fieldOf("sells").forGetter(Shop::sells),
                Offer.CODEC.listOf().fieldOf("buys").forGetter(Shop::buys),
                Stock.CODEC.listOf().optionalFieldOf("starting_stock", List.of()).forGetter(Shop::startingStock),
                Recipe.CODEC.listOf().optionalFieldOf("production", List.of()).forGetter(Shop::production)
        ).apply(instance, Shop::new));
    }

    public static final Codec<TradeCatalog> CODEC = RecordCodecBuilder.<TradeCatalog>create(instance -> instance.group(
            Codec.INT.fieldOf("schema_version").forGetter(TradeCatalog::schemaVersion),
            Codec.unboundedMap(Codec.STRING, Shop.CODEC).fieldOf("shops").forGetter(TradeCatalog::shops)
    ).apply(instance, TradeCatalog::new)).validate(TradeCatalog::validate);

    public static final TradeCatalog DEFAULT = new TradeCatalog(SCHEMA_VERSION, Map.of(
            "smithy", new Shop(500,
                    List.of(offer("medievalrpg:whetstone", 40, 0), offer("medievalrpg:repair_kit", 60, 0)),
                    List.of(offer("iron_ingot", 20, 24), offer("coal", 5, 16), offer("flint", 3, 16)),
                    List.of(stock("medievalrpg:whetstone", 2), stock("medievalrpg:repair_kit", 1),
                            stock("iron_ingot", 4), stock("coal", 2), stock("flint", 4)),
                    List.of(recipe(List.of(stock("iron_ingot", 1), stock("flint", 2)), stock("medievalrpg:whetstone", 2), 600, 8),
                            recipe(List.of(stock("iron_ingot", 2), stock("coal", 1)), stock("medievalrpg:repair_kit", 1), 900, 4))),
            "farm", new Shop(150,
                    List.of(offer("medievalrpg:improved_wheat_seeds", 15, 0), offer("medievalrpg:field_ration", 25, 0)),
                    List.of(offer("wheat_seeds", 1, 32), offer("bone_meal", 2, 16)),
                    List.of(stock("medievalrpg:improved_wheat_seeds", 4), stock("medievalrpg:field_ration", 2)),
                    List.of(recipe(List.of(stock("wheat_seeds", 2), stock("bone_meal", 1)), stock("medievalrpg:improved_wheat_seeds", 2), 600, 16),
                            recipe(List.of(stock("wheat", 3)), stock("medievalrpg:field_ration", 1), 600, 8))),
            "market", new Shop(300,
                    List.of(offer("medievalrpg:coin_pouch", 100, 0), offer("medievalrpg:travelers_cloak", 300, 0)),
                    List.of(offer("leather", 8, 16), offer("string", 3, 32), offer("white_wool", 4, 24)),
                    List.of(stock("medievalrpg:coin_pouch", 2), stock("medievalrpg:travelers_cloak", 1)),
                    List.of(recipe(List.of(stock("leather", 1), stock("string", 2)), stock("medievalrpg:coin_pouch", 1), 1_200, 3),
                            recipe(List.of(stock("white_wool", 3), stock("leather", 1)), stock("medievalrpg:travelers_cloak", 1), 2_400, 2))),
            "inn", new Shop(200,
                    List.of(offer("medievalrpg:hearty_stew", 15, 0), offer("medievalrpg:honey_mead", 30, 0)),
                    List.of(offer("bowl", 1, 16), offer("potato", 2, 32), offer("carrot", 2, 32),
                            offer("honey_bottle", 8, 8), offer("wheat", 1, 32)),
                    List.of(stock("medievalrpg:hearty_stew", 3), stock("medievalrpg:honey_mead", 2)),
                    List.of(recipe(List.of(stock("bowl", 1), stock("potato", 2), stock("carrot", 1)), stock("medievalrpg:hearty_stew", 1), 400, 8),
                            recipe(List.of(stock("honey_bottle", 1), stock("wheat", 2)), stock("medievalrpg:honey_mead", 1), 800, 6))),
            "guild", new Shop(1_000,
                    List.of(offer("medievalrpg:scroll_of_rebirth", 1_000, 0)),
                    List.of(offer("paper", 3, 24), offer("lapis_lazuli", 10, 16)),
                    List.of(stock("medievalrpg:scroll_of_rebirth", 1)),
                    List.of(recipe(List.of(stock("paper", 3), stock("lapis_lazuli", 2)), stock("medievalrpg:scroll_of_rebirth", 1), 2_400, 2)))));

    private static Recipe recipe(List<Stock> inputs, Stock output, int ticks, int maxStock) {
        return new Recipe(inputs, output, ticks, maxStock);
    }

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
            if (shop.sells.size() > 8 || shop.buys.size() > 8 || shop.production.size() > 8) {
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
            var stocks = new java.util.ArrayList<>(shop.startingStock);
            for (var recipe : shop.production) {
                if (recipe.inputs.isEmpty() || recipe.inputs.size() > 4) {
                    return DataResult.error(() -> entry.getKey() + ": a recipe needs one to four inputs");
                }
                stocks.addAll(recipe.inputs);
                stocks.add(recipe.output);
            }
            for (var stock : stocks) {
                if (!BuiltInRegistries.ITEM.containsKey(stock.item)) {
                    return DataResult.error(() -> entry.getKey() + ": unknown item " + stock.item);
                }
            }
        }
        return DataResult.success(this);
    }
}
