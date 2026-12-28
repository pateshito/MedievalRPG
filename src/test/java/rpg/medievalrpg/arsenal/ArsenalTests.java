package rpg.medievalrpg.arsenal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.TradeCatalog;
import rpg.medievalrpg.gametest.TestPlayers;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The weapons: that none lacks anything, that each can be come by, and what they do. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class ArsenalTests {
    private static final String PLATFORM = "rpg_platform";

    private ArsenalTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static JsonObject read(String path) {
        try (var stream = Arsenal.class.getResourceAsStream("/" + path)) {
            check(stream != null, "there is no " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException wrong) {
            throw new GameTestAssertException(path + ": " + wrong);
        }
    }

    private static boolean exists(String path) {
        return Arsenal.class.getResource("/" + path) != null;
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        player.getInventory().clearContent();
        // Nothing hurts who has just come in, and here they are to be hurt.
        set(ServerPlayer.class, player, "spawnInvulnerableTime", 0);
        return player;
    }

    /** Somebody that stands still in front of the player, facing them, and takes a lot. */
    private static <T extends Mob> T enemy(GameTestHelper helper, EntityType<T> type, int x, int z) {
        var mob = helper.spawnWithNoFreeWill(type, new BlockPos(x, 2, z));
        mob.setPersistenceRequired();
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)); // Against the sun.
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1_000);
        mob.setHealth(1_000);
        facing(mob, 180);
        return mob;
    }

    private static void facing(LivingEntity who, float yaw) {
        who.setYRot(yaw);
        who.setYHeadRot(yaw);
        who.setYBodyRot(yaw);
    }

    private static void hold(ServerPlayer player, ItemStack with) {
        if (player.getMainHandItem() == with) return;
        player.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (player.getAttribute(attribute) != null) player.getAttribute(attribute).removeModifier(modifier.id());
        });
        player.setItemInHand(InteractionHand.MAIN_HAND, with);
        with.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (player.getAttribute(attribute) != null) player.getAttribute(attribute).addOrUpdateTransientModifier(modifier);
        });
    }

    /** A blow with the whole arm, as from the client: what it takes from {@code target}. */
    private static float blow(ServerPlayer player, LivingEntity target, ItemStack with) {
        hold(player, with);
        rested(player);
        // Not one of the lucky blows a character gives now and then.
        player.getRandom().setSeed(42);
        target.invulnerableTime = 0;
        float before = target.getHealth();
        player.attack(target);
        return before - target.getHealth();
    }

    private static void rested(ServerPlayer player) {
        TestPlayers.rest(player);
    }

    private static void set(Class<?> of, ServerPlayer player, String name, int value) {
        try {
            var field = of.getDeclaredField(name);
            field.setAccessible(true);
            field.setInt(player, value);
        } catch (ReflectiveOperationException wrong) {
            throw new GameTestAssertException(wrong.toString());
        }
    }

    private static ItemStack of(Kind kind, Make make) {
        return new ItemStack(Arsenal.item(kind, make));
    }

    private static ItemStack of(Relic relic) {
        return new ItemStack(Arsenal.item(relic));
    }

    private static void end(GameTestHelper helper, ServerPlayer player, LivingEntity... others) {
        for (var other : others) other.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    // ---- that nothing is missing

    @GameTest(template = PLATFORM)
    public static void noWeaponLacksAnything(GameTestHelper helper) {
        var wrong = new ArrayList<String>();
        for (String language : List.of("es_es", "en_us")) {
            var texts = read("assets/medievalrpg/lang/" + language + ".json");
            for (var item : Arsenal.items()) if (!texts.has(item.getDescriptionId())) wrong.add(language + " " + item.getDescriptionId());
            for (var kind : Kind.values()) if (!texts.has("arsenal.medievalrpg.kind." + kind.id())) wrong.add(language + " " + kind.id());
            for (var relic : Relic.values()) {
                for (String end : List.of(".tooltip", ".source")) if (!texts.has("item.medievalrpg." + relic.id() + end)) wrong.add(language + " " + relic.id() + end);
                if (relic.people != null && !texts.has("accessory.medievalrpg.people." + relic.people)) wrong.add(language + " " + relic.people);
            }
        }
        for (var item : Arsenal.items()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            if (!exists("assets/medievalrpg/models/item/" + id + ".json")) wrong.add("model of " + id);
        }
        for (var item : Arsenal.weapons()) {
            String id = BuiltInRegistries.ITEM.getKey(item).getPath();
            if (!exists("assets/medievalrpg/textures/item/" + id + ".png")) wrong.add("picture of " + id);
        }
        check(Arsenal.weapons().size() == 5 * 11 + 11 * 8 + Relic.values().length, "there are " + Arsenal.weapons().size());
        check(wrong.isEmpty(), "missing: " + wrong);
        helper.succeed();
    }

    /** All but those with a name can be made, and no pattern makes two things. */
    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void everyWeaponCanBeMade(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var made = new HashSet<net.minecraft.world.item.Item>();
        for (var recipe : manager.getRecipes()) made.add(recipe.value().getResultItem(level.registryAccess()).getItem());
        var wrong = new ArrayList<String>();
        for (var kind : Kind.values()) for (var make : Make.values()) {
            if (!Forging.here(make) || !kind.comesIn(make)) continue;
            // There is one way to make each, and it is not the cheap one.
            if (made.contains(Arsenal.item(kind, make))) wrong.add("a recipe besides the table for " + make.id() + "_" + kind.id());
        }
        for (var kind : Kind.values()) for (var make : Make.values()) for (var work : Forging.works(kind, make)) made.add(work.result().getItem());
        for (var kind : Kind.values()) for (var make : Make.values()) {
            if (kind.comesIn(make) && !made.contains(Arsenal.item(kind, make))) wrong.add("nobody makes " + make.id() + "_" + kind.id());
        }
        var ours = new HashSet<>(Arsenal.items());
        for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!ours.contains(holder.value().getResultItem(level.registryAccess()).getItem())) continue;
            var grid = new ArrayList<ItemStack>();
            for (var ingredient : holder.value().getIngredients()) grid.add(ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems().length == 0 ? new ItemStack(Items.BARRIER) : ingredient.getItems()[0].copy());
            CraftingInput input;
            if (holder.value() instanceof ShapedRecipe shaped) input = CraftingInput.of(shaped.getWidth(), shaped.getHeight(), grid);
            else if (holder.value() instanceof ShapelessRecipe) input = CraftingInput.of(grid.size(), 1, grid);
            else continue;
            var fits = manager.getRecipesFor(RecipeType.CRAFTING, input, level);
            if (fits.size() != 1 || !fits.getFirst().id().equals(holder.id())) wrong.add(holder.id() + " makes " + fits.stream().map(other -> other.id().toString()).toList());
        }
        check(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    /** From ingots to the weapon at its table, step by step, with nothing left over and nothing for free. */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void weaponsAreMadeFromParts(GameTestHelper helper) {
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var bag = player.getInventory();
        var menu = new WeaponTableMenu(1, bag, net.minecraft.world.inventory.ContainerLevelAccess.NULL);
        for (var kind : Kind.values()) for (var make : Make.values()) {
            var works = Forging.works(kind, make);
            String what = make.id() + "_" + kind.id();
            check(works.isEmpty() != (Forging.here(make) && kind.comesIn(make)) && works.size() <= Forging.STEPS, what + " in " + works.size() + " steps");
            if (works.isEmpty()) continue;
            bag.clearContent();
            for (int step = 0; step < works.size(); step++) check(!menu.clickMenuButton(player, WeaponTableMenu.button(kind, make, step)), what + " out of nothing");
            var last = works.getLast();
            // Only what no step before makes.
            for (int step = 0; step < works.size(); step++) {
                var work = works.get(step);
                int times = step == works.size() - 1 ? 1 : last.needs().stream().filter(need -> need.what().test(work.result())).findFirst().orElseThrow().count();
                for (var need : work.needs()) {
                    var asked = need.what().getItems();
                    check(asked.length > 0 && !asked[0].is(Items.BARRIER), what + " asks for something that does not exist");
                    if (works.stream().noneMatch(other -> other != work && need.what().test(other.result()))) bag.add(asked[0].copyWithCount(need.count() * times));
                }
                for (int i = 0; i < times; i++) check(menu.clickMenuButton(player, WeaponTableMenu.button(kind, make, step)), what + " stops at step " + step);
            }
            check(bag.countItem(Arsenal.item(kind, make)) == last.result().getCount(), what + " is not made");
            check(bag.items.stream().allMatch(stack -> stack.isEmpty() || stack.is(Arsenal.item(kind, make))), what + " leaves something over");
        }
        // What is told to JEI: every thing that is made there, once.
        var all = Forging.all().stream().map(work -> work.result().getItem()).toList();
        check(new HashSet<>(all).size() == all.size() && all.containsAll(List.of(Arsenal.GRIP.get(), Arsenal.SHAFT.get(), Arsenal.BOWSTRING.get())), "a work is told twice or not at all");
        check(all.size() == 3 + 8 + (5 * 8 + 11 * 7) + (5 * 9 + 11 * 8), "there are " + all.size() + " works");
        check(!menu.clickMenuButton(player, -1) && !menu.clickMenuButton(player, 1_000_000), "a button that is not there");
        helper.succeed();
    }

    /** What hits hard is not made of a plank and a stick, and those that were are now of bronze. */
    @GameTest(template = PLATFORM)
    public static void strongWeaponsTakeGoodMetal(GameTestHelper helper) {
        var wrong = new ArrayList<String>();
        for (var kind : Kind.values()) for (var make : Make.values()) {
            if (make == Make.RELIC) continue;
            var id = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, make.id() + "_" + kind.id());
            check(BuiltInRegistries.ITEM.get(id) == Arsenal.item(kind, kind.comesIn(make) ? make : Make.BRONZE), id + " is lost");
            if (make.ordinal() < Make.BRONZE.ordinal() && kind.comesIn(make) && 1 + kind.damage + make.tier.getAttackDamageBonus() > 5) wrong.add(id + " hits too hard");
            if (Forging.works(kind, make).isEmpty() || make == Make.NETHERITE) continue;
            int metal = Forging.works(kind, make).getFirst().needs().stream().mapToInt(Forging.Need::count).sum();
            if (metal != Forging.metal(kind) || kind.melee() && metal < kind.damage * 2) wrong.add(id + " takes " + metal);
        }
        check(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    /** A trade.json with the weapons at what they cost before gets the prices of now, but for those somebody wrote. */
    @GameTest(template = PLATFORM)
    public static void oldPricesAreBroughtUpToDate(GameTestHelper helper) {
        java.util.function.BiFunction<String, Long, TradeCatalog.Offer> offer = (what, price) -> new TradeCatalog.Offer(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, what), price, 0);
        var stock = List.of(new TradeCatalog.Stock(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "copper_heavy_crossbow"), 1));
        var made = List.of(new TradeCatalog.Recipe(List.of(new TradeCatalog.Stock(ResourceLocation.withDefaultNamespace("copper_ingot"), 6)), stock.getFirst(), 6_000, 1));
        var shop = new TradeCatalog.Shop(55, List.of(offer.apply("copper_heavy_crossbow", 170L), offer.apply("iron_battleaxe", 250L), offer.apply("iron_spear", 33L)), List.of(), stock, made);
        var catalog = new TradeCatalog(TradeCatalog.SCHEMA_VERSION, 3, Map.of("gnome_smithy", shop)).withMissingShops();
        check(catalog.validateItems().isSuccess(), "it sells something that does not exist");
        var now = catalog.shops().get("gnome_smithy");
        check(now.sells().equals(List.of(offer.apply("bronze_heavy_crossbow", 320L), offer.apply("iron_battleaxe", 550L), offer.apply("iron_spear", 33L))), "it sells " + now.sells());
        check(now.startingStock().getFirst().item().getPath().equals("bronze_heavy_crossbow") && now.production().getFirst().output().item().getPath().equals("bronze_heavy_crossbow"), "it still makes the old one");
        helper.succeed();
    }

    /** Bettering a weapon with netherite keeps its enchantments and its wear. */
    @GameTest(template = PLATFORM)
    public static void netheriteKeepsWhatWasOnTheWeapon(GameTestHelper helper) {
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var sharp = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        var old = new ItemStack(Arsenal.item(Kind.GREATSWORD, Make.DIAMOND));
        old.enchant(sharp, 4);
        old.setDamageValue(100);
        // As a master smith leaves it.
        old.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 1_700);
        var bag = player.getInventory();
        for (var stack : List.of(old, new ItemStack(Items.NETHERITE_INGOT, 2), new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE),
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "ice_dragon_scale"))))) bag.add(stack);
        var work = Forging.works(Kind.GREATSWORD, Make.NETHERITE).getFirst();
        check(Forging.make(player, work), "it cannot be bettered");
        var made = bag.items.stream().filter(stack -> stack.is(Arsenal.item(Kind.GREATSWORD, Make.NETHERITE))).findFirst().orElseThrow();
        check(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(sharp, made) == 4 && made.getDamageValue() == 100, "it forgets what was on it");
        check(made.getMaxDamage() >= made.getItem().getDefaultInstance().getMaxDamage(), "it lasts as little as diamond: " + made.getMaxDamage());
        helper.succeed();
    }

    /** The new ores are in the ground of the world, and turn up in the stone they belong to. */
    @GameTest(template = PLATFORM)
    public static void theOresAreInTheGround(GameTestHelper helper) {
        var level = helper.getLevel();
        var access = level.registryAccess();
        var plains = access.registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        var middle = new BlockPos(4, 4, 4);
        for (var ore : Map.of("ore_silver", Arsenal.DEEPSLATE_SILVER_ORE, "ore_mithril", Arsenal.MITHRIL_ORE).entrySet()) {
            var id = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, ore.getKey());
            check(plains.getGenerationSettings().features().stream().anyMatch(step -> step.stream().anyMatch(feature -> feature.is(id))), "there is no " + id + " under the plains");
            var feature = access.registryOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE).get(id).feature().value();
            var around = BlockPos.betweenClosedStream(middle.offset(-3, -2, -3), middle.offset(3, 3, 3)).map(BlockPos::immutable).toList();
            for (var at : around) helper.setBlock(at, net.minecraft.world.level.block.Blocks.DEEPSLATE);
            for (int i = 0; i < 40; i++) feature.place(level, level.getChunkSource().getGenerator(), level.getRandom(), helper.absolutePos(middle));
            check(around.stream().anyMatch(at -> helper.getBlockState(at).is(ore.getValue().get())), id + " leaves nothing in the deepslate");
            for (var at : around) helper.setBlock(at, net.minecraft.world.level.block.Blocks.AIR);
        }
        helper.succeed();
    }

    /** Each of those with a name is come by somehow, and only in one way. */
    @GameTest(template = PLATFORM)
    public static void everyNamedWeaponIsComeBy(GameTestHelper helper) {
        var ways = new HashMap<String, List<String>>();
        java.util.function.BiConsumer<String, String> way = (what, how) -> ways.computeIfAbsent(what, any -> new ArrayList<>()).add(how);
        for (var ware : RelicSources.WARES) way.accept(ware.item(), "shop");
        RelicSources.DEEDS.forEach((deed, relic) -> {
            check(helper.getLevel().getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, deed)) != null, "there is no deed " + deed);
            way.accept(relic.id(), "deed");
        });
        way.accept(Relic.FAIR_BOW.id(), "festival");
        way.accept(Relic.STAR_KNIVES.id(), "wanderer");
        for (var recipe : helper.getLevel().getRecipeManager().getRecipes()) {
            var id = BuiltInRegistries.ITEM.getKey(recipe.value().getResultItem(helper.getLevel().registryAccess()).getItem());
            if (id.getNamespace().equals(Medievalrpg.MODID)) way.accept(id.getPath(), "recipe");
        }
        for (var entry : read("data/neoforge/loot_modifiers/global_loot_modifiers.json").getAsJsonArray("entries")) {
            var file = read("data/medievalrpg/loot_modifiers/" + entry.getAsString().substring(entry.getAsString().indexOf(':') + 1) + ".json");
            if (file.has("item")) way.accept(ResourceLocation.parse(file.get("item").getAsString()).getPath(), "loot");
        }
        var wrong = new ArrayList<String>();
        for (var relic : Relic.values()) {
            var found = ways.getOrDefault(relic.id(), List.of());
            if (found.size() != 1 && !(found.size() > 1 && found.stream().allMatch("loot"::equals))) wrong.add(relic.id() + ": " + found);
        }
        check(wrong.isEmpty(), "come by in no way or in several: " + wrong);
        helper.succeed();
    }

    /** What a workshop makes of these does not keep the rest short, and it has room to work. */
    @GameTest(template = PLATFORM)
    public static void theShopsCanMakeThem(GameTestHelper helper) {
        var wrong = new ArrayList<String>();
        for (var ware : RelicSources.WARES) for (String role : ware.shops()) {
            var shop = TradeCatalog.DEFAULT.shops().get(role);
            if (shop.sells().stream().noneMatch(offer -> offer.item().getPath().equals(ware.item()))) wrong.add(role + " does not sell " + ware.item());
            var wares = new HashSet<String>();
            RelicSources.WARES.forEach(each -> wares.add(each.item()));
            var own = shop.production().stream().filter(recipe -> recipe.output().item().getPath().equals(ware.item())).findFirst().orElseThrow(() -> new GameTestAssertException(role + " makes no " + ware.item()));
            for (var input : own.inputs()) {
                int most = shop.production().stream().filter(recipe -> !wares.contains(recipe.output().item().getPath())).flatMap(recipe -> recipe.inputs().stream())
                        .filter(other -> other.item().equals(input.item())).mapToInt(TradeCatalog.Stock::count).max().orElse(0);
                if (input.count() > most) wrong.add(role + " asks for " + input.count() + " " + input.item() + " for " + ware.item() + " and used " + most);
            }
            var things = new HashSet<ResourceLocation>();
            shop.sells().forEach(offer -> things.add(offer.item()));
            shop.production().forEach(recipe -> recipe.inputs().forEach(input -> things.add(input.item())));
            var villager = helper.spawnWithNoFreeWill(EntityType.VILLAGER, new BlockPos(2, 2, 2));
            if (things.size() > villager.getInventory().getContainerSize()) wrong.add(role + " handles " + things.size() + " things");
            villager.discard();
        }
        check(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    /** A trade.json that knew the accessories but not the weapons gets only the weapons. */
    @GameTest(template = PLATFORM)
    public static void oldShopsSellWeaponsToo(GameTestHelper helper) {
        var barracks = TradeCatalog.DEFAULT.shops().get("barracks");
        var plain = new TradeCatalog.Shop(55, List.of(), barracks.buys(), List.of(), List.of(), barracks.services());
        var now = new TradeCatalog(TradeCatalog.SCHEMA_VERSION, 2, Map.of("barracks", plain)).withMissingShops().shops().get("barracks");
        var sold = now.sells().stream().map(offer -> offer.item().getPath()).collect(java.util.stream.Collectors.toSet());
        check(now.startingCapital() == 55 && sold.equals(java.util.Set.of("iron_halberd", "iron_heavy_crossbow", "oathkeeper")), "the barracks sell " + sold);
        helper.succeed();
    }

    // ---- what each sort does

    @GameTest(template = PLATFORM)
    public static void lightWeapons(GameTestHelper helper) {
        var player = player(helper, "rpg-light");
        var husk = enemy(helper, EntityType.HUSK, 3, 5);
        var dagger = of(Kind.DAGGER, Make.IRON);
        float front = blow(player, husk, dagger);
        facing(husk, 0);
        float back = blow(player, husk, dagger);
        check(front > 0 && back > front * 1.8, "from behind the dagger does " + back + " and from the front " + front);
        facing(husk, 180);

        var silver = of(Kind.SCIMITAR, Make.SILVER);
        check(husk.getType().is(EntityTypeTags.UNDEAD), "a husk is not dead");
        var spider = enemy(helper, EntityType.CAVE_SPIDER, 4, 5);
        float alive = blow(player, spider, silver), dead = blow(player, husk, silver);
        check(dead > alive * 1.2, "silver does " + dead + " to the dead and " + alive + " to the living");
        check(spider.hasEffect(Arsenal.BLEEDING), "the scimitar leaves no wound");

        spider.getAttribute(Attributes.ARMOR).setBaseValue(20);
        float sword = blow(player, spider, new ItemStack(Items.IRON_SWORD)), rapier = blow(player, spider, of(Kind.RAPIER, Make.IRON));
        float strength = 1 + 2 + 2; // The hand, the rapier and the iron.
        check(rapier / strength > sword / 6 * 1.2, "the rapier does " + rapier + " to armour and the sword " + sword);
        end(helper, player, husk, spider);
    }

    @GameTest(template = PLATFORM)
    public static void heavyWeapons(GameTestHelper helper) {
        var player = player(helper, "rpg-heavy");
        var husk = enemy(helper, EntityType.HUSK, 3, 5);
        double armour = husk.getAttributeValue(Attributes.ARMOR);
        blow(player, husk, of(Kind.BATTLEAXE, Make.IRON));
        check(husk.hasEffect(Arsenal.CRACKED) && husk.getAttributeValue(Attributes.ARMOR) < armour, "the armour does not crack");
        blow(player, husk, of(Kind.WARHAMMER, Make.IRON));
        check(husk.hasEffect(Arsenal.STUNNED), "the hammer does not stun");
        float health = player.getHealth();
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().mobAttack(husk), 4);
        check(player.getHealth() == health, "a stunned enemy hits");
        husk.removeAllEffects();
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().mobAttack(husk), 4);
        check(player.getHealth() < health, "no enemy hits at all");

        // With something in the other hand they are only heavy.
        husk.removeAllEffects();
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        blow(player, husk, of(Kind.BATTLEAXE, Make.STEEL));
        check(!husk.hasEffect(Arsenal.CRACKED), "one hand is enough for a battleaxe");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        end(helper, player, husk);
    }

    /** Whom the blow of a weapon reaches: one ahead, one beside that one, one behind it and one over it. */
    @GameTest(template = PLATFORM, batch = "blows", timeoutTicks = 400)
    public static void eachWeaponReachesInItsWay(GameTestHelper helper) {
        var player = player(helper, "rpg-blows");
        var ahead = enemy(helper, EntityType.HUSK, 3, 5);
        var beside = enemy(helper, EntityType.HUSK, 4, 5);
        var behind = enemy(helper, EntityType.HUSK, 3, 6);
        var over = enemy(helper, EntityType.HUSK, 3, 5);
        var calm = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(2, 2, 5));
        over.setNoGravity(true);
        over.setPos(ahead.position().add(0, 2.6, 0));
        var all = List.of(ahead, beside, behind, over);
        var places = all.stream().map(LivingEntity::position).toList();
        for (var each : all) each.setNoAi(true);
        var way = new java.util.LinkedHashMap<ItemStack, String>();
        way.put(new ItemStack(Items.IRON_SWORD), "beside");
        way.put(new ItemStack(Items.IRON_AXE), "over");
        way.put(new ItemStack(Items.TRIDENT), "behind");
        for (var kind : Kind.values()) if (kind.melee() && kind != Kind.SCIMITAR) way.put(of(kind, kind == Kind.QUARTERSTAFF ? Make.WOOD : Make.IRON), switch (kind) {
            case BATTLEAXE, WARHAMMER, HALBERD -> "over";
            case SPEAR, RAPIER -> "behind";
            default -> "beside";
        });
        // The last, because they go on bleeding.
        way.put(of(Kind.SCIMITAR, Make.IRON), "beside");
        int at = 5;
        for (var entry : way.entrySet()) {
            var weapon = entry.getKey();
            float[] cow = {calm.getHealth()};
            helper.runAfterDelay(at, () -> {
                hold(player, weapon);
                TestPlayers.moveTo(helper, player, 3, 2, 3);
                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, ahead.getEyePosition());
                rested(player);
                for (int i = 0; i < all.size(); i++) {
                    all.get(i).setHealth(1_000);
                    all.get(i).invulnerableTime = 0;
                    // The blow before this one pushed them.
                    all.get(i).setPos(places.get(i));
                }
                check(Strikes.begin(player, 0), weapon + " does not strike");
                check(ahead.getHealth() == 1_000, weapon + " hurts before it lands");
                check(!Strikes.begin(player, 1), weapon + " strikes twice at once");
            });
            helper.runAfterDelay(at + 12, () -> {
                float whole = 1_000 - ahead.getHealth(), aside = 1_000 - beside.getHealth(), far = 1_000 - behind.getHealth(), high = 1_000 - over.getHealth();
                String said = weapon + " does " + whole + ", beside " + aside + ", behind " + far + " and over " + high;
                check(whole > 0 && calm.getHealth() == cow[0], said);
                float its = switch (entry.getValue()) {
                    case "beside" -> aside;
                    case "over" -> high;
                    default -> far;
                };
                check(its > 0 && its < whole, said);
                if (!entry.getValue().equals("beside")) check(aside == 0, said);
                if (!entry.getValue().equals("over")) check(high == 0, said);
            });
            at += 16;
        }
        helper.runAfterDelay(at, () -> {
            calm.discard();
            end(helper, player, ahead, beside, behind, over);
        });
    }

    /** To fall on somebody does no more than to strike them standing. */
    @GameTest(template = PLATFORM)
    public static void jumpingIsNoCriticalBlow(GameTestHelper helper) {
        var player = player(helper, "rpg-jumper");
        var husk = enemy(helper, EntityType.HUSK, 3, 5);
        var sword = new ItemStack(Items.IRON_SWORD);
        player.setOnGround(true);
        float standing = blow(player, husk, sword);
        player.setOnGround(false);
        player.fallDistance = 1;
        float falling = blow(player, husk, sword);
        check(standing > 0 && Math.abs(falling - standing) < .01, "falling it does " + falling + " and standing " + standing);
        end(helper, player, husk);
    }

    @GameTest(template = PLATFORM)
    public static void weaponsOfPole(GameTestHelper helper) {
        var player = player(helper, "rpg-pole");
        var husk = enemy(helper, EntityType.HUSK, 3, 5);
        double reach = player.entityInteractionRange();
        var horse = helper.spawnWithNoFreeWill(EntityType.HORSE, new BlockPos(4, 2, 5));
        float standing = blow(player, husk, of(Kind.SPEAR, Make.IRON));
        check(player.entityInteractionRange() == reach + 1.5, "the spear reaches " + player.entityInteractionRange());
        husk.startRiding(horse, true);
        float riding = blow(player, husk, player.getMainHandItem());
        check(riding > standing * 1.2, "against a rider the spear does " + riding + " and " + standing + " on foot");
        blow(player, husk, of(Kind.HALBERD, Make.IRON));
        check(!husk.isPassenger(), "the halberd leaves the rider up");
        horse.discard();

        player.setItemInHand(InteractionHand.MAIN_HAND, of(Kind.QUARTERSTAFF, Make.WOOD));
        husk.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 2, 5.5)));
        facing(player, 0);
        player.startUsingItem(InteractionHand.MAIN_HAND);
        float health = player.getHealth();
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().mobAttack(husk), 10);
        float stopped = health - player.getHealth();
        check(stopped > 0 && stopped < 6, "behind the staff the blow does " + stopped);
        end(helper, player, husk);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void weaponsThatFly(GameTestHelper helper) {
        var player = player(helper, "rpg-thrower");
        var husk = enemy(helper, EntityType.HUSK, 3, 6);
        player.setItemInHand(InteractionHand.MAIN_HAND, of(Kind.THROWING_KNIFE, Make.IRON).copyWithCount(5));
        var target = husk.getBoundingBox().getCenter();
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target);
        var stack = player.getMainHandItem();
        stack.use(player.level(), player, InteractionHand.MAIN_HAND);
        if (player.isUsingItem()) {
            stack.releaseUsing(player.level(), player, stack.getUseDuration(player) - 30);
            player.stopUsingItem();
        }
        helper.runAfterDelay(20, () -> {
            check(player.getMainHandItem().getCount() == 4, "there are " + player.getMainHandItem().getCount() + " knives in the hand");
            check(husk.getHealth() < 1_000, "the knife hurts nobody");
            end(helper, player, husk);
        });
    }

    // ---- those with a name

    @GameTest(template = PLATFORM)
    public static void namedWeaponsDoWhatTheySay(GameTestHelper helper) {
        var player = player(helper, "rpg-named");
        var husk = enemy(helper, EntityType.HUSK, 3, 5);
        blow(player, husk, of(Relic.HELLBRAND));
        check(husk.getRemainingFireTicks() > 0, "hellbrand does not burn");
        var spider = enemy(helper, EntityType.SPIDER, 4, 5);
        blow(player, spider, of(Relic.FANG_SPEAR));
        check(player.hasEffect(MobEffects.MOVEMENT_SPEED), "the fang gives no speed");
        for (int i = 0; i < 4; i++) blow(player, spider, of(Relic.GLACIER));
        check(spider.hasEffect(Arsenal.STUNNED) && spider.isFullyFrozen(), "the fourth blow of the glacier does not freeze");
        player.setHealth(6);
        blow(player, spider, of(Relic.BLOOD_OATH));
        check(player.getHealth() > 6, "the oath gives nothing back");
        float weak = blow(player, spider, of(Relic.SKULLSPLITTER));
        player.setHealth(player.getMaxHealth());
        spider.removeEffect(Arsenal.CRACKED);
        float whole = blow(player, spider, of(Relic.SKULLSPLITTER));
        check(weak > whole * 1.3, "wounded, the axe does " + weak + " and whole " + whole);
        spider.setHealth(150);
        blow(player, spider, of(Relic.GALLOWS_AXE));
        check(!spider.isAlive(), "the gallows spare one with " + spider.getHealth());

        player.setItemInHand(InteractionHand.MAIN_HAND, of(Relic.THORN_STAFF));
        float before = husk.getHealth();
        husk.invulnerableTime = 0;
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().mobAttack(husk), 2);
        check(husk.getHealth() < before, "the thorns prick nobody");
        end(helper, player, husk, spider);
    }

    @GameTest(template = PLATFORM)
    public static void thePupilLearns(GameTestHelper helper) {
        var player = player(helper, "rpg-pupil");
        var pupil = of(Relic.PUPIL);
        pupil.set(Arsenal.KILLS.get(), RelicPowers.LESSON - 1);
        var husk = enemy(helper, EntityType.HUSK, 3, 5);
        float first = blow(player, husk, pupil);
        husk.setHealth(1);
        blow(player, husk, pupil);
        check(!husk.isAlive() && RelicPowers.learned(player.getMainHandItem()) == 1, "it has brought down " + pupil.get(Arsenal.KILLS.get()));
        var other = enemy(helper, EntityType.HUSK, 3, 5);
        float then = blow(player, other, player.getMainHandItem());
        check(then > first, "it knows " + RelicPowers.learned(pupil) + " and hits " + then + " after " + first);
        pupil.set(Arsenal.KILLS.get(), RelicPowers.LESSON * RelicPowers.LESSONS);
        RelicPowers.killed(player, Relic.PUPIL, other, pupil);
        check(RelicPowers.learned(pupil) == RelicPowers.LESSONS, "it learns for ever");
        end(helper, player, husk, other);
    }

    @GameTest(template = PLATFORM)
    public static void deedsGiveTheirWeaponOnce(GameTestHelper helper) {
        var player = player(helper, "rpg-deeds");
        var advancement = player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "slay_dragon"));
        for (int i = 0; i < 2; i++) {
            for (String each : advancement.value().criteria().keySet()) player.getAdvancements().award(advancement, each);
            RelicSources.remember(player);
            for (String each : advancement.value().criteria().keySet()) player.getAdvancements().revoke(advancement, each);
        }
        int swords = player.getInventory().countItem(Arsenal.item(Relic.DRAGONBANE));
        check(swords == 1, "a dragon slain twice gives " + swords);
        end(helper, player);
    }

    /** Nothing of these breaks: at the end of its uses it waits for a smith. */
    @GameTest(template = PLATFORM)
    public static void noWeaponBreaks(GameTestHelper helper) {
        var player = player(helper, "rpg-worn");
        var husk = enemy(helper, EntityType.HUSK, 3, 5);
        var wrong = new ArrayList<String>();
        for (var kind : Kind.values()) {
            var stack = of(kind, Make.IRON);
            if (!stack.isDamageableItem()) continue;
            stack.setDamageValue(stack.getMaxDamage() - 1);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            stack.hurtAndBreak(3, player, EquipmentSlot.MAINHAND);
            if (player.getMainHandItem().isEmpty()) wrong.add(kind.id());
        }
        check(wrong.isEmpty(), "they break: " + wrong);
        end(helper, player, husk);
    }
}
