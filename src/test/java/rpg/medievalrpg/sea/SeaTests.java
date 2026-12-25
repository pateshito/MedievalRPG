package rpg.medievalrpg.sea;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;

import java.util.UUID;

/** The sea: ships that are steered and walked on, their guns, how they sink and are had back. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class SeaTests {
    private static final String PLATFORM = "rpg_platform";
    private static final int WIDE = 34;

    private SeaTests() {}

    /** Whoever stands on deck goes with the ship, wherever it goes and turns, and stops at its rail. */
    @GameTest(template = PLATFORM, batch = "sea_deck", timeoutTicks = 300)
    public static void theDeckIsFirm(GameTestHelper helper) {
        var middle = pool(helper);
        var owner = join(helper);
        var ship = ship(helper, owner, ShipKind.CARAVEL, middle, 0);
        var pig = EntityType.PIG.spawn(helper.getLevel(), BlockPos.containing(middle), MobSpawnType.COMMAND);
        pig.setNoAi(false);
        pig.goalSelector.removeAllGoals(goal -> true);
        int deck = ship.shape().plan.deck() + 1;
        var start = new Vec3(1.5, deck, -1.2);
        pig.setPos(ship.toWorld(start.add(0, 0.5, 0)));
        helper.runAfterDelay(10, () -> {
            check(pig.onGround() && Math.abs(pig.getY() - middle.y - deck) < 0.01, "it is not standing on the deck: " + ship.toLocal(pig.position()));
            ship.setSails(2);
            ship.turnFor(60, 1);
        });
        helper.runAfterDelay(70, () -> {
            check(ship.position().distanceTo(middle) > 4 && Math.abs(ship.getYRot()) > 30, "it does not sail: " + ship.position().subtract(middle) + " " + ship.getYRot());
            check(ship.toLocal(pig.position()).distanceTo(start) < 0.2, "the deck slides under it: " + ship.toLocal(pig.position()));
            // Pushed to the side, the rail stops it.
            ship.setSails(0);
            for (int k = 0; k < 12; k++) pig.move(net.minecraft.world.entity.MoverType.SELF, Ship.turn(new Vec3(0.5, -0.1, 0), ship.getYRot()));
            var local = ship.toLocal(pig.position());
            check(local.x > 2 && local.x < 4 && local.y >= deck - 0.01, "the rail does not stop it: " + local);
        });
        helper.runAfterDelay(110, () -> {
            // Up the steps to the helm, only by walking.
            pig.setPos(ship.toWorld(new Vec3(3, deck + 0.05, 0)));
            pig.setOnGround(true);
            for (int k = 0; k < 40; k++) pig.move(net.minecraft.world.entity.MoverType.SELF, Ship.turn(new Vec3(0, -0.08, -0.2), ship.getYRot()));
            check(ship.toLocal(pig.position()).y > deck + 2.9, "one cannot go up to the helm: " + ship.toLocal(pig.position()));
            pig.discard();
            end(helper, owner, middle);
            helper.succeed();
        });
    }

    /** It is steered as whoever holds the wheel wants, and land stops it. */
    @GameTest(template = PLATFORM, batch = "sea_helm", timeoutTicks = 500)
    public static void itIsSteered(GameTestHelper helper) {
        var middle = pool(helper);
        var owner = join(helper);
        var ship = ship(helper, owner, ShipKind.SLOOP, middle.add(0, 0, -20), 0);
        Deck.climb(owner, ship);
        check(ship.carries(owner), "they are not aboard");
        Deck.use(owner, ship, ship.shape().plan.helm(), net.minecraft.world.InteractionHand.MAIN_HAND);
        check(owner.getVehicle() == ship, "they do not take the helm");
        owner.setPlayerInput(0, 1, false, false);
        helper.runAfterDelay(5, () -> {
            check(ship.sails() == 1, "one press takes out " + ship.sails());
            owner.setPlayerInput(0, 0, false, false);
        });
        helper.runAfterDelay(8, () -> owner.setPlayerInput(1, 1, false, false));
        helper.runAfterDelay(30, () -> {
            check(ship.sails() == 2 && ship.getYRot() < -5, "left is not left: " + ship.getYRot());
            check(ship.toLocal(owner.position()).distanceTo(ship.stand()) < 0.01, "they are not at the helm");
            owner.setPlayerInput(-1, 0, false, false);
        });
        helper.runAfterDelay(330, () -> {
            var off = ship.position().subtract(middle);
            check(Math.abs(off.x) < WIDE && Math.abs(off.z) < WIDE && Math.abs(ship.getY() - middle.y) < 0.05, "it goes over land: " + off);
            owner.stopRiding();
            check(ship.carries(owner), "they fall off");
            end(helper, owner, middle);
            helper.succeed();
        });
    }

    // ---- a pool

    /** Water around a place over the platform; gives the middle of its surface. */
    static Vec3 pool(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 60, 4));
        fill(level, at, true);
        return new Vec3(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
    }

    private static void fill(ServerLevel level, BlockPos at, boolean water) {
        for (int x = -WIDE; x <= WIDE; x++) for (int z = -WIDE; z <= WIDE; z++) for (int y = -5; y <= 1; y++) {
            boolean wall = Math.abs(x) == WIDE || Math.abs(z) == WIDE || y == -5;
            level.setBlock(at.offset(x, y, z), !water || y == 1 && !wall ? Blocks.AIR.defaultBlockState() : wall ? Blocks.STONE.defaultBlockState() : Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    static Ship ship(GameTestHelper helper, ServerPlayer owner, ShipKind kind, Vec3 at, float yaw) {
        var fleet = Fleet.get(helper.getLevel().getServer());
        var ship = fleet.launch(helper.getLevel(), fleet.build(owner.getUUID(), kind, "Prueba"), at, yaw);
        check(ship != null && ship.fits(at, yaw), "it does not float free");
        return ship;
    }

    static ServerPlayer join(GameTestHelper helper) {
        return TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "Sailor" + helper.getLevel().random.nextInt(1000)));
    }

    static void end(GameTestHelper helper, ServerPlayer owner, Vec3 middle) {
        Fleet.get(helper.getLevel().getServer()).forget(owner.getUUID());
        TestPlayers.leave(owner);
        fill(helper.getLevel(), BlockPos.containing(middle).below(), false);
    }

    static void check(boolean ok, String problem) {
        if (!ok) throw new GameTestAssertException(problem);
    }
}
