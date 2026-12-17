package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.TradeCatalog;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.registry.ModItems;

import java.util.Optional;
import java.util.UUID;

/** Phase 11: services, supply and demand, and the storehouse moving goods between workshops. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class EconomyTests {
    private static final String PLATFORM = "rpg_platform";

    private EconomyTests() {}

    @GameTest(template = PLATFORM)
    public static void servicesRepairHealAndLodge(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-services"));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        var village = helper.absolutePos(BlockPos.ZERO);
        var inn = resident(helper, new BlockPos(2, 2, 2), "inn", village);
        player.getInventory().setItem(1, new ItemStack(ModItems.coin(Currency.SILVER), 2));

        var pickaxe = new ItemStack(Items.IRON_PICKAXE);
        pickaxe.setDamageValue(pickaxe.getMaxDamage() / 2);
        player.getInventory().setItem(0, pickaxe);
        player.getInventory().selected = 0;
        var repair = new TradeCatalog.Service("repair", 4);
        check(NpcServices.basePrice(player, repair) == 20, "half a pickaxe should cost 5 tenths of 4 copper");
        var result = NpcServices.perform(player, inn, repair, base -> base);
        check(result.problem() == null && result.price() == 20, "the repair failed: " + result.problem());
        check(player.getMainHandItem().getDamageValue() == 0, "the pickaxe was not repaired");
        check(Wallet.funds(player) == 180, "the repair was not paid: " + Wallet.funds(player));
        check("nothing_repair".equals(NpcServices.perform(player, inn, repair, base -> base).problem()),
                "an undamaged item was repaired again");

        var heal = new TradeCatalog.Service("heal", 20);
        check("nothing_heal".equals(NpcServices.perform(player, inn, heal, base -> base).problem()),
                "a healthy player was charged for healing");
        player.setHealth(5);
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
        check(NpcServices.perform(player, inn, heal, base -> base).problem() == null, "the healing failed");
        check(player.getHealth() == player.getMaxHealth() && !player.hasEffect(MobEffects.POISON),
                "the healing did not restore health or remove poison");

        var lodging = new TradeCatalog.Service("lodging", 30);
        player.getFoodData().setFoodLevel(4);
        check(NpcServices.perform(player, inn, lodging, base -> base).problem() == null, "the room was not rented");
        check(player.getFoodData().getFoodLevel() == 20, "the room did not feed the player");
        check(inn.blockPosition().equals(player.getRespawnPosition()), "the inn is not the respawn point");
        check(Wallet.funds(player) == 130, "the services cost the wrong amount: " + Wallet.funds(player));
        check("cannot_afford".equals(NpcServices.perform(player, inn,
                new TradeCatalog.Service("lodging", 10_000), base -> base).problem()), "a room was rented on credit");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void pricesFollowSupplyAndDemand(GameTestHelper helper) {
        var shop = TradeCatalog.DEFAULT.shops().get("smithy");
        var whetstone = shop.sells().getFirst();
        var iron = shop.buys().getFirst();
        check(NpcTrade.sellBase(shop, whetstone, java.util.List.of(new ItemStack(ModItems.item("whetstone"), 2))) == 40,
                "the usual stock should keep the base price");
        check(NpcTrade.sellBase(shop, whetstone, java.util.List.of(new ItemStack(ModItems.item("whetstone"), 1))) == 50,
                "a scarce item should be 25 % dearer");
        check(NpcTrade.sellBase(shop, whetstone, java.util.List.of(new ItemStack(ModItems.item("whetstone"), 8))) == 36,
                "a glut should be 10 % cheaper");
        check(NpcTrade.buyBase(iron, java.util.List.of(new ItemStack(Items.IRON_INGOT, 4))) == 20,
                "an NPC with little stock should pay the full price");
        check(NpcTrade.buyBase(iron, java.util.List.of(new ItemStack(Items.IRON_INGOT, 24))) == 10,
                "an NPC with a full stock should pay half");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void storehouseCarriesSurplusToWorkshops(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(0, 0, 1));
        var farm = resident(helper, new BlockPos(1, 2, 1), "farm", village);
        var inn = resident(helper, new BlockPos(3, 2, 1), "inn", village);
        var store = resident(helper, new BlockPos(5, 2, 1), "storehouse", village);
        farm.getInventory().addItem(new ItemStack(Items.WHEAT, 30));
        var population = NpcPopulation.get(level);
        var farmer = population.residents.get(farm.getUUID());
        var keeper = population.residents.get(store.getUUID());
        var innkeeper = population.residents.get(inn.getUUID());
        check(NpcLogistics.run(level) > 0, "nothing moved");
        long total = farmer.capital + keeper.capital + innkeeper.capital;
        check(farm.getInventory().countItem(Items.WHEAT) == 12, "the farm should keep four batches of wheat, has "
                + farm.getInventory().countItem(Items.WHEAT));
        check(inn.getInventory().countItem(Items.WHEAT) == 8, "the inn did not receive its wheat: "
                + inn.getInventory().countItem(Items.WHEAT));
        check(store.getInventory().countItem(Items.WHEAT) == 10, "the store should keep the rest of the wheat");
        long starting = TradeCatalog.DEFAULT.shops().get("farm").startingCapital()
                + TradeCatalog.DEFAULT.shops().get("inn").startingCapital()
                + TradeCatalog.DEFAULT.shops().get("storehouse").startingCapital();
        check(total == starting, "money appeared or vanished: " + total + " of " + starting);
        check(farmer.capital > TradeCatalog.DEFAULT.shops().get("farm").startingCapital(), "the farm was not paid");
        helper.succeed();
    }

    private static Villager resident(GameTestHelper helper, BlockPos pos, String role, BlockPos village) {
        var villager = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(pos), MobSpawnType.COMMAND);
        check(villager != null, "the villager did not spawn");
        villager.setNoAi(true);
        var identity = new NpcIdentity("Odo", ResourceLocation.parse("medievalrpg:human"), "cheerful", false, 40,
                Optional.empty());
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, "Hill", true, Long.MAX_VALUE);
        resident.role = role;
        resident.village = village;
        NpcPopulation.get(helper.getLevel()).add(resident);
        return villager;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
