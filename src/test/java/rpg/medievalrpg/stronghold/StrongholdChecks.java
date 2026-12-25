package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Looks over the drawn strongholds: everybody has a floor and room for their size, and the chests open and can be reached. */
final class StrongholdChecks {
    private StrongholdChecks() {}

    static List<String> problems(Blueprint b) {
        var found = new ArrayList<String>();
        var reached = walk(b);
        for (var post : b.posts) {
            var at = post.at();
            boolean lord = post.role() == Faction.Role.WARLORD, large = lord || post.faction() == Faction.TROLL;
            String who = post.faction() + " " + post.role() + " at " + at.toShortString();
            if (free(b, at.below())) found.add(who + " stands on nothing");
            for (int h = 0; h < (large ? 3 : 2); h++) if (!free(b, at.above(h))) found.add(who + " has no room: " + b.turned(at.getX(), at.getY() + h, at.getZ()));
            if (large) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!free(b, at.offset(dx, 1, dz))) {
                found.add(who + " touches " + b.turned(at.getX() + dx, at.getY() + 1, at.getZ() + dz));
                dx = dz = 2;
            }
            if (!reached.contains(at)) found.add(who + " cannot be reached");
        }
        for (var chest : b.chests) {
            var at = chest.at();
            var state = b.turned(at.getX(), at.getY(), at.getZ());
            if (!state.is(net.minecraft.world.level.block.Blocks.CHEST) && !state.is(net.minecraft.world.level.block.Blocks.BARREL)) found.add("chest at " + at.toShortString() + " became " + state);
            var over = b.turned(at.getX(), at.getY() + 1, at.getZ());
            if (over != null && over.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) found.add(chest.loot().location() + " at " + at.toShortString() + " does not open");
            boolean near = false;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -2; dy <= 1; dy++) near |= reached.contains(at.offset(dx, dy, dz));
            if (!near) found.add(chest.loot().location() + " at " + at.toShortString() + " cannot be reached");
        }
        return found;
    }

    private static boolean free(Blueprint b, BlockPos at) {
        var state = b.turned(at.getX(), at.getY(), at.getZ());
        if (state == null) return at.getY() > 0;
        // One opens it.
        if (state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) return true;
        return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /** Where a player can walk, climb a step or a ladder, or fall, coming from the road to the gate. */
    static HashSet<BlockPos> walk(Blueprint b) {
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        // The gate looks south before it is turned: the road is wherever the pad has the way in.
        for (int x = -b.pad; x <= b.pad; x++) for (int z = -b.pad; z <= b.pad; z++) if ((int) Blueprint.octagon(x, z) == b.pad) {
            var at = new BlockPos(x, 1, z);
            if (free(b, at) && free(b, at.above()) && !free(b, at.below()) && seen.add(at)) queue.add(at);
        }
        while (!queue.isEmpty()) {
            var at = queue.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) != 1) continue;
                for (int up = 1; up >= -20; up--) {
                    var to = at.offset(dx, up, dz);
                    if (Blueprint.octagon(to.getX(), to.getZ()) > b.pad) break;
                    if (!free(b, to) || !free(b, to.above()) || up == 1 && !free(b, at.above(2))) {
                        if (up <= 0) break;
                        continue;
                    }
                    if (free(b, to.below()) && !ladder(b, to.below())) continue;
                    if (b.turned(to.getX(), to.getY(), to.getZ()) != null && !b.turned(to.getX(), to.getY(), to.getZ()).getFluidState().isEmpty()) break;
                    if (seen.add(to)) queue.add(to);
                    break;
                }
            }
            for (var to : new BlockPos[] {at.above(), at.below()}) {
                if ((ladder(b, at) || ladder(b, to)) && (free(b, to) || ladder(b, to)) && seen.add(to)) queue.add(to);
            }
            // A ladder has a shape of its own: one steps onto it from the side.
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (Math.abs(dx) + Math.abs(dz) == 1) {
                var to = at.offset(dx, 0, dz);
                if (ladder(b, to) && seen.add(to)) queue.add(to);
            }
        }
        return seen;
    }

    private static boolean ladder(Blueprint b, BlockPos at) {
        var state = b.turned(at.getX(), at.getY(), at.getZ());
        return state != null && state.is(net.minecraft.world.level.block.Blocks.LADDER);
    }
}
