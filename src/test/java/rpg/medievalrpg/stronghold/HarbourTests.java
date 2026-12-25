package rpg.medievalrpg.stronghold;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

/** The harbours: whole, with their people, and only where there is a coast for them. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class HarbourTests {
    private HarbourTests() {}

    @GameTest(template = "rpg_platform", batch = "sea_harbour")
    public static void everyHarbourIsWhole(GameTestHelper helper) {
        for (var plan : new String[]{HarbourPlans.HARBOUR, HarbourPlans.DOCK}) for (long seed : new long[]{5, 77, -1234567, 640}) {
            var b = StrongholdPlans.draw(new StrongholdPlans.Key(plan, seed));
            var problems = StrongholdChecks.problems(b);
            check(problems.isEmpty(), plan + " with seed " + seed + ": " + problems);
            check(b.land != null && b.sailors.stream().filter(Blueprint.Sailor::builds).count() == 1, plan + " has no shipwright, or more than one");
            var walked = StrongholdChecks.walk(b);
            for (var sailor : b.sailors) {
                var at = sailor.at();
                check(!b.turned(at.getX(), 0, at.getZ()).isAir() && b.turned(at.getX(), 1, at.getZ()) == null && b.turned(at.getX(), 2, at.getZ()) == null, "somebody has no place at " + at);
                check(plan.equals(HarbourPlans.DOCK) || walked.contains(at), "somebody cannot be reached at " + at);
                // The water is where they say.
                var out = at.relative(sailor.sea(), plan.equals(HarbourPlans.DOCK) ? 4 : 30);
                check(b.drawnZ(out.getX(), out.getZ()) > b.land.front() - (plan.equals(HarbourPlans.DOCK) ? 1 : 0), "the sea is not towards " + sailor.sea());
            }
            for (var chest : b.chests) check(helper.getLevel().getServer().reloadableRegistries().getLootTable(chest.loot()) != LootTable.EMPTY, "there is no " + chest.loot().location());
        }
        var structure = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "harbour"));
        check(structure instanceof StrongholdStructure harbour && harbour.kind() == StrongholdStructure.Kind.HARBOUR, "there is no harbour in the world");
        helper.succeed();
    }

    /** Low ground behind and deep water ahead, whichever way that is; neither a cliff, nor a pond, nor dry land. */
    @GameTest(template = "rpg_platform", batch = "sea_harbour")
    public static void theyWantACoast(GameTestHelper helper) {
        for (int way = 0; way < 4; way++) {
            int ax = Blueprint.gateX(way), az = Blueprint.gateZ(way);
            java.util.function.IntBinaryOperator slope = (x, z) -> {
                int far = x * ax + z * az;
                return far > 0 ? -Math.min(20, far / 3) : 2;
            };
            check(StrongholdStructure.coast(slope, 0, 0, ax, az) < Integer.MAX_VALUE, "a good coast will not do");
            check(StrongholdStructure.coast(slope, 0, 0, -ax, -az) == Integer.MAX_VALUE, "it looks inland");
            check(StrongholdStructure.coast((x, z) -> slope.applyAsInt(x, z) + (x * ax + z * az <= 0 ? 30 : 0), 0, 0, ax, az) == Integer.MAX_VALUE, "it stands on a cliff");
            check(StrongholdStructure.coast((x, z) -> x * ax + z * az > 45 ? 3 : slope.applyAsInt(x, z), 0, 0, ax, az) == Integer.MAX_VALUE, "a pond is enough");
        }
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
