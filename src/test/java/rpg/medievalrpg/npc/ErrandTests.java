package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.networking.ErrandPackets;
import rpg.medievalrpg.registry.ModItems;

import java.util.Optional;
import java.util.UUID;

/** Phase 12: personal errands of villagers, from the offer to the reward, expiry and failure. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class ErrandTests {
    private static final String PLATFORM = "rpg_platform";

    private ErrandTests() {}

    @GameTest(template = PLATFORM)
    public static void errandOfferedAcceptedAndDelivered(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(BlockPos.ZERO);
        var villager = resident(helper, new BlockPos(2, 2, 2), "smithy", village);
        var resident = NpcPopulation.get(level).residents.get(villager.getUUID());
        resident.capital = 500;
        var data = NpcErrands.Data.get(level.getServer());
        check(NpcErrands.offer(level, data, NpcPopulation.get(level), village, NpcErrandsTestSupport.only(ErrandCatalog.GATHER)) == null,
                "no errand was offered");
        var errand = errandOf(data, villager);
        check(errand.state == NpcErrands.State.AVAILABLE && errand.gather(), "the smith should ask for goods");
        check(errand.funded && resident.capital == 500 - errand.copper, "the reward was not put aside from the capital");
        check(NpcErrands.offer(level, data, NpcPopulation.get(level), village) != null,
                "a resident with an open offer made a second one");

        var player = player(helper, "rpg-errand");
        var rival = player(helper, "rpg-rival");
        // The innate attitude comes from the UUIDs; fix it so a hostile draw cannot refuse the errand.
        NpcSocial.setFriendship(player, villager, 30);
        NpcErrands.act(player, errand.id, ErrandPackets.TURN_IN);
        check(errand.state == NpcErrands.State.AVAILABLE, "an offer was handed in before being accepted");
        String problem = NpcErrands.accept(player, data, errand);
        check(problem == null && errand.state.taken() && player.getUUID().equals(errand.player),
                "the offer was not accepted: " + problem);
        check(player.getData(rpg.medievalrpg.registry.ModAttachments.MANUAL).done().contains(rpg.medievalrpg.manual.FirstStep.ERRAND), "the manual did not tick the errand");
        check("taken".equals(NpcErrands.accept(rival, data, errand)) && player.getUUID().equals(errand.player),
                "a second player took an accepted errand");
        check(!NpcErrands.marks(player, data).isEmpty(), "the giver shows no mark to its player");

        NpcErrands.act(player, errand.id, ErrandPackets.TURN_IN);
        check(data.errands.containsKey(errand.id), "an errand was handed in without the goods");
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(errand.target));
        player.getInventory().setItem(0, new ItemStack(item, errand.count + 2));
        NpcErrands.update(level.getServer(), data);
        check(errand.state == NpcErrands.State.READY_TO_TURN_IN, "carrying the goods did not make it ready");

        NpcErrands.act(player, errand.id, ErrandPackets.TURN_IN);
        check(!data.errands.containsKey(errand.id), "the errand stayed open after handing it in");
        check(player.getInventory().countItem(item) == 2, "the goods were not taken exactly once");
        check(coins(player) == errand.copper, "the reward was not paid: " + coins(player) + " of " + errand.copper);
        check(villager.getInventory().countItem(item) == errand.count, "the villager did not keep the goods");
        check(resident.capital == 500 - errand.copper, "the capital changed again when paying");
        NpcErrands.act(player, errand.id, ErrandPackets.TURN_IN);
        check(coins(player) == errand.copper, "a repeated hand-in paid twice");

        TestPlayers.leave(player);
        TestPlayers.leave(rival);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void unacceptedOfferExpiresAndRefunds(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(BlockPos.ZERO);
        var villager = resident(helper, new BlockPos(2, 2, 2), "inn", village);
        var resident = NpcPopulation.get(level).residents.get(villager.getUUID());
        resident.capital = 300;
        var data = NpcErrands.Data.get(level.getServer());
        check(NpcErrands.offer(level, data, NpcPopulation.get(level), village) == null, "no errand was offered");
        var errand = errandOf(data, villager);
        check(errand.offerUntil - errand.created == NpcErrands.catalog().offerTicks(), "the offer does not last 30 minutes");

        long saved = data.clock;
        data.clock = errand.offerUntil - 1;
        NpcErrands.update(level.getServer(), data);
        check(data.errands.containsKey(errand.id), "the offer expired early");
        data.clock = errand.offerUntil;
        NpcErrands.update(level.getServer(), data);
        data.clock = saved;
        check(!data.errands.containsKey(errand.id) && errand.state == NpcErrands.State.EXPIRED, "the offer did not expire");
        check(resident.capital == 300, "the reward put aside was not given back, capital " + resident.capital);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void huntErrandCountsKillsAndGiverDeathFails(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(BlockPos.ZERO);
        var guard = resident(helper, new BlockPos(2, 2, 2), "barracks", village);
        var data = NpcErrands.Data.get(level.getServer());
        check(NpcErrands.offer(level, data, NpcPopulation.get(level), village, NpcErrandsTestSupport.only(ErrandCatalog.HUNT)) == null,
                "no errand was offered");
        var errand = errandOf(data, guard);
        check(!errand.gather(), "the guard should ask for a hunt");
        var player = player(helper, "rpg-hunter");
        NpcSocial.setFriendship(player, guard, 30);
        check(NpcErrands.accept(player, data, errand) == null, "the hunt was not accepted");

        var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(errand.target));
        for (int kill = 0; kill < errand.count; kill++) {
            var victim = (net.minecraft.world.entity.LivingEntity) type.create(level);
            check(victim != null, "the prey could not be created");
            victim.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2, 1.5)));
            NpcErrands.onKill(new LivingDeathEvent(victim, player.damageSources().playerAttack(player)));
        }
        check(errand.progress == errand.count && errand.state == NpcErrands.State.READY_TO_TURN_IN,
                "the kills were not counted: " + errand.progress + "/" + errand.count);
        NpcErrands.act(player, errand.id, ErrandPackets.TURN_IN);
        check(!data.errands.containsKey(errand.id) && coins(player) == errand.copper, "the hunt was not paid");

        // A new errand from the same guard fails for good when the guard dies.
        data.lastGiver.remove(village.asLong());
        check(NpcErrands.offer(level, data, NpcPopulation.get(level), village, NpcErrandsTestSupport.only(ErrandCatalog.HUNT)) == null,
                "no second errand was offered");
        var second = errandOf(data, guard);
        NpcErrands.act(player, second.id, ErrandPackets.ACCEPT);
        NpcPopulation.get(level).died(NpcPopulation.get(level).residents.get(guard.getUUID()));
        NpcErrands.update(level.getServer(), data);
        check(!data.errands.containsKey(second.id) && second.state == NpcErrands.State.FAILED,
                "the errand of a dead giver did not fail");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void visitErrandLeadsToARelative(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(0, 0, 3));
        var mother = resident(helper, new BlockPos(1, 2, 1), "home", village);
        var son = resident(helper, new BlockPos(6, 2, 6), "home", village);
        var population = NpcPopulation.get(level);
        population.residents.get(son.getUUID()).parentB = mother.getUUID();
        var data = NpcErrands.Data.get(level.getServer());
        String problem = NpcErrands.offer(level, data, population, village,
                definition -> definition.id().equals("family_news"));
        check(problem == null, "no visit was offered: " + problem);
        var errand = data.errands.values().stream().filter(open -> open.giver.equals(mother.getUUID())
                || open.giver.equals(son.getUUID())).findFirst().orElseThrow();
        var giver = errand.giver.equals(mother.getUUID()) ? mother : son;
        var relative = giver == mother ? son : mother;
        check(relative.getUUID().equals(errand.person()), "the visit does not lead to the relative");
        check(!errand.targetName.isEmpty(), "the visit has no name to show");

        var player = player(helper, "rpg-visitor");
        TestPlayers.moveTo(helper, player, giver == mother ? 2 : 6, 2, giver == mother ? 2 : 5);
        NpcSocial.setFriendship(player, giver, 30);
        check(NpcErrands.accept(player, data, errand) == null, "the visit was not accepted");
        NpcErrands.update(level.getServer(), data);
        check(errand.state == NpcErrands.State.ACCEPTED, "the visit was ready before going");
        check(NpcErrands.targets(player, data).stream().anyMatch(target -> target.kind() == ErrandPackets.TARGET_PERSON),
                "the map does not show the person to visit");
        var at = relative.blockPosition();
        player.teleportTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
        NpcErrands.update(level.getServer(), data);
        check(errand.state == NpcErrands.State.READY_TO_TURN_IN, "reaching the relative did not count");
        check(NpcErrands.targets(player, data).stream().anyMatch(target -> target.kind() == ErrandPackets.TARGET_GIVER),
                "the map does not lead back to the giver");
        var back = giver.blockPosition();
        player.teleportTo(back.getX() + 1.5, back.getY(), back.getZ() + 0.5);
        check(NpcErrands.turnIn(player, data, errand) == null && coins(player) == errand.copper, "the visit was not paid");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void exploreErrandAndDeadPersonFails(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(0, 0, 4));
        var guard = resident(helper, new BlockPos(2, 2, 2), "barracks", village);
        var population = NpcPopulation.get(level);
        var data = NpcErrands.Data.get(level.getServer());
        check(NpcErrands.offer(level, data, population, village, definition -> definition.id().equals("guard_patrol")) == null,
                "no patrol was offered");
        var errand = errandOf(data, guard);
        var place = errand.place();
        check(place != null, "the patrol has no place");
        double distance = Math.sqrt(place.distSqr(new BlockPos(village.getX(), place.getY(), village.getZ())));
        check(distance >= 78 && distance <= 162, "the place is not 80–160 blocks away: " + distance);
        var player = player(helper, "rpg-scout");
        NpcSocial.setFriendship(player, guard, 30);
        check(NpcErrands.accept(player, data, errand) == null, "the patrol was not accepted");
        check(NpcErrands.targets(player, data).stream().anyMatch(target -> target.kind() == ErrandPackets.TARGET_PLACE
                && target.pos().equals(place)), "the map does not show the place");
        check(!NpcErrands.arrived(player, errand), "the player arrived without going");
        var start = player.position();
        player.teleportTo(place.getX() + 3.5, start.y, place.getZ() + 0.5);
        check(NpcErrands.arrived(player, errand), "standing at the place did not count");
        player.teleportTo(start.x, start.y, start.z);
        TestPlayers.leave(player);

        // A visit fails for good when the person to visit dies.
        var friend = resident(helper, new BlockPos(6, 2, 6), "home", village);
        data.lastGiver.remove(village.asLong());
        data.errands.remove(errand.id);
        check(NpcErrands.offer(level, data, population, village, definition -> definition.id().equals("neighbour_errand")) == null,
                "no neighbour errand was offered");
        var visit = data.errands.values().stream().filter(open -> ErrandCatalog.VISIT.equals(open.type)
                && open.village.equals(village)).findFirst().orElseThrow();
        var target = visit.person().equals(friend.getUUID()) ? friend : guard;
        var visitor = player(helper, "rpg-friend");
        visit.state = NpcErrands.State.ACCEPTED;
        visit.player = visitor.getUUID();
        population.died(population.residents.get(target.getUUID()));
        NpcErrands.update(level.getServer(), data);
        check(visit.state == NpcErrands.State.FAILED && !data.errands.containsKey(visit.id),
                "the visit did not fail when the person died");
        TestPlayers.leave(visitor);
        helper.succeed();
    }

    // A parcel goes to another workshop, is delivered on arrival and is paid back at the giver.
    @GameTest(template = PLATFORM)
    public static void transportParcelDeliveredAndPaid(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(1, 0, 5));
        var smith = resident(helper, new BlockPos(1, 2, 1), "smithy", village);
        var innkeeper = resident(helper, new BlockPos(7, 2, 7), "inn", village);
        var population = NpcPopulation.get(level);
        var data = NpcErrands.Data.get(level.getServer());
        data.lastGiver.put(village.asLong(), innkeeper.getUUID());
        check(NpcErrands.offer(level, data, population, village, definition -> definition.id().equals("shop_delivery")) == null,
                "no delivery was offered");
        var errand = errandOf(data, smith);
        check(innkeeper.getUUID().equals(errand.person()), "the parcel is not for the other workshop");

        var player = player(helper, "rpg-courier");
        TestPlayers.moveTo(helper, player, 2, 2, 2);
        NpcSocial.setFriendship(player, smith, 30);
        check(NpcErrands.accept(player, data, errand) == null, "the delivery was not accepted");
        check(NpcErrands.carries(player, errand), "accepting did not hand over the parcel");
        NpcErrands.update(level.getServer(), data);
        check(errand.state == NpcErrands.State.ACCEPTED, "the parcel counted as delivered at the start");
        var at = innkeeper.blockPosition();
        player.teleportTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5);
        NpcErrands.update(level.getServer(), data);
        check(errand.state == NpcErrands.State.READY_TO_TURN_IN, "reaching the innkeeper did not deliver the parcel");
        check(!NpcErrands.carries(player, errand), "the delivered parcel stayed with the player");
        var back = smith.blockPosition();
        player.teleportTo(back.getX() + 1.5, back.getY(), back.getZ() + 0.5);
        check(NpcErrands.turnIn(player, data, errand) == null && coins(player) == errand.copper, "the delivery was not paid");

        // An errand item whose errand is over vanishes.
        player.getInventory().add(rpg.medievalrpg.item.ErrandItem.of(ModItems.errandParcel(), UUID.randomUUID(), "Nobody"));
        NpcErrands.dropStaleItems(player, data);
        check(player.getInventory().countItem(ModItems.errandParcel()) == 0, "a stale parcel was kept");
        TestPlayers.leave(player);
        helper.succeed();
    }

    // An escorted neighbour follows the player and the errand is ready at the place; a lost keepsake appears there.
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void escortAndLostKeepsake(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(2, 0, 6));
        var walker = resident(helper, new BlockPos(2, 2, 2), "home", village);
        var population = NpcPopulation.get(level);
        var data = NpcErrands.Data.get(level.getServer());
        check(NpcErrands.offer(level, data, population, village, definition -> definition.id().equals("home_escort")) == null,
                "no escort was offered");
        var offered = errandOf(data, walker);
        check(offered.place() != null, "the escort has no place");
        // The drawn place is 30–60 blocks away, where the test has no loaded entities; bring it next to the platform.
        var escort = relocate(data, offered, helper.absolutePos(new BlockPos(12, 2, 12)));
        var place = escort.place();
        var player = player(helper, "rpg-escort");
        TestPlayers.moveTo(helper, player, 6, 2, 6);
        NpcSocial.setFriendship(player, walker, 30);
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        check(NpcErrands.accept(player, data, escort) == null, "the escort was not accepted");
        check(NpcErrands.escortLeader(level, walker.getUUID()) == player, "the neighbour does not follow the player");
        TestPlayers.moveTo(helper, player, 8, 2, 8);
        NpcErrands.follow(walker, player);
        check(walker.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET).isPresent(),
                "the neighbour does not walk after the player");
        NpcErrands.update(level.getServer(), data);
        check(escort.state == NpcErrands.State.ACCEPTED, "the escort was ready before arriving");
        // Near the place but still on the platform: the chunk beyond may not be loaded yet, and nobody is found there.
        walker.teleportTo(place.getX() - 4.5, walker.getY(), place.getZ() - 4.5);
        player.teleportTo(place.getX() - 2.5, walker.getY(), place.getZ() - 4.5);
        NpcErrands.update(level.getServer(), data);
        check(escort.state == NpcErrands.State.READY_TO_TURN_IN, "arriving with the neighbour did not count");
        check(NpcErrands.turnIn(player, data, escort) == null && coins(player) == escort.copper, "the escort was not paid");
        check(NpcErrands.escortLeader(level, walker.getUUID()) == null, "the neighbour still follows after the escort");

        resident(helper, new BlockPos(6, 2, 2), "home", village);
        data.lastGiver.put(village.asLong(), walker.getUUID());
        check(NpcErrands.offer(level, data, population, village,
                definition -> definition.id().equals("home_lost_keepsake")) == null, "no lost keepsake was offered");
        var search = relocate(data, data.errands.values().stream().filter(open -> open.is(ErrandCatalog.RECOVER)
                && open.village.equals(village)).findFirst().orElseThrow(), helper.absolutePos(new BlockPos(14, 2, 4)));
        var giver = (Villager) level.getEntity(search.giver);
        var spot = search.place();
        var seeker = player(helper, "rpg-seeker");
        NpcSocial.setFriendship(seeker, giver, 30);
        seeker.teleportTo(giver.getX() + 1, giver.getY(), giver.getZ());
        check(NpcErrands.accept(seeker, data, search) == null, "the search was not accepted");
        seeker.teleportTo(spot.getX() - 6.5, giver.getY(), spot.getZ() + 0.5);
        NpcErrands.update(level.getServer(), data);
        var lying = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(spot).inflate(12, 300, 12),
                item -> search.id.equals(rpg.medievalrpg.item.ErrandItem.errand(item.getItem())));
        check(lying.size() == 1, "the keepsake did not appear at the place (" + lying.size() + ")");
        NpcErrands.update(level.getServer(), data);
        check(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(spot).inflate(12, 300, 12),
                item -> search.id.equals(rpg.medievalrpg.item.ErrandItem.errand(item.getItem()))).size() == 1,
                "a second keepsake appeared");
        seeker.getInventory().add(lying.getFirst().getItem().copy());
        lying.getFirst().discard();
        NpcErrands.update(level.getServer(), data);
        check(search.state == NpcErrands.State.READY_TO_TURN_IN, "carrying the keepsake did not count");
        seeker.teleportTo(giver.getX() + 1, giver.getY(), giver.getZ());
        check(NpcErrands.turnIn(seeker, data, search) == null && coins(seeker) == search.copper, "the search was not paid");
        check(seeker.getInventory().countItem(ModItems.lostKeepsake()) == 0, "the keepsake was not handed back");
        TestPlayers.leave(player);
        TestPlayers.leave(seeker);
        helper.succeed();
    }

    // A version 2 errands.json keeps its own errands and gains the new default parcels, escorts and searches.
    @GameTest(template = PLATFORM)
    public static void errandCatalogVersionTwoGainsNewErrands(GameTestHelper helper) {
        try {
            var directory = java.nio.file.Files.createTempDirectory("medievalrpg-errands");
            var file = directory.resolve("errands.json");
            java.nio.file.Files.writeString(file, """
                    { "schema_version": 2, "interval_minutes": 10, "offer_minutes": 20,
                      "definitions": [ { "id": "custom_iron", "roles": ["smithy"], "type": "gather",
                        "target": "minecraft:iron_ingot", "min": 2, "max": 3 } ] }
                    """);
            var settings = new rpg.medievalrpg.config.ErrandSettings(file);
            settings.loadAtStartup();
            var catalog = settings.catalog();
            check(catalog.intervalMinutes() == 10, "the migration did not keep the file's values");
            check(catalog.definition("custom_iron").isPresent(), "the migration lost a custom errand");
            check(catalog.definition("shop_delivery").isPresent() && catalog.definition("home_escort").isPresent()
                    && catalog.definition("home_lost_keepsake").isPresent(), "the new errands were not added");
            check(catalog.definition("smith_iron").isEmpty(), "the migration added old default errands");
            check(java.nio.file.Files.exists(directory.resolve("errands.v2.json")), "no backup of version 2");
            settings.loadAtStartup();
            check(settings.catalog().definitions().size() == catalog.definitions().size(), "the migration ran twice");
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("temporary file: " + failure.getMessage());
        }
        helper.succeed();
    }

    /** The same open errand leading to {@code place} instead of the one drawn. */
    private static NpcErrands.Errand relocate(NpcErrands.Data data, NpcErrands.Errand errand, BlockPos place) {
        var moved = new NpcErrands.Errand(errand.id, errand.definition, errand.type, place.getX() + "," + place.getZ(),
                errand.count, errand.copper, errand.xp, errand.friendship, errand.timeLimitTicks, errand.giver,
                errand.giverName, new BlockPos(errand.village.getX(), place.getY(), errand.village.getZ()),
                errand.created, errand.offerUntil, errand.funded);
        moved.targetName = place.getX() + ", " + place.getZ();
        data.errands.put(moved.id, moved);
        return moved;
    }

    private static NpcErrands.Errand errandOf(NpcErrands.Data data, Villager villager) {
        return data.errands.values().stream().filter(errand -> errand.giver.equals(villager.getUUID())
                && errand.state.open()).findFirst().orElseThrow(() -> new GameTestAssertException("no open errand"));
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

    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        return player;
    }

    /** Copper the player carries as coins (the test players have no pouch). */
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
