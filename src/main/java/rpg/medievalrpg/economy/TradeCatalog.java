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

    /**
     * Work the NPC does for the player. {@code repair} charges {@code price} per tenth of lost durability of the item
     * in the main hand; {@code heal} and {@code lodging} charge {@code price} once.
     */
    public record Service(String id, long price) {
        public static final List<String> KINDS = List.of("repair", "engrave", "heal", "lodging");
        static final Codec<Service> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Service::id),
                Codec.LONG.fieldOf("price").forGetter(Service::price)
        ).apply(instance, Service::new));
    }

    public record Shop(long startingCapital, List<Offer> sells, List<Offer> buys, List<Stock> startingStock,
                       List<Recipe> production, List<Service> services) {
        public Shop(long startingCapital, List<Offer> sells, List<Offer> buys, List<Stock> startingStock,
                    List<Recipe> production) {
            this(startingCapital, sells, buys, startingStock, production, List.of());
        }

        static final Codec<Shop> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("starting_capital").forGetter(Shop::startingCapital),
                Offer.CODEC.listOf().fieldOf("sells").forGetter(Shop::sells),
                Offer.CODEC.listOf().fieldOf("buys").forGetter(Shop::buys),
                Stock.CODEC.listOf().optionalFieldOf("starting_stock", List.of()).forGetter(Shop::startingStock),
                Recipe.CODEC.listOf().optionalFieldOf("production", List.of()).forGetter(Shop::production),
                Service.CODEC.listOf().optionalFieldOf("services", List.of()).forGetter(Shop::services)
        ).apply(instance, Shop::new));

        /** The usual stock of {@code item}: its starting reserve or half what its recipe keeps, whichever is more. */
        public int target(Item item) {
            int target = 0;
            for (var entry : startingStock) if (entry.resolve() == item) target = Math.max(target, entry.count());
            for (var recipe : production) if (recipe.output.resolve() == item) target = Math.max(target, recipe.maxStock / 2);
            return target;
        }

        /** Units of {@code item} the workshop keeps as recipe inputs (four batches of the largest use). */
        public int inputNeed(Item item) {
            int need = 0;
            for (var recipe : production) {
                for (var input : recipe.inputs) if (input.resolve() == item) need = Math.max(need, input.count * 4);
            }
            return need;
        }

        public boolean sells(Item item) {
            return sells.stream().anyMatch(offer -> offer.resolve() == item);
        }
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
                            recipe(List.of(stock("iron_ingot", 2), stock("coal", 1)), stock("medievalrpg:repair_kit", 1), 900, 4)),
                    List.of(new Service("repair", 4))),
            // The gnomes' smiths deal in what a steam robot is made of.
            "gnome_smithy", new Shop(600,
                    List.of(offer("medievalrpg:scrap", 6, 0), offer("medievalrpg:gear", 28, 0), offer("medievalrpg:boiler", 130, 0),
                            offer("medievalrpg:wrench", 60, 0), offer("medievalrpg:robot_frame", 130, 0), offer("medievalrpg:robot_arm", 90, 0),
                            offer("medievalrpg:robot_leg", 90, 0)),
                    List.of(offer("iron_ingot", 20, 32), offer("copper_ingot", 5, 48), offer("coal", 5, 32), offer("medievalrpg:scrap", 3, 48)),
                    List.of(stock("medievalrpg:scrap", 24), stock("medievalrpg:gear", 4), stock("medievalrpg:boiler", 1), stock("medievalrpg:robot_frame", 1),
                            stock("medievalrpg:robot_arm", 2), stock("medievalrpg:robot_leg", 2), stock("iron_ingot", 6), stock("copper_ingot", 24)),
                    List.of(recipe(List.of(stock("iron_ingot", 1), stock("copper_ingot", 2)), stock("medievalrpg:scrap", 8), 600, 48),
                            recipe(List.of(stock("iron_ingot", 1), stock("copper_ingot", 4)), stock("medievalrpg:gear", 2), 900, 8),
                            recipe(List.of(stock("copper_ingot", 6), stock("medievalrpg:scrap", 2)), stock("medievalrpg:boiler", 1), 1_600, 2),
                            recipe(List.of(stock("copper_ingot", 1), stock("medievalrpg:scrap", 3)), stock("medievalrpg:wrench", 1), 1_200, 2),
                            recipe(List.of(stock("copper_ingot", 4), stock("medievalrpg:scrap", 4), stock("medievalrpg:gear", 1)),
                                    stock("medievalrpg:robot_frame", 1), 2_400, 1),
                            recipe(List.of(stock("copper_ingot", 3), stock("medievalrpg:scrap", 2), stock("medievalrpg:gear", 1)),
                                    stock("medievalrpg:robot_arm", 1), 1_600, 2),
                            recipe(List.of(stock("copper_ingot", 4), stock("medievalrpg:scrap", 2), stock("medievalrpg:gear", 1)),
                                    stock("medievalrpg:robot_leg", 1), 1_600, 2)),
                    List.of(new Service("repair", 4))),
            // Those of the dwarves also deal in runestones, and engrave for whoever pays.
            "dwarf_smithy", new Shop(700,
                    List.of(offer("medievalrpg:whetstone", 40, 0), offer("medievalrpg:repair_kit", 60, 0), offer("medievalrpg:runestone", 90, 0)),
                    List.of(offer("iron_ingot", 20, 32), offer("gold_ingot", 40, 16), offer("coal", 5, 32), offer("flint", 3, 16), offer("medievalrpg:runestone", 45, 16)),
                    List.of(stock("medievalrpg:whetstone", 2), stock("medievalrpg:repair_kit", 1), stock("medievalrpg:runestone", 3),
                            stock("iron_ingot", 6), stock("coal", 4), stock("flint", 4)),
                    List.of(recipe(List.of(stock("iron_ingot", 1), stock("flint", 2)), stock("medievalrpg:whetstone", 2), 600, 8),
                            recipe(List.of(stock("iron_ingot", 2), stock("coal", 1)), stock("medievalrpg:repair_kit", 1), 900, 4)),
                    List.of(new Service("repair", 4), new Service("engrave", 250))),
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
                            recipe(List.of(stock("honey_bottle", 1), stock("wheat", 2)), stock("medievalrpg:honey_mead", 1), 800, 6)),
                    List.of(new Service("lodging", 30))),
            "barracks", new Shop(250,
                    List.of(offer("arrow", 2, 0), offer("shield", 80, 0), offer("iron_sword", 120, 0)),
                    List.of(offer("bone", 2, 32), offer("rotten_flesh", 1, 32), offer("string", 3, 32),
                            offer("gunpowder", 6, 16), offer("flint", 3, 16), offer("stick", 1, 32)),
                    List.of(stock("arrow", 16), stock("shield", 1), stock("iron_sword", 1)),
                    List.of(recipe(List.of(stock("flint", 1), stock("stick", 1)), stock("arrow", 4), 300, 32),
                            recipe(List.of(stock("iron_ingot", 1), stock("oak_planks", 6)), stock("shield", 1), 1_200, 2),
                            recipe(List.of(stock("iron_ingot", 2), stock("stick", 1)), stock("iron_sword", 1), 1_600, 2)),
                    List.of(new Service("heal", 20))),
            "town_hall", new Shop(300,
                    List.of(offer("map", 30, 0), offer("writable_book", 40, 0)),
                    List.of(offer("paper", 3, 24), offer("feather", 2, 16), offer("ink_sac", 4, 16)),
                    List.of(stock("map", 2), stock("writable_book", 1)),
                    List.of(recipe(List.of(stock("paper", 4)), stock("map", 1), 1_200, 3),
                            recipe(List.of(stock("paper", 3), stock("ink_sac", 1), stock("feather", 1)),
                                    stock("writable_book", 1), 1_200, 2))),
            "storehouse", new Shop(400,
                    List.of(offer("oak_log", 4, 0), offer("oak_planks", 1, 0), offer("stick", 1, 0), offer("torch", 2, 0)),
                    List.of(offer("oak_log", 3, 64), offer("cobblestone", 1, 64), offer("wheat", 1, 64),
                            offer("coal", 4, 32), offer("iron_ingot", 18, 32), offer("paper", 2, 32),
                            offer("leather", 6, 16), offer("string", 2, 32)),
                    List.of(stock("oak_log", 16), stock("oak_planks", 16), stock("stick", 16), stock("torch", 8)),
                    List.of(recipe(List.of(stock("oak_log", 1)), stock("oak_planks", 4), 200, 32),
                            recipe(List.of(stock("oak_planks", 2)), stock("stick", 4), 200, 32),
                            recipe(List.of(stock("stick", 1), stock("coal", 1)), stock("torch", 4), 300, 32))),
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
            var serviceIds = new java.util.HashSet<String>();
            for (var service : shop.services) {
                if (!Service.KINDS.contains(service.id) || service.price < 1 || service.price > Currency.MAX_BALANCE
                        || !serviceIds.add(service.id)) {
                    return DataResult.error(() -> role + ": invalid or repeated service " + service.id);
                }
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

    /** The shop of a role; a race may keep one of its own for it, as {@code <race>_<role>}. */
    public Shop shop(String role, ResourceLocation race) {
        var own = race == null ? null : shops.get(race.getPath() + "_" + role);
        return own == null ? shops.get(role) : own;
    }

    /** Adds the built-in shops of roles a configuration file written by an older version does not mention. */
    public TradeCatalog withMissingShops() {
        if (shops.keySet().containsAll(DEFAULT.shops.keySet())) return this;
        var merged = new HashMap<>(DEFAULT.shops);
        merged.putAll(shops);
        return new TradeCatalog(schemaVersion, Map.copyOf(merged));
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
