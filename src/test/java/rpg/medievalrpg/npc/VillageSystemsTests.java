package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.registry.ModItems;

import java.util.Optional;
import java.util.UUID;

/** Guards, crimes and village life added without new art. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class VillageSystemsTests {
    static final String PLATFORM = "rpg_platform";

    private VillageSystemsTests() {}

    // Hurting a resident twice makes the player wanted: the guards target the player, residents shelter at home, no
    // shop trades, and surrendering to a guard with enough money clears it. Village blocks are protected; the
    // player's own are not.
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void crimesAlertGuardsAndFinesClearThem(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(4, 1, 4));
        var guard = resident(helper, new BlockPos(1, 2, 1), "barracks", village);
        var guardResident = NpcPopulation.get(level).residents.get(guard.getUUID());
        guardResident.work = guard.blockPosition();
        var neighbour = resident(helper, new BlockPos(7, 2, 7), "home", village);
        var neighbourResident = NpcPopulation.get(level).residents.get(neighbour.getUUID());
        neighbourResident.home = helper.absolutePos(new BlockPos(1, 2, 7));
        var player = player(helper, "rpg-outlaw");

        neighbour.hurt(player.damageSources().playerAttack(player), 1);
        check(NpcLaw.notoriety(level, village, player.getUUID()) == NpcLaw.ASSAULT, "one hit did not count as assault");
        check(!NpcLaw.wanted(level, village, player), "one hit made the player wanted");
        neighbour.invulnerableTime = 0;
        neighbour.hurt(player.damageSources().playerAttack(player), 1);
        check(NpcLaw.wanted(level, village, player), "two hits did not make the player wanted");
        check(NpcGuards.alertTarget(level, village) == player, "the crime did not alert the guards");
        check(NpcGuards.threat(level, guard, guardResident) == player, "the guard does not go for the wanted player");
        check(NpcLife.takeShelter(level, neighbourResident, neighbour), "the neighbour does not shelter during the alert");
        check(neighbour.getBrain().getMemory(MemoryModuleType.WALK_TARGET)
                .filter(target -> target.getTarget().currentBlockPosition().equals(neighbourResident.home)).isPresent(),
                "the neighbour does not run home");
        check(!NpcLife.takeShelter(level, guardResident, guard), "the guard sheltered instead of fighting");

        check(NpcLaw.surrender(level, player, village) && NpcLaw.wanted(level, village, player),
                "surrendering without money cleared the record");
        long fine = NpcLaw.fine(NpcLaw.notoriety(level, village, player.getUUID()));
        player.getInventory().add(new ItemStack(ModItems.coin(Currency.SILVER), (int) (fine / 100 + 1)));
        check(NpcLaw.surrender(level, player, village), "the player could not surrender");
        check(NpcLaw.notoriety(level, village, player.getUUID()) == 0 && !NpcLaw.wanted(level, village, player),
                "paying the fine did not clear the record");
        check(!NpcGuards.alerted(level, village), "the alert outlived the fine");

        // Breaking a chest the village placed is vandalism; one the player placed is not.
        var chest = new BlockPos(5, 2, 1);
        helper.setBlock(chest, Blocks.CHEST);
        player.gameMode.destroyBlock(helper.absolutePos(chest));
        check(NpcLaw.notoriety(level, village, player.getUUID()) == NpcLaw.VANDALISM, "breaking a village chest was no crime");
        var own = helper.absolutePos(new BlockPos(5, 2, 3));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CHEST));
        var hit = new BlockHitResult(Vec3.atCenterOf(own.below()), Direction.UP, own.below(), false);
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        check(level.getBlockState(own).is(Blocks.CHEST), "the player's chest was not placed");
        player.gameMode.destroyBlock(own);
        check(NpcLaw.notoriety(level, village, player.getUUID()) == NpcLaw.VANDALISM, "breaking the player's own chest was a crime");

        TestPlayers.leave(player);
        helper.succeed();
    }

    // A farmer without a bed gets a free bed at the inn and may walk to it; the storekeeper walks its goods to the
    // workshops and settles each one on arrival.
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void workersLodgeAtTheInnAndTheStorekeeperWalks(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(4, 1, 0));
        var inn = resident(helper, new BlockPos(1, 2, 1), "inn", village);
        var innkeeper = NpcPopulation.get(level).residents.get(inn.getUUID());
        innkeeper.work = inn.blockPosition();
        var corner = helper.absolutePos(new BlockPos(0, 2, 0));
        innkeeper.workArea = new int[]{corner.getX(), corner.getZ(), corner.getX() + 8, corner.getZ() + 3};
        var bed = net.minecraft.world.level.block.Blocks.RED_BED.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.EAST);
        var part = net.minecraft.world.level.block.BedBlock.PART;
        var foot = net.minecraft.world.level.block.state.properties.BedPart.FOOT;
        var head = net.minecraft.world.level.block.state.properties.BedPart.HEAD;
        helper.setBlock(new BlockPos(3, 2, 3), bed.setValue(part, foot));
        helper.setBlock(new BlockPos(4, 2, 3), bed.setValue(part, head));
        helper.setBlock(new BlockPos(6, 2, 3), bed.setValue(part, foot));
        helper.setBlock(new BlockPos(7, 2, 3), bed.setValue(part, head));
        innkeeper.home = helper.absolutePos(new BlockPos(4, 2, 3));
        var farm = resident(helper, new BlockPos(7, 2, 1), "farm", village);
        var farmer = NpcPopulation.get(level).residents.get(farm.getUUID());
        farmer.work = farm.blockPosition();
        farmer.workArea = new int[]{farmer.work.getX() - 1, farmer.work.getZ() - 1, farmer.work.getX() + 1, farmer.work.getZ() + 1};
        NpcWork.lodgeWorkers(level, NpcPopulation.get(level));
        check(helper.absolutePos(new BlockPos(7, 2, 3)).equals(farmer.home), "the farmer got no free bed at the inn: " + farmer.home);
        check(NpcWork.allowed(level, farmer, farmer.home), "the farmer may not walk to its bed");

        var store = resident(helper, new BlockPos(9, 2, 9), "storehouse", village);
        var keeper = NpcPopulation.get(level).residents.get(store.getUUID());
        farm.getInventory().addItem(new ItemStack(Items.WHEAT, 30));
        NpcLogistics.TRIPS.put(keeper.id, new NpcLogistics.Trip(java.util.List.of(farmer.id, innkeeper.id),
                level.getGameTime() + NpcLogistics.LEG_TICKS));
        check(NpcLogistics.carry(level, keeper, store), "the storekeeper did not set off");
        check(store.getBrain().getMemory(MemoryModuleType.WALK_TARGET).isPresent(), "the storekeeper does not walk");
        check(farm.getInventory().countItem(Items.WHEAT) == 30, "goods moved before the storekeeper arrived");
        store.teleportTo(farm.getX() + 1, farm.getY(), farm.getZ());
        check(NpcLogistics.carry(level, keeper, store), "the trip ended after the first stop");
        check(farm.getInventory().countItem(Items.WHEAT) < 30, "arriving at the farm collected nothing");
        store.teleportTo(inn.getX() + 1, inn.getY(), inn.getZ());
        check(!NpcLogistics.carry(level, keeper, store) && !NpcLogistics.onTrip(keeper.id), "the trip did not end");
        check(inn.getInventory().countItem(Items.WHEAT) > 0, "arriving at the inn delivered nothing");
        helper.succeed();
    }

    // Children get one lesson a day from a teacher and a schooled adult is preferred for a post; the inn serves
    // lunch from its stock and keeps a reserve; the feast is every seventh evening.
    @GameTest(template = PLATFORM)
    public static void schoolLunchAndFeast(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(2, 1, 9));
        var population = NpcPopulation.get(level);
        resident(helper, new BlockPos(1, 2, 1), NpcRoles.INSTRUCTOR, village);
        var pupil = resident(helper, new BlockPos(2, 2, 2), "home", village);
        var child = population.residents.get(pupil.getUUID());
        child.identity = new NpcIdentity("Ada", ResourceLocation.parse("medievalrpg:human"), "curious", true, 8,
                Optional.empty());
        check(NpcDaily.lesson(level, population, child, pupil) && child.schooling == 1, "the child got no lesson");
        check(!NpcDaily.lesson(level, population, child, pupil), "the child got two lessons in a day");

        var elder = population.residents.get(resident(helper, new BlockPos(5, 2, 1), "home", village).getUUID());
        elder.identity = new NpcIdentity("Bors", ResourceLocation.parse("medievalrpg:human"), "grumpy", false, 60,
                Optional.empty());
        var scholar = population.residents.get(resident(helper, new BlockPos(6, 2, 1), "home", village).getUUID());
        scholar.schooling = NpcDaily.SCHOOLED;
        var post = new NpcRoles.Post("smithy", village, helper.absolutePos(new BlockPos(8, 2, 8)), null, null);
        check(NpcRoles.successor(population, post) == scholar, "the schooled neighbour was not preferred");

        var inn = resident(helper, new BlockPos(1, 2, 6), "inn", village);
        inn.getInventory().addItem(new ItemStack(ModItems.heartyStew(), 4));
        int served = NpcDaily.lunch(level, population);
        check(served == 2, "the inn should serve two meals and keep two portions, served " + served);
        check(inn.getInventory().countItem(ModItems.heartyStew()) == 2 && inn.getInventory().countItem(Items.BOWL) == 2,
                "the stock after lunch is wrong");
        check(NpcDaily.lunch(level, population) == 0, "lunch was served twice the same day");

        check(NpcDaily.feast(6 * 24_000L + 10_000) && !NpcDaily.feast(5 * 24_000L + 10_000)
                && !NpcDaily.feast(6 * 24_000L + 3_000), "the feast is not on the seventh evening");
        helper.succeed();
    }

    // A caravan loads the store's surplus, offers an escort, sells and buys what the workshops lack, and brings goods
    // and money home; an escorted caravan cannot be robbed.
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void caravanTradesWithAnotherVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(5, 1, 5));
        var population = NpcPopulation.get(level);
        var store = resident(helper, new BlockPos(2, 2, 2), "storehouse", village);
        var keeper = population.residents.get(store.getUUID());
        keeper.capital = 1_000;
        var smith = resident(helper, new BlockPos(6, 2, 2), "smithy", village);
        store.getInventory().addItem(new ItemStack(Items.WHEAT, 48));
        store.getInventory().addItem(new ItemStack(Items.LEATHER, 10));
        var caravan = new NpcCaravans.Caravan();
        caravan.destination = village.offset(600, 0, 0);
        var data = NpcCaravans.Data.get(level);
        data.caravans.put(village.asLong(), caravan);
        long now = level.getGameTime();

        check(NpcCaravans.depart(level, keeper, store, caravan, now), "the caravan did not set off");
        check(caravan.state == NpcCaravans.State.OUTBOUND, "the caravan is not on its way");
        check(store.getInventory().countItem(Items.WHEAT) == NpcCaravans.KEEP
                && store.getInventory().countItem(Items.LEATHER) == 10, "the caravan did not load just the surplus");
        check(caravan.until - now == 5 * 1_200, "600 blocks should take five minutes, took " + (caravan.until - now));
        var escort = NpcErrands.Data.get(level.getServer()).errands.values().stream()
                .filter(errand -> errand.giver.equals(keeper.id) && NpcCaravans.ESCORT_ERRAND.equals(errand.definition))
                .findFirst().orElse(null);
        check(escort != null && escort.place() != null && NpcCaravans.horizontal(escort.place(), village) <= 65,
                "no escort for the first stretch was offered");
        NpcCaravans.escorted(level, village);
        check(caravan.escorted, "completing the escort did not protect the caravan");

        NpcCaravans.step(level, data, population, keeper, caravan, caravan.until);
        check(caravan.state == NpcCaravans.State.RETURNING, "the caravan did not turn back");
        var smithy = NpcTrade.catalog().shops().get("smithy");
        var storehouse = NpcTrade.catalog().shops().get("storehouse");
        check(!caravan.cargo.isEmpty() && caravan.cargo.stream().allMatch(stack -> smithy.inputNeed(stack.getItem()) > 0
                        || storehouse.inputNeed(stack.getItem()) > 0),
                "the caravan did not buy inputs for the village's workshops: " + caravan.cargo);
        var bought = caravan.cargo.getFirst().copy();
        int before = store.getInventory().countItem(bought.getItem());
        long capital = keeper.capital;
        long money = caravan.money;
        NpcCaravans.step(level, data, population, keeper, caravan, caravan.until);
        check(caravan.state == NpcCaravans.State.HOME && !caravan.escorted, "the caravan did not come home");
        check(store.getInventory().countItem(bought.getItem()) == before + bought.getCount(), "the goods were not unloaded");
        check(keeper.capital == capital + money, "the money left over did not reach the store");
        helper.succeed();
    }

    static Villager resident(GameTestHelper helper, BlockPos pos, String role, BlockPos village) {
        var villager = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(pos), MobSpawnType.COMMAND);
        check(villager != null, "the villager did not spawn");
        villager.setNoAi(true);
        var identity = new NpcIdentity("Odo", ResourceLocation.parse("medievalrpg:human"), "cheerful", false, 40,
                Optional.empty());
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, "Hill", true, Long.MAX_VALUE);
        resident.role = role;
        resident.village = village;
        NpcPopulation.get(helper.getLevel()).add(resident);
        villager.getPersistentData().putString(NpcLife.ROLE, role);
        return villager;
    }

    static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 4, 2, 3);
        return player;
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
