package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.caravan.CaravanBeast;
import rpg.medievalrpg.caravan.CaravanCart;
import rpg.medievalrpg.caravan.Carter;
import rpg.medievalrpg.gametest.TestPlayers;

import java.util.List;
import java.util.UUID;

import static rpg.medievalrpg.npc.VillageSystemsTests.check;

/** The caravans as they are seen: waiting at home, on the road and coming back. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class CaravanTests {
    private static final String PLATFORM = "rpg_platform";
    private static final int LONG = 96;

    private CaravanTests() {}

    private static List<CaravanCart> carts(GameTestHelper helper, BlockPos village) {
        return helper.getLevel().getEntitiesOfClass(CaravanCart.class, new AABB(village).inflate(130));
    }

    /**
     * The cart waits by the storehouse, is loaded, sets off with whoever escorts it beside it, waits for them when they
     * stay behind, gets them their errand done past the first stretch, and comes back to unload what it brings.
     */
    @GameTest(template = PLATFORM, batch = "caravans", timeoutTicks = 6_000)
    public static void theyLeaveAndComeBackOnFoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(5, 1, 5));
        // The test server keeps awake only what is around the test.
        wake(level, village, true);
        // A long meadow with a wall across it that has to be gone round.
        for (var at : BlockPos.betweenClosed(village.offset(-20, 0, -14), village.offset(LONG, 9, 14))) {
            boolean wall = at.getX() == village.getX() + 40 && Math.abs(at.getZ() - village.getZ()) < 6 && at.getY() <= village.getY() + 3;
            level.setBlock(at, at.getY() == village.getY() ? Blocks.GRASS_BLOCK.defaultBlockState() : wall ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        var store = VillageSystemsTests.resident(helper, new BlockPos(2, 2, 2), "storehouse", village);
        var keeper = NpcPopulation.get(level).residents.get(store.getUUID());
        keeper.capital = 1_000;
        keeper.work = store.blockPosition();
        store.getInventory().addItem(new ItemStack(Items.WHEAT, 60));
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-escort"));
        player.setGameMode(GameType.CREATIVE);
        player.teleportTo(level, village.getX() + 0.5, village.getY() + 1, village.getZ() + 6.5, 0, 0);
        var caravan = new NpcCaravans.Caravan();
        caravan.destination = village.offset(300, 0, 0);
        caravan.nextDeparture = Long.MAX_VALUE / 2;
        NpcCaravans.Data.get(level).caravans.put(village.asLong(), caravan);

        helper.startSequence()
                .thenWaitUntil(() -> check(carts(helper, village).size() == 1, "no cart waits by the storehouse"))
                .thenExecuteAfter(20, () -> {
                    var cart = carts(helper, village).getFirst();
                    check(cart.getFirstPassenger() instanceof Carter driver && !driver.guards(), "nobody drives it: " + cart.getPassengers());
                    check(level.getEntitiesOfClass(Carter.class, cart.getBoundingBox().inflate(5), Carter::guards).size() == 1, "it has no guard");
                    check(cart.load() == 0, "it waits loaded");
                    check(NpcCaravans.depart(level, keeper, store, caravan, level.getGameTime()), "it did not set off");
                    check(NpcErrands.escortLeader(level, store.getUUID()) == null, "the storekeeper follows somebody");
                    var errand = errand(level, keeper);
                    errand.player = player.getUUID();
                    errand.state = NpcErrands.State.ACCEPTED;
                    check(NpcErrands.caravanEscort(level, village) == player, "nobody escorts it");
                })
                .thenExecuteAfter(15, () -> {
                    check(carts(helper, village).getFirst().load() > 0, "nothing is seen on it");
                    check(caravan.loading > 0 && caravan.loading <= 60, "it goes on waiting with its escort there: " + caravan.loading);
                })
                // It goes some way and then waits for the player, who has not moved.
                .thenExecuteAfter(1_100, () -> {
                    double gone = carts(helper, village).getFirst().getX() - village.getX();
                    check(gone > 12 && gone < 34, "it does not wait for its escort: " + gone);
                    check(NpcErrands.escortLeader(level, store.getUUID()) == null, "the storekeeper leaves the store though the cart is there");
                })
                .thenExecute(() -> helper.onEachTick(() -> {
                    var carts = carts(helper, village);
                    if (!player.isRemoved() && !carts.isEmpty()) player.teleportTo(level, carts.getFirst().getX(), village.getY() + 1, village.getZ() + 9.5, 0, 0);
                }))
                .thenWaitUntil(() -> check(errand(level, keeper).state == NpcErrands.State.READY_TO_TURN_IN, "the escort does not get done: " + carts(helper, village).stream().map(cart -> cart.position().subtract(village.getCenter())).toList()))
                .thenExecute(() -> {
                    var cart = carts(helper, village).getFirst();
                    var beast = level.getEntitiesOfClass(CaravanBeast.class, cart.getBoundingBox().inflate(6)).getFirst();
                    double apart = cart.position().subtract(beast.position()).horizontalDistance();
                    check(apart > 2.3 && apart < 2.9, "the cart does not follow its beast: " + apart);
                    check(Math.abs(cart.getY() - beast.getY()) < 0.6, "the cart is not on the ground");
                    check(cart.getX() - village.getX() >= NpcCaravans.ESCORT_DISTANCE - 4, "it was done too soon");
                    long left = caravan.until - level.getGameTime();
                    check(left > 0 && left < NpcCaravans.travelTicks(village, caravan.destination), "how much is left does not follow the cart: " + left);
                    // As if it came back from there with what it bought.
                    caravan.state = NpcCaravans.State.RETURNING;
                    caravan.loading = 0;
                    caravan.decided = true;
                    caravan.cargo.clear();
                    caravan.cargo.add(new ItemStack(Items.IRON_INGOT, 7));
                    caravan.until = level.getGameTime() + 2_000;
                })
                .thenWaitUntil(() -> check(caravan.state == NpcCaravans.State.HOME, "it does not come home: " + caravan.state))
                .thenExecuteAfter(15, () -> {
                    check(store.getInventory().countItem(Items.IRON_INGOT) == 7, "it did not unload");
                    var cart = carts(helper, village).getFirst();
                    check(cart.load() == 0 && cart.blockPosition().closerThan(store.blockPosition(), 20), "it does not wait by the storehouse");
                    TestPlayers.leave(player);
                    CaravanRoads.leave(village);
                    wake(level, village, false);
                    NpcCaravans.Data.get(level).caravans.remove(village.asLong());
                })
                .thenExecuteAfter(2, () -> check(carts(helper, village).isEmpty(), "something of it stays behind"))
                .thenSucceed();
    }

    private static void wake(net.minecraft.server.level.ServerLevel level, BlockPos village, boolean awake) {
        for (int x = village.getX() - 40 >> 4; x <= village.getX() + LONG + 24 >> 4; x++) for (int z = village.getZ() - 32 >> 4; z <= village.getZ() + 32 >> 4; z++) level.setChunkForced(x, z, awake);
    }

    private static NpcErrands.Errand errand(net.minecraft.server.level.ServerLevel level, NpcPopulation.Resident keeper) {
        return NpcErrands.Data.get(level.getServer()).errands.values().stream().filter(one -> one.giver.equals(keeper.id)).findFirst().orElseThrow();
    }

    /** Halfway, once a leg, an unescorted caravan may be robbed; an escorted one never. */
    @GameTest(template = PLATFORM)
    public static void robbersWaitHalfway(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(7, 1, 7));
        var store = VillageSystemsTests.resident(helper, new BlockPos(2, 2, 2), "storehouse", village);
        var population = NpcPopulation.get(level);
        var keeper = population.residents.get(store.getUUID());
        var data = NpcCaravans.Data.get(level);
        long now = level.getGameTime(), way = NpcCaravans.travelTicks(village, village.offset(600, 0, 0));
        int robbed = 0;
        for (int k = 0; k < 600; k++) {
            var caravan = new NpcCaravans.Caravan();
            caravan.destination = village.offset(600, 0, 0);
            caravan.state = NpcCaravans.State.OUTBOUND;
            caravan.escorted = k % 2 == 0;
            caravan.cargo.add(new ItemStack(Items.WHEAT, 5));
            caravan.until = now + way;
            NpcCaravans.step(level, data, population, keeper, caravan, now);
            check(!caravan.decided && !caravan.robbed, "it was robbed before it was halfway");
            NpcCaravans.step(level, data, population, keeper, caravan, now + way / 2);
            check(caravan.decided && caravan.robbed == caravan.cargo.isEmpty(), "what was robbed is still there");
            check(!caravan.escorted || !caravan.robbed, "an escorted caravan was robbed");
            boolean was = caravan.robbed;
            NpcCaravans.step(level, data, population, keeper, caravan, now + way - 1);
            check(caravan.robbed == was, "it was decided twice");
            if (was) robbed++;
        }
        // One in five of the 300 without an escort.
        check(robbed > 25 && robbed < 105, "robbed " + robbed + " of 300");
        helper.succeed();
    }
}
