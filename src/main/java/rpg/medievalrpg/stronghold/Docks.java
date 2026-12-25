package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.npc.Conquest;
import rpg.medievalrpg.npc.Festival;
import rpg.medievalrpg.sea.SeaFolk;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The docks of the villages that have deep water near: a pier with its shipwright, put up on the shore the first time
 * somebody comes, also in worlds that were there before the ships.
 */
public final class Docks {
    private static final int TURN = 100, FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** Ticks until a shore is looked for again where there was none, and how far from the village it may be. */
    private static final long AGAIN = 24_000;
    private static final int FAR = 56;

    private static final class Dock {
        @Nullable BlockPos at;
        int way;
        @Nullable UUID wright;
        long tried = Long.MIN_VALUE;
    }

    private static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        final Map<Long, Dock> docks = new HashMap<>();

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_docks");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            for (var each : tag.getList("docks", Tag.TAG_COMPOUND)) {
                var row = (CompoundTag) each;
                var dock = new Dock();
                if (row.contains("at")) dock.at = BlockPos.of(row.getLong("at"));
                dock.way = row.getInt("way");
                if (row.hasUUID("wright")) dock.wright = row.getUUID("wright");
                dock.tried = row.getLong("tried");
                data.docks.put(row.getLong("village"), dock);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var rows = new ListTag();
            docks.forEach((village, dock) -> {
                var row = new CompoundTag();
                row.putLong("village", village);
                if (dock.at != null) row.putLong("at", dock.at.asLong());
                row.putInt("way", dock.way);
                if (dock.wright != null) row.putUUID("wright", dock.wright);
                row.putLong("tried", dock.tried);
                rows.add(row);
            });
            tag.put("docks", rows);
            return tag;
        }
    }

    private Docks() {}

    /** Where the dock of {@code village} is, or null. */
    @Nullable
    public static BlockPos of(ServerLevel level, Settlement village) {
        var dock = Data.get(level).docks.get(village.center.asLong());
        return dock == null ? null : dock.at;
    }

    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % TURN != 50) return;
        for (var village : List.copyOf(Settlements.get(level).all())) {
            if (level.getNearestPlayer(village.center.getX(), village.center.getY(), village.center.getZ(), village.radius() + FAR + 16, false) != null) keep(level, village);
        }
    }

    static void keep(ServerLevel level, Settlement village) {
        var data = Data.get(level);
        var dock = data.docks.computeIfAbsent(village.center.asLong(), key -> new Dock());
        long now = level.getGameTime();
        if (dock.at == null) {
            if (dock.tried != Long.MIN_VALUE && now >= dock.tried && now - dock.tried < AGAIN || !level.isPositionEntityTicking(village.center) || !Festival.peaceful(level, village.center) || Conquest.fallen(level, village.center)) return;
            dock.tried = now;
            data.setDirty();
            var shore = shore(level, village.center, village.radius() + FAR, true);
            if (shore == null) return;
            dock.at = shore.at;
            dock.way = shore.way;
            build(level, shore.at, shore.way);
        }
        if (dock.wright != null && level.getEntity(dock.wright) != null) return;
        var plan = plan(dock.at, dock.way);
        for (var sailor : plan.sailors) {
            var at = dock.at.offset(sailor.at());
            if (!level.isPositionEntityTicking(at) || !level.areEntitiesLoaded(ChunkPos.asLong(at))) return;
            var wright = SeaFolk.settle(level, at, sailor.builds(), sailor.sea());
            if (wright == null) return;
            dock.wright = wright.getUUID();
            data.setDirty();
        }
    }

    record Shore(BlockPos at, int way) {}

    private static Blueprint plan(BlockPos at, int way) {
        return StrongholdPlans.get(new StrongholdPlans.Key(HarbourPlans.DOCK, Blueprint.facing(at.asLong(), way)));
    }

    /** For trying them: a dock on the shore nearest to {@code from}. */
    @Nullable
    public static BlockPos raise(ServerLevel level, BlockPos from, int reach) {
        var shore = shore(level, from, reach, false);
        if (shore == null) return null;
        build(level, shore.at, shore.way);
        for (var sailor : plan(shore.at, shore.way).sailors) SeaFolk.settle(level, shore.at.offset(sailor.at()), sailor.builds(), sailor.sea());
        return shore.at;
    }

    /** How far apart the columns that are looked at stand, and how many of them out to sea there must be water. */
    private static final int STEP = 3, OUT = 21;

    /** The nearest place to {@code from} with ground to stand on, open water before it and, if they have to {@code walk}, a dry way to it; or null. */
    @Nullable
    static Shore shore(ServerLevel level, BlockPos from, int reach, boolean walk) {
        int half = reach / STEP, wide = (half + OUT) * 2 + 1;
        // 1 for water, 2 for ground and 3 for what is not loaded: each is looked at once, for there are many.
        var seen = new byte[wide * wide];
        var pos = new BlockPos.MutableBlockPos();
        java.util.function.IntBinaryOperator what = (i, j) -> {
            int at = (i + half + OUT) * wide + j + half + OUT;
            if (seen[at] != 0) return seen[at];
            int x = from.getX() + i * STEP, z = from.getZ() + j * STEP;
            return seen[at] = (byte) (!level.isLoaded(pos.set(x, 0, z)) ? 3 : level.getFluidState(pos.set(x, surface(level, x, z), z)).is(FluidTags.WATER) ? 1 : 2);
        };
        for (int ring = 3; ring <= half; ring++) for (int i = -ring; i <= ring; i++) for (int j = -ring; j <= ring; j += Math.abs(i) == ring ? 1 : ring * 2) for (int way = 0; way < 4; way++) {
            int ax = Blueprint.gateX(way), az = Blueprint.gateZ(way);
            if (what.applyAsInt(i - ax * 2, j - az * 2) != 2 || what.applyAsInt(i + ax * 4, j + az * 4) != 1 || what.applyAsInt(i + ax * 12, j + az * 12) != 1 || what.applyAsInt(i + ax * OUT, j + az * OUT) != 1) continue;
            if (walk && !dry(what, i - ax * 2, j - az * 2)) continue;
            var at = suits(level, from.getX() + i * STEP, from.getZ() + j * STEP, way, from.getY());
            if (at != null) return new Shore(at, way);
        }
        return null;
    }

    /** Whether one gets from there to the middle without swimming, but for a brook. */
    private static boolean dry(java.util.function.IntBinaryOperator what, int i, int j) {
        int steps = Math.max(Math.abs(i), Math.abs(j)), wet = 0;
        for (int k = 0; k < steps; k++) if (what.applyAsInt(Math.round(i * (1 - k / (float) steps)), Math.round(j * (1 - k / (float) steps))) == 1 && ++wet > 3) return false;
        return true;
    }

    private static int surface(ServerLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
    }

    private static boolean wet(ServerLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z, int deep) {
        if (!level.isLoaded(pos.set(x, y, z)) || surface(level, x, z) != y) return false;
        for (int k = 0; k < deep; k++) if (!level.getFluidState(pos.set(x, y - k, z)).is(FluidTags.WATER)) return false;
        return true;
    }

    /** Where the floor of a dock at these columns would be, with the water towards the {@code way}-th side, or null. */
    @Nullable
    private static BlockPos suits(ServerLevel level, int x, int z, int way, int near) {
        int ax = Blueprint.gateX(way), az = Blueprint.gateZ(way);
        var pos = new BlockPos.MutableBlockPos();
        if (!level.isLoaded(pos.set(x + ax * 12, 0, z + az * 12)) || !level.isLoaded(pos.set(x, 0, z))) return null;
        int water = surface(level, x + ax * 12, z + az * 12);
        if (Math.abs(water - near) > 40 || !wet(level, pos, x + ax * 12, water, z + az * 12, 4)) return null;
        // The ground: low, and as nature left it.
        for (int f = -7; f <= 1; f += 2) for (int s = -4; s <= 4; s += 2) {
            int cx = x + ax * f - az * s, cz = z + az * f + ax * s;
            if (!level.isLoaded(pos.set(cx, 0, cz))) return null;
            int top = surface(level, cx, cz);
            var ground = level.getBlockState(pos.set(cx, top, cz));
            boolean wet = !ground.getFluidState().isEmpty();
            if (f <= -3 && (wet || top < water || top > water + 3) || top > water + 4 || !wet && !natural(ground)) return null;
        }
        for (int f = 4; f <= 22; f += 3) for (int s = -6; s <= 6; s += 3) if (!wet(level, pos, x + ax * f - az * s, water, z + az * f + ax * s, f < 8 ? 1 : 3)) return null;
        // No pond, but water to sail on.
        for (int f = 28; f <= 64; f += 9) for (int s = -9; s <= 9; s += 9) if (!wet(level, pos, x + ax * f - az * s, water, z + az * f + ax * s, 4)) return null;
        return new BlockPos(x, water + 1, z);
    }

    private static boolean natural(net.minecraft.world.level.block.state.BlockState ground) {
        return ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(BlockTags.BASE_STONE_OVERWORLD) || ground.is(BlockTags.TERRACOTTA) || ground.is(BlockTags.SNOW) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.CLAY)
                || ground.is(Blocks.SANDSTONE) || ground.is(BlockTags.LOGS);
    }

    static void build(ServerLevel level, BlockPos centre, int way) {
        var plan = plan(centre, way);
        var pos = new BlockPos.MutableBlockPos();
        for (int x = -plan.pad; x <= plan.pad; x++) for (int z = -plan.pad; z <= plan.pad; z++) StrongholdPiece.shore(level, plan, centre, pos, centre.getX() + x, centre.getZ() + z);
        // The world is made already: what joins with its neighbours has to do it now.
        for (int x = -plan.pad; x <= plan.pad; x++) for (int z = -plan.pad; z <= plan.pad; z++) for (int y = plan.bottom; y <= plan.top; y++) {
            if (plan.turned(x, y, z) == null) continue;
            pos.setWithOffset(centre, x, y, z);
            var state = level.getBlockState(pos);
            var joined = Block.updateFromNeighbourShapes(state, level, pos);
            if (joined != state && !joined.isAir()) level.setBlock(pos, joined, FLAGS);
        }
    }
}
