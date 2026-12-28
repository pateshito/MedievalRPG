package rpg.medievalrpg.hold;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.dragon.Scorch;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.npc.Escorts;
import rpg.medievalrpg.npc.Siege;
import rpg.medievalrpg.npc.Townsfolk;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.village.Culture;
import rpg.medievalrpg.village.Settlements;

import java.util.List;
import java.util.UUID;

/** The villages the players found: what is a building, who comes to live there, what they make, and who attacks them. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class HoldTests {
    private static final String PLATFORM = "rpg_platform";
    private static final int WIDE = 34, FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private HoldTests() {}

    private static void check(boolean ok, String problem) {
        if (!ok) throw new GameTestAssertException(problem);
    }

    // ---- the ground

    /** A meadow high over the others; the place one stands at in its middle. */
    private static BlockPos meadow(GameTestHelper helper) {
        var at = helper.absolutePos(new BlockPos(4, 60, 4));
        // What another test that failed may have left.
        for (var hold : List.copyOf(Holds.get(helper.getLevel().getServer()).all())) Holds.get(helper.getLevel().getServer()).forget(helper.getLevel(), hold);
        fill(helper.getLevel(), at, false);
        fill(helper.getLevel(), at, true);
        // All of it has to be alive before anybody walks on it.
        var level = helper.getLevel();
        level.getServer().managedBlock(() -> level.isPositionEntityTicking(at.offset(-WIDE, 0, -WIDE)) && level.isPositionEntityTicking(at.offset(WIDE, 0, WIDE)) && level.isPositionEntityTicking(at.offset(-WIDE, 0, WIDE)) && level.isPositionEntityTicking(at.offset(WIDE, 0, -WIDE)));
        level.setDayTime(1_000);
        return at.above();
    }

    private static void fill(ServerLevel level, BlockPos at, boolean grass) {
        for (int x = at.getX() - WIDE - 16 >> 4; x <= at.getX() + WIDE + 16 >> 4; x++) for (int z = at.getZ() - WIDE - 16 >> 4; z <= at.getZ() + WIDE + 16 >> 4; z++) level.setChunkForced(x, z, grass);
        for (int x = -WIDE; x <= WIDE; x++) for (int z = -WIDE; z <= WIDE; z++) for (int y = -5; y <= (grass ? 0 : 30); y++) {
            var pos = at.offset(x, y, z);
            if (grass || !level.getBlockState(pos).isAir()) {
                level.removeBlockEntity(pos);
                level.setBlock(pos, !grass ? Blocks.AIR.defaultBlockState() : y == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState(), FLAGS);
            }
        }
    }

    private static ServerPlayer join(GameTestHelper helper, String name, Side side, BlockPos at) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        var identity = new CharacterIdentity(name, ResourceLocation.fromNamespaceAndPath("medievalrpg", side == Side.EVIL ? "orc" : "human"), ResourceLocation.fromNamespaceAndPath("medievalrpg", "warrior")).withSide(side);
        player.setData(ModAttachments.PLAYER_PROFILE, player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity).orElseThrow());
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20_000, 9));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }

    /** Four walls and a roof with a door to the south, and what is inside, by its place from the middle of the floor. */
    private static void room(ServerLevel level, BlockPos middle, int half, Object... things) {
        for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) for (int y = -1; y <= 3; y++) {
            boolean wall = Math.abs(x) == half || Math.abs(z) == half;
            level.setBlock(middle.offset(x, y, z), wall || y == 3 || y == -1 ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState(), FLAGS);
        }
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        level.setBlock(middle.offset(0, 0, half), door, FLAGS);
        level.setBlock(middle.offset(0, 1, half), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), FLAGS);
        for (int k = 0; k < things.length; k += 3) {
            var at = middle.offset((Integer) things[k], 0, (Integer) things[k + 1]);
            var block = (Block) things[k + 2];
            if (block instanceof BedBlock) {
                level.setBlock(at, block.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD).setValue(BedBlock.FACING, Direction.NORTH), FLAGS);
                level.setBlock(at.south(), block.defaultBlockState().setValue(BedBlock.PART, BedPart.FOOT).setValue(BedBlock.FACING, Direction.NORTH), FLAGS);
            } else level.setBlock(at, block.defaultBlockState(), FLAGS);
        }
    }

    private static void farm(ServerLevel level, BlockPos at) {
        level.setBlock(at, Blocks.COMPOSTER.defaultBlockState(), FLAGS);
        for (int x = 1; x <= 5; x++) for (int z = 0; z < 5; z++) {
            level.setBlock(at.offset(x, -1, z), Blocks.FARMLAND.defaultBlockState(), FLAGS);
            level.setBlock(at.offset(x, 0, z), Blocks.WHEAT.defaultBlockState(), FLAGS);
        }
    }

    private static Hold found(GameTestHelper helper, ServerPlayer lord, BlockPos middle) {
        room(helper.getLevel(), middle, 3, 0, -2, HoldThings.TABLE.get());
        String why = Holds.found(lord, middle.north(2), "Robledal", new ItemStack(Items.BLUE_BANNER));
        check(why.isEmpty(), "it cannot be founded: " + why);
        return Holds.get(lord.server).of(lord.getUUID());
    }

    private static void end(GameTestHelper helper, BlockPos middle, ServerPlayer... players) {
        var level = helper.getLevel();
        for (var hold : List.copyOf(Holds.get(level.getServer()).all())) for (var player : players) if (hold.owner.equals(player.getUUID())) Holds.abandon(player, hold);
        level.getEntitiesOfClass(Mob.class, new AABB(middle).inflate(60)).forEach(Mob::discard);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(middle).inflate(60)).forEach(ItemEntity::discard);
        for (var player : players) TestPlayers.leave(player);
        fill(level, middle.below(), false);
    }

    private static Villager settle(ServerLevel level, Hold hold, String calling) {
        var one = Strangers.send(level, hold, calling, 1);
        check(one != null, "nobody comes");
        String why = Strangers.settle(level, hold, one);
        check(why.isEmpty(), "they do not stay: " + why);
        return one;
    }

    private static void grown(ServerLevel level, Hold hold) {
        for (var one : Townsfolk.of(level, hold.center)) check(one.adult(), "a child came by itself");
    }

    // ---- the tests

    /** A hall has to have a roof, a door and room; then it is a village, with one for each player. */
    @GameTest(template = PLATFORM, batch = "hold_found", timeoutTicks = 200)
    public static void aVillageIsFounded(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = meadow(helper);
        var lord = join(helper, "HoldLord", Side.GOOD, middle);
        var table = middle.north(2);
        room(level, middle, 3, 0, -2, HoldThings.TABLE.get());
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setBlock(middle.offset(x, 3, z), Blocks.AIR.defaultBlockState(), FLAGS);
        check(Holds.why(lord, table).equals("roof"), "without a roof: " + Holds.why(lord, table));
        room(level, middle, 3, 0, -2, HoldThings.TABLE.get());
        for (int y = 0; y < 2; y++) level.setBlock(middle.offset(0, y, 3), Blocks.OAK_PLANKS.defaultBlockState(), FLAGS);
        check(Holds.why(lord, table).equals("door"), "without a door: " + Holds.why(lord, table));
        room(level, middle, 3, 0, -2, HoldThings.TABLE.get());
        for (int z = -2; z <= 2; z++) for (int y = 0; y < 2; y++) level.setBlock(middle.offset(3, y, z), Blocks.AIR.defaultBlockState(), FLAGS);
        check(Holds.why(lord, table).equals("walls"), "without a wall: " + Holds.why(lord, table));
        check(Holds.found(lord, table, "   ", ItemStack.EMPTY).equals("walls"), "it is founded anyway");
        var hold = found(helper, lord, middle);
        check(hold != null && hold.name.equals("Robledal") && hold.banner.is(Items.BLUE_BANNER) && hold.has(Kind.HALL), "it is not as it was founded: " + hold.buildings);
        var village = Settlements.get(level).containing(middle).orElseThrow();
        check(village.owned() && Settlements.get(level).all().stream().noneMatch(one -> one == village), "the world takes it for one of its own");
        check(Siege.begin(level, join(helper, "HoldRaider", Side.EVIL, middle), middle) != null, "it can be besieged with a banner");
        check(Holds.why(lord, table).equals("another"), "two for one player");
        var other = join(helper, "HoldOther", Side.GOOD, middle);
        check(Holds.why(other, table).equals("near"), "another one right there");
        check(!hold.member(other.getUUID()), "anybody is a member");
        hold.helpers.put(other.getUUID(), "HoldOther");
        check(Holds.member(level, hold.center, other.getUUID()), "a helper is not a member");
        // All of it is kept.
        settle(level, bed(level, hold, middle), "farm");
        var saved = Holds.get(level.getServer()).save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        var again = Holds.load(saved, level.registryAccess()).at(hold.center);
        check(again != null && again.name.equals(hold.name) && again.helpers.equals(hold.helpers) && again.buildings.size() == hold.buildings.size() && again.folk.size() == 1 && again.rank == hold.rank && again.news.size() == hold.news.size(), "it is not the same afterwards");
        var kept = Settlements.load(Settlements.get(level).save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()), level.registryAccess()).at(hold.center).orElseThrow();
        check(kept.owned() && kept.radius() == village.radius(), "its land is forgotten");
        for (var player : List.copyOf(level.getServer().getPlayerList().getPlayers())) if (player.getGameProfile().getName().equals("HoldRaider")) TestPlayers.leave(player);
        end(helper, middle, lord, other);
        helper.succeed();
    }

    private static Hold bed(ServerLevel level, Hold hold, BlockPos middle) {
        room(level, middle.offset(12, 0, 0), 3, -2, -2, Blocks.RED_BED, 2, -2, Blocks.RED_BED);
        Holds.look(level, hold, Integer.MAX_VALUE);
        return hold;
    }

    /** What is built is recognised, whoever comes stays, takes up a trade and makes things, and nothing is lost for want of food. */
    @GameTest(template = PLATFORM, batch = "hold_life", timeoutTicks = 2_400)
    public static void aVillageLives(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = meadow(helper);
        var lord = join(helper, "HoldLord", Side.GOOD, middle);
        var hold = found(helper, lord, middle);
        check(Strangers.waits(level, hold).equals("bed"), "there are beds already");
        bed(level, hold, middle);
        room(level, middle.offset(-12, 0, 0), 3, -2, -2, Blocks.BARREL, -1, -2, Blocks.BARREL, 1, -2, Blocks.BARREL);
        Holds.look(level, hold, Integer.MAX_VALUE);
        check(hold.buildings.size() == 2, "three barrels are no store: " + hold.buildings);
        level.setBlock(middle.offset(-10, 0, -2), Blocks.BARREL.defaultBlockState(), FLAGS);
        room(level, middle.offset(0, 0, -14), 3, 0, -2, Blocks.SMITHING_TABLE);
        farm(level, middle.offset(10, 0, 10));
        Holds.look(level, hold, Integer.MAX_VALUE);
        var smithy = hold.buildings.stream().filter(one -> one.kind() == Kind.SMITHY).findFirst().orElseThrow();
        check(smithy.lacks().equals("furnace") && smithy.wants() == 1, "the smithy does not say what it lacks: " + smithy.lacks());
        check(hold.has(Kind.STORE) && hold.has(Kind.FARM) && hold.whole(Kind.HOUSE).size() == 1 && hold.whole(Kind.HOUSE).getFirst().beds().size() == 2, "not everything is recognised: " + hold.buildings);
        check(Strangers.waits(level, hold).isEmpty() && Steward.free(level, hold) == 2, "there is no room");
        // One comes on foot.
        var one = Strangers.send(level, hold, "smithy", 2);
        check(one != null && Townsfolk.guest(one), "nobody comes");
        double far = one.position().distanceTo(middle.getCenter());
        check(far > 15, "they appear right there");
        helper.runAfterDelay(2, () -> check(Strangers.lines(one) != null && Strangers.lines(one).equals("guest.smithy") && Strangers.offers(lord, one) != 0, "they have nothing to say"));
        helper.succeedWhen(() -> {
            if (hold.folk.isEmpty()) {
                helper.assertTrue(one.position().distanceTo(hold.table.getCenter()) < 9, "they do not get there: " + one.blockPosition().subtract(middle));
                check(Strangers.settle(level, hold, one).isEmpty(), "they do not stay");
                var here = Townsfolk.find(level, one.getUUID());
                check(here != null && here.home() != null, "they have no bed");
                // There is no smithy to speak of: they do whatever there is.
                check(here.role().equals("farm"), "they do " + here.role());
                check(hold.folk(one.getUUID()).calling.equals("smithy"), "they forget what they are good at");
                level.setBlock(middle.offset(2, 0, -16), Blocks.FURNACE.defaultBlockState(), FLAGS);
                settle(level, hold, "farm");
                Holds.look(level, hold, Integer.MAX_VALUE);
                check(Townsfolk.of(level, hold.center).size() == 2 && Steward.free(level, hold) == 0, "two do not fit");
                check(Strangers.settle(level, hold, Strangers.send(level, hold, "inn", 1)).equals("bed"), "a third fits");
                check(Steward.assign(level, hold, one.getUUID(), Kind.SMITHY), "they cannot be told what to do");
                check(!Steward.assign(level, hold, one.getUUID(), Kind.INN), "they work where there is nothing");
                check(Townsfolk.find(level, one.getUUID()).role().equals("smithy"), "they do not do as they are told");
                hold.larder = 0;
                long before = hold.copper;
                Steward.close(level, hold, hold.day + 1);
                check(hold.copper > before, "nobody pays");
                Steward.arrange(level, hold);
                check(Steward.count(level, hold, stack -> stack.is(Items.IRON_INGOT)) > 0 && Steward.count(level, hold, stack -> stack.is(Items.WHEAT)) + Steward.count(level, hold, stack -> stack.is(Items.CARROT)) > 0, "nothing is made: " + hold.goods);
                check(hold.goods.isEmpty(), "it is not in the barrels: " + hold.goods);
                check(Townsfolk.of(level, hold.center).size() == 2, "somebody left");
                // What stops working is seen, and work is not lost with it.
                level.setBlock(middle.offset(0, 0, -16), Blocks.AIR.defaultBlockState(), FLAGS);
                Holds.look(level, hold, Integer.MAX_VALUE);
                check(!hold.has(Kind.SMITHY) && !Townsfolk.find(level, one.getUUID()).role().equals("smithy"), "they work in a smithy that is not there");
                grown(level, hold);
            }
            var view = Desk.view(lord, hold, true, "");
            check(view.people().size() == 2 && view.numbers()[rpg.medievalrpg.networking.HoldPackets.LORD] == 1, "the table does not show it");
            end(helper, middle, lord);
        });
    }

    /** Nobody dies there: whoever falls rests at home. Those of the village may build and break, and others may not. */
    @GameTest(template = PLATFORM, batch = "hold_wounds", timeoutTicks = 500)
    public static void nobodyDies(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = meadow(helper);
        var lord = join(helper, "HoldLord", Side.GOOD, middle);
        var hold = bed(level, found(helper, lord, middle), middle);
        var one = settle(level, hold, "barracks");
        room(level, middle.offset(-12, 0, 0), 3, 0, -2, Blocks.GRINDSTONE, 2, -2, Blocks.RED_BED);
        Holds.look(level, hold, Integer.MAX_VALUE);
        check(Townsfolk.find(level, one.getUUID()).role().equals("barracks") && hold.guarded, "there is no guard");
        check(Escort.may(lord, one), "they cannot be asked");
        Escort.ask(lord, one);
        check(Escorts.leader(one) != null && Escort.count(level, hold) == 1, "they do not come along");
        lord.teleportTo(level, middle.getX() + 0.5, middle.getY(), middle.getZ() + 26.5, 0, 0);
        lord.setOnGround(true);
        helper.runAfterDelay(120, () -> {
            check(one.distanceTo(lord) < 12, "they stay behind: " + one.distanceTo(lord) + " " + one.blockPosition().subtract(middle) + " " + Escorts.leader(one));
            var foe = net.minecraft.world.entity.EntityType.HUSK.create(level);
            foe.moveTo(lord.getX() + 3, lord.getY(), lord.getZ(), 0, 0);
            level.addFreshEntity(foe);
        });
        // The weakest guards need their time.
        helper.runAfterDelay(380, () -> {
            var husks = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, new AABB(middle).inflate(50));
            check(husks.isEmpty(), "they do not fight: " + husks.stream().map(foe -> foe.getHealth() + " at " + foe.blockPosition().subtract(middle)).toList() + " and the guard, " + one.getPersistentData().getString("medievalrpg:guard_kit") + " with " + one.getMainHandItem() + ", at " + one.blockPosition().subtract(middle) + ", the lord at " + lord.blockPosition().subtract(middle));
            one.hurt(level.damageSources().generic(), 5_000);
            check(one.isAlive() && hold.folk(one.getUUID()).wounded > 0 && Townsfolk.resting(level, one.getUUID()), "they are not wounded");
            check(Escorts.leader(one) == null && one.distanceToSqr(middle.getCenter()) < 20 * 20, "they are not at home: " + one.blockPosition().subtract(middle));
            check(!one.hurt(level.damageSources().generic(), 5), "they are struck while they are down");
            // Nor do those stay where they fell who are too tall for the house.
            var tall = Strangers.send(level, hold, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "giant"), "barracks", 1);
            check(tall != null && Strangers.settle(level, hold, tall).isEmpty(), "the giant does not stay");
            tall.teleportTo(lord.getX() - 2, lord.getY(), lord.getZ());
            tall.hurt(level.damageSources().generic(), 5_000);
            check(tall.distanceToSqr(middle.getCenter()) < 20 * 20 && level.noCollision(tall), "the giant is not at home: " + tall.blockPosition().subtract(middle));
            end(helper, middle, lord);
            helper.succeed();
        });
    }

    /** Whatever their people and their weapon, a guard who goes with somebody fights for them. */
    @GameTest(template = PLATFORM, batch = "hold_escort", timeoutTicks = 3_000)
    public static void everyGuardFightsAlong(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = meadow(helper);
        var lord = join(helper, "HoldLord", Side.GOOD, middle);
        var hold = bed(level, found(helper, lord, middle), middle);
        room(level, middle.offset(-12, 0, 0), 3, 0, -2, Blocks.GRINDSTONE, 2, -2, Blocks.RED_BED);
        Holds.look(level, hold, Integer.MAX_VALUE);
        lord.teleportTo(level, middle.getX() + 0.5, middle.getY(), middle.getZ() + 20.5, 0, 0);
        lord.setOnGround(true);
        var races = Townsfolk.peoples(Side.GOOD).keySet().stream().sorted().toList();
        check(races.size() >= 5, "there are only " + races);
        var last = new Villager[1];
        for (int k = 0; k <= races.size(); k++) {
            int which = k;
            helper.runAfterDelay(1 + k * 260L, () -> {
                if (which > 0) {
                    var race = races.get(which - 1);
                    var guard = last[0];
                    check(!guard.isRemoved(), race.getPath() + " is gone: " + guard.getRemovalReason() + " " + guard.blockPosition().subtract(middle) + " " + hold.folk.keySet().contains(guard.getUUID()) + " of " + hold.folk.size());
                    var husks = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, new AABB(middle).inflate(50));
                    if (!husks.isEmpty()) check(false, race.getPath() + " does not fight: " + husks.getFirst().getHealth() + " at " + husks.getFirst().blockPosition().subtract(middle) + ", they hold " + guard.getMainHandItem() + " at " + guard.blockPosition().subtract(middle) + " leader " + Escorts.leader(guard)
                            + " riding " + guard.getVehicle() + " data " + guard.getPersistentData());
                    check(!guard.getMainHandItem().isEmpty() && Escorts.leader(guard) != null, race.getPath() + " is unarmed or has left: " + guard.getMainHandItem() + " " + guard.isAlive() + " " + guard.isRemoved() + " " + Escorts.leader(guard) + " " + guard.getPersistentData());
                    Escort.dismiss(guard.getUUID());
                    Townsfolk.leave(level, guard.getUUID());
                    Steward.arrange(level, hold);
                    check(hold.folk.isEmpty(), "somebody is left");
                }
                if (which == races.size()) {
                    end(helper, middle, lord);
                    helper.succeed();
                    return;
                }
                var one = Strangers.send(level, hold, races.get(which), "barracks", 1);
                check(one != null && Strangers.settle(level, hold, one).isEmpty(), "they do not stay");
                one.teleportTo(lord.getX() - 2, lord.getY(), lord.getZ());
                var post = Townsfolk.find(level, one.getUUID());
                check(post.role().equals("barracks"), races.get(which).getPath() + " got " + post.role() + " among " + Townsfolk.of(level, hold.center).stream().map(o -> o.identity().race().getPath() + ":" + o.role() + ":" + o.work() + ":" + o.adult()).toList());
                Escort.ask(lord, one);
                last[0] = one;
                var foe = net.minecraft.world.entity.EntityType.HUSK.create(level);
                foe.moveTo(lord.getX() + 3, lord.getY(), lord.getZ(), 0, 0);
                // Whether the weakest of them wins is luck; here it only matters that they fight.
                foe.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).setBaseValue(0);
                level.addFreshEntity(foe);
            });
        }
    }

    /** The builder raises what they are told in the manner of every people, and all of it is what it should be. */
    @GameTest(template = PLATFORM, batch = "hold_builder", timeoutTicks = 1_200)
    public static void theBuilderKnowsEveryStyle(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = meadow(helper);
        var lord = join(helper, "HoldLord", Side.GOOD, middle);
        var hold = found(helper, lord, middle);
        var styles = Culture.Habitat.values();
        var problems = new StringBuilder();
        for (int k = 0; k <= styles.length; k++) {
            int which = k;
            helper.runAfterDelay(1 + k * 20L, () -> {
                if (which == styles.length) {
                    check(problems.isEmpty(), problems.toString());
                    end(helper, middle, lord);
                    helper.succeed();
                    return;
                }
                for (var kind : Masons.WORKS) {
                    var door = middle.offset(18, 0, 6);
                    String why = Masons.why(level, hold, kind, styles[which], door, Direction.SOUTH);
                    check(why.isEmpty(), "it cannot be built there: " + why);
                    var ground = level.getBlockState(door.below());
                    var plan = Masons.draw(level, kind, styles[which], door, Direction.SOUTH);
                    check(level.getBlockState(door).isAir() && level.getBlockState(door.below()) == ground && level.getBlockState(door.north(3).above(2)).isAir(), "drawing it leaves something behind");
                    Masons.begin(level, hold, kind, styles[which], door, Direction.SOUTH);
                    check(Masons.working(hold) && plan.size() > 100, "there is nothing to build");
                    Masons.hurry(level, hold);
                    var one = hold.buildings.stream().filter(built -> built.kind() == kind && !built.station().closerThan(middle, 7)).findFirst().orElse(null);
                    if (one == null || !one.whole() || kind == Kind.HOUSE && one.beds().size() < 2) problems.append(styles[which]).append(' ').append(kind).append(": ").append(one == null ? "none of " + hold.buildings.stream().map(Building::kind).toList() : one.lacks() + " " + one.has()).append("; ");
                    if (System.getProperty("medievalrpg.showHouses") != null || one != null && !one.whole() && kind == Kind.HOUSE) for (int y = 0; y < 3; y++) for (int z = -8; z <= 10; z++) {
                        var row = new StringBuilder("y" + y + " ");
                        for (int x = 10; x <= 27; x++) row.append(letter(level, middle.offset(x, y, z)));
                        System.out.println("HOUSE " + styles[which] + " " + row);
                    }
                    if (hold.buildings.size() > 2) problems.append(styles[which]).append(' ').append(kind).append(" is more than one thing: ").append(hold.buildings.stream().map(Building::kind).toList()).append("; ");
                    for (int x = 8; x <= 30; x++) for (int z = -12; z <= 14; z++) for (int y = -5; y <= 28; y++) {
                        var pos = middle.offset(x, y, z);
                        if (y >= 0 && level.getBlockState(pos).isAir()) continue;
                        level.removeBlockEntity(pos);
                        level.setBlock(pos, y >= 0 ? Blocks.AIR.defaultBlockState() : y == -1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState(), FLAGS);
                    }
                }
                var dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(middle).inflate(40, 70, 40), one -> one.getItem().getItem() instanceof net.minecraft.world.item.BlockItem).stream().map(one -> one.getItem() + " at " + one.blockPosition().subtract(middle) + " for " + one.tickCount).toList();
                check(dropped.isEmpty(), styles[which] + ": something is dropped: " + dropped);
            });
        }
    }

    private static char letter(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.isAir()) return Rooms.roof(level, pos) > 0 ? '.' : ' ';
        return state.getBlock() instanceof DoorBlock ? 'D' : state.getBlock() instanceof BedBlock ? 'B' : state.getCollisionShape(level, pos).isEmpty() ? ',' : state.isCollisionShapeFullBlock(level, pos) ? '#' : 'o';
    }

    /** Ordered with the plan it costs wood, stone and wages, and is raised little by little. */
    @GameTest(template = PLATFORM, batch = "hold_works", timeoutTicks = 6_000)
    public static void aHouseIsRaised(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = meadow(helper);
        var lord = join(helper, "HoldLord", Side.GOOD, middle);
        var hold = bed(level, found(helper, lord, middle), middle);
        var door = middle.offset(-12, 0, 6);
        check(Masons.order(lord, hold, Kind.HOUSE, Culture.Habitat.GROVE, door, Direction.SOUTH).equals("works.nobody"), "it builds itself");
        room(level, middle.offset(0, 0, -14), 3, 0, -2, Blocks.CARTOGRAPHY_TABLE, 1, -2, Blocks.CRAFTING_TABLE);
        Holds.look(level, hold, Integer.MAX_VALUE);
        var one = settle(level, hold, "builder");
        check(Townsfolk.find(level, one.getUUID()).role().equals("builder"), "nobody builds");
        check(Masons.order(lord, hold, Kind.HOUSE, Culture.Habitat.GROVE, door, Direction.SOUTH).equals("works.wood"), "it needs no wood");
        lord.getInventory().add(new ItemStack(Items.OAK_LOG, 40));
        lord.getInventory().add(new ItemStack(Items.COBBLESTONE, 60));
        check(Masons.order(lord, hold, Kind.HOUSE, Culture.Habitat.GROVE, door, Direction.SOUTH).equals("money"), "it is free");
        hold.copper = 1_000;
        check(!Masons.order(lord, hold, Kind.HOUSE, Culture.Habitat.GROVE, middle.offset(12, 0, 3), Direction.SOUTH).isEmpty(), "on top of another house");
        String why = Masons.order(lord, hold, Kind.HOUSE, Culture.Habitat.GROVE, door, Direction.SOUTH);
        check(why.isEmpty(), "it does not begin: " + why);
        check(hold.copper == 600 && Desk.carried(lord, stack -> stack.is(Items.OAK_LOG)) == 8 && Desk.carried(lord, stack -> stack.is(Items.COBBLESTONE)) == 12, "it costs something else: " + hold.copper + " " + Desk.carried(lord, stack -> stack.is(Items.OAK_LOG)));
        helper.runAfterDelay(400, () -> check(Masons.working(hold) && Masons.done(hold) > 5 && Masons.done(hold) < 60, "it goes at another pace: " + Masons.done(hold)));
        helper.succeedWhen(() -> {
            helper.assertTrue(!Masons.working(hold), "it is not finished: " + Masons.done(hold));
            check(hold.whole(Kind.HOUSE).size() == 2 && Steward.free(level, hold) >= 3, "it is no house: " + hold.buildings);
            check(!Townsfolk.resting(level, one.getUUID()), "the builder is hurt");
            end(helper, middle, lord);
        });
    }

    /** An army comes, is announced, and the village holds; what was burnt is known to mend. */
    @GameTest(template = PLATFORM, batch = "hold_army", timeoutTicks = 2_400)
    public static void anArmyIsDrivenOff(GameTestHelper helper) {
        attack(helper, Side.GOOD, "army", true);
    }

    /** The Crown goes for the villages of the Legion. */
    @GameTest(template = PLATFORM, batch = "hold_crown", timeoutTicks = 2_400)
    public static void theCrownComesToo(GameTestHelper helper) {
        attack(helper, Side.EVIL, "army", true);
    }

    @GameTest(template = PLATFORM, batch = "hold_pirates", timeoutTicks = 2_400)
    public static void piratesLand(GameTestHelper helper) {
        attack(helper, Side.GOOD, "pirates", true);
    }

    /** One that nobody defends is beaten, and nobody is lost for it. */
    @GameTest(template = PLATFORM, batch = "hold_beaten", timeoutTicks = 6_000)
    public static void aBeatenVillageRecovers(GameTestHelper helper) {
        attack(helper, Side.GOOD, "army", false);
    }

    private static void attack(GameTestHelper helper, Side side, String who, boolean fights) {
        var level = helper.getLevel();
        var middle = meadow(helper);
        var lord = join(helper, "HoldLord", side, middle);
        var hold = bed(level, found(helper, lord, middle), middle);
        check(hold.side == side, "it is of the other side");
        settle(level, hold, "farm");
        hold.rank = Rank.VILLAGE;
        Perils.threaten(level, hold, who, 60);
        check(Perils.threatened(hold) && !Perils.fighting(hold), "it is not announced");
        var seen = new java.util.HashSet<UUID>();
        helper.onEachTick(() -> {
            if (!Perils.fighting(hold)) return;
            for (var one : level.getEntitiesOfClass(Mob.class, new AABB(middle).inflate(60), one -> one.isAlive() && one.tickCount > 4 && !(one instanceof Villager villager && villager.getPersistentData().getLong("medievalrpg:village") == hold.center.asLong() && hold.folk.containsKey(villager.getUUID())))) {
                if (seen.add(one.getUUID()) && !fights) continue;
                if (!fights) continue;
                one.invulnerableTime = 0;
                one.hurt(lord.damageSources().playerAttack(lord), 5_000);
            }
            // Whoever does not fight is there all the same, but away from the square.
            if (!fights && lord.distanceToSqr(middle.getCenter()) < 24 * 24) lord.teleportTo(level, middle.getX() + 0.5, middle.getY() + 12, middle.getZ() + 30.5, 0, 0);
            if (!fights) lord.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(!Perils.threatened(hold), "it goes on: " + Perils.minutes(hold) + " " + Perils.battle(hold));
            check(seen.size() >= 4, "only " + seen.size() + " came");
            check(fights == (hold.weary == 0) && fights == hold.fame > 0, "it ended otherwise: " + hold.weary + " " + hold.fame);
            check(Townsfolk.of(level, hold.center).size() == 1, "somebody was lost");
            if (!fights) {
                check(Strangers.waits(level, hold).equals("weary"), "strangers come all the same");
                check(Scorch.left(level, hold.center) > 0, "nothing was burnt");
                Scorch.mendAll(level, hold.center);
                Holds.look(level, hold, Integer.MAX_VALUE);
                check(Scorch.left(level, hold.center) == 0 && hold.has(Kind.HALL) && hold.has(Kind.HOUSE), "it is not as it was: " + hold.buildings);
            }
            end(helper, middle, lord);
        });
    }

    /** A dragon burns its roofs: nobody loses their home for it, and in two days all is mended. */
    @GameTest(template = PLATFORM, batch = "hold_dragon", timeoutTicks = 4_000)
    public static void aDragonComes(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = meadow(helper);
        var lord = join(helper, "HoldLord", Side.GOOD, middle);
        var hold = bed(level, found(helper, lord, middle), middle);
        settle(level, hold, "farm");
        settle(level, hold, "farm");
        var away = rpg.medievalrpg.dragon.DragonTests.near(level, middle);
        check(rpg.medievalrpg.dragon.Raids.order(level, Holds.village(level, hold), 1) != null, "nobody comes");
        boolean[] burnt = {false};
        helper.onEachTick(() -> {
            if (!lord.isRemoved()) lord.setHealth(lord.getMaxHealth());
        });
        helper.succeedWhen(() -> {
            if (!burnt[0]) {
                helper.assertTrue(Scorch.left(level, hold.center) > 0, "nothing burns");
                check(rpg.medievalrpg.dragon.Raids.around(lord), "nobody sees it");
                Holds.look(level, hold, Integer.MAX_VALUE);
                check(level.getBlockState(hold.table).is(HoldThings.TABLE.get()) && hold.has(Kind.HALL) && hold.whole(Kind.HOUSE).size() == 1, "what is burnt is no building any more: " + hold.buildings);
                burnt[0] = true;
            }
            for (var dragon : level.getEntitiesOfClass(rpg.medievalrpg.dragon.Dragon.class, new AABB(middle).inflate(80))) if (dragon.getHealth() > dragon.getMaxHealth() * 0.6F) {
                dragon.invulnerableTime = 0;
                dragon.hurt(lord.damageSources().playerAttack(lord), 60);
            }
            helper.assertTrue(!rpg.medievalrpg.dragon.Raids.against(level, hold.center) && !rpg.medievalrpg.dragon.Raids.around(lord), "it is still there");
            check(Townsfolk.of(level, hold.center).size() == 2, "somebody was lost");
            Scorch.mendAll(level, hold.center);
            Holds.look(level, hold, Integer.MAX_VALUE);
            check(Scorch.left(level, hold.center) == 0 && hold.has(Kind.HALL) && hold.whole(Kind.HOUSE).getFirst().beds().size() == 2, "it is not as it was: " + hold.buildings);
            away.run();
            end(helper, middle, lord);
        });
    }

    /** It is asked for things and pays for them; it feasts, and goes up when it has what it takes. */
    @GameTest(template = PLATFORM, batch = "hold_fame", timeoutTicks = 200)
    public static void itIsHeardOf(GameTestHelper helper) {
        var level = helper.getLevel();
        var middle = meadow(helper);
        var lord = join(helper, "HoldLord", Side.GOOD, middle);
        var hold = bed(level, found(helper, lord, middle), middle);
        room(level, middle.offset(0, 0, -14), 3, -2, -2, Blocks.RED_BED, 2, -2, Blocks.RED_BED, 2, 1, Blocks.FLETCHING_TABLE, -2, 1, Blocks.OAK_LOG, -2, 2, Blocks.OAK_LOG, 1, 2, Blocks.OAK_LOG, 2, 2, Blocks.OAK_LOG);
        room(level, middle.offset(-12, 0, 0), 3, -2, -2, Blocks.BARREL, -1, -2, Blocks.BARREL, 1, -2, Blocks.BARREL, 2, -2, Blocks.BARREL);
        farm(level, middle.offset(10, 0, 10));
        level.setBlock(middle.offset(-8, 0, 12), Blocks.BELL.defaultBlockState(), FLAGS);
        for (int k = 0; k < 3; k++) level.setBlock(middle.offset(-10 + k * 2, 0, 15), Blocks.LANTERN.defaultBlockState(), FLAGS);
        Holds.look(level, hold, Integer.MAX_VALUE);
        check(hold.kinds() == 4 && Steward.free(level, hold) == 4, "it is not what was built: " + hold.buildings);
        for (int k = 0; k < 4; k++) settle(level, hold, "farm");
        check(hold.rank == Rank.VILLAGE, "it does not grow: " + hold.rank + " " + hold.people + " " + hold.kinds());
        check(Settlements.get(level).at(hold.center).orElseThrow().radius() == Rank.VILLAGE.radius, "it reaches no farther");
        hold.copper = 5_000;
        hold.larder = 40;
        String why = Festive.celebrate(lord, hold);
        check(why.isEmpty() && rpg.medievalrpg.npc.Festival.on(level, hold.center), "there is no feast: " + why);
        check(Festive.celebrate(lord, hold).equals("feast.on"), "two at once");
        rpg.medievalrpg.npc.Festival.end(level, hold.center);
        for (int k = 0; k < 12; k++) {
            Titles.ask(level, hold, 0);
            check(Titles.asked(hold) && !Titles.text(hold).getString().isEmpty(), "nothing is asked");
        }
        hold.charge = new net.minecraft.nbt.CompoundTag();
        hold.charge.putString("what", "goods");
        hold.charge.putString("item", "minecraft:wheat");
        hold.charge.putInt("count", 20);
        hold.charge.putLong("worth", 300);
        check(!Titles.deliver(lord, hold).isEmpty(), "it is paid for nothing");
        lord.getInventory().add(new ItemStack(Items.WHEAT, 24));
        long before = hold.copper;
        int fame = hold.fame;
        check(Titles.deliver(lord, hold).isEmpty() && hold.copper == before + 300 && hold.fame > fame && Desk.carried(lord, stack -> stack.is(Items.WHEAT)) == 4, "it is not paid");
        check(lord.getTabListDisplayName() != null && Titles.renown(lord.server, lord.getUUID()) > 0, "nobody knows their title");
        end(helper, middle, lord);
        check(Settlements.get(level).owned().isEmpty(), "it is not given up");
        helper.succeed();
    }
}
