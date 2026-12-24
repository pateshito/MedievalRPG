package rpg.medievalrpg.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.stronghold.Foes;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Personal errands of villagers (master specification, section 22): how often they appear, how long an offer lasts and
 * what each role asks for. A {@code gather} errand asks the player to bring items, which the villager keeps, and a
 * {@code craft} errand does the same with something the player has to make; a {@code hunt} errand asks the player to
 * kill creatures; an {@code explore} errand sends the player to a place {@code min}–{@code max} blocks from the
 * village; a {@code visit} errand sends the player to another resident ({@value #FAMILY}: a relative of the giver, or
 * {@value #NEIGHBOUR}: anyone else in the village) and back. A {@code transport} errand hands the player a parcel for
 * another resident ({@value #FAMILY}, {@value #NEIGHBOUR} or {@value #WORKSHOP}: someone who keeps a shop or workshop);
 * an {@code escort} errand asks the player to walk the giver safely to a place {@code min}–{@code max} blocks away; a
 * {@code recover} errand sends the player to find something the giver lost that far away and bring it back. Times are
 * minutes of active server time.
 */
public record ErrandCatalog(int schemaVersion, int intervalMinutes, int offerMinutes, String scope,
                            int activeRadius, int maxAvailablePerVillage, int maxActivePerPlayer,
                            List<Definition> definitions) {
    public static final int SCHEMA_VERSION = 3;
    public static final String GATHER = "gather";
    public static final String CRAFT = "craft";
    public static final String HUNT = "hunt";
    public static final String EXPLORE = "explore";
    public static final String VISIT = "visit";
    public static final String TRANSPORT = "transport";
    public static final String ESCORT = "escort";
    public static final String RECOVER = "recover";
    public static final List<String> TYPES = List.of(GATHER, CRAFT, HUNT, EXPLORE, VISIT, TRANSPORT, ESCORT, RECOVER);
    /** Types that lead to a place picked when the offer is made. */
    public static final List<String> PLACE_TYPES = List.of(EXPLORE, ESCORT, RECOVER);
    /** Types that lead to another resident. */
    public static final List<String> PERSON_TYPES = List.of(VISIT, TRANSPORT);
    /** Visit targets. */
    public static final String FAMILY = "family";
    public static final String NEIGHBOUR = "neighbour";
    /** Transport target: a resident with a shop or workshop. */
    public static final String WORKSHOP = "workshop";
    /** Explore target: a place picked at random when the offer is made. */
    public static final String PLACE = "place";
    /** Hunt target that counts every hostile monster. */
    public static final String ANY_MONSTER = "monster";
    /** Role entry that matches every resident. */
    public static final String ANY_ROLE = "*";
    public static final String SCOPE_VILLAGE = "village";
    public static final String SCOPE_GLOBAL = "global";

    /**
     * One kind of errand. {@code target} is an item or entity id, a tag written {@code #namespace:path} or, for a hunt,
     * {@value #ANY_MONSTER}. The number asked is drawn between {@code min} and {@code max}; the reward is
     * {@code baseCopper + copperPerUnit × count}. {@code timeLimitMinutes} 0 means no deadline once accepted.
     * The weight triples when the giver's character is one of {@code traits}, and when {@code withChildren} is set and
     * the giver has young children.
     */
    public record Definition(String id, List<String> roles, String type, String target, int min, int max,
                             long baseCopper, long copperPerUnit, int xp, int friendship, int timeLimitMinutes,
                             int weight, List<String> traits, boolean withChildren) {
        public Definition(String id, List<String> roles, String type, String target, int min, int max,
                          long baseCopper, long copperPerUnit, int xp, int friendship, int timeLimitMinutes, int weight) {
            this(id, roles, type, target, min, max, baseCopper, copperPerUnit, xp, friendship, timeLimitMinutes, weight,
                    List.of(), false);
        }

        static final Codec<Definition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Definition::id),
                Codec.STRING.listOf().fieldOf("roles").forGetter(Definition::roles),
                Codec.STRING.fieldOf("type").forGetter(Definition::type),
                Codec.STRING.fieldOf("target").forGetter(Definition::target),
                Codec.intRange(1, 256).fieldOf("min").forGetter(Definition::min),
                Codec.intRange(1, 256).fieldOf("max").forGetter(Definition::max),
                Codec.LONG.optionalFieldOf("base_copper", 0L).forGetter(Definition::baseCopper),
                Codec.LONG.optionalFieldOf("copper_per_unit", 0L).forGetter(Definition::copperPerUnit),
                Codec.intRange(0, 100_000).optionalFieldOf("xp", 0).forGetter(Definition::xp),
                Codec.intRange(0, 20).optionalFieldOf("friendship", 3).forGetter(Definition::friendship),
                Codec.intRange(0, 10_080).optionalFieldOf("time_limit_minutes", 0).forGetter(Definition::timeLimitMinutes),
                Codec.intRange(1, 100).optionalFieldOf("weight", 1).forGetter(Definition::weight),
                Codec.STRING.listOf().optionalFieldOf("traits", List.of()).forGetter(Definition::traits),
                Codec.BOOL.optionalFieldOf("with_children", false).forGetter(Definition::withChildren)
        ).apply(instance, Definition::new));

        /** Whether the player hands in items: {@code gather} and {@code craft}. */
        public boolean gather() {
            return GATHER.equals(type) || CRAFT.equals(type);
        }

        /** The player is sent somewhere or to someone: the number asked is a distance, and the errand counts once. */
        public boolean travel() {
            return PLACE_TYPES.contains(type) || PERSON_TYPES.contains(type);
        }

        boolean servesRole(String role) {
            return roles.contains(ANY_ROLE) || roles.contains(role);
        }

        long copper(int count) {
            return Math.min(Currency.MAX_BALANCE, baseCopper + copperPerUnit * count);
        }
    }

    public static final Codec<ErrandCatalog> CODEC = RecordCodecBuilder.<ErrandCatalog>create(instance -> instance.group(
            Codec.INT.fieldOf("schema_version").forGetter(ErrandCatalog::schemaVersion),
            Codec.intRange(1, 1_440).fieldOf("interval_minutes").forGetter(ErrandCatalog::intervalMinutes),
            Codec.intRange(1, 1_440).fieldOf("offer_minutes").forGetter(ErrandCatalog::offerMinutes),
            Codec.STRING.optionalFieldOf("scope", SCOPE_VILLAGE).forGetter(ErrandCatalog::scope),
            Codec.intRange(16, 1_024).optionalFieldOf("active_radius", 160).forGetter(ErrandCatalog::activeRadius),
            Codec.intRange(1, 16).optionalFieldOf("max_available_per_village", 3).forGetter(ErrandCatalog::maxAvailablePerVillage),
            Codec.intRange(1, 16).optionalFieldOf("max_active_per_player", 3).forGetter(ErrandCatalog::maxActivePerPlayer),
            Definition.CODEC.listOf().fieldOf("definitions").forGetter(ErrandCatalog::definitions)
    ).apply(instance, ErrandCatalog::new)).validate(ErrandCatalog::validate);

    public static final ErrandCatalog DEFAULT = new ErrandCatalog(SCHEMA_VERSION, 15, 30, SCOPE_VILLAGE, 160, 3, 3, List.of(
            gather("smith_iron", List.of("smithy"), "minecraft:iron_ingot", 3, 6, 10, 12, 25),
            gather("smith_coal", List.of("smithy"), "minecraft:coal", 8, 16, 10, 2, 15),
            gather("farm_bone_meal", List.of("farm"), "minecraft:bone_meal", 8, 16, 10, 2, 15),
            gather("farm_seeds", List.of("farm"), "minecraft:wheat_seeds", 16, 32, 10, 1, 10),
            gather("tailor_leather", List.of("market"), "minecraft:leather", 3, 6, 10, 6, 20),
            gather("tailor_string", List.of("market"), "minecraft:string", 6, 12, 10, 2, 15),
            gather("tailor_wool", List.of("market"), "minecraft:white_wool", 4, 8, 10, 3, 15),
            gather("inn_potatoes", List.of("inn"), "minecraft:potato", 8, 16, 10, 1, 15),
            gather("inn_carrots", List.of("inn"), "minecraft:carrot", 8, 16, 10, 1, 15),
            gather("inn_honey", List.of("inn"), "minecraft:honey_bottle", 2, 4, 10, 6, 20),
            gather("guild_paper", List.of("guild", "instructor"), "minecraft:paper", 6, 12, 10, 2, 15),
            hunt("guild_monsters", List.of("guild", "instructor"), ANY_MONSTER, 4, 8, 20, 6, 40),
            hunt("guard_zombies", List.of("barracks"), "minecraft:zombie", 3, 6, 15, 8, 35),
            hunt("guard_skeletons", List.of("barracks"), "minecraft:skeleton", 3, 6, 15, 8, 35),
            hunt("guard_spiders", List.of("barracks"), "minecraft:spider", 2, 4, 15, 10, 35),
            gather("hall_logs", List.of("town_hall"), "#minecraft:logs", 16, 32, 15, 1, 20),
            gather("hall_stone", List.of("town_hall"), "minecraft:cobblestone", 32, 64, 30, 0, 15),
            gather("store_wheat", List.of("storehouse"), "minecraft:wheat", 16, 32, 10, 1, 15),
            gather("home_bread", List.of("home"), "minecraft:bread", 2, 4, 10, 5, 15),
            gather("home_logs", List.of("home"), "#minecraft:logs", 8, 16, 10, 1, 15),
            gather("home_torches", List.of("home"), "minecraft:torch", 8, 16, 10, 1, 10),
            hunt("home_pests", List.of("home"), ANY_MONSTER, 3, 5, 20, 5, 30),
            // Crafted goods.
            craft("hall_bookshelf", List.of("town_hall", "guild"), "minecraft:bookshelf", 1, 3, 20, 25, 40, List.of("curious")),
            craft("smith_bucket", List.of("smithy", "farm"), "minecraft:bucket", 1, 2, 10, 30, 30, List.of()),
            craft("store_chest", List.of("storehouse"), "minecraft:chest", 2, 4, 10, 10, 25, List.of()),
            craft("home_bed", List.of("home"), "#minecraft:beds", 1, 1, 30, 0, 30, List.of("shy", "reserved")),
            craft("inn_cake", List.of("inn", "home"), "minecraft:cake", 1, 1, 40, 0, 35, List.of("cheerful")),
            // Places to look at and people to find.
            new Definition("guild_scout", List.of("guild", "instructor", "town_hall"), EXPLORE, PLACE, 120, 250, 30, 0, 60,
                    4, 0, 1, List.of("curious", "proud"), false),
            new Definition("guard_patrol", List.of("barracks"), EXPLORE, PLACE, 80, 160, 25, 0, 45, 4, 0, 1,
                    List.of("grumpy", "proud"), false),
            new Definition("home_lost_goat", List.of("home", "farm"), EXPLORE, PLACE, 60, 140, 20, 0, 35, 5, 0, 1,
                    List.of("patient"), false),
            new Definition("family_news", List.of(ANY_ROLE), VISIT, FAMILY, 1, 1, 15, 0, 25, 6, 0, 1,
                    List.of("shy", "reserved"), false),
            new Definition("family_help", List.of("home"), VISIT, FAMILY, 1, 1, 20, 0, 30, 6, 0, 1, List.of(), true),
            new Definition("neighbour_errand", List.of(ANY_ROLE), VISIT, NEIGHBOUR, 1, 1, 10, 0, 20, 4, 0, 1,
                    List.of("cheerful", "curious"), false),
            // Parcels to carry, neighbours to escort and lost things to find.
            new Definition("shop_delivery", List.of("market", "farm", "smithy", "inn", "storehouse"), TRANSPORT, WORKSHOP,
                    1, 1, 20, 0, 30, 4, 0, 2, List.of("proud"), false),
            new Definition("family_parcel", List.of("home"), TRANSPORT, FAMILY, 1, 1, 15, 0, 25, 6, 0, 1,
                    List.of("reserved"), true),
            new Definition("home_escort", List.of("home"), ESCORT, PLACE, 30, 60, 40, 0, 50, 6, 20, 1,
                    List.of("shy", "patient"), false),
            new Definition("home_lost_keepsake", List.of("home", "inn", "market"), RECOVER, PLACE, 40, 100, 30, 0, 40, 6,
                    0, 1, List.of("curious", "cheerful"), false),
            new Definition("guild_lost_satchel", List.of("guild", "instructor"), RECOVER, PLACE, 80, 160, 45, 0, 60, 4, 0,
                    1, List.of(), false)));

    private static Definition craft(String id, List<String> roles, String target, int min, int max, long base,
                                    long perUnit, int xp, List<String> traits) {
        return new Definition(id, roles, CRAFT, target, min, max, base, perUnit, xp, 4, 0, 1, traits, false);
    }

    private static Definition gather(String id, List<String> roles, String target, int min, int max, long base,
                                     long perUnit, int xp) {
        return new Definition(id, roles, GATHER, target, min, max, base, perUnit, xp, 3, 0, 1,
                id.equals("home_bread") ? List.of("cheerful") : List.of(), id.equals("home_bread"));
    }

    private static Definition hunt(String id, List<String> roles, String target, int min, int max, long base,
                                   long perUnit, int xp) {
        return new Definition(id, roles, HUNT, target, min, max, base, perUnit, xp, 4, 0, 1);
    }

    public Optional<Definition> definition(String id) {
        return definitions.stream().filter(definition -> definition.id().equals(id)).findFirst();
    }

    public int intervalTicks() {
        return intervalMinutes * 1_200;
    }

    public int offerTicks() {
        return offerMinutes * 1_200;
    }

    private static DataResult<ErrandCatalog> validate(ErrandCatalog catalog) {
        if (catalog.schemaVersion != SCHEMA_VERSION) {
            return DataResult.error(() -> "schema_version must be " + SCHEMA_VERSION);
        }
        if (!catalog.scope.equals(SCOPE_VILLAGE) && !catalog.scope.equals(SCOPE_GLOBAL)) {
            return DataResult.error(() -> "scope must be \"village\" or \"global\"");
        }
        var ids = new HashSet<String>();
        for (var definition : catalog.definitions) {
            String id = definition.id;
            if (!ids.add(id) || ResourceLocation.tryParse("medievalrpg:" + id) == null) {
                return DataResult.error(() -> "repeated or invalid errand id " + id);
            }
            if (!TYPES.contains(definition.type)) {
                return DataResult.error(() -> id + ": type must be one of " + TYPES);
            }
            if (PLACE_TYPES.contains(definition.type) && (!definition.target.equals(PLACE) || definition.min < 16)) {
                return DataResult.error(() -> id + ": an " + definition.type
                        + " errand needs the target \"place\" and min of 16 or more");
            }
            if (VISIT.equals(definition.type) && !definition.target.equals(FAMILY) && !definition.target.equals(NEIGHBOUR)) {
                return DataResult.error(() -> id + ": a visit errand needs the target \"family\" or \"neighbour\"");
            }
            if (TRANSPORT.equals(definition.type) && !definition.target.equals(FAMILY)
                    && !definition.target.equals(NEIGHBOUR) && !definition.target.equals(WORKSHOP)) {
                return DataResult.error(() -> id + ": a transport errand needs the target \"family\", \"neighbour\" or \"workshop\"");
            }
            if (definition.roles.isEmpty()) return DataResult.error(() -> id + ": no roles");
            if (definition.max < definition.min) return DataResult.error(() -> id + ": max below min");
            if (definition.baseCopper < 0 || definition.copperPerUnit < 0
                    || definition.baseCopper + definition.copperPerUnit * definition.max > Currency.MAX_BALANCE) {
                return DataResult.error(() -> id + ": reward out of range");
            }
            if (definition.gather() && definition.target.equals(ANY_MONSTER)) {
                return DataResult.error(() -> id + ": a gather errand needs an item");
            }
            if (!definition.target.equals(ANY_MONSTER) && !definition.travel()
                    && ResourceLocation.tryParse(definition.target.startsWith("#") ? definition.target.substring(1)
                    : definition.target) == null) {
                return DataResult.error(() -> id + ": invalid target " + definition.target);
            }
        }
        return DataResult.success(catalog);
    }

    /** Checks, once the registries are loaded, that every item and creature asked for exists. */
    public static DataResult<ErrandCatalog> validateTargets(ErrandCatalog catalog) {
        for (var definition : catalog.definitions) {
            if (definition.target.startsWith("#") || definition.target.equals(ANY_MONSTER) || definition.travel()
                    || definition.type.equals(HUNT) && Foes.role(definition.target)) continue;
            var id = ResourceLocation.parse(definition.target);
            boolean exists = definition.gather() ? BuiltInRegistries.ITEM.containsKey(id)
                    : BuiltInRegistries.ENTITY_TYPE.containsKey(id);
            if (!exists) return DataResult.error(() -> definition.id + ": unknown target " + id);
        }
        return DataResult.success(catalog);
    }

    // ---- matching targets

    static Predicate<ItemStack> items(String target) {
        if (target.startsWith("#")) {
            var tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(target.substring(1)));
            return stack -> stack.is(tag);
        }
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(target));
        return stack -> !stack.isEmpty() && stack.is(item);
    }

    static boolean counts(String target, LivingEntity victim) {
        if (target.equals(ANY_MONSTER)) return victim instanceof Enemy;
        if (Foes.role(target)) return Foes.counts(target, victim);
        if (target.startsWith("#")) {
            return victim.getType().is(TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(target.substring(1))));
        }
        return BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).equals(ResourceLocation.parse(target));
    }

    /** An item that stands for the target in the screen: the item itself, the first of a tag, or a weapon for a hunt. */
    static ItemStack icon(String type, String target) {
        if (EXPLORE.equals(type)) return new ItemStack(Items.COMPASS);
        if (VISIT.equals(type)) return new ItemStack(Items.PAPER);
        if (TRANSPORT.equals(type)) return new ItemStack(rpg.medievalrpg.registry.ModItems.errandParcel());
        if (ESCORT.equals(type)) return new ItemStack(Items.LEAD);
        if (RECOVER.equals(type)) return new ItemStack(rpg.medievalrpg.registry.ModItems.lostKeepsake());
        if (HUNT.equals(type)) {
            if (!target.equals(ANY_MONSTER) && !target.startsWith("#") && !Foes.role(target)) {
                var egg = net.minecraft.world.item.SpawnEggItem.byId(
                        BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(target)));
                if (egg != null) return new ItemStack(egg);
            }
            return new ItemStack(Items.IRON_SWORD);
        }
        if (target.startsWith("#")) {
            var tag = TagKey.create(Registries.ITEM, ResourceLocation.parse(target.substring(1)));
            return BuiltInRegistries.ITEM.getTag(tag).flatMap(set -> set.stream().findFirst())
                    .map(holder -> new ItemStack(holder.value())).orElse(new ItemStack(Items.CHEST));
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(target)));
    }

    /** Translation key of what is asked: an item, a creature, any monster or a tag. */
    static String label(String type, String target) {
        if (PLACE_TYPES.contains(type)) return "errand.medievalrpg.target.place";
        if (PERSON_TYPES.contains(type)) return "errand.medievalrpg.target.person";
        if (target.equals(ANY_MONSTER)) return "errand.medievalrpg.target.monster";
        if (Foes.role(target)) return "errand.medievalrpg.target." + target.replace(':', '.');
        if (target.startsWith("#")) {
            return "errand.medievalrpg.target.tag." + target.substring(1).replace(':', '.').replace('/', '.');
        }
        var id = ResourceLocation.parse(target);
        return HUNT.equals(type) ? BuiltInRegistries.ENTITY_TYPE.get(id).getDescriptionId()
                : BuiltInRegistries.ITEM.get(id).getDescriptionId();
    }
}
