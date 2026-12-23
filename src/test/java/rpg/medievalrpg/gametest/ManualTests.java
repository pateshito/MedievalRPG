package rpg.medievalrpg.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.manual.FirstStep;
import rpg.medievalrpg.manual.Manual;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModItems;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The adventurer's manual: given once, never lost for good, and its first steps tick themselves. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class ManualTests {
    private static final String PLATFORM = "rpg_platform";

    private ManualTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        return player;
    }

    private static ServerPlayer character(GameTestHelper helper, String name, String race, String archetype) {
        var player = player(helper, name);
        RobotTests.become(player, id(race), id(archetype));
        return player;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static Manual.State state(ServerPlayer player) {
        return player.getData(ModAttachments.MANUAL);
    }

    private static int books(ServerPlayer player) {
        return player.getInventory().countItem(ModItems.manual());
    }

    @GameTest(template = PLATFORM)
    public static void everyCharacterGetsOneBookOnce(GameTestHelper helper) {
        var player = player(helper, "Reader");
        Manual.onLogin(player);
        check(books(player) == 0 && !state(player).given(), "somebody without a character got the book");
        RobotTests.become(player, id("human"), id("warrior"));
        Manual.onLogin(player);
        check(books(player) == 1 && state(player).given(), "the new character got no book");
        player.getInventory().clearContent();
        Manual.onLogin(player);
        check(books(player) == 0, "a second book was given");

        // It is not lost with a full inventory: it falls beside the player.
        var full = character(helper, "Full", "human", "warrior");
        for (int i = 0; i < full.getInventory().items.size(); i++) full.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
        Manual.onLogin(full);
        check(!helper.getLevel().getEntitiesOfClass(ItemEntity.class, full.getBoundingBox().inflate(4),
                item -> item.getItem().is(ModItems.manual())).isEmpty(), "the book was lost with a full inventory");

        var saved = Manual.State.CODEC.encodeStart(NbtOps.INSTANCE, new Manual.State(true, java.util.Set.of(FirstStep.TALK, FirstStep.ROBOT))).getOrThrow();
        check(Manual.State.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(new Manual.State(true, java.util.Set.of(FirstStep.ROBOT, FirstStep.TALK))),
                "the steps were not saved");
        TestPlayers.leave(player);
        TestPlayers.leave(full);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anotherBookCanBeMade(GameTestHelper helper) {
        var input = CraftingInput.of(2, 2, List.of(new ItemStack(Items.PAPER), new ItemStack(Items.STICK), new ItemStack(Items.PAPER), ItemStack.EMPTY));
        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
        check(recipe.isPresent() && recipe.get().value().assemble(input, helper.getLevel().registryAccess()).is(ModItems.manual()),
                "paper and a stick do not make a manual");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void stepsTickThemselvesOnce(GameTestHelper helper) {
        var player = character(helper, "Stepper", "human", "warrior");
        check(state(player).done().isEmpty(), "a new character has steps done");
        var progression = Medievalrpg.progression();
        progression.awardXp(player, 1000);
        progression.assign(player, player.getData(ModAttachments.PLAYER_PROFILE).progression().orElseThrow().revision(), Map.of(RpgAttribute.STRENGTH, 1));
        check(state(player).done().contains(FirstStep.ATTRIBUTE), "raising an attribute was not ticked");

        var worn = new ItemStack(Items.IRON_PICKAXE);
        worn.setDamageValue(100);
        var slot = new Slot(new SimpleContainer(worn), 0, 0, 0);
        var kit = new ItemStack(ModItems.item("repair_kit"));
        check(kit.overrideStackedOnOther(slot, ClickAction.SECONDARY, player), "the kit did not mend the pickaxe");
        check(state(player).done().contains(FirstStep.REPAIR), "repairing was not ticked");

        Manual.done(player, FirstStep.ROBOT);
        check(!state(player).done().contains(FirstStep.ROBOT), "a human ticked the step of the gnomes");
        for (var step : FirstStep.of(false)) Manual.done(player, step);
        check(state(player).count(FirstStep.of(false)) == FirstStep.values().length - 1, "not every step was ticked");

        // Raised before there was a manual: nobody is asked to do it again.
        player.setData(ModAttachments.MANUAL, Manual.State.EMPTY);
        Manual.onLogin(player);
        check(state(player).done().equals(java.util.Set.of(FirstStep.ATTRIBUTE)), "an old character starts with " + state(player).done());
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void aWorkingRobotIsAStepOfGnomes(GameTestHelper helper) {
        var gnome = character(helper, "Tinker", "gnome", "engineer");
        var robot = rpg.medievalrpg.robot.SteamRobot.place(helper.getLevel(), helper.absoluteVec(new net.minecraft.world.phys.Vec3(4.5, 2, 4.5)), 0, gnome.getUUID());
        check(robot != null, "there was no room for the robot");
        robot.repair(1000);
        check(!state(gnome).done().contains(FirstStep.ROBOT), "a frame counted as a robot");
        robot.assemble();
        robot.repair(1000);
        check(state(gnome).done().contains(FirstStep.ROBOT), "the working robot was not ticked");
        robot.discard();
        TestPlayers.leave(gnome);
        helper.succeed();
    }
}
