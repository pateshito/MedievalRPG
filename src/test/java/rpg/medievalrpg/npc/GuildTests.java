package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.networking.ErrandPackets;
import rpg.medievalrpg.registry.ModItems;

import java.util.Optional;
import java.util.UUID;

/** Phase 13: village guilds, ranks and board contracts. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class GuildTests {
    private static final String PLATFORM = "rpg_platform";

    private GuildTests() {}

    private static GuildCatalog.Contract contract(String id) {
        return GuildCatalog.DEFAULT.contracts().stream().filter(contract -> contract.id().equals(id)).findFirst()
                .orElseThrow();
    }

    @GameTest(template = PLATFORM)
    public static void contractsNeedMembershipAndRankAndGiveReputation(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(0, 0, 5));
        var master = resident(helper, new BlockPos(2, 2, 2), "guild", village);
        var population = NpcPopulation.get(level);
        var data = NpcErrands.Data.get(level.getServer());
        var guild = NpcGuilds.guild(level.getServer(), village);
        long treasury = guild.treasury;
        var resident = population.residents.get(master.getUUID());

        check(NpcGuilds.publish(level, data, village, resident, contract("e_wheat")) == null, "the wheat contract was not posted");
        check(NpcGuilds.publish(level, data, village, resident, contract("d_iron")) == null, "the iron contract was not posted");
        var wheat = contractOf(data, village, "e_wheat");
        var iron = contractOf(data, village, "d_iron");
        check(wheat.funded && guild.treasury == treasury - wheat.copper - iron.copper, "the rewards were not put aside");
        check(wheat.offerUntil - wheat.created == NpcGuilds.catalog().contractOfferTicks(),
                "a contract should stay on the board for 2 hours");

        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-guildsman"));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        check("not_member".equals(NpcErrands.accept(player, data, wheat)), "a stranger took a contract");
        check(NpcGuilds.join(player, village), "joining failed");
        check(player.getData(rpg.medievalrpg.registry.ModAttachments.MANUAL).done().contains(rpg.medievalrpg.manual.FirstStep.GUILD), "the manual did not tick the guild");
        check(!NpcGuilds.join(player, village), "joined twice");
        check("rank".equals(NpcErrands.accept(player, data, iron)), "rank E took a rank D contract");
        check(NpcErrands.accept(player, data, wheat) == null, "a member could not take a rank E contract");

        player.getInventory().setItem(0, new ItemStack(Items.WHEAT, 64));
        NpcErrands.update(level.getServer(), data);
        check(wheat.state == NpcErrands.State.READY_TO_TURN_IN, "carrying the wheat did not make it ready");
        check(NpcErrands.turnIn(player, data, wheat) == null, "the contract was not handed in");
        check(coins(player) == wheat.copper, "the contract was not paid");
        check(NpcGuilds.reputation(level.getServer(), village, player.getUUID()) == 10, "the reputation was not awarded");
        check(NpcErrands.marks(player, data).stream().anyMatch(mark -> mark.kind() == ErrandPackets.MARK_GUILD),
                "the guild master shows no blue mark for the open contract");

        NpcGuilds.award(player, village, 45);
        check(NpcGuilds.catalog().rank(NpcGuilds.reputation(level.getServer(), village, player.getUUID())) == 1,
                "55 reputation should be rank D");
        check(NpcErrands.accept(player, data, iron) == null, "rank D could not take the rank D contract");
        check(NpcGuilds.leave(player, village), "leaving failed");
        check(NpcGuilds.reputation(level.getServer(), village, player.getUUID()) < 0, "the reputation stayed after leaving");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void contractPassesToSuccessorAndExpiresIntoTreasury(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(0, 0, 6));
        var master = resident(helper, new BlockPos(2, 2, 2), "guild", village);
        var successor = resident(helper, new BlockPos(5, 2, 5), "guild", village);
        var population = NpcPopulation.get(level);
        var data = NpcErrands.Data.get(level.getServer());
        var guild = NpcGuilds.guild(level.getServer(), village);
        long treasury = guild.treasury;
        var first = population.residents.get(master.getUUID());
        check(NpcGuilds.publish(level, data, village, first, contract("e_monsters")) == null, "no contract posted");
        var contract = contractOf(data, village, "e_monsters");
        population.died(first);
        NpcErrands.update(level.getServer(), data);
        check(data.errands.containsKey(contract.id) && contract.giver.equals(successor.getUUID()),
                "the successor did not take the contract over");

        long saved = data.clock;
        data.clock = contract.offerUntil;
        NpcErrands.update(level.getServer(), data);
        data.clock = saved;
        check(contract.state == NpcErrands.State.EXPIRED && !data.errands.containsKey(contract.id),
                "the contract did not expire");
        check(guild.treasury == treasury, "the treasury did not get the reward back: " + guild.treasury + " of " + treasury);
        check(NpcGuilds.post(level, data, population, village) == null, "the guild posted nothing");
        helper.succeed();
    }

    // The smithy, the market and the instructor lead guilds of their own, with their contracts, ranks and perks.
    @GameTest(template = PLATFORM)
    public static void themedGuildsPostTheirOwnContractsAndGivePerks(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(0, 0, 7));
        var smith = resident(helper, new BlockPos(2, 2, 2), "smithy", village);
        resident(helper, new BlockPos(6, 2, 2), "market", village);
        var population = NpcPopulation.get(level);
        var data = NpcErrands.Data.get(level.getServer());
        check(NpcGuilds.post(level, data, population, village, GuildCatalog.SMITHS) == null, "the smiths posted nothing");
        var posted = data.errands.values().stream().filter(errand -> errand.contract && errand.village.equals(village)
                && errand.guild.equals(GuildCatalog.SMITHS)).findFirst().orElseThrow(() -> new GameTestAssertException("no smiths' contract"));
        check(posted.giver.equals(smith.getUUID()) && posted.definition.startsWith("smith_"),
                "the smiths' contract is not the smith's: " + posted.definition);
        check(NpcGuilds.post(level, data, population, village, GuildCatalog.MAGES) != null,
                "a village without an instructor posted for the mages");

        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-smithy-member"));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        NpcGuilds.join(player, village);
        check("not_member".equals(NpcErrands.contractProblem(player, posted)),
                "the adventurers' guild opened the smiths' contracts");
        check(NpcGuilds.join(player, village, GuildCatalog.SMITHS), "joining the smiths failed");
        NpcGuilds.award(player, village, GuildCatalog.SMITHS, 600);
        check(NpcGuilds.reputation(level.getServer(), village, player.getUUID()) == 0,
                "the smiths' reputation went to the adventurers' guild");
        var smithResident = population.residents.get(smith.getUUID());
        check(Math.abs(NpcGuilds.priceBonus(player, smithResident) - 0.16) < 1e-9,
                "rank A with the smiths should give 16 % at the smithy, gave " + NpcGuilds.priceBonus(player, smithResident));
        check(NpcGuilds.cooldownFactor(player) == 1, "the smiths shortened skill cooldowns");
        NpcGuilds.join(player, village, GuildCatalog.MAGES);
        NpcGuilds.award(player, village, GuildCatalog.MAGES, 150);
        check(Math.abs(NpcGuilds.cooldownFactor(player) - 0.94) < 1e-9, "rank C with the mages should cut cooldowns 6 %");
        TestPlayers.leave(player);
        helper.succeed();
    }

    // A shared hunt takes up to two helpers; their kills count and everyone in the party gets the reward.
    @GameTest(template = PLATFORM)
    public static void sharedHuntsSplitTheWork(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(0, 0, 8));
        var master = resident(helper, new BlockPos(2, 2, 2), "guild", village);
        var data = NpcErrands.Data.get(level.getServer());
        var resident = NpcPopulation.get(level).residents.get(master.getUUID());
        check(NpcGuilds.publish(level, data, village, resident, contract("c_raid_party")) == null, "no shared hunt posted");
        var hunt = contractOf(data, village, "c_raid_party");
        check(hunt.coop, "the raid party is not shared");

        var leader = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-party-leader"));
        var helperPlayer = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-party-helper"));
        TestPlayers.moveTo(helper, leader, 3, 2, 3);
        TestPlayers.moveTo(helper, helperPlayer, 3, 2, 2);
        for (var member : java.util.List.of(leader, helperPlayer)) {
            NpcGuilds.join(member, village);
            NpcGuilds.award(member, village, 150);
        }
        check(NpcErrands.accept(leader, data, hunt) == null, "the leader could not take the hunt");
        check(NpcErrands.joinable(hunt), "the taken hunt is not open to helpers");
        check(NpcErrands.accept(helperPlayer, data, hunt) == null && hunt.helpers.contains(helperPlayer.getUUID()),
                "the helper could not join the party");
        check("taken".equals(NpcErrands.accept(helperPlayer, data, hunt)), "the helper joined twice");

        hunt.progress = hunt.count;
        hunt.state = NpcErrands.State.READY_TO_TURN_IN;
        check(!NpcErrands.joinable(hunt), "a finished hunt still takes helpers");
        check(NpcErrands.turnIn(helperPlayer, data, hunt) == null, "the helper could not hand the hunt in");
        check(NpcGuilds.reputation(level.getServer(), village, leader.getUUID()) == 150 + hunt.reputation
                && NpcGuilds.reputation(level.getServer(), village, helperPlayer.getUUID()) == 150 + hunt.reputation,
                "not everyone in the party got the reputation");
        // Without a pouch the leader's share cannot be deposited, so whoever hands in keeps it all.
        check(coins(helperPlayer) == hunt.copper, "the money was lost: " + coins(helperPlayer) + " of " + hunt.copper);
        TestPlayers.leave(leader);
        TestPlayers.leave(helperPlayer);
        helper.succeed();
    }

    /** The contracts for illagers give way to those of the strongholds, unless the owner of the server changed them. */
    @GameTest(template = PLATFORM)
    public static void guildCatalogVersionTwoHuntsInStrongholds(GameTestHelper helper) {
        try {
            var directory = java.nio.file.Files.createTempDirectory("medievalrpg-guilds");
            var file = directory.resolve("guilds.json");
            java.nio.file.Files.writeString(file, """
                    { "schema_version": 2, "contract_interval_minutes": 30, "contract_offer_minutes": 60,
                      "rank_thresholds": [0, 50, 150, 300, 600, 1000, 1600],
                      "contracts": [
                        { "id": "b_evoker", "type": "hunt", "target": "minecraft:evoker", "min": 1, "max": 1, "rank": "B" },
                        { "id": "a_ravager", "type": "hunt", "target": "minecraft:zombie", "min": 5, "max": 5, "rank": "A" },
                        { "id": "c_raid_party", "type": "hunt", "target": "minecraft:pillager", "min": 8, "max": 12, "rank": "C", "coop": true } ] }
                    """);
            var settings = new rpg.medievalrpg.config.GuildSettings(file);
            settings.loadAtStartup();
            var targets = new java.util.HashMap<String, String>();
            for (var contract : settings.catalog().contracts()) targets.put(contract.id(), contract.target());
            check(settings.catalog().contractIntervalMinutes() == 30, "the migration did not keep the file's values");
            check(!targets.containsKey("b_evoker") && "minecraft:zombie".equals(targets.get("a_ravager")), "wrong contracts were replaced: " + targets);
            check("#medievalrpg:raiders".equals(targets.get("c_raid_party")) && targets.containsKey("a_captain")
                    && targets.containsKey("s_warlord"), "the contracts of the strongholds are missing: " + targets);
            check(!targets.containsKey("e_wheat"), "the migration added other default contracts");
            check(java.nio.file.Files.exists(directory.resolve("guilds.v2.json")), "no backup of version 2");
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("temporary file: " + failure.getMessage());
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void guildCatalogVersionOneGainsThemedContracts(GameTestHelper helper) {
        try {
            var directory = java.nio.file.Files.createTempDirectory("medievalrpg-guilds");
            var file = directory.resolve("guilds.json");
            java.nio.file.Files.writeString(file, """
                    { "schema_version": 1, "contract_interval_minutes": 30, "contract_offer_minutes": 60,
                      "rank_thresholds": [0, 50, 150, 300, 600, 1000, 1600],
                      "contracts": [ { "id": "custom_wheat", "type": "gather", "target": "minecraft:wheat",
                        "min": 8, "max": 16, "rank": "E" } ] }
                    """);
            var settings = new rpg.medievalrpg.config.GuildSettings(file);
            settings.loadAtStartup();
            var catalog = settings.catalog();
            check(catalog.contractIntervalMinutes() == 30, "the migration did not keep the file's values");
            var ids = catalog.contracts().stream().map(GuildCatalog.Contract::id).toList();
            check(ids.contains("custom_wheat"), "the migration lost a custom contract");
            check(ids.contains("smith_iron_bulk") && ids.contains("merchant_paper") && ids.contains("mage_lapis")
                    && ids.contains("c_raid_party"), "the themed and shared contracts were not added");
            check(!ids.contains("e_wheat"), "the migration added old default contracts");
            check(java.nio.file.Files.exists(directory.resolve("guilds.v1.json")), "no backup of version 1");
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("temporary file: " + failure.getMessage());
        }
        helper.succeed();
    }

    private static NpcErrands.Errand contractOf(NpcErrands.Data data, BlockPos village, String id) {
        return data.errands.values().stream().filter(errand -> errand.contract && errand.village.equals(village)
                && errand.definition.equals(id)).findFirst().orElseThrow(() -> new GameTestAssertException("no " + id));
    }

    private static Villager resident(GameTestHelper helper, BlockPos pos, String role, BlockPos village) {
        var villager = TestVillagers.spawn(helper.getLevel(), helper.absolutePos(pos));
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

    private static long coins(ServerPlayer player) {
        var inventory = player.getInventory();
        return inventory.countItem(ModItems.coin(Currency.COPPER))
                + inventory.countItem(ModItems.coin(Currency.SILVER)) * 100L
                + inventory.countItem(ModItems.coin(Currency.GOLD)) * 10_000L;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
