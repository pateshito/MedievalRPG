package rpg.medievalrpg.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gadget.CableHook;
import rpg.medievalrpg.gadget.CampStoveBlock;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.GadgetMenu;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.gadget.HandDrillItem;
import rpg.medievalrpg.gadget.Jetpack;
import rpg.medievalrpg.gadget.RivetTurret;
import rpg.medievalrpg.gadget.SteamMine;
import rpg.medievalrpg.gadget.SteamThrusters;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.Robots;

import java.util.UUID;

/** What gnomes have apart from their robot: the scrap armour with its gadgets, the bench, the jetpack and the tools. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class GadgetTests {
    private static final String PLATFORM = "rpg_platform";

    private GadgetTests() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ServerPlayer human(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        RobotTests.become(player, id("human"), id("warrior"));
        return player;
    }

    private static void wear(ServerPlayer player, Gadget gadget) {
        var piece = new ItemStack(Gadgets.armor(gadget.slot()));
        piece.set(Gadgets.FITTED.get(), gadget);
        player.setItemSlot(gadget.slot(), piece);
    }

    /** What the gadgets do in {@code ticks} ticks, right now. */
    private static void tick(ServerPlayer player, int ticks) {
        for (int i = 0; i < ticks; i++) {
            player.tickCount++;
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        }
    }

    private static void end(GameTestHelper helper, ServerPlayer... players) {
        for (var player : players) TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void gnomesStartWithSixHearts(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-frail");
        Medievalrpg.progression().restore(gnome);
        check(Math.abs(gnome.getMaxHealth() - 12) < 0.01, "a new gnome has " + gnome.getMaxHealth() + " of health");
        var races = rpg.medievalrpg.player.character.CharacterCatalog.loadBuiltIn().races();
        double own = races.get(Gnomes.RACE).multipliers().get(RpgAttribute.VITALITY);
        check(own == 0.6, "the vitality of the gnomes is " + own);
        races.forEach((race, data) -> check(race.equals(Gnomes.RACE) || data.multipliers().getOrDefault(RpgAttribute.VITALITY, 1.0) > own, race + " has less vitality than the gnomes"));
        end(helper, gnome);
    }

    /** Anybody is protected by the armour; the gadgets in it only work for gnomes. */
    @GameTest(template = PLATFORM)
    public static void gadgetsOnlyWorkForGnomes(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-tinkerer");
        var human = human(helper, "rpg-scrapper");
        double step = human.getAttributeValue(Attributes.STEP_HEIGHT);
        for (var player : new ServerPlayer[] {gnome, human}) {
            wear(player, Gadget.REINFORCED_PLATES);
            wear(player, Gadget.LEG_PISTONS);
            wear(player, Gadget.BOOT_SPRINGS);
            tick(player, 5);
        }
        check(human.getItemBySlot(EquipmentSlot.CHEST).canEquip(EquipmentSlot.CHEST, human), "a human cannot wear the armour");
        check(human.getAttributeValue(Attributes.STEP_HEIGHT) == step, "the pistons work for a human");
        check(gnome.getAttributeValue(Attributes.STEP_HEIGHT) >= 1, "a gnome with pistons does not climb a block");
        check(gnome.getAttribute(Attributes.ARMOR).hasModifier(id("reinforced_plates")) && !human.getAttribute(Attributes.ARMOR).hasModifier(id("reinforced_plates")),
                "the plates protect the wrong one");
        check(gnome.getAttribute(Attributes.JUMP_STRENGTH).hasModifier(id("boot_springs")), "the springs do nothing");
        gnome.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        gnome.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        tick(gnome, 5);
        check(!gnome.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(id("leg_pistons")) && !gnome.getAttribute(Attributes.JUMP_STRENGTH).hasModifier(id("boot_springs")),
                "a gadget works without wearing it");
        end(helper, gnome, human);
    }

    /** The bench puts gadgets in the pieces worn and takes them out, without making or losing any. */
    @GameTest(template = PLATFORM)
    public static void benchFitsGadgets(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-benchworker");
        var at = helper.absolutePos(new BlockPos(4, 2, 3));
        helper.getLevel().setBlockAndUpdate(at, Gadgets.BENCH.get().defaultBlockState());
        var hit = new net.minecraft.world.phys.BlockHitResult(at.getCenter(), net.minecraft.core.Direction.UP, at, false);
        var human = human(helper, "rpg-onlooker");
        helper.getLevel().getBlockState(at).useWithoutItem(helper.getLevel(), human, hit);
        check(!(human.containerMenu instanceof GadgetMenu), "a human uses the bench");
        helper.getLevel().getBlockState(at).useWithoutItem(helper.getLevel(), gnome, hit);
        check(gnome.containerMenu instanceof GadgetMenu, "the bench did not open");
        var menu = gnome.containerMenu;
        var bag = gnome.getInventory();
        bag.setItem(9, new ItemStack(Gadgets.item(Gadget.JETPACK)));
        bag.setItem(10, new ItemStack(Gadgets.item(Gadget.REINFORCED_PLATES)));
        bag.setItem(11, new ItemStack(Gadgets.item(Gadget.HELMET_LAMP)));
        bag.setItem(12, new ItemStack(Gadgets.armor(EquipmentSlot.CHEST)));
        menu.clicked(8, 0, ClickType.QUICK_MOVE, gnome);
        check(bag.countItem(Gadgets.item(Gadget.JETPACK)) == 1, "a gadget was fitted without armour");
        bag.setItem(0, ItemStack.EMPTY);
        bag.setItem(9, new ItemStack(Gadgets.item(Gadget.JETPACK)));
        menu.clicked(11, 0, ClickType.QUICK_MOVE, gnome);
        check(gnome.getItemBySlot(EquipmentSlot.CHEST).is(Gadgets.armor(EquipmentSlot.CHEST)), "the chestplate was not put on");
        menu.clicked(8, 0, ClickType.QUICK_MOVE, gnome);
        check(Gadgets.wears(gnome, Gadget.JETPACK) && bag.getItem(9).isEmpty(), "the jetpack was not fitted");
        menu.clicked(10, 0, ClickType.QUICK_MOVE, gnome);
        check(bag.getItem(11).is(Gadgets.item(Gadget.HELMET_LAMP)) || bag.countItem(Gadgets.item(Gadget.HELMET_LAMP)) == 1, "a lamp was lost");
        // Changing one gadget for another by hand.
        menu.clicked(9, 0, ClickType.PICKUP, gnome);
        menu.clicked(5, 0, ClickType.PICKUP, gnome);
        check(Gadgets.wears(gnome, Gadget.REINFORCED_PLATES) && menu.getCarried().is(Gadgets.item(Gadget.JETPACK)), "the gadgets were not swapped");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(5, 0, ClickType.QUICK_MOVE, gnome);
        check(Gadgets.in(gnome.getItemBySlot(EquipmentSlot.CHEST)) == null && bag.countItem(Gadgets.item(Gadget.REINFORCED_PLATES)) == 1, "the plates were not taken out once");
        var iron = new ItemStack(Items.IRON_CHESTPLATE);
        gnome.setItemSlot(EquipmentSlot.CHEST, iron);
        check(!menu.getSlot(5).mayPlace(new ItemStack(Gadgets.item(Gadget.JETPACK))), "a gadget fits in iron armour");
        gnome.closeContainer();
        end(helper, gnome, human);
    }

    /** Four seconds of flight on a piece of coal or so, and twice as long to cool down. */
    @GameTest(template = PLATFORM)
    public static void jetpackBurnsCoalAndOverheats(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-pilot-gnome");
        wear(gnome, Gadget.JETPACK);
        gnome.setPos(gnome.getX(), gnome.getY() + 3, gnome.getZ());
        gnome.setOnGround(false);
        var state = gnome.getData(ModAttachments.JETPACK);
        Jetpack.hold(gnome, true);
        tick(gnome, 5);
        check(state.heat() == 0, "it flies without coal");
        gnome.getInventory().add(new ItemStack(Items.COAL, 5));
        gnome.fallDistance = 6;
        tick(gnome, 1);
        check(state.heat() > 0 && gnome.getInventory().countItem(Items.COAL) == 4, "it did not burn a piece of coal");
        check(gnome.fallDistance == 0, "a stopped fall still hurts");
        tick(gnome, Jetpack.MAX_HEAT / 2 - 1);
        check(state.hot() && gnome.getInventory().countItem(Items.COAL) == 4, "it did not overheat after four seconds");
        tick(gnome, Jetpack.MAX_HEAT - 1);
        check(state.hot() && state.heat() == 1, "it works again while it is still hot, at " + state.heat());
        tick(gnome, 2);
        check(!state.hot() && state.heat() > 0, "it does not work again once cold");
        Jetpack.hold(gnome, false);
        tick(gnome, 10);
        check(state.heat() == 0, "it does not cool down");
        end(helper, gnome);
    }

    @GameTest(template = PLATFORM)
    public static void lampMagnetAndMendingArmWork(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-gadgeteer");
        var level = helper.getLevel();
        wear(gnome, Gadget.HELMET_LAMP);
        wear(gnome, Gadget.MENDING_ARM);
        wear(gnome, Gadget.SCRAP_MAGNET);
        var chest = gnome.getItemBySlot(EquipmentSlot.CHEST);
        chest.setDamageValue(chest.getMaxDamage() - 5);
        gnome.getInventory().add(new ItemStack(Robots.SCRAP.get(), 2));
        var there = helper.absoluteVec(new Vec3(6, 2, 3));
        var coin = new ItemEntity(level, there.x, there.y, there.z, new ItemStack(Items.GOLD_NUGGET), 0, 0, 0);
        level.addFreshEntity(coin);
        tick(gnome, 4);
        check(coin.getDeltaMovement().x < -0.1, "the magnet does not pull");
        coin.discard();
        var light = BlockPos.containing(gnome.getEyePosition());
        check(level.getBlockState(light).is(Robots.LIGHT.get()), "the lamp gives no light");
        tick(gnome, 200);
        check(chest.getDamageValue() < chest.getMaxDamage() * 0.8 && gnome.getInventory().countItem(Robots.SCRAP.get()) == 0,
                "the arm did not mend the armour: " + chest.getDamageValue() + " of " + chest.getMaxDamage());
        gnome.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        tick(gnome, 1);
        check(level.getBlockState(light).isAir(), "the light stayed after taking off the helmet");
        end(helper, gnome);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void gnomesFightAndDigWithoutARobot(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-gunner");
        var human = human(helper, "rpg-clumsy");
        TestPlayers.moveTo(helper, human, 1, 2, 1);
        var level = helper.getLevel();
        // The drill.
        var drill = new ItemStack(Gadgets.HAND_DRILL.get());
        var stone = Blocks.STONE.defaultBlockState();
        check(drill.getDestroySpeed(stone) <= 1, "the drill works without coal");
        human.getInventory().setItem(9, new ItemStack(Items.COAL));
        drill.inventoryTick(level, human, 0, true);
        check(HandDrillItem.fuel(drill) == 0, "a human got the drill going");
        gnome.getInventory().setItem(9, new ItemStack(Items.COAL));
        drill.inventoryTick(level, gnome, 0, true);
        check(HandDrillItem.fuel(drill) == HandDrillItem.COAL && gnome.getInventory().countItem(Items.COAL) == 0, "no coal was put in the drill");
        check(drill.getDestroySpeed(stone) > 6 && drill.isCorrectToolForDrops(stone) && !drill.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()),
                "the drill should dig like iron, only faster");
        drill.getItem().mineBlock(drill, level, stone, helper.absolutePos(new BlockPos(2, 1, 2)), gnome);
        check(HandDrillItem.fuel(drill) == HandDrillItem.COAL - 1, "digging burns nothing");
        // The gun.
        human.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Gadgets.RIVET_GUN.get()));
        human.getInventory().add(new ItemStack(Robots.SCRAP.get()));
        human.getMainHandItem().use(level, human, InteractionHand.MAIN_HAND);
        check(human.getInventory().countItem(Robots.SCRAP.get()) == 1, "a human fired the rivet gun");
        var target = RobotTests.zombie(helper, 3, 7);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Gadgets.RIVET_GUN.get()));
        gnome.getInventory().add(new ItemStack(Robots.SCRAP.get(), 2));
        gnome.setYRot(0);
        gnome.setXRot(0);
        gnome.getMainHandItem().use(level, gnome, InteractionHand.MAIN_HAND);
        check(gnome.getInventory().countItem(Robots.SCRAP.get()) == 1, "a shot should take a piece of scrap");
        helper.runAfterDelay(12, () -> {
            float shot = target.getMaxHealth() - target.getHealth();
            check(shot >= 4 && shot < 10, "a rivet did " + shot);
            target.setHealth(target.getMaxHealth());
            target.invulnerableTime = 0;
            gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Gadgets.STEAM_BOMB.get(), 2));
            gnome.getMainHandItem().use(level, gnome, InteractionHand.MAIN_HAND);
            check(gnome.getMainHandItem().getCount() == 1, "the bomb was not used up");
        });
        helper.runAfterDelay(40, () -> {
            check(target.getHealth() < target.getMaxHealth() - 2 && target.getRemainingFireTicks() > 0, "the bomb burned nobody: " + target.getHealth());
            helper.assertBlockPresent(level.getBlockState(helper.absolutePos(new BlockPos(3, 1, 7))).getBlock(), new BlockPos(3, 1, 7));
            check(gnome.getHealth() == gnome.getMaxHealth() && human.getHealth() == human.getMaxHealth(), "the bomb hurt a friend");
            target.discard();
            end(helper, gnome, human);
        });
    }

    /** Backpacks and pockets are not made any more: whoever still has one gets back what it held and what it was made of. */
    @GameTest(template = PLATFORM)
    public static void oldBackpacksGiveEverythingBack(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-packer");
        var bag = gnome.getInventory();
        wear(gnome, Gadget.BACKPACK);
        var chest = gnome.getItemBySlot(EquipmentSlot.CHEST);
        chest.setDamageValue(7);
        chest.set(Gadgets.STORED.get(), ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.DIAMOND, 5), new ItemStack(Robots.SCRAP.get(), 60))));
        // With no room, everything waits where it is.
        for (int i = 0; i < bag.items.size(); i++) bag.items.set(i, new ItemStack(Items.IRON_SWORD));
        tick(gnome, 40);
        check(chest.get(Gadgets.FITTED.get()) == Gadget.BACKPACK && chest.get(Gadgets.STORED.get()).nonEmptyStream().mapToInt(ItemStack::getCount).sum() == 65,
                "something was lost without room for it");
        check(Gadgets.in(chest) == null, "the backpack still counts as a gadget");
        for (int i = 0; i < 12; i++) bag.items.set(i, ItemStack.EMPTY);
        var pockets = new ItemStack(Gadgets.item(Gadget.LEG_POCKETS));
        pockets.set(Gadgets.STORED.get(), ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.EMERALD, 3))));
        bag.items.set(0, pockets);
        tick(gnome, 40);
        check(bag.countItem(Items.DIAMOND) == 5 && bag.countItem(Items.EMERALD) == 3 && bag.countItem(Robots.SCRAP.get()) == 63, "what was put away did not come back");
        check(bag.countItem(Items.LEATHER) == 8 && bag.countItem(Robots.GEAR.get()) == 3 && bag.countItem(Items.CHEST) == 1 && bag.countItem(Items.WHITE_WOOL) == 1
                && bag.countItem(Items.STRING) == 1, "the materials did not come back");
        check(bag.countItem(Gadgets.item(Gadget.LEG_POCKETS)) == 0 && !chest.has(Gadgets.FITTED.get()) && !chest.has(Gadgets.STORED.get()) && chest.getDamageValue() == 7,
                "the old gadgets are still there");
        tick(gnome, 40);
        check(bag.countItem(Items.LEATHER) == 8, "the materials came back twice");
        end(helper, gnome);
    }

    /** The thrusters throw their gnome where it walks, through the enemies, three times for a piece of coal. */
    @GameTest(template = PLATFORM)
    public static void thrustersRush(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-rusher");
        var human = human(helper, "rpg-envious");
        var zombie = RobotTests.zombie(helper, 4, 4);
        gnome.setPos(zombie.position().add(-0.8, 0, 0));
        for (var player : new ServerPlayer[]{gnome, human}) wear(player, Gadget.STEAM_THRUSTERS);
        human.getInventory().add(new ItemStack(Items.COAL));
        SteamThrusters.rush(human, -90);
        check(human.getInventory().countItem(Items.COAL) == 1 && human.getDeltaMovement().horizontalDistance() < 0.1, "the thrusters work for a human");
        SteamThrusters.rush(gnome, -90);
        check(gnome.getDeltaMovement().horizontalDistance() < 0.1, "they work without coal");
        gnome.getInventory().add(new ItemStack(Items.COAL, 2));
        gnome.fallDistance = 9;
        SteamThrusters.rush(gnome, -90);
        check(gnome.getDeltaMovement().x > 1 && gnome.fallDistance == 0, "no rush: " + gnome.getDeltaMovement());
        tick(gnome, 1);
        float left = zombie.getHealth();
        check(left < zombie.getMaxHealth() && zombie.getRemainingFireTicks() > 0, "the enemy in the way was not scalded");
        gnome.setDeltaMovement(Vec3.ZERO);
        SteamThrusters.rush(gnome, -90);
        check(gnome.getDeltaMovement().equals(Vec3.ZERO), "they do not need to cool down");
        for (int i = 0; i < 3; i++) {
            gnome.getCooldowns().removeCooldown(Gadgets.item(Gadget.STEAM_THRUSTERS));
            SteamThrusters.rush(gnome, 0);
        }
        check(gnome.getInventory().countItem(Items.COAL) == 0, "four rushes should take two pieces of coal");
        zombie.discard();
        end(helper, gnome, human);
    }

    @GameTest(template = PLATFORM)
    public static void divingHelmetAndValveBurnCoal(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-diver");
        wear(gnome, Gadget.DIVING_HELMET);
        var helmet = gnome.getItemBySlot(EquipmentSlot.HEAD);
        check(!Gadgets.breathes(gnome), "it breathes without coal");
        for (int y = 2; y < 5; y++) helper.setBlock(new BlockPos(3, y, 3), Blocks.WATER);
        gnome.getInventory().add(new ItemStack(Items.COAL, 2));
        gnome.setAirSupply(100);
        for (int i = 0; i < 40; i++) {
            gnome.baseTick();
            tick(gnome, 1);
        }
        check(gnome.isEyeInFluid(net.minecraft.tags.FluidTags.WATER), "the diver is not under water");
        check(gnome.getInventory().countItem(Items.COAL) == 1 && helmet.has(Gadgets.FUEL.get()), "no coal was put in the helmet");
        check(gnome.getAirSupply() > 100, "the diver is drowning, with air for " + gnome.getAirSupply());
        for (int y = 2; y < 5; y++) helper.setBlock(new BlockPos(3, y, 3), Blocks.AIR);
        // The valve.
        wear(gnome, Gadget.SAFETY_VALVE);
        var zombie = RobotTests.zombie(helper, 3, 5);
        gnome.setHealth(gnome.getMaxHealth());
        gnome.invulnerableTime = 0;
        gnome.hurt(gnome.damageSources().genericKill(), 1); // Gets past the protection of whoever has just joined.
        check(zombie.getHealth() == zombie.getMaxHealth() && gnome.getInventory().countItem(Items.COAL) == 1, "the valve burst with a scratch");
        gnome.setHealth(3);
        gnome.invulnerableTime = 0;
        gnome.hurt(gnome.damageSources().genericKill(), 1); // Gets past the protection of whoever has just joined.
        check(zombie.getHealth() < zombie.getMaxHealth() && gnome.getInventory().countItem(Items.COAL) == 0, "the valve did not burst");
        check(gnome.getCooldowns().isOnCooldown(Gadgets.item(Gadget.SAFETY_VALVE)), "the valve needs no time to recharge");
        zombie.discard();
        end(helper, gnome);
    }

    @GameTest(template = PLATFORM)
    public static void clawsForgetTheFall(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-climber");
        for (int y = 2; y < 7; y++) helper.setBlock(new BlockPos(3, y, 4), Blocks.STONE);
        var at = helper.absoluteVec(new Vec3(3.5, 4, 4 - gnome.getBbWidth() / 2 - 0.01));
        gnome.setPos(at);
        gnome.setOnGround(false);
        gnome.fallDistance = 8;
        tick(gnome, 1);
        check(gnome.fallDistance == 8, "a wall stops a fall without claws");
        wear(gnome, Gadget.CLIMBING_CLAWS);
        check(Gadgets.atWall(gnome), "the wall was not found");
        tick(gnome, 1);
        check(gnome.fallDistance == 0, "the claws do not stop the fall");
        end(helper, gnome);
    }

    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void cableHookBitesAndLetsGo(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-climbing-hook");
        var level = helper.getLevel();
        for (int y = 2; y < 6; y++) helper.setBlock(new BlockPos(3, y, 7), Blocks.STONE);
        gnome.setYRot(0);
        gnome.setXRot(0);
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Gadgets.CABLE_HOOK.get()));
        gnome.getMainHandItem().use(level, gnome, InteractionHand.MAIN_HAND);
        check(CableHook.of(gnome) != null, "no hook was shot");
        helper.runAfterDelay(10, () -> {
            var hook = CableHook.of(gnome);
            check(hook != null && hook.anchored(), "the hook did not bite the wall");
            check(gnome.getMainHandItem().getDamageValue() == 1, "the hook does not wear out");
            check(hook.pull(gnome).z > 2, "it does not pull to the wall: " + hook.pull(gnome));
            gnome.getMainHandItem().use(level, gnome, InteractionHand.MAIN_HAND);
            check(CableHook.of(gnome) == null, "it cannot be let go");
            gnome.getMainHandItem().use(level, gnome, InteractionHand.MAIN_HAND);
        });
        helper.runAfterDelay(20, () -> {
            check(CableHook.of(gnome) != null, "it was not shot again");
            gnome.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
        helper.runAfterDelay(25, () -> {
            check(CableHook.of(gnome) == null, "the hook stays without the gun");
            end(helper, gnome);
        });
    }

    @GameTest(template = PLATFORM)
    public static void blowtorchBurnsAndInjectorHeals(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-welder");
        var human = human(helper, "rpg-patient");
        TestPlayers.moveTo(helper, human, 1, 2, 1);
        var level = helper.getLevel();
        var near = RobotTests.zombie(helper, 3, 5);
        var behind = RobotTests.zombie(helper, 3, 1);
        gnome.setYRot(0);
        gnome.setXRot(0);
        var torch = new ItemStack(Gadgets.BLOWTORCH.get());
        gnome.setItemInHand(InteractionHand.MAIN_HAND, torch);
        torch.use(level, gnome, InteractionHand.MAIN_HAND);
        check(near.getHealth() == near.getMaxHealth() && torch.getDamageValue() == 0, "the torch burns without coal");
        gnome.getInventory().setItem(9, new ItemStack(Items.COAL));
        torch.use(level, gnome, InteractionHand.MAIN_HAND);
        check(near.getHealth() < near.getMaxHealth() && near.getRemainingFireTicks() > 0, "the torch burned nobody");
        check(behind.getHealth() == behind.getMaxHealth(), "it burns behind");
        check(gnome.getInventory().countItem(Items.COAL) == 0 && torch.getDamageValue() == 1, "it burned no coal");
        near.discard();
        behind.discard();
        var injector = new ItemStack(Gadgets.TONIC_INJECTOR.get());
        gnome.setItemInHand(InteractionHand.MAIN_HAND, injector);
        injector.use(level, gnome, InteractionHand.MAIN_HAND);
        check(injector.getDamageValue() == 0, "it was wasted on a healthy gnome");
        human.setHealth(5);
        gnome.interactOn(human, InteractionHand.MAIN_HAND);
        check(human.getHealth() >= 9 && injector.getDamageValue() == 1, "the companion was not healed: " + human.getHealth());
        human.setHealth(5);
        gnome.interactOn(human, InteractionHand.MAIN_HAND);
        check(human.getHealth() == 5, "it needs no time to refill");
        end(helper, gnome, human);
    }

    private static net.minecraft.world.item.context.UseOnContext ground(GameTestHelper helper, ServerPlayer player, int x, int z) {
        var pos = helper.absolutePos(new BlockPos(x, 1, z));
        return new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                Vec3.atCenterOf(pos).add(0, 0.5, 0), net.minecraft.core.Direction.UP, pos, false));
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void minesAndTurretsKnowTheirEnemies(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-sapper");
        var level = helper.getLevel();
        var bounds = new net.minecraft.world.phys.AABB(gnome.blockPosition()).inflate(8);
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Gadgets.STEAM_MINE.get(), 2));
        check(gnome.getMainHandItem().useOn(ground(helper, gnome, 6, 6)).consumesAction(), "the mine was not put down");
        check(gnome.getMainHandItem().getCount() == 1, "the mine was not used up");
        var mines = level.getEntitiesOfClass(SteamMine.class, bounds);
        check(mines.size() == 1, "there are " + mines.size() + " mines");
        var cow = net.minecraft.world.entity.EntityType.COW.create(level);
        cow.setNoAi(true);
        cow.moveTo(mines.getFirst().position());
        level.addFreshEntity(cow);
        helper.runAfterDelay(30, () -> {
            check(mines.getFirst().isAlive() && cow.getHealth() == cow.getMaxHealth(), "a cow set the mine off");
            cow.discard();
            var zombie = RobotTests.zombie(helper, 6, 6);
            helper.runAfterDelay(6, () -> {
                check(!mines.getFirst().isAlive() && zombie.getHealth() < zombie.getMaxHealth(), "the mine did not go off");
                zombie.discard();
                turret(helper, gnome, bounds);
            });
        });
    }

    private static void turret(GameTestHelper helper, ServerPlayer gnome, net.minecraft.world.phys.AABB bounds) {
        var level = helper.getLevel();
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Gadgets.RIVET_TURRET.get()));
        gnome.getMainHandItem().useOn(ground(helper, gnome, 5, 3));
        check(gnome.getMainHandItem().isEmpty(), "the turret was not set up");
        var turret = level.getEntitiesOfClass(RivetTurret.class, bounds).getFirst();
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Robots.SCRAP.get(), 10));
        gnome.interactOn(turret, InteractionHand.MAIN_HAND);
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL, 2));
        gnome.interactOn(turret, InteractionHand.MAIN_HAND);
        check(turret.scrap() == 10 && turret.steam() > 0 && gnome.getMainHandItem().isEmpty(), "the turret was not loaded");
        var target = RobotTests.zombie(helper, 5, 7);
        helper.runAfterDelay(40, () -> {
            check(target.getHealth() < target.getMaxHealth() && turret.scrap() < 10, "the turret does not shoot: " + turret.scrap());
            target.discard();
            int left = turret.scrap();
            turret.hurt(turret.damageSources().generic(), 1000);
            check(turret.isRemoved(), "the turret stands without health");
            var fallen = level.getEntitiesOfClass(ItemEntity.class, bounds).stream().map(ItemEntity::getItem).toList();
            check(fallen.stream().anyMatch(stack -> stack.is(Gadgets.RIVET_TURRET.get()) && rpg.medievalrpg.item.Unusable.is(stack)), "the wrecked turret was lost");
            check(fallen.stream().filter(stack -> stack.is(Robots.SCRAP.get())).mapToInt(ItemStack::getCount).sum() == left, "its scrap was lost");
            level.getEntitiesOfClass(ItemEntity.class, bounds).forEach(net.minecraft.world.entity.Entity::discard);
            end(helper, gnome);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void stoveHealsWhoeverIsNear(GameTestHelper helper) {
        var gnome = RobotTests.gnome(helper, "rpg-camper");
        var human = human(helper, "rpg-weary");
        gnome.getFoodData().setFoodLevel(10);
        human.getFoodData().setFoodLevel(10);
        var pos = new BlockPos(5, 2, 5);
        helper.setBlock(pos, Gadgets.STOVE.get());
        human.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL, 3));
        helper.useBlock(pos, human);
        check(!helper.getBlockState(pos).getValue(CampStoveBlock.LIT), "a human lit the stove");
        gnome.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL, 3));
        for (int i = 0; i < 2; i++) {
            helper.getBlockState(pos).useItemOn(gnome.getMainHandItem(), helper.getLevel(), gnome, InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(helper.absolutePos(pos).getCenter(), net.minecraft.core.Direction.UP, helper.absolutePos(pos), false));
        }
        check(helper.getBlockState(pos).getValue(CampStoveBlock.LIT) && gnome.getMainHandItem().getCount() == 1, "the stove was not lit");
        human.setHealth(5);
        helper.runAfterDelay(130, () -> {
            check(human.getHealth() >= 6.9 && human.getHealth() <= 8.1, "the stove healed up to " + human.getHealth());
            helper.setBlock(pos, Blocks.AIR);
            check(helper.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(pos)).inflate(2)).stream()
                    .anyMatch(item -> item.getItem().is(Items.COAL) && item.getItem().getCount() == 1), "the coal left was lost");
            helper.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(pos)).inflate(3)).forEach(net.minecraft.world.entity.Entity::discard);
            end(helper, gnome, human);
        });
    }

    /** Every invention can be made. */
    @GameTest(template = PLATFORM)
    public static void inventionsHaveRecipes(GameTestHelper helper) {
        var results = new java.util.HashSet<net.minecraft.world.item.Item>();
        for (var recipe : helper.getLevel().getRecipeManager().getRecipes()) results.add(recipe.value().getResultItem(helper.getLevel().registryAccess()).getItem());
        for (var item : Gadgets.items()) check(results.contains(item), item + " cannot be made");
        helper.succeed();
    }
}
