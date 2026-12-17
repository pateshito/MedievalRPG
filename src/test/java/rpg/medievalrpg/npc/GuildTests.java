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

    private static NpcErrands.Errand contractOf(NpcErrands.Data data, BlockPos village, String id) {
        return data.errands.values().stream().filter(errand -> errand.contract && errand.village.equals(village)
                && errand.definition.equals(id)).findFirst().orElseThrow(() -> new GameTestAssertException("no " + id));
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
