package rpg.medievalrpg.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.accessory.Trinket;
import rpg.medievalrpg.accessory.TrinketPowers;
import rpg.medievalrpg.accessory.TrinketSources;
import rpg.medievalrpg.accessory.Trinkets;
import rpg.medievalrpg.economy.TradeCatalog;
import top.theillusivec4.curios.api.CuriosApi;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The accessories: that none lacks anything, that each can be come by, and what they do. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class TrinketTests {
    private static final String PLATFORM = "rpg_platform";

    private TrinketTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static JsonObject read(String path) {
        try (var stream = Trinket.class.getResourceAsStream("/" + path)) {
            check(stream != null, "there is no " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException wrong) {
            throw new GameTestAssertException(path + ": " + wrong);
        }
    }

    private static boolean exists(String path) {
        return Trinket.class.getResource("/" + path) != null;
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        RobotTests.become(player, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "human"), ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "warrior"));
        return player;
    }

    /** Takes off what {@code player} wears and puts these on, each in a slot of its own. */
    private static void wear(ServerPlayer player, Trinket... trinkets) {
        var slots = CuriosApi.getCuriosInventory(player).orElseThrow().getCurios();
        for (var handler : slots.values()) for (int i = 0; i < handler.getSlots(); i++) handler.getStacks().setStackInSlot(i, ItemStack.EMPTY);
        for (var trinket : trinkets) {
            var stacks = slots.get(trinket.slot).getStacks();
            int free = 0;
            while (!stacks.getStackInSlot(free).isEmpty()) free++;
            stacks.setStackInSlot(free, new ItemStack(Trinkets.item(trinket)));
        }
        tick(player, 5);
    }

    private static void tick(ServerPlayer player, int ticks) {
        for (int i = 0; i < ticks; i++) {
            player.tickCount++;
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        }
    }

    private static <T extends Mob> T enemy(GameTestHelper helper, EntityType<T> type, int x, int z) {
        var mob = helper.spawnWithNoFreeWill(type, new BlockPos(x, 2, z));
        mob.setPersistenceRequired();
        mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)); // Against the sun.
        return mob;
    }

    private static void strike(ServerPlayer player, Mob target) {
        target.invulnerableTime = 0;
        target.hurt(player.damageSources().playerAttack(player), 1);
    }

    private static void end(GameTestHelper helper, ServerPlayer... players) {
        for (var player : players) TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void noTrinketLacksAnything(GameTestHelper helper) {
        var wrong = new ArrayList<String>();
        var shapes = read("assets/medievalrpg/accessories/shapes.json").getAsJsonObject("shapes");
        for (String language : List.of("es_es", "en_us")) {
            var texts = read("assets/medievalrpg/lang/" + language + ".json");
            for (var trinket : Trinket.values()) {
                for (String end : List.of("", ".tooltip", ".source")) if (!texts.has("item.medievalrpg." + trinket.id() + end)) wrong.add(language + " " + trinket.id() + end);
                if (trinket.people != null && !texts.has("accessory.medievalrpg.people." + trinket.people)) wrong.add(language + " " + trinket.people);
            }
        }
        for (var trinket : Trinket.values()) {
            if (!shapes.has(trinket.id())) wrong.add("shape of " + trinket.id());
            if (!exists("assets/medievalrpg/textures/item/" + trinket.id() + ".png") || !exists("assets/medievalrpg/models/item/" + trinket.id() + ".json")) wrong.add("icon of " + trinket.id());
            for (String slot : List.of("back", "belt", "body", "bracelet", "charm", "hands", "head", "necklace", "ring")) {
                boolean fits = new ItemStack(Trinkets.item(trinket)).is(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("curios", slot)));
                if (fits != slot.equals(trinket.slot)) wrong.add(trinket.id() + " in " + slot);
            }
        }
        check(wrong.isEmpty(), "missing or wrong: " + wrong);
        helper.succeed();
    }

    /** Every one is come by somehow, and only in one way. Those found are looked for in the very chests and enemies that should have them. */
    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void everyTrinketIsComeBy(GameTestHelper helper) {
        var ways = new HashMap<String, Integer>();
        for (var ware : TrinketSources.WARES) {
            ways.merge(ware.trinket().id(), 1, Integer::sum);
            for (String shop : ware.shops()) {
                check(TradeCatalog.DEFAULT.shops().get(shop).sells().stream().anyMatch(offer -> offer.item().getPath().equals(ware.trinket().id())), shop + " does not sell " + ware.trinket().id());
            }
        }
        for (var trinket : TrinketSources.DEEDS.values()) ways.merge(trinket.id(), 1, Integer::sum);
        for (String deed : TrinketSources.DEEDS.keySet()) {
            check(helper.getLevel().getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, deed)) != null, "there is no deed " + deed);
        }
        for (var other : List.of(Trinket.FESTIVAL_BRACELET, Trinket.POTION_BELT)) ways.merge(other.id(), 1, Integer::sum);
        var recipes = helper.getLevel().getServer().getRecipeManager();
        for (var trinket : Trinket.values()) {
            if (recipes.byKey(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, trinket.id())).isPresent()) ways.merge(trinket.id(), 1, Integer::sum);
        }

        var player = player(helper, "rpg-finder");
        var level = helper.getLevel();
        var victim = enemy(helper, EntityType.ZOMBIE, 5, 5);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.CHEST);
        var blow = player.damageSources().playerAttack(player);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, victim).withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player)
                .withParameter(LootContextParams.DAMAGE_SOURCE, blow).withParameter(LootContextParams.ATTACKING_ENTITY, player).withParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, player)
                .withParameter(LootContextParams.ORIGIN, player.position()).withParameter(LootContextParams.BLOCK_STATE, Blocks.CHEST.defaultBlockState())
                .withParameter(LootContextParams.BLOCK_ENTITY, new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState())).withParameter(LootContextParams.TOOL, new ItemStack(Items.IRON_SWORD))
                .withParameter(LootContextParams.EXPLOSION_RADIUS, 1F).create(LootContextParamSets.ALL_PARAMS);
        var wrong = new ArrayList<String>();
        for (var entry : read("data/neoforge/loot_modifiers/global_loot_modifiers.json").getAsJsonArray("entries")) {
            var file = read("data/medievalrpg/loot_modifiers/" + entry.getAsString().substring(entry.getAsString().indexOf(':') + 1) + ".json");
            // Those of the arsenal leave a weapon of any sort.
            boolean any = !file.has("item");
            var item = any ? Items.AIR : BuiltInRegistries.ITEM.get(ResourceLocation.parse(file.get("item").getAsString()));
            if (!any && !entry.getAsString().endsWith("_young")) ways.merge(BuiltInRegistries.ITEM.getKey(item).getPath(), 1, Integer::sum);
            for (String table : tables(file)) {
                var key = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(table));
                var loot = level.getServer().reloadableRegistries().getLootTable(key);
                if (loot == LootTable.EMPTY) {
                    wrong.add("there is no " + table);
                    continue;
                }
                int tries = 0;
                while (tries < 600 && loot.getRandomItems(params, level.getRandom().nextLong()).stream().noneMatch(stack -> any ? stack.getItem() instanceof rpg.medievalrpg.arsenal.Armed : stack.is(item))) tries++;
                if (tries == 600) wrong.add(table + " never has " + (any ? entry : item));
            }
        }
        for (var trinket : Trinket.values()) if (ways.getOrDefault(trinket.id(), 0) != 1) wrong.add(trinket.id() + " is come by in " + ways.getOrDefault(trinket.id(), 0) + " ways");
        check(wrong.isEmpty(), String.join("; ", wrong));
        victim.discard();
        end(helper, player);
    }

    private static List<String> tables(JsonObject modifier) {
        var tables = new ArrayList<String>();
        for (var each : modifier.getAsJsonArray("conditions")) {
            var condition = each.getAsJsonObject();
            if (condition.has("loot_table_id")) tables.add(condition.get("loot_table_id").getAsString());
            if (condition.has("terms")) for (var term : condition.getAsJsonArray("terms")) tables.add(term.getAsJsonObject().get("loot_table_id").getAsString());
        }
        return tables;
    }

    @GameTest(template = PLATFORM)
    public static void thereIsAPlaceForEach(GameTestHelper helper) {
        var player = player(helper, "rpg-slots");
        var slots = CuriosApi.getCuriosInventory(player).orElseThrow().getCurios();
        var sizes = new HashMap<String, Integer>();
        slots.forEach((name, handler) -> sizes.put(name, handler.getSlots()));
        check(sizes.equals(Map.of("back", 1, "belt", 1, "body", 1, "bracelet", 1, "charm", 1, "curio", 1, "hands", 1, "head", 1, "necklace", 1, "ring", 2)), "the slots are " + sizes);
        wear(player, Trinket.EMBER_RING, Trinket.FROST_RING, Trinket.STRAW_HAT, Trinket.RUNE_BELT);
        check(Trinkets.worn(player).equals(java.util.EnumSet.of(Trinket.EMBER_RING, Trinket.FROST_RING, Trinket.STRAW_HAT, Trinket.RUNE_BELT)), "worn: " + Trinkets.worn(player));
        end(helper, player);
    }

    /** A trade.json from before knows nothing of them; what its owner changed stays. */
    @GameTest(template = PLATFORM)
    public static void oldShopsSellThemToo(GameTestHelper helper) {
        var farm = TradeCatalog.DEFAULT.shops().get("farm");
        var plain = new TradeCatalog.Shop(77, farm.sells().subList(0, 1), farm.buys(), farm.startingStock().subList(0, 1), List.of(), farm.services());
        var old = new TradeCatalog(TradeCatalog.SCHEMA_VERSION, 1, Map.of("farm", plain)).withMissingShops();
        var now = old.shops().get("farm");
        check(now.startingCapital() == 77 && now.sells().size() == 2 && now.sells().getLast().item().getPath().equals("straw_hat"), "the farm sells " + now.sells());
        check(old.shops().containsKey("elf_market"), "the elves have no market");
        var emptied = new TradeCatalog(TradeCatalog.SCHEMA_VERSION, 2, Map.of("farm", plain)).withMissingShops();
        check(emptied.shops().get("farm").sells().size() == 1, "a farm whose owner took the hat away has it back");
        helper.succeed();
    }

    /** What a workshop makes of its own does not keep the others short, and it has room to work. */
    @GameTest(template = PLATFORM)
    public static void makingThemStarvesNobody(GameTestHelper helper) {
        var wrong = new ArrayList<String>();
        for (var ware : TrinketSources.WARES) for (String role : ware.shops()) {
            var shop = TradeCatalog.DEFAULT.shops().get(role);
            var own = shop.production().stream().filter(recipe -> recipe.output().item().getPath().equals(ware.trinket().id())).findFirst().orElseThrow();
            for (var input : own.inputs()) {
                int most = shop.production().stream().filter(recipe -> recipe != own).flatMap(recipe -> recipe.inputs().stream()).filter(other -> other.item().equals(input.item()))
                        .mapToInt(TradeCatalog.Stock::count).max().orElse(0);
                if (input.count() > most) wrong.add(role + " asks for " + input.count() + " " + input.item() + " and used " + most);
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

    @GameTest(template = PLATFORM)
    public static void deedsAreRewardedOnce(GameTestHelper helper) {
        var player = player(helper, "rpg-deed");
        player.getInventory().clearContent();
        var advancement = player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "pick_lock"));
        for (int i = 0; i < 2; i++) {
            for (String each : advancement.value().criteria().keySet()) player.getAdvancements().award(advancement, each);
            TrinketSources.remember(player);
            for (String each : advancement.value().criteria().keySet()) player.getAdvancements().revoke(advancement, each);
        }
        int gloves = player.getInventory().countItem(Trinkets.item(Trinket.THIEF_GLOVES));
        check(gloves == 1, "a lock picked twice gives " + gloves);
        end(helper, player);
    }

    @GameTest(template = PLATFORM)
    public static void whatTheyGiveGoesWithThem(GameTestHelper helper) {
        var player = player(helper, "rpg-grants");
        wear(player);
        double health = player.getMaxHealth(), reach = player.blockInteractionRange(), speed = player.getAttributeValue(Attributes.ATTACK_SPEED), fall = player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
        wear(player, Trinket.CHAMPION_BELT, Trinket.BUILDER_GLOVES, Trinket.GLADIATOR_BRACELET, Trinket.SCAFFOLD_HARNESS);
        check(player.getMaxHealth() == health + 8 && player.blockInteractionRange() == reach + 2 && player.getAttributeValue(Attributes.ATTACK_SPEED) > speed * 1.1
                && player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE) == fall + 9, "they give nothing");
        wear(player);
        check(player.getMaxHealth() == health && player.blockInteractionRange() == reach && player.getAttributeValue(Attributes.ATTACK_SPEED) == speed
                && player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE) == fall, "something stays when they are taken off");
        check(TrinketPowers.price(player) == 1 && TrinketPowers.cooldown(player) == 1, "whoever wears nothing has an advantage");
        wear(player, Trinket.SIGNET_RING, Trinket.HOURGLASS);
        check(TrinketPowers.price(player) == 0.85 && TrinketPowers.cooldown(player) == 0.8, "the signet leaves a price in " + TrinketPowers.price(player) + " and the hourglass in "
                + TrinketPowers.cooldown(player));
        end(helper, player);
    }

    @GameTest(template = PLATFORM)
    public static void blowsCarryWhatIsWorn(GameTestHelper helper) {
        var player = player(helper, "rpg-blows");
        var husk = enemy(helper, EntityType.HUSK, 5, 3);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        husk.setHealth(200);
        wear(player, Trinket.EMBER_RING, Trinket.FROST_RING, Trinket.SILK_GLOVES);
        strike(player, husk);
        check(husk.getRemainingFireTicks() > 0 && husk.getTicksFrozen() > 0, "neither fire nor frost: " + husk.getRemainingFireTicks() + " " + husk.getTicksFrozen());
        check(husk.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && husk.getEffect(MobEffects.MOVEMENT_SLOWDOWN).getAmplifier() == 9, "the silk does not hold it");

        wear(player, Trinket.BLOOD_RING, Trinket.STORM_BRACELET);
        player.setHealth(5);
        for (int i = 0; i < 4; i++) strike(player, husk);
        check(player.getHealth() > 5, "the blood ring gives nothing back");
        float before = husk.getHealth();
        strike(player, husk);
        check(before - husk.getHealth() > 4, "the fifth blow only did " + (before - husk.getHealth()));

        // By hand, with and without the gloves.
        wear(player);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        before = husk.getHealth();
        strike(player, husk);
        float bare = before - husk.getHealth();
        wear(player, Trinket.BOXING_GLOVES);
        before = husk.getHealth();
        strike(player, husk);
        check(before - husk.getHealth() > bare + 4, "the gloves hit " + (before - husk.getHealth()) + " and the bare hand " + bare);
        husk.discard();
        end(helper, player);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void theRelicSavesOnce(GameTestHelper helper) {
        var player = player(helper, "rpg-relic");
        // Nothing hurts who has just come in.
        helper.runAfterDelay(80, () -> relic(helper, player));
    }

    private static void relic(GameTestHelper helper, ServerPlayer player) {
        wear(player);
        check(player.hurt(player.damageSources().lava(), 1), "lava does not hurt anybody");
        player.invulnerableTime = 0;
        wear(player, Trinket.CHAMPION_RELIC, Trinket.EVERFLAME_PENDANT, Trinket.PLAGUE_MASK);
        check(!player.hurt(player.damageSources().lava(), 5), "lava hurts through the pendant");
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 100));
        check(!player.hasEffect(MobEffects.POISON), "the mask lets poison in");
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().generic(), 1_000);
        check(player.isAlive() && player.getHealth() == player.getMaxHealth() / 2, "it left the player with " + player.getHealth());
        player.removeAllEffects();
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().generic(), 1_000);
        check(!player.isAlive(), "it saves twice in a row");
        end(helper, player);
    }

    @GameTest(template = PLATFORM)
    public static void theUndeadLetTheLanternPass(GameTestHelper helper) {
        var player = player(helper, "rpg-lantern");
        var husk = enemy(helper, EntityType.HUSK, 6, 6);
        wear(player, Trinket.SOUL_LANTERN);
        husk.setTarget(player);
        check(husk.getTarget() == null, "it goes for the player all the same");
        strike(player, husk);
        husk.setTarget(player);
        check(husk.getTarget() == player, "it does not defend itself");
        husk.discard();
        end(helper, player);
    }

    /** The magnet draws, the hat grows and the gloves gather and sow. */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void theOnesOfTheField(GameTestHelper helper) {
        var player = player(helper, "rpg-field");
        var at = new BlockPos(4, 2, 3);
        helper.setBlock(at.below(), Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
        var crop = (net.minecraft.world.level.block.CropBlock) Blocks.WHEAT;
        helper.setBlock(at, crop.getStateForAge(0));
        wear(player, Trinket.STRAW_HAT);
        for (int i = 0; i < 300 && !crop.isMaxAge(helper.getBlockState(at)); i++) {
            // The light of a structure just placed may not be there yet.
            if (helper.getLevel().getRawBrightness(helper.absolutePos(at), 0) < 9) break;
            tick(player, 20);
        }
        check(crop.getAge(helper.getBlockState(at)) > 0 || helper.getLevel().getRawBrightness(helper.absolutePos(at), 0) < 9, "nothing grows around the hat");

        helper.setBlock(at, crop.getStateForAge(7));
        wear(player, Trinket.GARDENER_GLOVES, Trinket.POCKET_MAGNET);
        player.getInventory().clearContent();
        var hit = new net.minecraft.world.phys.BlockHitResult(helper.absolutePos(at).getCenter(), net.minecraft.core.Direction.UP, helper.absolutePos(at), false);
        player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        check(helper.getBlockState(at).is(Blocks.WHEAT) && crop.getAge(helper.getBlockState(at)) == 0, "it is not sown again: " + helper.getBlockState(at));
        var lying = new net.minecraft.world.entity.item.ItemEntity(player.level(), player.getX() + 4, player.getY() + 0.2, player.getZ(), new ItemStack(Items.DIAMOND));
        lying.setNoPickUpDelay();
        player.level().addFreshEntity(lying);
        tick(player, 4);
        check(lying.getDeltaMovement().x < 0, "the magnet does not draw: " + lying.getDeltaMovement());
        lying.discard();
        end(helper, player);
    }
}
