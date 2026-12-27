package rpg.medievalrpg.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.RobotArms;
import rpg.medievalrpg.robot.RobotChassis;
import rpg.medievalrpg.robot.RobotLedger;
import rpg.medievalrpg.robot.RobotMenu;
import rpg.medievalrpg.robot.RobotModule;
import rpg.medievalrpg.robot.RobotPart;
import rpg.medievalrpg.robot.RobotSlot;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.robot.Specialty;
import rpg.medievalrpg.robot.SteamRobot;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The steam robot of the gnomes: building, fuel, riding, breaking down, modules, panel and the engineer's skills. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class RobotTests {
    private static final String PLATFORM = "rpg_platform";
    private static final ResourceLocation ENGINEER = id("engineer");

    private RobotTests() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    static ServerPlayer gnome(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        become(player, Gnomes.RACE, ENGINEER);
        return player;
    }

    static void become(ServerPlayer player, ResourceLocation race, ResourceLocation archetype) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        player.setData(ModAttachments.PLAYER_PROFILE,
                profile.createCharacter(new CharacterIdentity(player.getGameProfile().getName(), race, archetype)).orElseThrow());
    }

    /** A working robot of {@code owner} with a full boiler, with the owner in it. */
    private static SteamRobot robot(GameTestHelper helper, ServerPlayer owner, RobotModule... modules) {
        var robot = SteamRobot.place(helper.getLevel(), helper.absoluteVec(new Vec3(4.5, 2, 4.5)), 0, owner.getUUID());
        check(robot != null, "there was no room for the robot");
        robot.assemble();
        robot.repair(1000);
        for (var module : modules) fit(robot, module);
        robot.addPressure(5000);
        check(owner.startRiding(robot), "the owner could not ride the robot");
        return robot;
    }

    /** The robot of an engineer, as a wreck and next to it. */
    public static SteamRobot beside(GameTestHelper helper, ServerPlayer owner) {
        var robot = SteamRobot.place(helper.getLevel(), helper.absoluteVec(new Vec3(2, 2, 2)), 0, owner.getUUID());
        check(robot != null, "there was no room for the robot");
        robot.assemble();
        return robot;
    }

    /** Something to do for every skill: the robot works, with its owner in it, but is damaged and out of steam. */
    static void wearOut(SteamRobot robot, ServerPlayer owner) {
        robot.repair(1000);
        robot.setHealth(10);
        robot.spend(100_000);
        robot.addPressure(100);
        owner.stopRiding();
        robot.moveTo(owner.getX(), owner.getY(), owner.getZ(), 0, 0);
        check(owner.startRiding(robot, true), "the engineer could not get back in");
    }

    private static void fit(SteamRobot robot, RobotModule module) {
        for (var slot : RobotSlot.values()) {
            if (slot.accepts(module) && robot.modules().getItem(slot.ordinal()).isEmpty()) {
                robot.modules().setItem(slot.ordinal(), new ItemStack(Robots.item(module)));
                return;
            }
        }
        throw new GameTestAssertException("no place for " + module);
    }

    static LivingEntity zombie(GameTestHelper helper, double x, double z) {
        var zombie = EntityType.ZOMBIE.create(helper.getLevel());
        var at = helper.absoluteVec(new Vec3(x, 2, z));
        zombie.moveTo(at.x, at.y, at.z, 0, 0);
        zombie.setNoAi(true);
        zombie.setBaby(false);
        zombie.setSilent(true);
        helper.getLevel().addFreshEntity(zombie);
        return zombie;
    }

    private static void lookAt(ServerPlayer player, Vec3 target) {
        player.getVehicle().positionRider(player);
        var to = target.subtract(player.getEyePosition());
        player.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        player.setXRot((float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
    }

    private static void end(GameTestHelper helper, ServerPlayer player, SteamRobot... robots) {
        for (var robot : robots) robot.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    /** Like everybody else, a gnome has to make its first robot. */
    @GameTest(template = PLATFORM)
    public static void gnomeStartsWithNothing(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-newcomer");
        for (int tick = 1; tick <= 40; tick++) {
            gnome.tickCount = tick;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(gnome));
        }
        check(gnome.getInventory().isEmpty(), "a new gnome was given something");
        end(helper, gnome);
    }

    /** The headlamp lights the world around the robot, follows it, and leaves nothing behind. */
    @GameTest(template = PLATFORM, timeoutTicks = 140)
    public static void headlampLightsTheSurroundings(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-lamplighter");
        var robot = robot(helper, gnome, RobotModule.HEADLAMP);
        gnome.stopRiding();
        var level = helper.getLevel();
        var first = robot.blockPosition().above();
        var orphan = helper.absolutePos(new BlockPos(1, 3, 1));
        level.setBlockAndUpdate(orphan, Robots.LIGHT.get().defaultBlockState());
        helper.runAfterDelay(10, () -> {
            check(level.getBlockState(first).is(Robots.LIGHT.get()), "the robot gives no light");
            check(level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, first) == 15, "it is dark by the robot");
            check(!gnome.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION), "the headlamp still gives night vision");
            robot.teleportTo(robot.getX() + 2, robot.getY(), robot.getZ());
        });
        helper.runAfterDelay(50, () -> {
            check(level.getBlockState(first).isAir(), "the light stayed behind");
            check(level.getBlockState(robot.blockPosition().above()).is(Robots.LIGHT.get()), "the light did not follow the robot");
            check(level.getBlockState(orphan).isAir(), "a light without a robot did not go out");
            robot.modules().setItem(RobotSlot.BACK.ordinal(), ItemStack.EMPTY);
        });
        helper.runAfterDelay(55, () -> {
            check(level.getBlockState(robot.blockPosition().above()).isAir(), "it gives light without a headlamp");
            fit(robot, RobotModule.HEADLAMP);
        });
        helper.runAfterDelay(60, () -> {
            var last = robot.blockPosition().above();
            check(level.getBlockState(last).is(Robots.LIGHT.get()), "the lamp did not light again");
            robot.discard();
            check(level.getBlockState(last).isAir(), "a robot that is gone left its light");
            end(helper, gnome);
        });
    }

    /** A frame takes its pieces one by one, says what is missing, and comes apart again without losing any. */
    @GameTest(template = PLATFORM)
    public static void robotIsBuiltPieceByPiece(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-assembler");
        var robot = SteamRobot.place(helper.getLevel(), helper.absoluteVec(new Vec3(4.5, 2, 4.5)), 0, gnome.getUUID());
        check(robot != null && !robot.complete(), "a bare frame passes for a whole robot");
        robot.repair(1000);
        check(robot.wrecked(), "a frame without its pieces works");
        give(gnome, robot, Robots.ARM.get(), 3);
        check(gnome.getMainHandItem().getCount() == 1, "it should take two arms");
        give(gnome, robot, Robots.LEG.get(), 1);
        robot.openCustomInventoryScreen(gnome);
        check(!(gnome.containerMenu instanceof RobotMenu), "a frame has a panel");

        var tag = robot.saveWithoutId(new CompoundTag());
        var copy = Robots.ROBOT.get().create(helper.getLevel());
        copy.load(tag);
        check(!copy.complete() && copy.has(RobotPart.LEFT_ARM) && copy.has(RobotPart.RIGHT_LEG) && !copy.has(RobotPart.LEFT_LEG), "the pieces were not saved");
        tag.remove("Parts");
        copy.load(tag);
        check(copy.complete(), "the robots of before the pieces came apart");

        give(gnome, robot, Robots.LEG.get(), 1);
        give(gnome, robot, Robots.BOILER.get(), 1);
        check(robot.complete() && gnome.getMainHandItem().isEmpty(), "it is not whole with all its pieces");
        robot.repair(1000);
        check(!robot.wrecked(), "a whole and mended robot does not work");
        robot.discard();

        var other = SteamRobot.place(helper.getLevel(), helper.absoluteVec(new Vec3(4.5, 2, 4.5)), 0, gnome.getUUID());
        give(gnome, other, Robots.ARM.get(), 1);
        gnome.getInventory().clearContent();
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Robots.WRENCH.get()));
        gnome.setShiftKeyDown(true);
        other.interact(gnome, InteractionHand.MAIN_HAND);
        gnome.setShiftKeyDown(false);
        check(other.isRemoved() && gnome.getInventory().countItem(Robots.FRAME.get()) == 1 && gnome.getInventory().countItem(Robots.ARM.get()) == 1,
                "taking a frame apart lost its pieces");
        end(helper, gnome);
    }

    /** Offers {@code robot} the same piece {@code count} times. */
    private static void give(ServerPlayer gnome, SteamRobot robot, net.minecraft.world.item.Item piece, int count) {
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(piece, count));
        for (int i = 0; i < count; i++) robot.interact(gnome, InteractionHand.MAIN_HAND);
    }

    @GameTest(template = PLATFORM)
    public static void frameIsMendedIntoARobot(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-builder");
        var robot = SteamRobot.place(helper.getLevel(), helper.absoluteVec(new Vec3(5.5, 2, 5.5)), 0, gnome.getUUID());
        check(robot != null && robot.wrecked(), "a new frame should need mending");
        robot.assemble();
        check(!gnome.startRiding(robot), "a frame was ridden before mending it");
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Robots.WRENCH.get()));
        robot.interact(gnome, InteractionHand.MAIN_HAND);
        check(robot.wrecked() && robot.getHealth() == 1, "it was mended without scrap");
        gnome.getInventory().add(new ItemStack(Robots.SCRAP.get(), 16));
        for (int i = 0; i < 8 && robot.wrecked(); i++) {
            robot.interact(gnome, InteractionHand.MAIN_HAND);
            gnome.getCooldowns().removeCooldown(Robots.WRENCH.get());
        }
        int left = gnome.getInventory().countItem(Robots.SCRAP.get());
        check(!robot.wrecked() && left >= 10 && left < 16, "half of a scrap robot should take a few pieces, left " + left);
        check(RobotLedger.get(gnome.server).of(gnome.getUUID()).filter(entry -> entry.robot().equals(robot.getUUID()) && !entry.wreck()).isPresent(),
                "the robot was not written down");
        // One each: a second frame is refused.
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Robots.FRAME.get()));
        var floor = helper.absolutePos(new BlockPos(2, 1, 6));
        gnome.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(gnome, InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(floor.getCenter(), net.minecraft.core.Direction.UP, floor, false)));
        check(gnome.getMainHandItem().is(Robots.FRAME.get()), "a gnome placed a second robot");
        robot.discard();
        check(RobotLedger.get(gnome.server).of(gnome.getUUID()).isEmpty(), "a destroyed robot is still written down");
        end(helper, gnome);
    }

    @GameTest(template = PLATFORM)
    public static void onlyItsGnomeRidesIt(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-owner");
        var other = gnome(helper, "rpg-other-gnome");
        var human = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-human"));
        TestPlayers.moveTo(helper, human, 2, 2, 2);
        become(human, id("human"), id("warrior"));
        var robot = robot(helper, gnome);
        gnome.stopRiding();
        check(!other.startRiding(robot) && !human.startRiding(robot), "somebody else drove the robot");
        TestPlayers.leave(other);
        TestPlayers.leave(human);
        end(helper, gnome, robot);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void fuelMakesSteamOnlyWhileRidden(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-stoker");
        var robot = robot(helper, gnome);
        robot.spend(100_000);
        check(robot.pressure() == 0, "the boiler did not empty");
        gnome.stopRiding();
        robot.fuel().setItem(0, new ItemStack(Items.COAL, 4));
        robot.fuel().setItem(1, new ItemStack(Items.LAVA_BUCKET));
        helper.runAfterDelay(25, () -> {
            check(robot.pressure() == 0 && robot.fuel().getItem(0).getCount() == 4, "it burned fuel with nobody on it");
            check(gnome.startRiding(robot), "the owner could not get back in");
        });
        helper.runAfterDelay(75, () -> {
            check(robot.fuel().getItem(0).getCount() == 3 && robot.fire() > 0, "no coal was put in the fire");
            check(robot.pressure() > 50 && robot.pressure() < 95, "50 ticks of fire should make about 75 of pressure, not " + robot.pressure());
            check(robot.fuelLeft() == 4, "the gauge counts " + robot.fuelLeft() + " pieces of fuel");
            end(helper, gnome, robot);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 140)
    public static void robotTakesTheBlowsAndBreaksDown(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-pilot");
        var robot = robot(helper, gnome, RobotModule.IRON_FIST, RobotModule.CARGO_CHEST);
        robot.fuel().setItem(0, new ItemStack(Items.COAL, 7));
        robot.cargo().setItem(0, new ItemStack(Items.DIAMOND, 3));
        // Somebody who has just joined cannot be hurt for three seconds.
        helper.runAfterDelay(70, () -> blows(helper, gnome, robot));
    }

    private static void blows(GameTestHelper helper, ServerPlayer gnome, SteamRobot robot) {
        var enemy = zombie(helper, 6.5, 6.5);
        float health = gnome.getHealth(), metal = robot.getHealth();
        gnome.invulnerableTime = 0;
        gnome.hurt(gnome.damageSources().mobAttack(enemy), 10);
        check(gnome.getHealth() == health, "the rider was hurt");
        check(robot.getHealth() < metal && robot.getHealth() > metal - 10, "the robot should lose part of 10 behind its armour");
        gnome.hurt(gnome.damageSources().starve(), 1);
        check(gnome.getHealth() < health, "the robot cannot eat for its rider");
        robot.hurt(robot.damageSources().playerAttack(gnome), 50);
        check(!robot.wrecked(), "the owner wrecked the robot");
        robot.invulnerableTime = 0;
        robot.hurt(robot.damageSources().mobAttack(enemy), 5000);
        check(robot.isAlive() && robot.wrecked() && gnome.getVehicle() == null, "a robot without health should throw its rider and stay as a wreck");
        check(robot.fuel().getItem(0).getCount() == 7 && robot.cargo().getItem(0).getCount() == 3 && robot.has(RobotModule.IRON_FIST), "the wreck lost what it carried");
        robot.invulnerableTime = 0;
        check(!robot.hurt(robot.damageSources().mobAttack(enemy), 50) && robot.isAlive(), "a wreck was hurt");
        check(!gnome.startRiding(robot), "a wreck was ridden");
        robot.repair(robot.getMaxHealth() / 2);
        check(!robot.wrecked(), "it does not work after mending half of it");
        enemy.discard();
        end(helper, gnome, robot);
    }

    @GameTest(template = PLATFORM)
    public static void weaponsAreUselessToGnomes(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-swordless");
        var target = zombie(helper, 5.5, 3.5);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
        target.hurt(gnome.damageSources().playerAttack(gnome), 10);
        float sword = target.getMaxHealth() - target.getHealth();
        check(sword > 0 && sword < 4, "a blow of 10 from a gnome did " + sword);
        target.discard();
        var robot = robot(helper, gnome, RobotModule.IRON_FIST);
        var other = zombie(helper, 4.5, 7);
        other.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
        lookAt(gnome, other.getBoundingBox().getCenter());
        robot.hold(RobotSlot.RIGHT_ARM, true);
        helper.runAfterDelay(3, () -> {
            check(other.getMaxHealth() - other.getHealth() >= 6, "the iron fist did " + (other.getMaxHealth() - other.getHealth()));
            check(robot.pressure() < robot.capacity(), "the fist spent no pressure");
            check(other.getLastHurtByMob() == gnome, "the blow is not the rider's");
            other.discard();
            end(helper, gnome, robot);
        });
    }

    /** A click that ends before the arm moves still counts, also just before the arm has rested, but only once. */
    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void shortClicksMoveTheArm(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-clicker");
        var robot = robot(helper, gnome);
        int[] before = {robot.pressure()};
        robot.hold(RobotSlot.LEFT_ARM, true);
        robot.hold(RobotSlot.LEFT_ARM, false);
        helper.runAfterDelay(3, () -> {
            check(robot.pressure() < before[0] - 3, "a short click did nothing");
            before[0] = robot.pressure();
        });
        helper.runAfterDelay(12, () -> { // The claw rests for 16 ticks.
            robot.hold(RobotSlot.LEFT_ARM, true);
            robot.hold(RobotSlot.LEFT_ARM, false);
        });
        helper.runAfterDelay(14, () -> check(robot.pressure() >= before[0], "the arm did not rest"));
        helper.runAfterDelay(20, () -> {
            check(robot.pressure() < robot.capacity() - 3, "a click just before the arm had rested was lost");
            before[0] = robot.pressure();
        });
        helper.runAfterDelay(50, () -> {
            check(robot.pressure() >= before[0], "the arm goes on by itself");
            end(helper, gnome, robot);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void drillSawAndHarvesterWork(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-worker");
        var robot = robot(helper, gnome, RobotModule.DRILL, RobotModule.HARVESTER);
        for (int x = 3; x <= 5; x++) for (int y = 2; y <= 4; y++) helper.setBlock(new BlockPos(x, y, 7), Blocks.STONE);
        lookAt(gnome, helper.absoluteVec(new Vec3(4.5, 3.5, 7)));
        robot.hold(RobotSlot.RIGHT_ARM, true);
        helper.runAfterDelay(3, () -> {
            for (int x = 3; x <= 5; x++) for (int y = 2; y <= 4; y++) helper.assertBlockNotPresent(Blocks.STONE, new BlockPos(x, y, 7));
            // Whatever a neighbouring test leaves on the ground may have ended up there.
            check(!gnome.getMainHandItem().is(robot.chassis().drill), "the rider kept the drill in the hand");
            robot.hold(RobotSlot.RIGHT_ARM, false);
            for (int x = 3; x <= 5; x++) {
                helper.setBlock(new BlockPos(x, 1, 7), Blocks.FARMLAND);
                helper.setBlock(new BlockPos(x, 2, 7), ((CropBlock) Blocks.WHEAT).getStateForAge(7));
            }
            lookAt(gnome, helper.absoluteVec(new Vec3(4.5, 2.2, 7.5)));
            robot.hold(RobotSlot.LEFT_ARM, true);
        });
        helper.runAfterDelay(7, () -> {
            for (int x = 3; x <= 5; x++) {
                helper.assertBlockProperty(new BlockPos(x, 2, 7), CropBlock.AGE, 0);
                helper.setBlock(new BlockPos(x, 2, 7), Blocks.AIR);
            }
            robot.hold(RobotSlot.LEFT_ARM, false);
            robot.modules().setItem(RobotSlot.RIGHT_ARM.ordinal(), new ItemStack(Robots.item(RobotModule.SAW)));
            for (int y = 2; y <= 8; y++) helper.setBlock(new BlockPos(4, y, 7), Blocks.OAK_LOG);
            lookAt(gnome, helper.absoluteVec(new Vec3(4.5, 2.5, 7.5)));
            robot.hold(RobotSlot.RIGHT_ARM, true);
        });
        helper.runAfterDelay(30, () -> {
            for (int y = 3; y <= 8; y++) helper.assertBlockNotPresent(Blocks.OAK_LOG, new BlockPos(4, y, 7));
            end(helper, gnome, robot);
        });
    }

    @GameTest(template = PLATFORM)
    public static void panelFitsModulesAndUpgrades(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-mechanic");
        var robot = robot(helper, gnome);
        robot.openCustomInventoryScreen(gnome);
        check(gnome.containerMenu instanceof RobotMenu, "the panel did not open");
        var menu = (RobotMenu) gnome.containerMenu;
        gnome.getInventory().setItem(9, new ItemStack(Robots.item(RobotModule.CARGO_CHEST)));
        gnome.getInventory().setItem(10, new ItemStack(Items.COAL, 32));
        gnome.getInventory().setItem(11, new ItemStack(Items.DIRT, 5));
        int first = RobotSlot.values().length + SteamRobot.FUEL_SLOTS;
        menu.clicked(first + 1, 0, ClickType.QUICK_MOVE, gnome);
        check(robot.fuel().getItem(0).getCount() == 32, "coal did not go to the fuel store");
        menu.clicked(first + 2, 0, ClickType.QUICK_MOVE, gnome);
        check(robot.fuel().countItem(Items.DIRT) == 0, "dirt is not fuel");
        menu.clicked(first, 0, ClickType.QUICK_MOVE, gnome);
        check(robot.has(RobotModule.CARGO_CHEST), "the chest was not fitted");
        check(gnome.containerMenu instanceof RobotMenu changed && changed.cargo && changed != menu, "the panel did not grow with the chest");
        robot.cargo().setItem(3, new ItemStack(Items.EMERALD));
        gnome.containerMenu.clicked(RobotSlot.BACK.ordinal(), 0, ClickType.PICKUP, gnome);
        check(robot.has(RobotModule.CARGO_CHEST), "a chest with things inside was taken off");

        check(!gnome.containerMenu.clickMenuButton(gnome, RobotMenu.UPGRADE), "it was upgraded for free");
        for (var cost : RobotChassis.COPPER.costs) gnome.getInventory().add(new ItemStack(cost.item().get(), cost.count()));
        check(gnome.containerMenu.clickMenuButton(gnome, RobotMenu.UPGRADE) && robot.chassis() == RobotChassis.COPPER, "it was not upgraded");
        check(robot.getMaxHealth() == RobotChassis.COPPER.health && robot.getHealth() == robot.getMaxHealth(), "the copper body is not stronger");
        for (var cost : RobotChassis.COPPER.costs) check(gnome.getInventory().countItem(cost.item().get()) == 0, "the parts were not used");
        gnome.closeContainer();
        end(helper, gnome, robot);
    }

    @GameTest(template = PLATFORM)
    public static void robotIsSavedWhole(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-archivist");
        var robot = robot(helper, gnome, RobotModule.SAW, RobotModule.LARGE_BOILER, RobotModule.CARGO_CHEST);
        robot.setChassis(RobotChassis.STEEL);
        robot.addPressure(5000);
        robot.fuel().setItem(4, new ItemStack(Items.CHARCOAL, 9));
        robot.cargo().setItem(26, new ItemStack(Items.GOLD_INGOT, 2));
        robot.setHealth(71);
        var tag = robot.saveWithoutId(new CompoundTag());
        var copy = Robots.ROBOT.get().create(helper.getLevel());
        copy.load(tag);
        check(copy.chassis() == RobotChassis.STEEL && copy.getHealth() == 71 && copy.getMaxHealth() == RobotChassis.STEEL.health, "the body changed: " + copy.getHealth());
        check(copy.module(RobotSlot.RIGHT_ARM) == RobotModule.SAW && copy.has(RobotModule.LARGE_BOILER), "the modules changed");
        check(copy.pressure() == 1400 && copy.capacity() == 1400, "the pressure changed: " + copy.pressure());
        check(copy.fuel().getItem(4).getCount() == 9 && copy.cargo().getItem(26).getCount() == 2, "the stores changed");
        check(gnome.getUUID().equals(copy.getOwnerUUID()) && !copy.wrecked(), "the owner changed");
        end(helper, gnome, robot);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 160)
    public static void engineerSkillsActOnTheRobot(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-engineer");
        var skills = Medievalrpg.skills();
        var state = SkillService.state(gnome);
        for (var skill : SkillCatalog.get().of(ENGINEER)) state = state.unlock(skill.id());
        state = state.unlock(SkillCatalog.get().ultimate(ENGINEER).orElseThrow().id());
        gnome.setData(ModAttachments.SKILLS, state);
        check(use(gnome, "quick_fix") == false, "a skill of the robot worked without one");
        var robot = robot(helper, gnome, RobotModule.IRON_FIST);
        robot.setHealth(10);
        check(use(gnome, "quick_fix") && robot.getHealth() > 15, "quick fix mended nothing");
        robot.spend(100_000);
        check(use(gnome, "stoke") && robot.pressure() >= 290, "stoking gave " + robot.pressure());
        check(use(gnome, "overpressure") && robot.boost(SteamRobot.Boost.DAMAGE) > 0 && robot.boost(SteamRobot.Boost.SPEED) > 0, "no overpressure");
        check(use(gnome, "brace_plates") && use(gnome, "field_workshop"), "a boost was refused");
        check(!use(gnome, "steam_vent"), "the vent was wasted with nobody around");
        var enemy = zombie(helper, 6.5, 4.5);
        check(use(gnome, "steam_vent") && enemy.getHealth() < enemy.getMaxHealth(), "the vent burned nobody");
        check(use(gnome, "scrap_barrage"), "the barrage was refused");
        check(use(gnome, "ram"), "the charge was refused");
        enemy.discard();
        // The ultimate brings a wreck back.
        robot.breakDown();
        check(!use(gnome, "stoke") && robot.wrecked(), "a wreck was stoked");
        gnome.teleportTo(robot.getX() + 2, robot.getY(), robot.getZ());
        gnome.getData(ModAttachments.SKILL_COOLDOWNS).clear();
        Medievalrpg.vitals().synchronize(gnome, true);
        restore(gnome);
        check(skills.use(gnome, rpg.medievalrpg.player.skill.SkillState.ULTIMATE), "the ultimate was refused");
        check(!robot.wrecked() && robot.pressure() == robot.capacity(), "the colossus is still a wreck");
        // The whistle.
        TestPlayers.moveTo(helper, gnome, 3, 2, 3);
        robot.teleportTo(robot.getX() + 30, robot.getY() + 3, robot.getZ());
        check(use(gnome, "steam_whistle"), "the whistle was refused");
        helper.runAfterDelay(20, () -> {
            var found = helper.getLevel().getEntity(robot.getUUID());
            check(found != null && found.distanceTo(gnome) < 8, "the robot did not come");
            end(helper, gnome, robot);
        });
    }

    private static void restore(ServerPlayer player) {
        player.setData(ModAttachments.VITALS, rpg.medievalrpg.player.progression.Vitals.FULL);
    }

    private static boolean use(ServerPlayer player, String skill) {
        player.getData(ModAttachments.SKILL_COOLDOWNS).clear();
        restore(player);
        Medievalrpg.skills().equip(player, 0, Optional.of(id(skill)));
        return Medievalrpg.skills().use(player, 0);
    }

    @GameTest(template = PLATFORM)
    public static void everyPartCanBeMade(GameTestHelper helper) {
        var level = helper.getLevel();
        var made = new HashSet<net.minecraft.world.item.Item>();
        for (var recipe : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!recipe.id().getNamespace().equals(Medievalrpg.MODID)) continue;
            made.add(recipe.value().getResultItem(level.registryAccess()).getItem());
            check(recipe.value().getIngredients().stream().noneMatch(ingredient -> !ingredient.isEmpty() && ingredient.getItems().length == 0),
                    recipe.id() + " asks for something that does not exist");
        }
        var all = new java.util.ArrayList<>(Robots.items());
        all.addAll(rpg.medievalrpg.gadget.Gadgets.items());
        for (var item : all) check(made.contains(item), "there is no recipe for " + item);
        helper.succeed();
    }

    /** The smithy of a gnome village sells the parts of a robot, and it can make everything it sells. */
    @GameTest(template = PLATFORM)
    public static void gnomeSmithySellsRobotParts(GameTestHelper helper) {
        var catalog = rpg.medievalrpg.economy.TradeCatalog.DEFAULT;
        var shop = catalog.shop("smithy", Gnomes.RACE);
        var sold = shop.sells().stream().map(offer -> BuiltInRegistries.ITEM.get(offer.item())).collect(java.util.stream.Collectors.toSet());
        for (var item : List.of(Robots.SCRAP.get(), Robots.GEAR.get(), Robots.BOILER.get(), Robots.WRENCH.get(), Robots.FRAME.get(),
                Robots.ARM.get(), Robots.LEG.get())) {
            check(sold.contains(item), "the gnome smithy does not sell " + item);
        }
        var human = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "human");
        check(catalog.shop("smithy", human) != shop, "every smithy sells robots");
        check(catalog.shop("farm", Gnomes.RACE) == catalog.shop("farm", human), "the other shops of the gnomes changed");
        helper.succeed();
    }

    /** Through the eyes of the robot its rider looks, reaches and shoots from its front; on foot, from their own again. */
    @GameTest(template = PLATFORM)
    public static void riderSeesThroughTheRobot(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-periscope");
        var robot = robot(helper, gnome);
        gnome.setYRot(0);
        gnome.setYHeadRot(0);
        var own = gnome.getEyePosition();
        check(own.y > robot.getY() + 1.7, "the rider sits too low: " + (own.y - robot.getY()));
        robot.lookThrough(true);
        var eyes = gnome.getEyePosition();
        check(eyes.y < own.y && eyes.z > robot.getZ() + 0.5 && robot.getBoundingBox().contains(eyes), "the eyes are at " + eyes.subtract(robot.position()));
        check(eyes.distanceTo(gnome.getEyePosition(1)) < 0.01, "the crosshair does not match");
        gnome.stopRiding();
        check(Math.abs(gnome.getEyePosition().y - gnome.getEyeY()) < 0.001, "the gnome still looks from the robot");
        robot.discard();
        TestPlayers.leave(gnome);
        helper.succeed();
    }

    // ---- specialties

    private static void grow(ServerPlayer gnome, int level) {
        var profile = gnome.getData(ModAttachments.PLAYER_PROFILE);
        var state = profile.progression().orElseThrow();
        gnome.setData(ModAttachments.PLAYER_PROFILE, profile.withProgression(new rpg.medievalrpg.player.progression.ProgressionState(level, 0, state.earnedPoints(), state.revision(), state.invested())));
    }

    /** Has {@code specialty} at {@code level}; the robot hears of it within a second. */
    private static void specialise(ServerPlayer gnome, Specialty specialty, int level) {
        grow(gnome, level);
        gnome.setData(ModAttachments.SPECIALTY, Optional.of(specialty));
    }

    @GameTest(template = PLATFORM)
    public static void specialtyIsChosenAndChanged(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-chooser");
        check(!Specialty.choose(gnome, Specialty.ARTILLERY) && Specialty.of(gnome).isEmpty(), "a beginner chose a specialty");
        grow(gnome, 10);
        check(Specialty.choose(gnome, Specialty.ARTILLERY) && Specialty.ARTILLERY.rank(gnome) == 1, "the first choice was refused");
        check(!Specialty.choose(gnome, Specialty.ARTILLERY), "the same one was chosen again");
        check(!Specialty.choose(gnome, Specialty.BULWARK), "it was changed without paying");
        gnome.getInventory().setItem(5, new ItemStack(Robots.GEAR.get(), Specialty.CHANGE + 1));
        check(Specialty.choose(gnome, Specialty.BULWARK) && gnome.getInventory().countItem(Robots.GEAR.get()) == 1, "the change cost something else");
        check(Specialty.ARTILLERY.rank(gnome) == 0 && Specialty.BULWARK.rank(gnome) == 1, "it has the wrong specialty");
        grow(gnome, 30);
        check(Specialty.BULWARK.rank(gnome) == Specialty.RANKS, "level 30 does not give everything");
        var codec = Specialty.CODEC;
        for (var specialty : Specialty.values()) {
            check(codec.parse(net.minecraft.nbt.NbtOps.INSTANCE, codec.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, specialty).getOrThrow()).getOrThrow() == specialty, specialty + " is not saved");
        }
        var human = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-no-chooser"));
        become(human, id("human"), id("warrior"));
        specialise(human, Specialty.INVENTION, 30);
        check(Specialty.of(human).isEmpty() && Specialty.INVENTION.rank(human) == 0, "a human has the specialty of an engineer");
        check(!Specialty.choose(human, Specialty.BULWARK), "a human chose a specialty");
        TestPlayers.leave(human);
        TestPlayers.leave(gnome);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void bulwarkHoldsOnce(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-bulwark");
        var robot = robot(helper, gnome);
        float plain = robot.getMaxHealth();
        double speed = robot.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        robot.setHealth(plain / 2);
        specialise(gnome, Specialty.BULWARK, 30);
        helper.runAfterDelay(25, () -> {
            check(robot.specialty() == Specialty.BULWARK, "the robot was not told");
            check(Math.abs(robot.getMaxHealth() - plain * 1.2F) < 0.1 && Math.abs(robot.getHealth() - robot.getMaxHealth() / 2) < 0.6, "its health is " + robot.getHealth() + " of " + robot.getMaxHealth());
            check(robot.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) == speed, "its plates make it slower");
            robot.invulnerableTime = 0;
            robot.hurt(robot.damageSources().generic(), 1000);
            check(!robot.wrecked() && Math.abs(robot.getHealth() - robot.getMaxHealth() / 4) < 0.1 && gnome.getVehicle() == robot, "the plates did not hold: " + robot.getHealth());
            var saved = new CompoundTag();
            robot.addAdditionalSaveData(saved);
            var copy = new SteamRobot(Robots.ROBOT.get(), helper.getLevel());
            copy.readAdditionalSaveData(saved);
            check(copy.specialty() == Specialty.BULWARK && copy.getMaxHealth() == robot.getMaxHealth(), "the specialty was not saved with the robot");
            robot.invulnerableTime = 0;
            robot.hurt(robot.damageSources().generic(), 1000);
            check(robot.wrecked(), "the plates held twice in a row");
            end(helper, gnome, robot);
        });
    }

    @GameTest(template = PLATFORM)
    public static void gunnerHitsHarderAndDiggerDigsDeeper(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-digger");
        var robot = robot(helper, gnome, RobotModule.DRILL);
        for (int x = 3; x <= 5; x++) for (int y = 2; y <= 4; y++) for (int z = 7; z <= 8; z++) helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        grow(gnome, 30);
        double plain = RobotArms.damage(gnome, robot, 7);
        specialise(gnome, Specialty.ARTILLERY, 30);
        helper.runAfterDelay(22, () -> {
            check(Math.abs(RobotArms.damage(gnome, robot, 7) / plain - 1.15) < 0.001, "a gunner does " + RobotArms.damage(gnome, robot, 7) + " for " + plain);
            specialise(gnome, Specialty.EXCAVATION, 30);
        });
        helper.runAfterDelay(44, () -> {
            check(Math.abs(RobotArms.damage(gnome, robot, 7) / plain - 1) < 0.001, "a digger does " + RobotArms.damage(gnome, robot, 7) + " for " + plain);
            robot.addPressure(5000);
            lookAt(gnome, helper.absoluteVec(new Vec3(4.5, 3.5, 7)));
            robot.hold(RobotSlot.RIGHT_ARM, true);
        });
        helper.runAfterDelay(48, () -> {
            for (int x = 3; x <= 5; x++) for (int y = 2; y <= 4; y++) for (int z = 7; z <= 8; z++) helper.assertBlockNotPresent(Blocks.STONE, new BlockPos(x, y, z));
            int spent = robot.capacity() - robot.pressure();
            check(spent < 18 * RobotModule.DRILL.cost(), "the digger spent " + spent);
            end(helper, gnome, robot);
        });
    }

    @GameTest(template = PLATFORM)
    public static void inventorsMakeBetterGadgets(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-inventor");
        grow(gnome, 10);
        double plain = Gnomes.craft(gnome, 5);
        gnome.setData(ModAttachments.SPECIALTY, Optional.of(Specialty.INVENTION));
        check(Math.abs(Gnomes.craft(gnome, 5) / plain - 1.2) < 0.001, "an inventor makes " + Gnomes.craft(gnome, 5) + " of " + plain);
        TestPlayers.leave(gnome);
        helper.succeed();
    }

    /** What only one specialty can use does nothing for the others, and nobody loses what every engineer has. */
    @GameTest(template = PLATFORM)
    public static void exclusivesAreOnlyForTheirSpecialty(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-exclusive");
        var robot = robot(helper, gnome);
        var plain = robot.getMaxHealth();
        for (var module : RobotModule.values()) check(robot.opens(module) == (module.specialty() == null), "without a specialty: " + module);
        fit(robot, RobotModule.MORTAR);
        check(!robot.has(RobotModule.MORTAR) && robot.module(RobotSlot.RIGHT_ARM) == null, "the mortar works for anybody");
        specialise(gnome, Specialty.ARTILLERY, 10);
        helper.runAfterDelay(22, () -> {
            check(robot.has(RobotModule.MORTAR) && robot.opens(RobotModule.IRON_FIST), "a gunner cannot use a mortar or a fist");
            check(!robot.opens(RobotModule.SHOULDER_GUN) && !robot.opens(RobotModule.BORER), "a gunner of level 10 has too much");
            specialise(gnome, Specialty.INVENTION, 20);
        });
        helper.runAfterDelay(44, () -> {
            check(!robot.has(RobotModule.MORTAR) && !robot.modules().getItem(RobotSlot.RIGHT_ARM.ordinal()).isEmpty(), "the mortar of a former gunner works or was lost");
            check(robot.opens(RobotModule.CLOCKWORK_PILOT) && robot.getMaxHealth() == plain, "an inventor has no pilot, or a weaker robot");
            robot.openCustomInventoryScreen(gnome);
            var menu = gnome.containerMenu;
            check(menu instanceof rpg.medievalrpg.robot.RobotMenu, "the panel did not open");
            check(!menu.getSlot(RobotSlot.LEFT_ARM.ordinal()).mayPlace(new ItemStack(Robots.item(RobotModule.BORER))), "the panel takes the borer of another");
            check(menu.getSlot(RobotSlot.LEFT_ARM.ordinal()).mayPlace(new ItemStack(Robots.item(RobotModule.DRILL))), "the panel refuses a drill");
            end(helper, gnome, robot);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 140)
    public static void mortarBurstsAndShoulderGunShoots(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-mortar");
        var robot = robot(helper, gnome, RobotModule.MORTAR, RobotModule.SHOULDER_GUN);
        specialise(gnome, Specialty.ARTILLERY, 20);
        // With health to spare: with luck in its favour the shoulder gun could kill one before its time.
        var one = sturdy(helper, 4, 8);
        var two = sturdy(helper, 5.5, 8.5);
        helper.runAfterDelay(60, () -> {
            for (var zombie : new LivingEntity[]{one, two}) {
                check(zombie.isAlive(), "a zombie was gone too early: " + zombie.getRemovalReason() + ", " + zombie.getCombatTracker().getDeathMessage().getString());
            }
            check(one.getHealth() < one.getMaxHealth() || two.getHealth() < two.getMaxHealth(), "the shoulder gun did not shoot");
            robot.modules().setItem(RobotSlot.BACK.ordinal(), ItemStack.EMPTY);
            one.setHealth(200);
            two.setHealth(200);
            robot.addPressure(5000);
            lookAt(gnome, one.position());
            robot.hold(RobotSlot.RIGHT_ARM, true);
            robot.hold(RobotSlot.RIGHT_ARM, false);
        });
        helper.runAfterDelay(100, () -> {
            check(one.getHealth() < 198 && two.getHealth() < 198, "the shell left them at " + one.getHealth() + " and " + two.getHealth()
                    + " removed " + one.getRemovalReason() + " " + two.getRemovalReason() + " age " + one.tickCount + " " + two.tickCount + " at " + helper.relativeVec(one.position()) + helper.relativeVec(two.position()) + " robot " + helper.relativeVec(robot.position())
                    + " pressure " + robot.pressure() + " riding " + (gnome.getVehicle() == robot) + " look " + gnome.getYRot() + "/" + gnome.getXRot());
            one.discard();
            two.discard();
            end(helper, gnome, robot);
        });
    }

    @GameTest(template = PLATFORM)
    public static void borerDigsFiveByFiveAndProspectorPoints(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-borer");
        var robot = robot(helper, gnome, RobotModule.BORER, RobotModule.PROSPECTOR);
        for (int x = 2; x <= 6; x++) for (int y = 2; y <= 6; y++) helper.setBlock(new BlockPos(x, y, 7), Blocks.STONE);
        specialise(gnome, Specialty.EXCAVATION, 20);
        helper.runAfterDelay(22, () -> {
            check(robot.has(RobotModule.PROSPECTOR), "the prospector does not work");
            robot.addPressure(5000);
            lookAt(gnome, helper.absoluteVec(new Vec3(4.5, 4.5, 7)));
            robot.hold(RobotSlot.RIGHT_ARM, true);
        });
        helper.runAfterDelay(26, () -> {
            for (int x = 2; x <= 6; x++) for (int y = 2; y <= 6; y++) helper.assertBlockNotPresent(Blocks.STONE, new BlockPos(x, y, 7));
            gnome.setYRot(0); // To the south.
            var from = new BlockPos(0, 60, 0);
            var ahead = SteamRobot.bearing(gnome, from, new BlockPos(0, 60, 6));
            check(ahead.equals("6 m ↑"), "ahead is " + ahead);
            var right = SteamRobot.bearing(gnome, from, new BlockPos(-3, 56, 0));
            check(right.equals("5 m →▼4"), "to the right and below is " + right);
            end(helper, gnome, robot);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 140)
    public static void towerShieldAndReactivePlating(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-shield");
        var robot = robot(helper, gnome, RobotModule.TOWER_SHIELD, RobotModule.REACTIVE_PLATING);
        specialise(gnome, Specialty.BULWARK, 20);
        var front = shaded(helper, 4.5, 6.4);
        var behind = shaded(helper, 4.5, 2);
        helper.runAfterDelay(65, () -> {
            check(robot.has(RobotModule.TOWER_SHIELD) && robot.has(RobotModule.REACTIVE_PLATING), "a bulwark cannot use them");
            robot.spend(100_000); // Out of steam nothing bursts.
            robot.setYRot(0);
            var hits = new float[2];
            robot.addPressure(60);
            robot.hold(RobotSlot.RIGHT_ARM, true);
            helper.runAfterDelay(2, () -> {
                robot.setYRot(0);
                hits[0] = blow(robot, front);
                hits[1] = blow(robot, behind);
                check(hits[0] > 0 && hits[0] < hits[1] * 0.45, "the shield lets through " + hits[0] + " of " + hits[1]);
                check(front.getHealth() == front.getMaxHealth(), "the plates burst without steam");
                robot.addPressure(5000);
                blow(robot, front);
                check(front.getHealth() < front.getMaxHealth() && robot.pressure() < robot.capacity() - 90, "the plates did not burst");
                front.setHealth(front.getMaxHealth());
                front.invulnerableTime = 0;
                blow(robot, front);
                check(front.getHealth() == front.getMaxHealth(), "the plates burst again at once");
                front.discard();
                behind.discard();
                end(helper, gnome, robot);
            });
        });
    }

    /** One that the sun does not burn, for the tests that wait. */
    private static LivingEntity shaded(GameTestHelper helper, double x, double z) {
        var zombie = zombie(helper, x, z);
        zombie.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 1_000));
        return zombie;
    }

    private static LivingEntity sturdy(GameTestHelper helper, double x, double z) {
        var zombie = (net.minecraft.world.entity.monster.Zombie) shaded(helper, x, z);
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        zombie.setHealth(200);
        zombie.setPersistenceRequired();
        return zombie;
    }

    private static float blow(SteamRobot robot, LivingEntity from) {
        robot.repair(1000);
        robot.invulnerableTime = 0;
        robot.hurt(robot.damageSources().mobAttack(from), 10);
        return robot.getMaxHealth() - robot.getHealth();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 260)
    public static void clockworkPilotFollowsAndFights(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-pilot");
        var robot = robot(helper, gnome, RobotModule.CLOCKWORK_PILOT);
        specialise(gnome, Specialty.INVENTION, 20);
        helper.runAfterDelay(22, () -> {
            gnome.stopRiding();
            robot.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
            TestPlayers.moveTo(helper, gnome, 8, 2, 8);
        });
        helper.runAfterDelay(60, () -> {
            check(!robot.alone() && robot.distanceTo(gnome) > 7, "it follows without being wound up");
            gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Robots.GEAR.get()));
            robot.interact(gnome, InteractionHand.MAIN_HAND);
            check(gnome.getVehicle() == null && gnome.getMainHandItem().getCount() == 1, "the gear was used for something else");
        });
        var enemy = new LivingEntity[1];
        helper.runAfterDelay(150, () -> {
            check(robot.alone() && robot.distanceTo(gnome) < 6.5, "it stayed " + robot.distanceTo(gnome) + " away");
            enemy[0] = shaded(helper, 2.5, 5.5);
        });
        helper.runAfterDelay(240, () -> {
            check(enemy[0].getHealth() < enemy[0].getMaxHealth() && enemy[0].getLastHurtByMob() == gnome, "it did not fight");
            enemy[0].discard();
            end(helper, gnome, robot);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 160)
    public static void walkingMineRunsToTheEnemy(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-mines");
        TestPlayers.moveTo(helper, gnome, 1, 2, 1);
        var stack = new ItemStack(rpg.medievalrpg.gadget.Gadgets.WALKING_MINE.get(), 2);
        gnome.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var ground = helper.absolutePos(new BlockPos(2, 1, 2));
        var context = new net.minecraft.world.item.context.UseOnContext(gnome, InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(ground.getCenter().add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false));
        specialise(gnome, Specialty.ARTILLERY, 30);
        stack.useOn(context);
        check(stack.getCount() == 2, "a gunner used a walking mine");
        specialise(gnome, Specialty.INVENTION, 10);
        stack.useOn(context);
        check(stack.getCount() == 1, "an inventor could not use a walking mine");
        var enemy = shaded(helper, 7.5, 7.5);
        helper.runAfterDelay(130, () -> {
            check(enemy.getHealth() < enemy.getMaxHealth(), "the mine did not reach the enemy");
            enemy.discard();
            TestPlayers.leave(gnome);
            helper.succeed();
        });
    }
}
