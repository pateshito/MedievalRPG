package rpg.medievalrpg.sea;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.networking.SeaPackets;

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

    /** A broadside breaks the ship of the pirates, and one sinks: whoever owned it still has it, cargo and all. */
    @GameTest(template = PLATFORM, batch = "sea_guns", timeoutTicks = 700)
    public static void gunsSinkShips(GameTestHelper helper) {
        var middle = pool(helper);
        var owner = join(helper);
        var ship = ship(helper, owner, ShipKind.SLOOP, middle.add(-14, 0, 0), 0);
        var foe = SeaThings.SHIP.get().create(helper.getLevel());
        foe.become(new Hull(UUID.randomUUID(), null, ShipKind.SLOOP));
        foe.moveTo(middle.x + 12, middle.y, middle.z, 0, 0);
        foe.turnTo(0);
        helper.getLevel().addFreshEntity(foe);
        var hull = ship.hull();
        hull.hold.setItem(3, new ItemStack(Items.DIAMOND, 7));
        Deck.climb(owner, ship);
        // Towards positive x, where the other one is: its left side.
        owner.setYRot(-90);
        owner.setXRot(0);
        check(Gunnery.fire(owner, ship), "the guns do not fire");
        check(!Gunnery.fire(owner, ship), "they fire again at once");
        helper.runAfterDelay(40, () -> {
            check(foe.health() < foe.most() && ship.health() == ship.most(), "the broadside misses: " + foe.health() + " " + ship.health());
            ship.harm(50, null);
            float hurt = ship.health();
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_PLANKS, 5));
            Deck.use(owner, ship, ship.shape().plan.helm(), InteractionHand.MAIN_HAND);
            check(ship.health() > hurt && owner.getMainHandItem().getCount() == 4, "planks do not mend it");
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RED_DYE));
            var sail = ship.shape().plan.blocks().entrySet().stream().filter(one -> one.getValue().is(net.minecraft.tags.BlockTags.WOOL)).map(java.util.Map.Entry::getKey).min(java.util.Comparator.comparingInt(net.minecraft.core.Vec3i::getY)).orElseThrow();
            var under = ship.toWorld(new Vec3(sail.getX(), ship.shape().plan.deck() + 1.05, 0));
            owner.setPos(under.x, under.y, under.z);
            Deck.use(owner, ship, sail, InteractionHand.MAIN_HAND);
            check(ship.cloth() == net.minecraft.world.item.DyeColor.RED, "the sails are not dyed");
            foe.harm(1000, owner);
            ship.harm(1000, null);
            check(foe.sinking() >= 0 && ship.sinking() >= 0 && hull.sunk, "they do not go under");
        });
        helper.runAfterDelay(60 + Ship.SINKS, () -> {
            check(foe.isRemoved() && ship.isRemoved() && Fleet.live(hull) == null, "they are still there");
            var fleet = Fleet.get(helper.getLevel().getServer());
            check(fleet.of(owner.getUUID()).contains(hull) && hull.hold.getItem(3).getCount() == 7, "it is lost with its cargo");
            var again = fleet.launch(helper.getLevel(), hull, middle, 90);
            check(again != null && !hull.sunk && again.health() == again.most() && again.cloth() == net.minecraft.world.item.DyeColor.RED, "it does not come back as it was");
            end(helper, owner, middle);
            helper.succeed();
        });
    }

    /** What is shot at a ship stops at its planks, and an arrow can be picked up. */
    @GameTest(template = PLATFORM, batch = "sea_arrows", timeoutTicks = 200)
    public static void planksStopArrows(GameTestHelper helper) {
        var middle = pool(helper);
        var owner = join(helper);
        var ship = ship(helper, owner, ShipKind.CARAVEL, middle, 0);
        var from = middle.add(14, 2.5, 0);
        var arrow = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), from.x, from.y, from.z, new ItemStack(Items.ARROW), null);
        arrow.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.ALLOWED;
        arrow.setDeltaMovement(-2.5, 0.05, 0);
        helper.getLevel().addFreshEntity(arrow);
        helper.runAfterDelay(20, () -> {
            check(arrow.isRemoved(), "it goes through the hull: " + ship.toLocal(arrow.position()));
            var left = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(middle, middle).inflate(16));
            check(left.size() == 1 && left.getFirst().getItem().is(Items.ARROW), "the arrow is lost");
            left.getFirst().discard();
            end(helper, owner, middle);
            helper.succeed();
        });
    }

    /** It is saved with the world, and the body it had before it was brought elsewhere never comes back. */
    @GameTest(template = PLATFORM, batch = "sea_saved", timeoutTicks = 200)
    public static void itIsSaved(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = pool(helper);
        var owner = join(helper);
        var ship = ship(helper, owner, ShipKind.CARAVEL, middle, 30);
        var hull = ship.hull();
        hull.better[Hull.CANVAS] = 2;
        hull.hold.setItem(5, new ItemStack(Items.EMERALD, 9));
        ship.harm(40, null);
        var registries = level.registryAccess();
        var fleet = Fleet.load(Fleet.get(level.getServer()).save(new net.minecraft.nbt.CompoundTag(), registries), registries);
        var loaded = fleet.find(hull.id);
        check(loaded != null && loaded.better[Hull.CANVAS] == 2 && loaded.hold.getItem(5).getCount() == 9 && loaded.health == hull.health && loaded.name.equals("Prueba") && loaded.out, "the fleet is not saved whole");
        var tag = new net.minecraft.nbt.CompoundTag();
        check(ship.save(tag), "the ship is not saved with its chunk");
        ship.discard();
        // A tick for the world to forget its number.
        helper.runAfterDelay(2, () -> {
            var back = (Ship) EntityType.loadEntityRecursive(tag, level, one -> one);
            check(level.addFreshEntity(back) && Fleet.live(hull) == back && back.hull() == hull && Math.abs(back.getYRot() - 30) < 0.1 && back.health() == hull.health, "it does not come back with its chunk");
            // Leaving the game aboard and coming back.
            Deck.climb(owner, back);
            var stood = back.toLocal(owner.position());
            Aboard.leave(owner);
            back.setPos(middle.add(5, 0, 5));
            Aboard.enter(owner);
            check(back.toLocal(owner.position()).distanceTo(stood) < 0.1, "they do not come back to the deck");
            Fleet.get(level.getServer()).launch(level, hull, middle.add(0, 0, 8), 0);
            check(back.isRemoved(), "there are two of it");
        });
        helper.runAfterDelay(4, () -> {
            var old = (Ship) EntityType.loadEntityRecursive(tag, level, one -> one);
            old.setUUID(UUID.randomUUID());
            check(!level.addFreshEntity(old) && Ships.all(level).stream().filter(one -> hull.id.equals(one.known)).count() == 1, "its old body comes back");
            end(helper, owner, middle);
            helper.succeed();
        });
    }

    /** The shipwright builds, improves, raises, mends and names, for money, and leaves each ship by the pier. */
    @GameTest(template = PLATFORM, batch = "sea_yard", timeoutTicks = 200)
    public static void theShipwrightWorks(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = pool(helper);
        var owner = join(helper);
        var shore = BlockPos.containing(middle).offset(0, 0, -WIDE);
        for (int x = -2; x <= 2; x++) for (int z = -3; z <= 0; z++) level.setBlockAndUpdate(shore.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        var wright = SeaFolk.settle(level, shore, true, net.minecraft.core.Direction.SOUTH);
        owner.setPos(shore.getX() + 0.5, shore.getY(), shore.getZ() - 0.5);
        var fleet = Fleet.get(level.getServer());
        var nobody = new UUID(0, 0);
        Shipyard.act(owner, new SeaPackets.Order(SeaPackets.BUY, nobody, 0, "Perla"));
        check(fleet.of(owner.getUUID()).isEmpty(), "ships are given away");
        owner.getInventory().add(new ItemStack(ModItems.coin(Currency.GOLD), 40));
        long had = Wallet.funds(owner);
        Shipyard.act(owner, new SeaPackets.Order(SeaPackets.BUY, nobody, 0, "Perla"));
        check(fleet.of(owner.getUUID()).size() == 1, "no ship is built");
        var hull = fleet.of(owner.getUUID()).getFirst();
        check(Wallet.funds(owner) == had - Shipyard.price(owner, ShipKind.SLOOP.price) && hull.name.equals("Perla"), "it costs " + (had - Wallet.funds(owner)));
        helper.runAfterDelay(3, () -> {
            check(Fleet.live(hull) != null && Shipyard.moored(hull, wright), "it is not by the pier");
            for (int what = 0; what < 3; what++) Shipyard.act(owner, new SeaPackets.Order(SeaPackets.IMPROVE, hull.id, what, ""));
            check(hull.better[0] == 1 && hull.better[1] == 1 && hull.better[2] == 1 && hull.health == hull.most() && Fleet.live(hull).most() == hull.most(), "it is not improved");
            Shipyard.act(owner, new SeaPackets.Order(SeaPackets.RENAME, hull.id, 0, "Gaviota"));
            Shipyard.act(owner, new SeaPackets.Order(SeaPackets.PAINT, hull.id, net.minecraft.world.item.DyeColor.BLUE.getId(), ""));
            check(Fleet.live(hull).getDisplayName().getString().equals("Gaviota") && Fleet.live(hull).cloth() == net.minecraft.world.item.DyeColor.BLUE, "it is not named nor painted");
            Fleet.live(hull).harm(1000, null);
            check(hull.sunk, "it does not sink");
            Shipyard.act(owner, new SeaPackets.Order(SeaPackets.REPAIR, hull.id, 0, ""));
            check(!hull.sunk && hull.health == hull.most(), "it is not raised");
        });
        helper.runAfterDelay(6, () -> {
            check(Fleet.live(hull) != null && Shipyard.moored(hull, wright) && Ships.all(level).stream().filter(one -> hull.id.equals(one.known)).count() == 1, "it does not come back to the pier");
            // Nobody orders anything for the ship of another.
            var other = join(helper);
            other.setPos(owner.position());
            Shipyard.act(other, new SeaPackets.Order(SeaPackets.RENAME, hull.id, 0, "Robada"));
            check(hull.name.equals("Gaviota"), "anybody renames it");
            TestPlayers.leave(other);
            wright.discard();
            for (int x = -2; x <= 2; x++) for (int z = -3; z < 0; z++) level.setBlockAndUpdate(shore.offset(x, -1, z), Blocks.AIR.defaultBlockState());
            end(helper, owner, middle);
            helper.succeed();
        });
    }

    // ---- a pool

    /** Water around a place over the platform; gives the middle of its surface. */
    static Vec3 pool(GameTestHelper helper) {
        return pool(helper, WIDE);
    }

    static Vec3 pool(GameTestHelper helper, int wide) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 60, 4));
        fill(level, at, true, wide);
        return new Vec3(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
    }

    private static void fill(ServerLevel level, BlockPos at, boolean water, int wide) {
        // All of it has to live, not only what is near the platform.
        for (int x = at.getX() - wide - 16 >> 4; x <= at.getX() + wide + 16 >> 4; x++) for (int z = at.getZ() - wide - 16 >> 4; z <= at.getZ() + wide + 16 >> 4; z++) level.setChunkForced(x, z, water);
        for (int x = -wide; x <= wide; x++) for (int z = -wide; z <= wide; z++) for (int y = -5; y <= 1; y++) {
            boolean wall = Math.abs(x) == wide || Math.abs(z) == wide || y == -5;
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
        end(helper, owner, middle, WIDE);
    }

    static void end(GameTestHelper helper, ServerPlayer owner, Vec3 middle, int wide) {
        Fleet.get(helper.getLevel().getServer()).forget(owner.getUUID());
        TestPlayers.leave(owner);
        fill(helper.getLevel(), BlockPos.containing(middle).below(), false, wide);
    }

    static void check(boolean ok, String problem) {
        if (!ok) throw new GameTestAssertException(problem);
    }
}
