package rpg.medievalrpg.village;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.io.IOException;
import java.util.Collection;
import java.util.Locale;
import java.util.function.Function;

/** Finishes CTOV templates for the village: vanilla stand-ins for blocks of absent mods, and a bed for each worker. */
public final class TemplateFurnishing {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int REACH = 8;

    private TemplateFurnishing() {}

    /** Vanilla block that plays the same part as a block from a mod that is not installed, or null to leave air. */
    static Block standIn(ResourceLocation missing) {
        var path = missing.getPath().toLowerCase(Locale.ROOT);
        if (path.contains("barrel") || path.contains("box") || path.contains("crate")) return Blocks.BARREL;
        if (path.contains("arms") || path.contains("anvil") || path.contains("forge")) return Blocks.SMITHING_TABLE;
        if (path.contains("table") || path.contains("workbench") || path.contains("bench")) return Blocks.CRAFTING_TABLE;
        if (path.contains("shelf")) return Blocks.BOOKSHELF;
        if (path.contains("lantern") || path.contains("lamp")) return Blocks.LANTERN;
        return null;
    }

    /**
     * Reads the template's raw palette and fills the cells whose block belongs to a mod that is not installed.
     * @param toWorld turns a template-relative position into the placed world position
     */
    static int replaceMissingBlocks(ServerLevel level, ResourceLocation template, Function<BlockPos, BlockPos> toWorld) {
        var file = ResourceLocation.fromNamespaceAndPath(template.getNamespace(), "structure/" + template.getPath() + ".nbt");
        var resource = level.getServer().getResourceManager().getResource(file);
        if (resource.isEmpty()) return 0;
        CompoundTag root;
        try (var input = resource.get().open()) {
            root = NbtIo.readCompressed(input, NbtAccounter.unlimitedHeap());
        } catch (IOException exception) {
            LogUtils.getLogger().warn("Could not read {} to replace missing blocks", file, exception);
            return 0;
        }
        var palette = root.contains("palette", Tag.TAG_LIST) ? root.getList("palette", Tag.TAG_COMPOUND)
                : root.getList("palettes", Tag.TAG_LIST).getList(0);
        var standIns = new Block[palette.size()];
        boolean any = false;
        for (int index = 0; index < palette.size(); index++) {
            var name = ResourceLocation.tryParse(palette.getCompound(index).getString("Name"));
            if (name != null && !BuiltInRegistries.BLOCK.containsKey(name)) {
                standIns[index] = standIn(name);
                any |= standIns[index] != null;
            }
        }
        if (!any) return 0;
        int replaced = 0;
        var blocks = root.getList("blocks", Tag.TAG_COMPOUND);
        for (int index = 0; index < blocks.size(); index++) {
            var entry = blocks.getCompound(index);
            int state = entry.getInt("state");
            if (state < 0 || state >= standIns.length || standIns[state] == null) continue;
            var pos = entry.getList("pos", Tag.TAG_INT);
            var world = toWorld.apply(new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)));
            if (level.getBlockState(world).isAir()) {
                level.setBlock(world, standIns[state].defaultBlockState(), FLAGS);
                replaced++;
            }
        }
        return replaced;
    }

    /**
     * A bed for a worker inside its building: a free bed of the template if there is one, otherwise a new bed against
     * an interior wall on the entrance floor, away from the door and the work station.
     * @return the bed's head, or null when the building has no room for one
     */
    public static BlockPos workerBed(ServerLevel level, StarterVillagePlan.Plot plot, BlockPos entrance, BlockPos station,
                                     Collection<BlockPos> taken) {
        int floor = entrance.getY();
        for (int x = plot.west(); x < plot.west() + plot.width(); x++) {
            for (int z = plot.north(); z < plot.north() + plot.depth(); z++) {
                for (int y = floor - 1; y <= floor + 12; y++) {
                    var pos = new BlockPos(x, y, z);
                    var state = level.getBlockState(pos);
                    if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD
                            && !taken.contains(pos)) {
                        return pos;
                    }
                }
            }
        }
        // Only the floor reached from the station without crossing a door and under a roof is "inside": porches,
        // eaves and yards are not, even when walls surround them on three sides. Without room inside, no bed.
        if (station == null) return null;
        var inside = interior(level, plot, station);
        BlockPos best = null;
        Direction bestFacing = null;
        double bestScore = -1;
        for (int x = plot.west(); x < plot.west() + plot.width(); x++) {
            for (int z = plot.north(); z < plot.north() + plot.depth(); z++) {
              for (int y = floor; y <= floor + 1; y++) {
                var foot = new BlockPos(x, y, z);
                for (var facing : Direction.Plane.HORIZONTAL) {
                    var head = foot.relative(facing);
                    if (!inside.contains(foot) || !inside.contains(head)
                            || !plot.contains(head.getX(), head.getZ()) || !fits(level, foot) || !fits(level, head)
                            || !solid(level, head.relative(facing)) || !indoors(level, foot) || nearDoor(level, foot)
                            || nearDoor(level, head) || foot.distManhattan(entrance) < 3 || foot.distManhattan(station) < 2
                            || head.distManhattan(station) < 2) {
                        continue;
                    }
                    double score = foot.distSqr(entrance);
                    if (score > bestScore) {
                        best = foot;
                        bestFacing = facing;
                        bestScore = score;
                    }
                }
              }
            }
        }
        if (best == null) return null;
        var head = best.relative(bestFacing);
        var bed = Blocks.BROWN_BED.defaultBlockState().setValue(BedBlock.FACING, bestFacing);
        level.setBlock(best, bed.setValue(BedBlock.PART, BedPart.FOOT), FLAGS);
        level.setBlock(head, bed.setValue(BedBlock.PART, BedPart.HEAD), FLAGS);
        return head;
    }

    private static final int INTERIOR_LIMIT = 4_096;

    /**
     * Walkable cells of the building that holds {@code station}: a flood fill from the station through open, roofed
     * cells of the plot that never passes through a door. Steps of one block up or down are allowed.
     */
    static java.util.Set<BlockPos> interior(ServerLevel level, StarterVillagePlan.Plot plot, BlockPos station) {
        return interior(level, plot::contains, station);
    }

    /** Columns of ground a building flood fill may enter. */
    @FunctionalInterface
    public interface Ground {
        boolean contains(int x, int z);
    }

    /** {@link #interior(ServerLevel, StarterVillagePlan.Plot, BlockPos)} for any ground, such as a worker's plot. */
    public static java.util.Set<BlockPos> interior(ServerLevel level, Ground plot, BlockPos station) {
        var inside = new java.util.HashSet<BlockPos>();
        var queue = new java.util.ArrayDeque<BlockPos>();
        for (var direction : Direction.Plane.HORIZONTAL) {
            for (int dy = -1; dy <= 1; dy++) {
                var start = station.relative(direction).above(dy);
                if (open(level, plot, start) && inside.add(start)) queue.add(start);
            }
        }
        while (!queue.isEmpty() && inside.size() < INTERIOR_LIMIT) {
            var cell = queue.poll();
            for (var direction : Direction.Plane.HORIZONTAL) {
                for (int dy = -1; dy <= 1; dy++) {
                    var next = cell.relative(direction).above(dy);
                    if (!inside.contains(next) && open(level, plot, next)) {
                        inside.add(next);
                        queue.add(next);
                    }
                }
            }
        }
        return inside;
    }

    /** A cell someone can stand in: inside the plot, room to stand, ground below, a roof above and no door. */
    private static boolean open(ServerLevel level, Ground plot, BlockPos pos) {
        if (!plot.contains(pos.getX(), pos.getZ())) return false;
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock || level.getBlockState(pos.above()).getBlock() instanceof DoorBlock) {
            return false;
        }
        // Carpets, slabs and other low blocks can be walked over; anything taller blocks the way.
        var shape = state.getCollisionShape(level, pos);
        if (!shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.5
                || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
            return false;
        }
        var below = pos.below();
        if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return false;
        for (int up = 2; up <= REACH + 4; up++) {
            if (!level.getBlockState(pos.above(up)).isAir()) return true;
        }
        return false;
    }

    private static boolean fits(ServerLevel level, BlockPos pos) {
        var below = pos.below();
        return level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    private static boolean solid(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isSolidRender(level, pos);
    }

    /** Roofed, and walled on at least three sides within a few blocks (the fourth is usually the doorway). */
    private static boolean indoors(ServerLevel level, BlockPos pos) {
        boolean roofed = false;
        for (int up = 2; up <= REACH && !roofed; up++) {
            roofed = !level.getBlockState(pos.above(up)).isAir();
        }
        if (!roofed) return false;
        int walls = 0;
        for (var direction : Direction.Plane.HORIZONTAL) {
            boolean wall = false;
            for (int step = 1; step <= REACH && !wall; step++) {
                wall = solid(level, pos.relative(direction, step).above());
            }
            if (wall) walls++;
        }
        return walls >= 3;
    }

    private static boolean nearDoor(ServerLevel level, BlockPos pos) {
        for (var direction : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(pos.relative(direction)).getBlock() instanceof DoorBlock) return true;
        }
        return level.getBlockState(pos).getBlock() instanceof DoorBlock;
    }
}
