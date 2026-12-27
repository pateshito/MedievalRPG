package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.caravan.Convoy;
import rpg.medievalrpg.village.Culture;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;

import java.util.HashMap;
import java.util.Map;

/**
 * The caravans of {@link NpcCaravans} where there are players to see them. One at home waits by the storehouse; one that
 * travels is on the straight way between the two villages, as far along as the time it has been going, and there it
 * appears when a player comes near. From then on it is what is seen that counts: it arrives when its cart arrives.
 */
public final class CaravanRoads {
    static final int EVERY = 10;
    /** How near a player has to be for it to appear, and how far for it to be left to itself. */
    private static final double NEAR = 76, FAR = 100;
    /** Ticks it takes to load the cart, and the most it waits for who is to escort it. */
    static final int LOADING = 900, PATIENCE = 2_400;
    /** Whoever escorts it goes at most this far from it. */
    private static final double BESIDE = 24;

    /** Where the cart waits in a village and which way it looks. */
    record Yard(BlockPos at, float yaw) {}

    private static final class Out {
        final Convoy convoy;
        @Nullable final Yard yard;
        @Nullable BlockPos goal;
        NpcCaravans.State goes;
        int waited;

        Out(Convoy convoy, @Nullable Yard yard) {
            this.convoy = convoy;
            this.yard = yard;
        }
    }

    private static final Map<Long, Out> OUT = new HashMap<>();

    private CaravanRoads() {}

    public static void forget() {
        OUT.clear();
    }

    static boolean seen(BlockPos village) {
        return OUT.containsKey(village.asLong());
    }

    static void tick(ServerLevel level) {
        var data = NpcCaravans.Data.get(level);
        long now = level.getGameTime();
        for (var entry : data.caravans.entrySet()) {
            var village = BlockPos.of(entry.getKey());
            var caravan = entry.getValue();
            var out = OUT.get(entry.getKey());
            if (caravan.destination == null || Conquest.fallen(level, village)) {
                leave(village);
                continue;
            }
            if (out != null && (!out.convoy.whole() || !near(level, out.convoy.position(), FAR))) {
                leave(village);
                out = null;
            }
            if (out == null) {
                out = appear(level, village, caravan, now);
                if (out == null) continue;
                OUT.put(entry.getKey(), out);
            }
            if (move(level, village, caravan, out, now)) data.setDirty();
            else leave(village);
        }
    }

    /** What is seen of the caravan of {@code village} goes; where it is by now is known all the same. */
    static void leave(BlockPos village) {
        var out = OUT.remove(village.asLong());
        if (out != null) out.convoy.disband();
    }

    private static boolean near(ServerLevel level, Vec3 at, double far) {
        for (var player : level.players()) if (player.position().subtract(at).horizontalDistanceSqr() < far * far) return true;
        return false;
    }

    /** How much of the way it has gone, from 0 to 1. */
    static double gone(BlockPos village, NpcCaravans.Caravan caravan, long now) {
        return Math.clamp(1 - (caravan.until - now) / (double) NpcCaravans.travelTicks(village, caravan.destination), 0, 1);
    }

    @Nullable
    private static Out appear(ServerLevel level, BlockPos village, NpcCaravans.Caravan caravan, long now) {
        double gone = caravan.state == NpcCaravans.State.HOME ? 0 : gone(village, caravan, now);
        boolean setsOut = gone < 0.04;
        var from = Vec3.atBottomCenterOf(caravan.state == NpcCaravans.State.RETURNING ? caravan.destination : village);
        var to = Vec3.atBottomCenterOf(caravan.state == NpcCaravans.State.RETURNING ? village : caravan.destination);
        var where = from.lerp(to, gone);
        if (!near(level, where, NEAR)) return null;
        var settlement = Settlements.get(level).at(village).orElse(null);
        var race = settlement == null ? Culture.HUMAN : settlement.race;
        boolean home = caravan.state != NpcCaravans.State.RETURNING;
        var yard = level.isPositionEntityTicking(village) ? yard(level, village, settlement) : null;
        Convoy convoy;
        if (caravan.state == NpcCaravans.State.HOME || home && setsOut && yard != null) {
            if (yard == null) return null;
            convoy = Convoy.form(level, village, race, yard.at, yard.yaw);
        } else {
            // Under the ground there is nothing to see until it comes out.
            var end = setsOut ? caravan.destination : village;
            boolean below = Settlements.get(level).at(end).map(other -> other.habitat.underground()).orElse(false);
            if (below && NpcCaravans.horizontal(BlockPos.containing(where), end) < 24) return null;
            var at = Convoy.land(level, BlockPos.containing(where), 8);
            if (at == null) return null;
            var way = to.subtract(from);
            convoy = Convoy.form(level, village, race, at, (float) Math.toDegrees(Math.atan2(-way.x, way.z)));
        }
        // On the road there is nothing to wait for.
        if (!setsOut) caravan.loading = 0;
        return convoy == null ? null : new Out(convoy, yard);
    }

    /** False when it has to go out of sight. */
    private static boolean move(ServerLevel level, BlockPos village, NpcCaravans.Caravan caravan, Out out, long now) {
        var convoy = out.convoy;
        convoy.load(caravan.state == NpcCaravans.State.HOME ? 0 : (caravan.cargo.size() + 1) / 2 + (caravan.cargo.isEmpty() ? 0 : 1));
        if (caravan.state != out.goes) {
            out.goes = caravan.state;
            out.goal = null;
            out.waited = 0;
        }
        if (caravan.state == NpcCaravans.State.HOME) {
            // It has come home, or its village is waking up: it goes to its place if it is not there.
            if (out.yard == null) return false;
            return convoy.go(out.yard.at, 4) != Convoy.Step.LOST;
        }
        if (caravan.loading > 0) {
            var hired = caravan.state == NpcCaravans.State.OUTBOUND ? NpcErrands.caravanEscort(level, village) : null;
            // With the escort at hand there is no reason to wait any longer.
            caravan.loading = hired != null && beside(hired, convoy) ? Math.min(caravan.loading - EVERY, 60) : caravan.loading - EVERY;
            caravan.until += EVERY;
            convoy.rest();
            convoy.busy();
            return true;
        }
        if (caravan.state == NpcCaravans.State.OUTBOUND && stretch(village, convoy)) {
            var hired = NpcErrands.caravanEscort(level, village);
            if (hired != null && !beside(hired, convoy) && out.waited < PATIENCE) {
                out.waited += EVERY;
                caravan.until += EVERY;
                convoy.rest();
                return true;
            }
        }
        boolean returns = caravan.state == NpcCaravans.State.RETURNING;
        double reach = returns && out.yard != null ? 3 : 12;
        if (out.goal == null) out.goal = returns ? out.yard != null ? out.yard.at : end(level, village) : end(level, caravan.destination);
        // The ground of the far village is not known until it is near.
        else if (!returns && now % 200 < EVERY) out.goal = end(level, caravan.destination);
        var step = convoy.go(out.goal, reach);
        if (step == Convoy.Step.LOST) return false;
        double total = Math.max(1, NpcCaravans.horizontal(village, caravan.destination));
        double left = NpcCaravans.horizontal(BlockPos.containing(convoy.position()), out.goal);
        caravan.until = step == Convoy.Step.THERE ? now : now + Math.max(EVERY * 2, (long) (NpcCaravans.travelTicks(village, caravan.destination) * Math.min(1, left / total)));
        return true;
    }

    private static BlockPos end(ServerLevel level, BlockPos village) {
        var at = Convoy.land(level, village, 12);
        return at == null ? village : at;
    }

    // ---- who escorts it

    private static boolean beside(ServerPlayer player, Convoy convoy) {
        return player.position().distanceToSqr(convoy.position()) < BESIDE * BESIDE;
    }

    /** Whether it is still on the stretch for which it asks for an escort. */
    private static boolean stretch(BlockPos village, Convoy convoy) {
        return NpcCaravans.horizontal(BlockPos.containing(convoy.position()), village) < NpcCaravans.ESCORT_DISTANCE;
    }

    /** Whether the escort walks with the cart and so the storekeeper has no need to go. */
    static boolean walks(BlockPos village) {
        var out = OUT.get(village.asLong());
        return out != null && out.goes == NpcCaravans.State.OUTBOUND && stretch(village, out.convoy);
    }

    /** Whether the caravan of {@code village} has got past the first stretch with {@code player} beside it. */
    static boolean brought(BlockPos village, ServerPlayer player) {
        var out = OUT.get(village.asLong());
        return out != null && out.goes == NpcCaravans.State.OUTBOUND && !stretch(village, out.convoy) && beside(player, out.convoy);
    }

    // ---- where it waits

    /** By the storehouse, outside, where there is room for the beast and the cart; null if there is nowhere under the open sky. */
    @Nullable
    static Yard yard(ServerLevel level, BlockPos village, @Nullable Settlement settlement) {
        if (settlement != null && settlement.habitat.underground()) return null;
        NpcPopulation.Resident keeper = null;
        for (var one : NpcPopulation.get(level).living) if (one.present() && one.village.equals(village) && one.role.equals(NpcLogistics.STOREHOUSE)) keeper = one;
        if (keeper == null) return null;
        var work = keeper.work == null ? village : keeper.work;
        var plot = keeper.workArea;
        int reach = 16, side = 2 * reach + 1;
        var grounds = new BlockPos[side][side];
        var road = new boolean[side][side];
        for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) {
            var column = work.offset(x - reach, 0, z - reach);
            if (plot != null && column.getX() >= plot[0] && column.getX() <= plot[2] && column.getZ() >= plot[1] && column.getZ() <= plot[3]) continue;
            var at = open(level, column);
            if (at == null || Math.abs(at.getY() - work.getY()) > 4) continue;
            grounds[x][z] = at;
            var under = level.getBlockState(at.below());
            road[x][z] = under.is(Blocks.DIRT_PATH) || under.is(Blocks.GRAVEL) || under.is(Blocks.COBBLESTONE) || under.is(BlockTags.STONE_BRICKS) || under.is(Blocks.COARSE_DIRT) || under.is(Blocks.ROOTED_DIRT);
        }
        Yard best = null;
        double most = Double.NEGATIVE_INFINITY;
        for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) {
            if (grounds[x][z] == null) continue;
            for (var way : Direction.Plane.HORIZONTAL) {
                double worth = -0.6 * Math.hypot(x - reach, z - reach);
                boolean fits = true;
                // Two blocks before the feet of the beast, four and a half behind, and the guard on one side.
                for (int along = -5; along <= 2 && fits; along++) for (int across = -1; across <= 2 && fits; across++) {
                    int a = x + way.getStepX() * along + way.getClockWise().getStepX() * across, b = z + way.getStepZ() * along + way.getClockWise().getStepZ() * across;
                    fits = a >= 0 && b >= 0 && a < side && b < side && grounds[a][b] != null && Math.abs(grounds[a][b].getY() - grounds[x][z].getY()) <= (Math.abs(along) <= 1 ? 0 : 1);
                    if (fits && road[a][b]) worth += 0.25;
                }
                if (fits && worth > most) {
                    most = worth;
                    best = new Yard(grounds[x][z], way.toYRot());
                }
            }
        }
        return best;
    }

    /** The ground of a column with nothing on it: a street, a square or a field, and no crop nor roof. */
    @Nullable
    private static BlockPos open(ServerLevel level, BlockPos column) {
        var at = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, column);
        var under = level.getBlockState(at.below());
        if (!under.getFluidState().isEmpty() || under.is(Blocks.FARMLAND) || !under.isFaceSturdy(level, at.below(), Direction.UP) && !under.is(Blocks.DIRT_PATH)) return null;
        for (int up = 0; up < 3; up++) if (!level.getBlockState(at.above(up)).getCollisionShape(level, at.above(up)).isEmpty() || !level.getFluidState(at.above(up)).isEmpty()) return null;
        return at;
    }
}
