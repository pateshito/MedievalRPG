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
import rpg.medievalrpg.robot.RobotChassis;
import rpg.medievalrpg.robot.RobotLedger;
import rpg.medievalrpg.robot.RobotMenu;
import rpg.medievalrpg.robot.RobotModule;
import rpg.medievalrpg.robot.RobotSlot;
import rpg.medievalrpg.robot.Robots;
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

    private static ServerPlayer gnome(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        become(player, Gnomes.RACE, ENGINEER);
        player.setData(ModAttachments.ROBOT_KIT, true);
        return player;
    }

    private static void become(ServerPlayer player, ResourceLocation race, ResourceLocation archetype) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        player.setData(ModAttachments.PLAYER_PROFILE,
                profile.createCharacter(new CharacterIdentity(player.getGameProfile().getName(), race, archetype)).orElseThrow());
    }

    /** A working robot of {@code owner} with a full boiler, with the owner in it. */
    private static SteamRobot robot(GameTestHelper helper, ServerPlayer owner, RobotModule... modules) {
        var robot = SteamRobot.place(helper.getLevel(), helper.absoluteVec(new Vec3(4.5, 2, 4.5)), 0, owner.getUUID());
        check(robot != null, "there was no room for the robot");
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

    private static LivingEntity zombie(GameTestHelper helper, double x, double z) {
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

    @GameTest(template = PLATFORM)
    public static void gnomeSetsOutWithTheParts(GameTestHelper helper) {
        var gnome = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-kit"));
        TestPlayers.moveTo(helper, gnome, 3, 2, 3);
        become(gnome, Gnomes.RACE, ENGINEER);
        gnome.tickCount = 6;
        helper.runAfterDelay(3, () -> gnome.tickCount = 27);
        gnome.tickCount = 7;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(gnome));
        for (var stack : Gnomes.kit()) {
            check(gnome.getInventory().countItem(stack.getItem()) == stack.getCount(), "the kit has no " + stack);
        }
        gnome.tickCount = 27;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(gnome));
        check(gnome.getInventory().countItem(Robots.FRAME.get()) == 1, "the kit was given twice");
        end(helper, gnome);
    }

    @GameTest(template = PLATFORM)
    public static void frameIsMendedIntoARobot(GameTestHelper helper) {
        var gnome = gnome(helper, "rpg-builder");
        var robot = SteamRobot.place(helper.getLevel(), helper.absoluteVec(new Vec3(5.5, 2, 5.5)), 0, gnome.getUUID());
        check(robot != null && robot.wrecked(), "a new frame should need mending");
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
            check(robot.pressure() > 60 && robot.pressure() < 130, "50 ticks of fire should make about 100 of pressure, not " + robot.pressure());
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
            check(other.getMaxHealth() - other.getHealth() >= 8, "the iron fist did " + (other.getMaxHealth() - other.getHealth()));
            check(robot.pressure() < robot.capacity(), "the fist spent no pressure");
            check(other.getLastHurtByMob() == gnome, "the blow is not the rider's");
            other.discard();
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
            check(gnome.getMainHandItem().isEmpty(), "the rider kept the drill in the hand");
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
        robot.setHealth(101);
        var tag = robot.saveWithoutId(new CompoundTag());
        var copy = Robots.ROBOT.get().create(helper.getLevel());
        copy.load(tag);
        check(copy.chassis() == RobotChassis.STEEL && copy.getHealth() == 101 && copy.getMaxHealth() == RobotChassis.STEEL.health, "the body changed: " + copy.getHealth());
        check(copy.module(RobotSlot.RIGHT_ARM) == RobotModule.SAW && copy.has(RobotModule.LARGE_BOILER), "the modules changed");
        check(copy.pressure() == 1600 && copy.capacity() == 1600, "the pressure changed: " + copy.pressure());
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
        check(use(gnome, "stoke") && robot.pressure() >= 440, "stoking gave " + robot.pressure());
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
        for (var item : Robots.items()) check(made.contains(item), "there is no recipe for " + item);
        helper.succeed();
    }

    /** The smithy of a gnome village sells the parts of a robot, and it can make everything it sells. */
    @GameTest(template = PLATFORM)
    public static void gnomeSmithySellsRobotParts(GameTestHelper helper) {
        var catalog = rpg.medievalrpg.economy.TradeCatalog.DEFAULT;
        var shop = catalog.shop("smithy", Gnomes.RACE);
        var sold = shop.sells().stream().map(offer -> BuiltInRegistries.ITEM.get(offer.item())).collect(java.util.stream.Collectors.toSet());
        for (var item : List.of(Robots.SCRAP.get(), Robots.GEAR.get(), Robots.BOILER.get(), Robots.WRENCH.get(), Robots.FRAME.get())) {
            check(sold.contains(item), "the gnome smithy does not sell " + item);
        }
        var human = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "human");
        check(catalog.shop("smithy", human) != shop, "every smithy sells robots");
        check(catalog.shop("farm", Gnomes.RACE) == catalog.shop("farm", human), "the other shops of the gnomes changed");
        helper.succeed();
    }
}
