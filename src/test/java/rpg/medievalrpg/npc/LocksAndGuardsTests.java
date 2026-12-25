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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.robot.SteamRobot;
import rpg.medievalrpg.stronghold.Faction;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.stronghold.Strongholds;
import rpg.medievalrpg.village.TestSettlement;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The locked chests of the villages, their thieves, and the guards that stand in for the iron golems. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class LocksAndGuardsTests {
    private static final String PLATFORM = "rpg_platform";
    private static final List<String> RACES = List.of("human", "elf", "dark_elf", "dwarf", "orc", "beastfolk", "goblin", "giant", "gnome");

    private LocksAndGuardsTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ResourceLocation race(String name) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name);
    }

    private static ServerPlayer player(GameTestHelper helper, String name, int x, int z) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, x, 2, z);
        return player;
    }

    private static Villager resident(GameTestHelper helper, BlockPos pos, String role, BlockPos village, String race) {
        var level = helper.getLevel();
        var villager = TestVillagers.spawn(level, helper.absolutePos(pos));
        var identity = new NpcIdentity("Test", race(race), "curious", false, 30, Optional.empty());
        villager.setData(ModAttachments.NPC_IDENTITY, Optional.of(identity));
        villager.getPersistentData().putString(NpcLife.ROLE, role);
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, "Tester", true, level.getGameTime() + 1_000_000);
        resident.village = village;
        resident.role = role;
        resident.work = helper.absolutePos(pos);
        NpcPopulation.get(level).add(resident);
        return villager;
    }

    private static Renegade soldier(GameTestHelper helper, BlockPos pos) {
        var soldier = Strongholds.type(Faction.ORC).create(helper.getLevel());
        soldier.moveTo(helper.absolutePos(pos).getBottomCenter());
        helper.getLevel().addFreshEntity(soldier);
        return soldier;
    }

    private static void leave(GameTestHelper helper, Villager... villagers) {
        for (var villager : villagers) {
            var population = NpcPopulation.get(helper.getLevel());
            var resident = population.residents.remove(villager.getUUID());
            population.living.remove(resident);
            GuardRobots.abandon(helper.getLevel(), villager);
            villager.discard();
        }
    }

    private static void use(ServerPlayer player, BlockPos pos) {
        player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static int picks(ServerPlayer player) {
        return player.getInventory().countItem(ModItems.lockpick());
    }

    @GameTest(template = PLATFORM)
    public static void villageChestsStayShut(GameTestHelper helper) {
        var level = helper.getLevel();
        var centre = helper.absolutePos(new BlockPos(4, 2, 4));
        var chest = helper.absolutePos(new BlockPos(4, 3, 4));
        level.setBlockAndUpdate(chest.below(), Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND));
        var hopper = (HopperBlockEntity) level.getBlockEntity(chest.below());
        var thief = player(helper, "LockThief", 5, 5);
        TestSettlement.during(level, centre, race("human"), () -> {
            use(thief, chest);
            check(thief.containerMenu == thief.inventoryMenu && VillageLocks.attempt(thief) == null, "the chest opened without a lockpick");
            thief.gameMode.destroyBlock(chest);
            check(level.getBlockState(chest).is(Blocks.CHEST), "a locked chest was broken");
            check(!HopperBlockEntity.suckInItems(level, hopper) && hopper.isEmpty(), "a hopper drained a locked chest");
            var blast = new java.util.ArrayList<>(List.of(chest, chest.above()));
            blast.removeIf(pos -> VillageLocks.sealed(level, pos));
            check(blast.equals(List.of(chest.above())), "a blast opens a locked chest");

            // One's own chest is one's own, in the village or out of it.
            var own = helper.absolutePos(new BlockPos(2, 2, 2));
            level.setBlockAndUpdate(own, Blocks.BARREL.defaultBlockState());
            check(VillageLocks.locked(level, own, thief), "the barrel of the village is not locked");
            level.getChunkAt(own).getData(ModAttachments.PLAYER_BUILT).add(own.asLong());
            check(!VillageLocks.locked(level, own, thief), "the player's barrel is locked");
            level.getChunkAt(own).getData(ModAttachments.PLAYER_BUILT).remove(own.asLong());
            level.removeBlock(own, false);
        });
        check(!VillageLocks.locked(level, chest, thief), "a chest far from any village is locked");
        check(HopperBlockEntity.suckInItems(level, hopper), "hoppers no longer work");
        TestPlayers.leave(thief);
        helper.succeed();
    }

    /** Villagers empty their hand after showing their wares: a guard gets the weapon back, and no arrow stops the game meanwhile. */
    @GameTest(template = PLATFORM)
    public static void guardsAreNeverUnarmed(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var kit : GuardKit.values()) {
            var guard = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
            kit.issue(guard);
            var weapon = guard.getMainHandItem().getItem();
            guard.setHealth(5);
            guard.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            var arrow = net.minecraft.world.entity.projectile.ProjectileUtil.getMobArrow(guard, new ItemStack(Items.ARROW), 1, NpcGuards.bow(guard.getMainHandItem()));
            check(arrow != null, "no arrow");
            kit.issue(guard);
            check(weapon != Items.AIR && guard.getMainHandItem().is(weapon) && guard.getHealth() == 5, kit + " stays unarmed, or is healed by it");
        }
        // Nor do they put it away to show somebody what they sell.
        var customer = player(helper, "GuardGazer", 5, 5);
        var guard = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
        guard.setPos(customer.position().add(1, 0, 0));
        guard.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.INTERACTION_TARGET, customer);
        check(!new net.minecraft.world.entity.ai.behavior.ShowTradesToPlayer(10, 20).tryStart(level, guard, level.getGameTime()), "they show their wares");
        helper.succeed();
    }

    /** What a guard shoots goes past whom they defend, and strikes the enemy behind. */
    @GameTest(template = PLATFORM, batch = "guard_shots")
    public static void shotsGoPastFriends(GameTestHelper helper) {
        var level = helper.getLevel();
        var foes = new java.util.ArrayList<net.minecraft.world.entity.monster.Husk>();
        for (int row = 0; row < 2; row++) {
            var guard = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.VILLAGER, new BlockPos(1, 2, 2 + row * 4));
            var friend = player(helper, "GuardFriend" + row, 3, 2 + row * 4);
            friend.setPos(guard.position().add(1.6, 0, 0));
            var foe = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(5, 2, 2 + row * 4));
            foe.setPos(guard.position().add(3.2, 0, 0));
            foes.add(foe);
            net.minecraft.world.entity.projectile.Projectile shot = row == 0 ? net.minecraft.world.entity.projectile.ProjectileUtil.getMobArrow(guard, new ItemStack(Items.ARROW), 1, new ItemStack(Items.BOW))
                    : new rpg.medievalrpg.robot.ScrapShot(level, guard, 4);
            check(NpcGuards.spares(shot, friend) == false, "one that is aimed at nobody spares somebody");
            NpcGuards.shoot(level, guard, foe, shot, 2.2F);
            check(NpcGuards.spares(shot, friend) && !NpcGuards.spares(shot, foe), "it would strike the wrong one");
        }
        helper.succeedWhen(() -> check(foes.stream().allMatch(foe -> foe.getHealth() < foe.getMaxHealth()), "the friend stops it: " + foes.stream().map(foe -> foe.getHealth()).toList()));
    }

    @GameTest(template = PLATFORM)
    public static void pickingBreaksPicksAndOpens(GameTestHelper helper) {
        var level = helper.getLevel();
        var chest = helper.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        var thief = player(helper, "PickThief", 5, 5);
        thief.getInventory().add(new ItemStack(ModItems.lockpick(), 2));
        TestSettlement.during(level, chest, race("human"), () -> {
            use(thief, chest);
            var attempt = VillageLocks.attempt(thief);
            check(attempt != null && thief.containerMenu == thief.inventoryMenu, "the lock cannot be picked");
            float wrong = attempt.sweet > 90 ? 0 : 180;
            for (int i = 0; i < attempt.tier.slips; i++) {
                check(picks(thief) == 2, "the pick broke before its time");
                attempt.nextTurn = 0;
                VillageLocks.turn(thief, wrong);
                VillageLocks.turn(thief, wrong); // Too soon: it does not count.
            }
            check(picks(thief) == 1, "the pick did not break");
            attempt.nextTurn = 0;
            VillageLocks.turn(thief, Float.NaN);
            check(attempt.opens == 0, "a nonsense angle opened the lock");
            VillageLocks.turn(thief, attempt.sweet);
            check(attempt.opens != 0 && thief.containerMenu == thief.inventoryMenu, "the right angle did nothing");
            attempt.opens = level.getGameTime();
            VillageLocks.tick(level, thief, attempt);
            check(thief.containerMenu instanceof ChestMenu, "the picked chest did not open");
            thief.closeContainer();
            VillageLocks.tick(level, thief, VillageLocks.attempt(thief));
            check(VillageLocks.attempt(thief) == null, "the thief is still watched with the chest closed");
            check(!VillageLocks.locked(level, chest, thief), "the lock closed at once");
            use(thief, chest);
            check(thief.containerMenu instanceof ChestMenu, "the open chest does not open again");
            thief.closeContainer();
            VillageLocks.stop(thief);

            var data = VillageLocks.Data.get(level);
            var saved = VillageLocks.Data.load(data.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()), level.registryAccess());
            check(saved.open(level, chest.asLong(), thief.getUUID()), "the picked lock was not saved");
            check(!saved.open(level, chest.asLong(), UUID.randomUUID()), "the lock is open for everybody");
        });
        check(VillageLocks.turned(0, 10) == 1 && VillageLocks.turned(10, 10) == 1 && VillageLocks.turned(11, 10) < 1
                && VillageLocks.turned(11, 10) > VillageLocks.turned(30, 10) && VillageLocks.turned(90, 10) == 0, "the lock does not guide the thief");
        var made = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(2, 1,
                List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.COPPER_INGOT))), level);
        check(made.isPresent() && made.get().value().getResultItem(level.registryAccess()).is(ModItems.lockpick()), "lockpicks cannot be made");
        TestPlayers.leave(thief);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void whoSeesTheThiefTells(GameTestHelper helper) {
        var level = helper.getLevel();
        var chest = helper.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        var thief = player(helper, "SeenThief", 5, 4);
        thief.getInventory().add(new ItemStack(ModItems.lockpick(), 4));
        var witness = resident(helper, new BlockPos(8, 2, 4), "home", chest, "human");
        TestSettlement.during(level, chest, race("human"), () -> {
            // East of the thief: looking further east they see nothing; looking west, everything.
            witness.setYHeadRot(-90);
            check(VillageLocks.notices(level, thief, witness) == 0, "seen by somebody with their back turned");
            witness.setYHeadRot(90);
            check(VillageLocks.notices(level, thief, witness) > 0, "not seen by somebody in front");

            use(thief, chest);
            var attempt = VillageLocks.attempt(thief);
            int liking = NpcSocial.friendship(thief, witness);
            int looks = 0;
            while (VillageLocks.attempt(thief) != null && looks++ < 40) {
                witness.setYHeadRot(90);
                VillageLocks.watch(level, thief, attempt);
            }
            check(looks > 3 && looks < 40, "caught after " + looks + " looks");
            check(NpcLaw.notoriety(level, chest, thief.getUUID()) >= NpcLaw.THEFT, "stealing was no crime");
            check(NpcSocial.friendship(thief, witness) <= Math.max(-100, liking + VillageLocks.ANGER), "the witness is not angry");

            // Nobody called: it is a crime, but they are not wanted. With the guards called, they are.
            NpcLaw.Data.get(level).villages.remove(chest.asLong());
            NpcGuards.clearAlert(level, chest, thief.getUUID());
            use(thief, chest);
            VillageLocks.caught(level, thief, VillageLocks.attempt(thief), witness, false);
            check(!NpcLaw.wanted(level, chest, thief) && !NpcGuards.alerted(level, chest), "wanted without anybody calling the guards");
            use(thief, chest);
            NpcLaw.Data.get(level).villages.remove(chest.asLong());
            VillageLocks.caught(level, thief, VillageLocks.attempt(thief), witness, true);
            check(NpcLaw.wanted(level, chest, thief) && NpcGuards.alertTarget(level, chest) == thief, "the guards were not called");
            check(VillageLocks.locked(level, chest, thief), "the thief who was caught still has the chest open");

            witness.getPersistentData().putString(NpcLife.ROLE, "barracks");
            check(VillageLocks.calls(thief, witness) == 1, "a guard may look the other way");
        });
        NpcLaw.Data.get(level).villages.remove(chest.asLong());
        NpcGuards.clearAlert(level, chest, thief.getUUID());
        leave(helper, witness);
        TestPlayers.leave(thief);
        helper.succeed();
    }

    /** Those who are in no register count too: the king, a sentry. And those who left the village do not. */
    @GameTest(template = PLATFORM)
    public static void anybodyOfTheVillageIsAWitness(GameTestHelper helper) {
        var level = helper.getLevel();
        var chest = helper.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        var thief = player(helper, "KnownThief", 5, 4);
        thief.getInventory().add(new ItemStack(ModItems.lockpick(), 4));
        var stranger = TestVillagers.spawn(level, helper.absolutePos(new BlockPos(8, 2, 4)));
        var gone = resident(helper, new BlockPos(7, 2, 5), "home", chest, "human");
        NpcPopulation.get(level).residents.get(gone.getUUID()).away = true;
        var second = resident(helper, new BlockPos(7, 2, 3), "home", chest, "human");
        TestSettlement.during(level, chest, race("human"), () -> {
            var witnesses = VillageLocks.awake(level, thief, chest, 12);
            check(witnesses.contains(stranger), "somebody without a record sees nothing");
            check(witnesses.contains(second) && !witnesses.contains(gone), "wrong witnesses: " + witnesses);
            int first = NpcSocial.friendship(thief, stranger), other = NpcSocial.friendship(thief, second);
            use(thief, chest);
            var attempt = VillageLocks.attempt(thief);
            for (int look = 0; look < 40 && VillageLocks.attempt(thief) != null; look++) {
                stranger.setYHeadRot(90);
                second.setYHeadRot(90);
                VillageLocks.watch(level, thief, attempt);
            }
            check(VillageLocks.attempt(thief) == null, "nobody caught the thief");
            check(NpcSocial.friendship(thief, stranger) < Math.max(-99, first) && NpcSocial.friendship(thief, second) < Math.max(-99, other),
                    "not all who saw it are angry");
        });
        NpcLaw.Data.get(level).villages.remove(chest.asLong());
        NpcGuards.clearAlert(level, chest, thief.getUUID());
        stranger.discard();
        leave(helper, gone, second);
        TestPlayers.leave(thief);
        helper.succeed();
    }

    /** The soldiers of the dark capital are no villagers, but they keep its chests like any guard. */
    @GameTest(template = PLATFORM)
    public static void theSoldiersOfTheLegionCatchThieves(GameTestHelper helper) {
        var level = helper.getLevel();
        var chest = helper.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        var thief = player(helper, "LegionThief", 5, 4);
        var identity = new CharacterIdentity("LegionThief", race("undead"), race("warrior")).withSide(Side.EVIL);
        thief.setData(ModAttachments.PLAYER_PROFILE, thief.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity).orElseThrow());
        thief.getInventory().add(new ItemStack(ModItems.lockpick(), 4));
        var soldier = soldier(helper, new BlockPos(8, 2, 4));
        var comrade = soldier(helper, new BlockPos(8, 2, 6));
        TestSettlement.during(level, chest, race("orc"), true, () -> {
            check(soldier.isAlliedTo(thief), "the soldier is no ally of the Legion");
            check(VillageLocks.awake(level, thief, chest, 12).contains(soldier), "the soldiers do not count");
            soldier.setYHeadRot(-90);
            check(VillageLocks.notices(level, thief, soldier) == 0, "seen by a soldier with their back turned");
            // A noise makes them turn round.
            soldier.eye(thief);
            for (int tick = 0; tick < 30; tick++) {
                soldier.tickCount++;
                soldier.tick();
            }
            check(VillageLocks.notices(level, thief, soldier) > 0, "the soldier did not look round");
            check(soldier.getTarget() != thief, "attacked before doing anything");

            use(thief, chest);
            var attempt = VillageLocks.attempt(thief);
            check(attempt != null, "the chest is not locked for one of the Legion");
            int looks = 0;
            while (VillageLocks.attempt(thief) != null && looks++ < 40) {
                soldier.setYHeadRot(90);
                VillageLocks.watch(level, thief, attempt);
            }
            check(looks > 2 && looks < 20, "caught after " + looks + " looks");
            check(NpcLaw.wanted(level, chest, thief), "a soldier who saw it let it pass");
            check(!soldier.isAlliedTo(thief) && soldier.getTarget() == thief && comrade.getTarget() == thief, "the soldiers do not go for the thief");

            // Once it is paid they leave them alone.
            NpcLaw.Data.get(level).villages.remove(chest.asLong());
            NpcGuards.clearAlert(level, chest, thief.getUUID());
            for (int tick = 0; tick < 21; tick++) {
                soldier.tickCount++;
                soldier.tick();
            }
            check(soldier.getTarget() != thief, "the soldier goes on after it was paid");
        });
        soldier.discard();
        comrade.discard();
        TestPlayers.leave(thief);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void everyRaceArmsItsGuards(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(4, 2, 4));
        var weapons = new java.util.HashSet<String>();
        for (var race : RACES) {
            var guard = resident(helper, new BlockPos(4, 2, 4), "barracks", village, race);
            var kit = GuardKit.of(guard);
            check(kit.name().equalsIgnoreCase(race), race + " fights as " + kit);
            kit.issue(guard);
            check(!guard.getMainHandItem().isEmpty() && guard.getMaxHealth() == (float) kit.health && guard.getHealth() == guard.getMaxHealth(),
                    race + " guard badly armed: " + guard.getMainHandItem() + ", " + guard.getMaxHealth());
            guard.setHealth(5);
            kit.issue(guard);
            check(guard.getHealth() == 5, "a guard was healed by dressing again");
            weapons.add(guard.getMainHandItem() + "/" + kit.damage);

            var target = EntityType.HUSK.create(level);
            target.setNoAi(true);
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
            target.setHealth(200);
            target.moveTo(guard.getX() + 1.4, guard.getY(), guard.getZ());
            level.addFreshEntity(target);
            guard.getPersistentData().remove("medievalrpg:guard_next_blow");
            NpcGuards.defend(level, guard, kit, target);
            check(kit.shoots() ? !level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, guard.getBoundingBox().inflate(3)).isEmpty()
                    : target.getHealth() < 200, race + " guard does not fight");
            level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, guard.getBoundingBox().inflate(3)).forEach(net.minecraft.world.entity.Entity::discard);
            target.discard();

            // They never call a golem.
            for (int i = 0; i < 20; i++) guard.spawnGolemIfNeeded(level, level.getGameTime(), 0);
            leave(helper, guard);
        }
        check(weapons.size() == RACES.size(), "two races fight alike: " + weapons);
        check(level.getEntitiesOfClass(IronGolem.class, new net.minecraft.world.phys.AABB(village).inflate(8)).isEmpty(), "a guard called a golem");
        helper.succeed();
    }

    // The gnome finds a robot, rides it, loses it to a beating that never reaches them, and mends it.
    @GameTest(template = PLATFORM, timeoutTicks = 1_800, batch = "guard_robot")
    public static void gnomeGuardsRideRobots(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(4, 2, 4));
        var guard = resident(helper, new BlockPos(4, 2, 4), "barracks", village, "gnome");
        var player = player(helper, "RobotEnvy", 1, 1);
        var broken = new boolean[1];
        helper.succeedWhen(() -> {
            if (!broken[0]) {
                var robot = GuardRobots.ridden(guard);
                check(robot != null, "the guard has no robot yet");
                check(robot.guard() == guard && robot.getControllingPassenger() == guard && guard.getNavigation() == robot.getNavigation(),
                        "the guard does not drive the robot");
                check(!player.startRiding(robot), "a player took the robot");
                float health = guard.getHealth(), frame = robot.getHealth();
                guard.hurt(level.damageSources().mobAttack(guard.getVehicle() instanceof SteamRobot other ? other : guard), 6);
                check(guard.getHealth() == health && robot.getHealth() < frame, "the robot does not take the blows");
                robot.breakDown();
                check(robot.wrecked() && guard.getVehicle() == null, "the broken robot keeps its guard");
                broken[0] = true;
            }
            var robot = GuardRobots.ridden(guard);
            check(robot != null && !robot.wrecked(), "the guard has not mended the robot yet");
            leave(helper, guard);
            check(robot.isRemoved(), "the robot outlived its guard");
            TestPlayers.leave(player);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 600, batch = "guard_sword")
    public static void swordsmanBeatsMonster(GameTestHelper helper) {
        fight(helper, "human");
    }

    @GameTest(template = PLATFORM, timeoutTicks = 600, batch = "guard_bow")
    public static void archerBeatsMonster(GameTestHelper helper) {
        fight(helper, "elf");
    }

    /** Left to themselves, the guard goes for the monster, kills it and lives. */
    private static void fight(GameTestHelper helper, String race) {
        var guard = resident(helper, new BlockPos(2, 2, 2), "barracks", helper.absolutePos(new BlockPos(4, 2, 4)), race);
        var husk = helper.spawn(EntityType.HUSK, new BlockPos(7, 2, 7));
        helper.succeedWhen(() -> {
            check(!husk.isAlive(), "the monster lives, with " + husk.getHealth());
            check(guard.isAlive(), "the guard fell");
            leave(helper, guard);
        });
    }

    @GameTest(template = PLATFORM)
    public static void barracksFillTheirRanks(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(4, 2, 4));
        var guard = resident(helper, new BlockPos(4, 2, 4), "barracks", village, "goblin");
        var population = new NpcPopulation();
        var resident = NpcPopulation.get(level).residents.get(guard.getUUID());
        population.add(resident);
        var enlisted = new int[1];
        NpcGuards.Enlister enlister = (where, garrison) -> {
            var recruit = new NpcPopulation.Resident(UUID.randomUUID(), resident.identity, "Recruit", true, 0);
            recruit.role = "barracks";
            recruit.work = garrison.work();
            recruit.village = garrison.village();
            population.add(recruit);
            enlisted[0]++;
            return true;
        };
        NpcGuards.recruit(level, population, enlister);
        check(enlisted[0] == 0, "guards came to a place that is no village");
        TestSettlement.during(level, village, race("goblin"), () -> {
            NpcGuards.recruit(level, population, enlister);
            check(enlisted[0] == GuardKit.GOBLIN.garrison - 1, enlisted[0] + " goblins joined");
            var saved = NpcPopulation.load(population.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()), level.registryAccess());
            check(saved.recruits.equals(population.recruits) && !saved.recruits.isEmpty(), "the recruits were not saved");
            population.died(population.living.getLast());
            NpcGuards.recruit(level, population, enlister);
            check(enlisted[0] == GuardKit.GOBLIN.garrison - 1, "a fallen guard was replaced at once");
            population.recruit(resident.work, level.getGameTime());
            NpcGuards.recruit(level, population, enlister);
            check(enlisted[0] == GuardKit.GOBLIN.garrison, "nobody took the place of the fallen guard");

            // A village left without barracks posts its guards in the square; an empty one has nobody to guard.
            var bare = new NpcPopulation();
            var posts = new java.util.ArrayList<NpcGuards.Garrison>();
            NpcGuards.recruit(level, bare, (where, garrison) -> posts.add(garrison));
            check(posts.isEmpty(), "guards came to an empty village");
            var neighbour = new NpcPopulation.Resident(UUID.randomUUID(), resident.identity, "Neighbour", true, 0);
            neighbour.role = "home";
            neighbour.village = village;
            bare.add(neighbour);
            NpcGuards.recruit(level, bare, (where, garrison) -> posts.add(garrison));
            check(posts.size() == GuardKit.GOBLIN.garrison && posts.getFirst().work().equals(village)
                    && posts.getFirst().race().equals(race("goblin")), "a village without barracks has no guards: " + posts);
        });
        leave(helper, guard);
        helper.succeed();
    }
}
