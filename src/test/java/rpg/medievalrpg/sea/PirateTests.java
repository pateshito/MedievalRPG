package rpg.medievalrpg.sea;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.stronghold.ShipPlans;

import java.util.UUID;

import static rpg.medievalrpg.sea.SeaTests.check;

/** Those who rob at sea: how they walk their deck, how they board and what is left when their captain falls. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class PirateTests {
    private static final String PLATFORM = "rpg_platform";

    private PirateTests() {}

    /** On every ship one gets from anywhere on deck to the helm and back, and from there to every post but that of the lookout. */
    @GameTest(template = PLATFORM, batch = "sea_footing")
    public static void everyDeckIsWalked(GameTestHelper helper) {
        for (var kind : ShipKind.values()) for (int guns = 0; guns <= Hull.BEST; guns++) for (boolean pirate : new boolean[]{true, false}) {
            var shape = ShipShape.of(new ShipPlans.Look(kind, guns, 3, DyeColor.WHITE, pirate));
            var footing = shape.footing();
            var middle = new Vec3(1, shape.plan.deck() + 1, -1);
            var helm = Vec3.atLowerCornerOf(shape.plan.helm()).add(0, 0, -1);
            check(way(footing, middle, helm) && way(footing, helm, middle), kind + " " + guns + ": there is no way to the helm");
            var cut = shape.plan.crew().stream().filter(post -> !way(footing, helm, Vec3.atLowerCornerOf(post))).toList();
            // One is up the mast.
            check(cut.size() <= 1, kind + " " + guns + ": nobody gets to " + cut + " of " + shape.plan.crew());
        }
        helper.succeed();
    }

    private static boolean way(Footing footing, Vec3 from, Vec3 to) {
        for (int k = 0; k < 200; k++) {
            var next = footing.next(from, to);
            if (next == null) return false;
            if (next == to) return true;
            from = next;
        }
        return false;
    }

    /** Whoever goes aboard alone is fought, and once the captain falls the others give up, the hold opens and the ship goes down. */
    @GameTest(template = PLATFORM, batch = "sea_captain", timeoutTicks = 500)
    public static void withoutACaptainTheyYield(GameTestHelper helper) {
        var middle = SeaTests.pool(helper);
        var level = helper.getLevel();
        var owner = SeaTests.join(helper);
        owner.setGameMode(GameType.SURVIVAL);
        var ship = Pirates.launch(level, new Hull(UUID.randomUUID(), null, ShipKind.CARAVEL), middle, 0, null, false);
        var crew = ship.crew;
        check(crew.hands.size() == ShipKind.CARAVEL.crew && crew.captain != null && !ship.hull().hold.isEmpty(), "there is no crew, or nothing in the hold");
        var captain = crew.captain;
        // Before anybody comes, each stands where they should, the captain by the wheel.
        for (int after : new int[]{4, 9, 14}) helper.runAfterDelay(after, () -> {
            var at = ship.toLocal(captain.position());
            check(at.distanceTo(ship.stand()) < 1, "the captain leaves the wheel at " + after + ": " + at + " and not " + ship.stand());
        });
        var bow = new Vec3(0, ship.shape().plan.deck() + 1.05, 8);
        var barrel = ship.shape().plan.holds().getFirst();
        helper.onEachTick(() -> {
            if (helper.getTick() <= 25) owner.setPos(middle.x - 31, middle.y + 1, middle.z - 31);
            else if (!owner.isRemoved() && !ship.isRemoved() && captain.isAlive()) {
                var at = ship.toWorld(bow);
                owner.setPos(at.x, at.y, at.z);
                owner.setHealth(owner.getMaxHealth());
            }
        });
        helper.runAfterDelay(20, () -> check(crew.hands.stream().allMatch(one -> Ships.under(one) == ship), "some have fallen overboard"));
        helper.runAfterDelay(160, () -> {
            check(owner.getLastHurtByMob() instanceof Pirate, "nobody fights them: " + crew.hands.stream().map(one -> ship.toLocal(one.position()).toString()).toList());
            check(crew.hands.stream().filter(one -> one.distanceTo(owner) < 4).count() >= 2, "they do not find the way");
            Deck.use(owner, ship, barrel, InteractionHand.MAIN_HAND);
            check(owner.containerMenu == owner.inventoryMenu, "the hold is open while the captain lives");
            captain.hurt(level.damageSources().playerAttack(owner), 10_000);
            check(crew.beaten() && crew.hands.stream().filter(one -> one != captain).allMatch(Pirate::yields), "they go on");
            var at = ship.toWorld(new Vec3(barrel.getX(), barrel.getY(), barrel.getZ() + 1));
            owner.setPos(at.x, at.y, at.z);
        });
        helper.runAfterDelay(165, () -> {
            Deck.use(owner, ship, barrel, InteractionHand.MAIN_HAND);
            check(owner.containerMenu != owner.inventoryMenu, "the hold stays closed");
            owner.closeContainer();
            ship.founder();
            check(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, ship.getBoundingBox().inflate(25)).size() > 3, "what she carried is lost");
        });
        helper.runAfterDelay(165 + Ship.SINKS + 10, () -> {
            check(ship.isRemoved(), "she does not go down");
            clean(helper, middle);
            SeaTests.end(helper, owner, middle);
            helper.succeed();
        });
    }

    /** They come alongside, make fast and cross over; whoever drives them off and hoists the sails gets away. */
    @GameTest(template = PLATFORM, batch = "sea_board", timeoutTicks = 1600)
    public static void theyBoard(GameTestHelper helper) {
        var middle = SeaTests.pool(helper);
        var level = helper.getLevel();
        var owner = SeaTests.join(helper);
        owner.setGameMode(GameType.SURVIVAL);
        var mine = SeaTests.ship(helper, owner, ShipKind.SLOOP, middle.add(-12, 0, 0), 0);
        Deck.climb(owner, mine);
        var foe = Pirates.launch(level, new Hull(UUID.randomUUID(), null, ShipKind.SLOOP), middle.add(10, 0, -6), 0, mine, true);
        var stood = mine.toLocal(owner.position());
        int[] boarded = {0, 0};
        helper.onEachTick(() -> {
            if (owner.isRemoved() || mine.isRemoved() || foe.isRemoved()) return;
            var at = mine.toWorld(stood);
            owner.setPos(at.x, at.y, at.z);
            owner.setHealth(owner.getMaxHealth());
            // Hurt enough for them to stop firing and come for it: there is no room here for a chase.
            mine.hull().health = mine.most() * 0.35F;
            mine.refresh();
            if (foe.hooked() == mine) boarded[0]++;
            if (foe.crew.hands.stream().anyMatch(one -> Ships.under(one) == mine)) boarded[1]++;
        });
        helper.succeedWhen(() -> {
            check(boarded[0] > 100, "they do not make fast: " + mine.toLocal(foe.position()) + " " + foe.getYRot());
            check(boarded[1] > 40 && owner.getLastHurtByMob() instanceof Pirate, "they do not cross: " + boarded[1]);
            check(foe.crew.hands.stream().allMatch(Pirate::dead), "these are not the drowned");
            var side = mine.toLocal(foe.position());
            check(Math.abs(side.x) > 6 && Math.abs(side.x) < 9 && Math.abs(side.z) < 6, "they do not lie side by side: " + side);
            foe.crew.hands.forEach(net.minecraft.world.entity.Entity::discard);
            foe.discard();
            clean(helper, middle);
            SeaTests.end(helper, owner, middle);
        });
    }

    /** In open water they catch up with whoever flees, show them their guns, fire and only then come for them. */
    @GameTest(template = PLATFORM, batch = "sea_chase", timeoutTicks = 3000)
    public static void theyGiveChase(GameTestHelper helper) {
        int wide = 120;
        var middle = SeaTests.pool(helper, wide);
        var owner = SeaTests.join(helper);
        owner.setGameMode(GameType.SURVIVAL);
        var mine = SeaTests.ship(helper, owner, ShipKind.CARAVEL, middle.add(-60, 0, -30), -90);
        Deck.climb(owner, mine);
        var foe = Pirates.launch(helper.getLevel(), new Hull(UUID.randomUUID(), null, ShipKind.CARAVEL), middle.add(20, 0, 60), 150, mine, false);
        var stood = mine.toLocal(owner.position());
        var told = new java.util.ArrayList<String>();
        int[] seen = {0, 0};
        helper.onEachTick(() -> {
            if (owner.isRemoved() || mine.isRemoved() || foe.isRemoved()) return;
            // Round and round, as wide as the pool lets.
            mine.setSails(2);
            mine.turnFor(2, 0.3F);
            var at = mine.toWorld(stood);
            owner.setPos(at.x, at.y, at.z);
            owner.setHealth(owner.getMaxHealth());
            if (mine.health() < mine.most()) seen[0]++;
            if (foe.hooked() == mine) seen[1]++;
            if (helper.getTick() % 60 == 0) told.add(helper.getTick() + ": " + Pirates.tells(foe));
        });
        helper.succeedWhen(() -> {
            check(seen[0] > 0, "they do not hit: " + told);
            check(seen[1] > 40, "they do not catch it: " + told);
            com.mojang.logging.LogUtils.getLogger().info("The chase: {}", told);
            foe.crew.hands.forEach(net.minecraft.world.entity.Entity::discard);
            foe.discard();
            clean(helper, middle);
            SeaTests.end(helper, owner, middle, wide);
        });
    }

    private static void clean(GameTestHelper helper, Vec3 middle) {
        for (var one : helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(BlockPos.containing(middle)).inflate(50), one -> one instanceof Pirate || one instanceof net.minecraft.world.entity.item.ItemEntity)) one.discard();
    }
}
