package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

import java.util.ArrayDeque;
import java.util.HashSet;

/** The islands of the treasures: whoever keeps them has where to stand, and whoever looks for them can get there. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class IsleTests {
    private IsleTests() {}

    @GameTest(template = "rpg_platform", batch = "sea_isles", timeoutTicks = 200)
    public static void everyTreasureIsWithinReach(GameTestHelper helper) {
        var faults = new StringBuilder();
        for (var plan : IslePlans.ALL) for (long seed : new long[]{5, 77, -1234567, 640, 99991, 31337}) {
            var b = StrongholdPlans.draw(new StrongholdPlans.Key(plan, seed));
            String who = plan + ":" + seed + " ";
            var swum = swim(b);
            if (b.chests.stream().filter(chest -> chest.loot().location().getPath().endsWith("isle/treasure")).count() != 1) faults.append(who).append("has not one treasure\n");
            for (var chest : b.chests) {
                var at = chest.at();
                check(helper.getLevel().getServer().reloadableRegistries().getLootTable(chest.loot()) != LootTable.EMPTY, "there is no " + chest.loot().location());
                var state = b.turned(at.getX(), at.getY(), at.getZ());
                if (!state.is(Blocks.CHEST) && !state.is(Blocks.BARREL)) faults.append(who).append(chest).append(" became ").append(state).append('\n');
                var over = b.turned(at.getX(), at.getY() + 1, at.getZ());
                if (over != null && over.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) faults.append(who).append(chest).append(" does not open\n");
                // What is buried has to be dug for.
                boolean near = false;
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -1; dy <= 4; dy++) near |= swum.contains(at.offset(dx, dy, dz));
                if (!near) faults.append(who).append(chest).append(" cannot be reached\n");
            }
            check(plan.equals("isle_fire") ? b.posts.size() == 4 : b.corsairs.stream().filter(Blueprint.Corsair::captain).count() == 1, plan + " has nobody to lead");
            for (var corsair : b.corsairs) stands(b, corsair.at(), swum, who, faults);
            for (var post : b.posts) stands(b, post.at(), swum, who, faults);
            var structure = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE).get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, plan));
            check(structure instanceof StrongholdStructure isle && isle.kind() == StrongholdStructure.Kind.ISLE, "there is no " + plan + " in the world");
        }
        check(faults.isEmpty(), faults.toString());
        helper.succeed();
    }

    private static void stands(Blueprint b, BlockPos at, HashSet<BlockPos> swum, String who, StringBuilder faults) {
        if (open(b, at.below())) faults.append(who).append(at.toShortString()).append(" has no floor\n");
        if (!open(b, at) || !open(b, at.above())) faults.append(who).append(at.toShortString()).append(" has no room\n");
        else if (!swum.contains(at)) faults.append(who).append(at.toShortString()).append(" cannot be reached\n");
    }

    /** Whether one fits: what is not drawn is ground if it has nothing drawn under it. */
    private static boolean open(Blueprint b, BlockPos at) {
        var state = b.turned(at.getX(), at.getY(), at.getZ());
        if (state != null) return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() && !state.is(Blocks.LAVA);
        for (int y = at.getY() - 1; y >= b.bottom; y--) if (b.turned(at.getX(), y, at.getZ()) != null) return true;
        return at.getY() >= -1;
    }

    /** Everywhere one gets to from the sea, climbing or swimming. */
    private static HashSet<BlockPos> swim(Blueprint b) {
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        var from = new BlockPos(b.pad, 0, b.pad);
        seen.add(from);
        queue.add(from);
        while (!queue.isEmpty()) {
            var at = queue.poll();
            for (var way : Direction.values()) {
                var next = at.relative(way);
                if (Math.abs(next.getX()) > b.pad || Math.abs(next.getZ()) > b.pad || next.getY() < -14 || next.getY() > b.top + 2 || seen.contains(next) || !open(b, next) || !open(b, next.above())) continue;
                seen.add(next);
                queue.add(next);
            }
        }
        return seen;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
