package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.robot.SteamRobot;

import java.util.Optional;

/** Guards get where they are called, whatever is in the way. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class GuardMarchTests {
    private static final String PLATFORM = "rpg_platform";

    private GuardMarchTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static Villager guard(GameTestHelper helper, BlockPos pos, BlockPos work, String race) {
        var level = helper.getLevel();
        var guard = TestVillagers.spawn(level, helper.absolutePos(pos));
        var identity = new NpcIdentity("Test", ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, race), "curious", false, 30, Optional.empty());
        guard.setData(ModAttachments.NPC_IDENTITY, Optional.of(identity));
        guard.getPersistentData().putString(NpcLife.ROLE, "barracks");
        var resident = new NpcPopulation.Resident(guard.getUUID(), identity, "Tester", true, level.getGameTime() + 1_000_000);
        resident.village = helper.absolutePos(new BlockPos(4, 2, 4));
        resident.role = "barracks";
        resident.work = helper.absolutePos(work);
        NpcPopulation.get(level).add(resident);
        return guard;
    }

    private static void leave(GameTestHelper helper, Villager guard, Husk husk) {
        var population = NpcPopulation.get(helper.getLevel());
        population.living.remove(population.residents.remove(guard.getUUID()));
        GuardRobots.abandon(helper.getLevel(), guard);
        guard.discard();
        husk.discard();
    }

    /** Walls three blocks high around a square, in the corners given. */
    private static void walls(GameTestHelper helper, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (x != x0 && x != x1 && z != z0 && z != z1) continue;
                for (int y = 2; y <= 4; y++) helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            }
        }
    }

    private static void door(GameTestHelper helper, int x, int z) {
        var state = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
        helper.setBlock(new BlockPos(x, 2, z), state);
        helper.setBlock(new BlockPos(x, 3, z), state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /** An enemy that waits where it is, and that the village has been warned of. */
    private static Husk enemy(GameTestHelper helper, BlockPos pos) {
        var husk = helper.spawn(EntityType.HUSK, pos);
        husk.setNoAi(true);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        husk.setHealth(500);
        return husk;
    }

    private static void arrives(GameTestHelper helper, Villager guard, Husk husk) {
        var level = helper.getLevel();
        var village = helper.absolutePos(new BlockPos(4, 2, 4));
        helper.onEachTick(() -> {
            if (husk.isAlive()) NpcGuards.alert(level, village, husk);
        });
        helper.succeedWhen(() -> {
            check(husk.getHealth() < 500, "the guard has not reached the enemy; it is at " + helper.relativeVec(guard.position())
                    + (guard.isPassenger() ? " on its robot" : " on foot"));
            leave(helper, guard, husk);
            NpcGuards.clearAlert(level, village, husk.getUUID());
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 300, batch = "guard_door")
    public static void guardOpensTheDoor(GameTestHelper helper) {
        walls(helper, 4, 2, 8, 6);
        door(helper, 4, 4);
        arrives(helper, guard(helper, new BlockPos(1, 2, 4), new BlockPos(1, 2, 4), "human"), enemy(helper, new BlockPos(7, 2, 4)));
    }

    // A robot does not fit through a door, and thieves are mostly behind one: its rider goes in on foot.
    @GameTest(template = PLATFORM, timeoutTicks = 500, batch = "guard_robot_door")
    public static void gnomeGetsOffAtTheDoor(GameTestHelper helper) {
        walls(helper, 4, 2, 8, 6);
        door(helper, 4, 4);
        var guard = guard(helper, new BlockPos(1, 2, 7), new BlockPos(1, 2, 7), "gnome");
        var robot = SteamRobot.forGuard(helper.getLevel(), Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1))), 0);
        check(robot != null && guard.startRiding(robot, true), "the guard is not on a robot");
        guard.getPersistentData().putUUID("medievalrpg:guard_robot", robot.getUUID());
        arrives(helper, guard, enemy(helper, new BlockPos(7, 2, 5)));
    }

    // With no way out at all, the guard is back at the barracks once nobody looks.
    @GameTest(template = PLATFORM, timeoutTicks = 900, batch = "guard_trapped")
    public static void trappedGuardGetsOut(GameTestHelper helper) {
        walls(helper, 0, 0, 2, 2);
        arrives(helper, guard(helper, new BlockPos(1, 2, 1), new BlockPos(6, 2, 2), "human"), enemy(helper, new BlockPos(6, 2, 7)));
    }

    // Called in their sleep, they get up.
    @GameTest(template = PLATFORM, timeoutTicks = 300, batch = "guard_asleep")
    public static void sleepingGuardWakes(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.RED_BED);
        var guard = guard(helper, new BlockPos(1, 2, 1), new BlockPos(1, 2, 1), "human");
        guard.startSleeping(helper.absolutePos(new BlockPos(1, 2, 1)));
        arrives(helper, guard, enemy(helper, new BlockPos(6, 2, 6)));
    }

    // The robot of a guard looks as far for its way as any villager, not the sixteen blocks of an idle machine.
    @GameTest(template = PLATFORM)
    public static void guardRobotsSeeFar(GameTestHelper helper) {
        var robot = SteamRobot.forGuard(helper.getLevel(), Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 4))), 0);
        check(robot != null && robot.getAttributeValue(Attributes.FOLLOW_RANGE) >= 48, "the robot of a guard looks too near for its way");
        robot.discard();
        helper.succeed();
    }
}
