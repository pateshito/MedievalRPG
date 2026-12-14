package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.accessory.Accessories;
import rpg.medievalrpg.economy.TradeCatalog;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.inventory.BackAccessorySlot;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModComponents;
import rpg.medievalrpg.registry.ModItems;

import java.util.Optional;
import java.util.UUID;

/** Goods that only village merchants make: no recipe, produced from inputs, and their effects. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class ExclusiveGoodsTests {
    private static final String PLATFORM = "rpg_platform";
    private static final String[] EXCLUSIVE = {"whetstone", "repair_kit", "improved_wheat_seeds", "field_ration",
            "travelers_cloak", "hearty_stew", "honey_mead", "scroll_of_rebirth", "coin_pouch"};

    private ExclusiveGoodsTests() {}

    @GameTest(template = PLATFORM)
    public static void exclusiveGoodsHaveNoRecipeAndAreSold(GameTestHelper helper) {
        var recipes = helper.getLevel().getServer().getRecipeManager().getRecipes();
        var access = helper.getLevel().registryAccess();
        check(TradeCatalog.DEFAULT.validateItems().isSuccess(), "the default catalog is invalid");
        for (var name : EXCLUSIVE) {
            var item = ModItems.item(name);
            check(item != Items.AIR, name + " is not registered");
            boolean craftable = recipes.stream().anyMatch(recipe -> recipe.value().getResultItem(access).is(item));
            check(!craftable, name + " has a recipe");
            boolean sold = TradeCatalog.DEFAULT.shops().values().stream().anyMatch(shop -> shop.sells().stream()
                    .anyMatch(offer -> offer.item().equals(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name))));
            check(sold, name + " is not sold by any merchant");
        }
        var guild = TradeCatalog.DEFAULT.shops().get("guild").sells().getFirst();
        check(guild.price() == 1_000, "the guild should sell the scroll for 10 silver");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void guildAndInnProduceFromInputs(GameTestHelper helper) {
        var guild = resident(helper, "guild", new BlockPos(3, 2, 3));
        var scroll = ModItems.item("scroll_of_rebirth");
        guild.villager.getInventory().addItem(new ItemStack(Items.PAPER, 3));
        guild.villager.getInventory().addItem(new ItemStack(Items.LAPIS_LAZULI, 1));
        check(!NpcWork.produce(helper.getLevel(), guild.resident, guild.villager), "a scroll was written without enough lapis");
        guild.villager.getInventory().addItem(new ItemStack(Items.LAPIS_LAZULI, 1));
        check(NpcWork.produce(helper.getLevel(), guild.resident, guild.villager), "the guild master did not write a scroll");
        check(guild.villager.getInventory().countItem(scroll) == 1
                && guild.villager.getInventory().countItem(Items.PAPER) == 0, "the scroll inputs were not consumed");

        var inn = resident(helper, "inn", new BlockPos(6, 2, 6));
        var stew = ModItems.item("hearty_stew");
        var inventory = inn.villager.getInventory();
        inventory.addItem(new ItemStack(Items.BOWL, 2));
        inventory.addItem(new ItemStack(Items.POTATO, 4));
        inventory.addItem(new ItemStack(Items.CARROT, 2));
        check(NpcWork.produce(helper.getLevel(), inn.resident, inn.villager), "the innkeeper did not cook");
        check(!NpcWork.produce(helper.getLevel(), inn.resident, inn.villager), "the innkeeper ignored the cooldown");
        check(inventory.countItem(stew) == 1 && inventory.countItem(Items.BOWL) == 1, "the stew was not cooked from its inputs");
        guild.villager.discard();
        inn.villager.discard();
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smithGoodsSharpenAndRepair(GameTestHelper helper) {
        var player = player(helper, "rpg-smith-goods");
        var menu = player.inventoryMenu;
        var sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(200);
        player.getInventory().setItem(0, sword);
        var weaponSlot = menu.getSlot(InventoryMenu.USE_ROW_SLOT_START);

        var kit = new ItemStack(ModItems.item("repair_kit"), 2);
        check(kit.getItem().overrideStackedOnOther(kit, weaponSlot, ClickAction.SECONDARY, player), "the kit was not applied");
        int expected = 200 - sword.getMaxDamage() / 4;
        check(player.getInventory().getItem(0).getDamageValue() == expected,
                "the kit repaired to " + player.getInventory().getItem(0).getDamageValue() + ", expected " + expected);
        check(kit.getCount() == 1, "the kit was not consumed");

        var whetstone = new ItemStack(ModItems.item("whetstone"));
        check(whetstone.getItem().overrideStackedOnOther(whetstone, weaponSlot, ClickAction.SECONDARY, player),
                "the whetstone was not applied");
        check(whetstone.isEmpty(), "the whetstone was not consumed");
        var until = player.getInventory().getItem(0).get(ModComponents.SHARPENED_UNTIL.get());
        check(until != null && until > helper.getLevel().getGameTime(), "the sword was not sharpened");

        player.getInventory().selected = 0;
        var sharp = damageDealt(helper, player, new BlockPos(2, 2, 2));
        player.getInventory().getItem(0).remove(ModComponents.SHARPENED_UNTIL.get());
        var plain = damageDealt(helper, player, new BlockPos(6, 2, 6));
        check(sharp - plain > 1.0F, "a sharpened hit did " + sharp + " against " + plain + " unsharpened");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void farmGoodsHealAndPlant(GameTestHelper helper) {
        var player = player(helper, "rpg-farm-goods");
        player.setHealth(4.0F);
        var ration = new ItemStack(ModItems.item("field_ration"));
        ration.finishUsingItem(helper.getLevel(), player);
        check(player.getHealth() >= 10.0F, "the ration healed only to " + player.getHealth());
        var seeds = ModItems.improvedWheatSeeds();
        check(seeds instanceof net.minecraft.world.item.ItemNameBlockItem block
                        && block.getBlock() instanceof rpg.medievalrpg.block.ImprovedWheatBlock,
                "improved seeds do not plant the improved crop");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void cloakWornInBackSlotGivesSpeed(GameTestHelper helper) {
        var player = player(helper, "rpg-cloak");
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        double base = speed.getValue();
        var slot = player.inventoryMenu.slots.stream().filter(BackAccessorySlot.class::isInstance).findFirst().orElse(null);
        check(slot != null, "the inventory has no back slot");
        check(!slot.mayPlace(new ItemStack(Items.IRON_SWORD)), "the back slot accepted a sword");

        player.getInventory().setItem(9, new ItemStack(ModItems.travelersCloak()));
        player.inventoryMenu.quickMoveStack(player, InventoryMenu.INV_SLOT_START);
        check(player.getData(ModAttachments.EQUIPPED_BACK).is(ModItems.travelersCloak()), "shift-click did not equip the cloak");
        check(player.getInventory().getItem(9).isEmpty(), "the cloak stayed in the inventory");
        Accessories.onPlayerTick(new PlayerTickEvent.Post(player));
        check(speed.getValue() > base * 1.09, "the cloak did not raise speed: " + speed.getValue() + " from " + base);

        player.inventoryMenu.quickMoveStack(player, player.inventoryMenu.slots.indexOf(slot));
        check(player.getData(ModAttachments.EQUIPPED_BACK).isEmpty(), "the cloak was not taken off");
        Accessories.onPlayerTick(new PlayerTickEvent.Post(player));
        check(Math.abs(speed.getValue() - base) < 1.0E-6, "the speed bonus outlived the cloak");
        TestPlayers.leave(player);
        helper.succeed();
    }

    private static float damageDealt(GameTestHelper helper, ServerPlayer player, BlockPos pos) {
        var target = helper.spawnWithNoFreeWill(EntityType.PIG, pos);
        float before = target.getHealth();
        target.hurt(player.damageSources().playerAttack(player), 1.0F);
        float dealt = before - target.getHealth();
        target.discard();
        return dealt;
    }

    private record Worker(Villager villager, NpcPopulation.Resident resident) {}

    private static Worker resident(GameTestHelper helper, String role, BlockPos pos) {
        var villager = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(pos), MobSpawnType.COMMAND);
        check(villager != null, "the villager did not spawn");
        villager.setNoAi(true);
        var identity = new NpcIdentity("Aldous", ResourceLocation.parse("medievalrpg:human"), "patient", false, 50, Optional.empty());
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, "Worker", true, Long.MAX_VALUE);
        resident.role = role;
        return new Worker(villager, resident);
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        return player;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
