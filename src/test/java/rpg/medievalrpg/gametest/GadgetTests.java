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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.GadgetMenu;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.gadget.HandDrillItem;
import rpg.medievalrpg.gadget.Jetpack;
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
}
