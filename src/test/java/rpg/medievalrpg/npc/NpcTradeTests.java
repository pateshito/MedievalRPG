package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.networking.TradePackets;
import rpg.medievalrpg.registry.ModComponents;
import rpg.medievalrpg.registry.ModItems;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Phase 11: payments, change and NPC shops with real stock and capital. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class NpcTradeTests {
    private static final String PLATFORM = "rpg_platform";

    private NpcTradeTests() {}

    @GameTest(template = PLATFORM)
    public static void walletPaysFromPouchThenCoinsWithChange(GameTestHelper helper) {
        var player = player(helper, "rpg-wallet");
        equipPouch(player, 50);
        player.getInventory().setItem(0, new ItemStack(ModItems.coin(Currency.SILVER), 1));
        check(Wallet.funds(player) == 150, "funds should be 150, were " + Wallet.funds(player));
        check(Wallet.pay(player, 120, List.of(new ItemStack(Items.IRON_PICKAXE))), "the payment was rejected");
        check(pouch(player) == 30, "the change should go to the pouch, balance " + pouch(player));
        check(player.getInventory().countItem(ModItems.coin(Currency.SILVER)) == 0, "the silver coin was not spent");
        check(player.getInventory().countItem(Items.IRON_PICKAXE) == 1, "the goods were not delivered");

        check(!Wallet.pay(player, 31, List.of()), "a payment above the funds was accepted");
        check(pouch(player) == 30, "a rejected payment changed the balance");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void walletRejectsWhenChangeDoesNotFit(GameTestHelper helper) {
        var player = player(helper, "rpg-change");
        var inventory = player.getInventory();
        for (int index = 0; index < inventory.items.size(); index++) {
            inventory.setItem(index, new ItemStack(Items.STONE, 64));
        }
        inventory.setItem(0, new ItemStack(ModItems.coin(Currency.GOLD), 1));
        // One copper from a gold coin leaves 99 silver and 99 copper: four stacks for one freed slot.
        check(!Wallet.pay(player, 1, List.of()), "a payment whose change cannot fit was accepted");
        check(inventory.countItem(ModItems.coin(Currency.GOLD)) == 1, "the rejected payment took the gold coin");
        check(inventory.countItem(ModItems.coin(Currency.COPPER)) == 0, "the rejected payment created coins");

        inventory.setItem(1, ItemStack.EMPTY);
        inventory.setItem(2, ItemStack.EMPTY);
        inventory.setItem(3, ItemStack.EMPTY);
        check(Wallet.pay(player, 1, List.of()), "the payment failed with room for the change");
        long value = inventory.countItem(ModItems.coin(Currency.SILVER)) * 100L + inventory.countItem(ModItems.coin(Currency.COPPER));
        check(value == 9_999 && inventory.countItem(ModItems.coin(Currency.GOLD)) == 0, "wrong change: " + value);
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void smithSellsStockAndBuysMaterials(GameTestHelper helper) {
        var player = player(helper, "rpg-customer");
        equipPouch(player, 300);
        var villager = smith(helper, new BlockPos(5, 2, 4));
        var resident = NpcPopulation.get(helper.getLevel()).residents.get(villager.getUUID());
        // Exact prices: a smith who happens to dislike this player would charge more.
        NpcSocial.setFriendship(player, villager, 0);

        check(NpcTrade.open(player, villager), "the smith did not open a shop");
        check(resident.capital == 500, "starting capital should be 500, was " + resident.capital);
        var kit = ModItems.item("repair_kit");
        check(villager.getInventory().countItem(kit) == 1, "the starting stock is missing");

        var token = token(player);
        NpcTrade.request(player, new TradePackets.Request(token, true, 1, 1));
        check(player.getInventory().countItem(kit) == 1, "the repair kit was not delivered");
        check(player.getData(rpg.medievalrpg.registry.ModAttachments.MANUAL).done().contains(rpg.medievalrpg.manual.FirstStep.TRADE), "the manual did not tick the purchase");
        check(pouch(player) == 240 && resident.capital == 560, "money did not move: pouch " + pouch(player) + ", capital " + resident.capital);
        check(villager.getInventory().countItem(kit) == 0, "the smith kept the repair kit");

        NpcTrade.request(player, new TradePackets.Request(token, true, 1, 1));
        check(pouch(player) == 240 && resident.capital == 560, "a reused token traded again");
        NpcTrade.request(player, new TradePackets.Request(token(player), true, 1, 1));
        check(pouch(player) == 240 && player.getInventory().countItem(kit) == 1, "an empty stock was sold");

        player.getInventory().add(new ItemStack(Items.IRON_INGOT, 10));
        NpcTrade.request(player, new TradePackets.Request(token(player), false, 0, 5));
        check(pouch(player) == 340 && resident.capital == 460, "selling 5 ingots paid wrong: pouch " + pouch(player));
        check(villager.getInventory().countItem(Items.IRON_INGOT) == 9 && player.getInventory().countItem(Items.IRON_INGOT) == 5,
                "the ingots did not move to the smith");

        player.getInventory().add(new ItemStack(Items.IRON_INGOT, 11));
        NpcTrade.request(player, new TradePackets.Request(token(player), false, 0, 16));
        check(pouch(player) == 340 && villager.getInventory().countItem(Items.IRON_INGOT) == 9, "the smith bought past its limit");

        var named = new ItemStack(Items.IRON_INGOT, 5);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("heirloom"));
        player.getInventory().clearContent();
        player.getInventory().add(named);
        NpcTrade.request(player, new TradePackets.Request(token(player), false, 0, 1));
        check(player.getInventory().countItem(Items.IRON_INGOT) == 5 && pouch(player) == 340, "a renamed item was bought");

        var tokenBeforeLeaving = token(player);
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        player.teleportTo(player.getX() + 20, player.getY(), player.getZ());
        player.getInventory().add(new ItemStack(Items.COAL, 4));
        NpcTrade.request(player, new TradePackets.Request(tokenBeforeLeaving, false, 1, 4));
        check(player.getInventory().countItem(Items.COAL) == 4, "a trade went through out of reach");

        var saved = NpcPopulation.get(helper.getLevel()).save(new CompoundTag(), helper.getLevel().registryAccess());
        boolean persisted = saved.getList("residents", 10).stream()
                .map(CompoundTag.class::cast)
                .anyMatch(row -> row.hasUUID("id") && row.getUUID("id").equals(villager.getUUID()) && row.getLong("capital") == 460);
        check(persisted, "the capital was not saved");
        NpcPopulation.get(helper.getLevel()).died(resident);
        villager.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void tailorSewsPouchesFromMaterials(GameTestHelper helper) {
        var station = new BlockPos(5, 2, 4);
        helper.setBlock(station, net.minecraft.world.level.block.Blocks.BARREL);
        var villager = TestVillagers.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 4)));
        check(villager != null, "the villager did not spawn");
        villager.setNoAi(true);
        var identity = new NpcIdentity("Odile", ResourceLocation.parse("medievalrpg:human"), "cheerful", true, 35, Optional.empty());
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, "Weaver", true, Long.MAX_VALUE);
        resident.role = "market";
        resident.work = helper.absolutePos(station);
        var inventory = villager.getInventory();
        inventory.addItem(new ItemStack(Items.LEATHER, 1));
        inventory.addItem(new ItemStack(Items.STRING, 1));
        NpcWork.work(helper.getLevel(), resident, villager);
        check(inventory.countItem(ModItems.coinPouch()) == 0, "a pouch was sewn without enough string");
        inventory.addItem(new ItemStack(Items.STRING, 1));
        NpcWork.work(helper.getLevel(), resident, villager);
        check(inventory.countItem(ModItems.coinPouch()) == 1, "the tailor did not sew a pouch");
        check(inventory.countItem(Items.LEATHER) == 0 && inventory.countItem(Items.STRING) == 0, "the materials were not consumed");
        inventory.addItem(new ItemStack(Items.LEATHER, 1));
        inventory.addItem(new ItemStack(Items.STRING, 2));
        NpcWork.work(helper.getLevel(), resident, villager);
        check(inventory.countItem(ModItems.coinPouch()) == 1, "the tailor ignored the work cooldown");
        villager.discard();
        helper.succeed();
    }

    // Villagers of other villages and wandering traders use the coin shop; nobody opens the vanilla emerald screen.
    @GameTest(template = PLATFORM)
    public static void outsidersTradeForCoinsNeverEmeralds(GameTestHelper helper) {
        var player = player(helper, "rpg-outsider");
        equipPouch(player, 300);
        var armorer = TestVillagers.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(5, 2, 4)));
        check(armorer != null, "the villager did not spawn");
        armorer.setNoAi(true);
        armorer.setVillagerData(armorer.getVillagerData().setProfession(net.minecraft.world.entity.npc.VillagerProfession.ARMORER));
        NpcSocial.setFriendship(player, armorer, 0);

        armorer.mobInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(player.containerMenu == player.inventoryMenu && armorer.getTradingPlayer() == null,
                "the armorer opened the vanilla emerald trading screen");

        check(NpcTrade.open(player, armorer), "the armorer did not open a coin shop");
        var kit = ModItems.item("repair_kit");
        check(armorer.getPersistentData().getLong(NpcTrade.CAPITAL) == 500, "an outsider smith should start with 500 copper");
        check(armorer.getInventory().countItem(kit) == 1, "the outsider's starting stock is missing");
        NpcTrade.request(player, new TradePackets.Request(token(player), true, 1, 1));
        check(player.getInventory().countItem(kit) == 1 && armorer.getInventory().countItem(kit) == 0, "the kit was not sold");
        check(pouch(player) < 300 && armorer.getPersistentData().getLong(NpcTrade.CAPITAL) > 500, "the kit was not paid in coins");

        NpcTrade.open(player, armorer);
        check(armorer.getInventory().countItem(kit) == 0, "the stock refilled on the same day");
        armorer.getPersistentData().putLong(NpcTrade.RESTOCKED, -1);
        NpcTrade.open(player, armorer);
        check(armorer.getInventory().countItem(kit) == 1, "the outsider did not restock on a new day");

        var nitwit = TestVillagers.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 5)));
        check(nitwit != null, "the second villager did not spawn");
        nitwit.setNoAi(true);
        nitwit.setVillagerData(nitwit.getVillagerData().setProfession(net.minecraft.world.entity.npc.VillagerProfession.NITWIT));
        check(!NpcTrade.open(player, nitwit), "a villager without a trade opened a shop");

        var trader = EntityType.WANDERING_TRADER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 6)), MobSpawnType.COMMAND);
        check(trader != null, "the wandering trader did not spawn");
        trader.setNoAi(true);
        trader.mobInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(player.containerMenu == player.inventoryMenu && trader.getTradingPlayer() == null,
                "the wandering trader opened the vanilla emerald trading screen");
        check(NpcTrade.open(player, trader), "the wandering trader did not open a coin shop");
        TestPlayers.leave(player);
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        return player;
    }

    private static Villager smith(GameTestHelper helper, BlockPos pos) {
        var villager = TestVillagers.spawn(helper.getLevel(), helper.absolutePos(pos));
        check(villager != null, "the villager did not spawn");
        villager.setNoAi(true);
        var identity = new NpcIdentity("Bertrand", ResourceLocation.parse("medievalrpg:human"), "cheerful", false, 40, Optional.empty());
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, "Forge", true, Long.MAX_VALUE);
        resident.role = "smithy";
        NpcPopulation.get(helper.getLevel()).add(resident);
        return villager;
    }

    private static void equipPouch(ServerPlayer player, long balance) {
        var pouch = new ItemStack(ModItems.coinPouch());
        pouch.set(ModComponents.POUCH_BALANCE, balance);
        check(rpg.medievalrpg.accessory.Accessories.equip(player, rpg.medievalrpg.accessory.Accessories.BELT, pouch),
                "the player has no belt slot");
    }

    private static long pouch(ServerPlayer player) {
        return rpg.medievalrpg.accessory.Accessories.pouch(player).getOrDefault(ModComponents.POUCH_BALANCE, 0L);
    }

    private static UUID token(ServerPlayer player) {
        var session = NpcTrade.SESSIONS.get(player);
        check(session != null, "no trade session is open");
        return session.token();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
