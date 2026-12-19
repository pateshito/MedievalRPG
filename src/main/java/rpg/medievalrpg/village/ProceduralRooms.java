package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.List;

/**
 * Rooms of the villages the mod builds without templates: a box with walls, floor and ceiling, a door in the wall that
 * faces {@code front}, and the furniture of its trade. On the surface a room is a house with a roof; underground it is
 * carved out of the rock and lined.
 */
final class ProceduralRooms {
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private ProceduralRooms() {}

    /**
     * A room: walls on {@code x0..x1} and {@code z0..z1} (inclusive), people stand at {@code y}, the door is in the
     * wall that looks towards {@code front}, at {@code door}.
     */
    record Room(int x0, int z0, int x1, int z1, int y, Direction front, BlockPos door) {
        boolean wall(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1 && (x == x0 || x == x1 || z == z0 || z == z1);
        }

        boolean inside(int x, int z) {
            return x > x0 && x < x1 && z > z0 && z < z1;
        }

        int[] workArea() {
            return new int[]{x0, z0, x1, z1};
        }

        /** The ground in front of the door, where its path starts. */
        BlockPos step() {
            return door.relative(front);
        }

        /** A room of {@code width} by {@code depth} (outer, along and across the door wall) whose door is at {@code door}. */
        static Room facing(BlockPos door, Direction front, int width, int depth) {
            var back = front.getOpposite();
            var right = front.getClockWise();
            var a = door.relative(right, width / 2);
            var b = door.relative(right, -(width - 1 - width / 2)).relative(back, depth - 1);
            return new Room(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()),
                    Math.max(a.getZ(), b.getZ()), door.getY(), front, door.immutable());
        }
    }

    /** What a room became: its trade, its station, its beds and, for a farm, its crops. */
    record Building(StarterVillagePlan.Role role, Room room, BlockPos station, List<BlockPos> beds, List<BlockPos> crops) {}

    static void set(ServerLevel level, int x, int y, int z, BlockState state) {
        level.setBlock(new BlockPos(x, y, z), state, FLAGS);
    }

    static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, FLAGS);
    }

    /** A house on the ground: foundation down to the ground, floor, walls with windows, flat ceiling and a stepped roof. */
    static void house(ServerLevel level, VillageStyle style, Room room, int lowestGround) {
        int top = room.y() + style.height();
        for (int x = room.x0(); x <= room.x1(); x++) {
            for (int z = room.z0(); z <= room.z1(); z++) {
                for (int y = Math.min(lowestGround, room.y() - 1) - 1; y < room.y() - 1; y++) {
                    set(level, x, y, z, style.foundation());
                }
                set(level, x, room.y() - 1, z, room.wall(x, z) ? style.foundation() : style.floor());
                boolean corner = (x == room.x0() || x == room.x1()) && (z == room.z0() || z == room.z1());
                for (int y = room.y(); y < top; y++) {
                    BlockState state;
                    if (!room.wall(x, z)) state = Blocks.AIR.defaultBlockState();
                    else if (corner) state = style.pillar();
                    else if (y == room.y() + style.scale() && (x + z) % 3 == 0) state = style.window();
                    else state = style.wall();
                    set(level, x, y, z, state);
                }
            }
        }
        // Overhanging ceiling, then rings that step in to a ridge.
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
            for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                set(level, x, top, z, room.wall(x, z) || !room.inside(x, z) ? style.trim() : style.roof());
            }
        }
        for (int k = 1; ; k++) {
            int ax = room.x0() - 1 + k, bx = room.x1() + 1 - k, az = room.z0() - 1 + k, bz = room.z1() + 1 - k;
            if (ax > bx || az > bz) break;
            for (int x = ax; x <= bx; x++) {
                for (int z = az; z <= bz; z++) {
                    if (x == ax || x == bx || z == az || z == bz || bx - ax < 2 || bz - az < 2) {
                        set(level, x, top + k, z, style.roof());
                    }
                }
            }
        }
        // Clear what stood above: trees, snow.
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
            for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                int roofTop = top + Math.min(room.x1() - room.x0(), room.z1() - room.z0()) / 2 + 2;
                for (int y = roofTop; y < roofTop + 12; y++) {
                    var pos = new BlockPos(x, y, z);
                    var state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    if (state.is(net.minecraft.tags.BlockTags.LOGS) || state.is(net.minecraft.tags.BlockTags.LEAVES)
                            || state.canBeReplaced()) {
                        set(level, pos, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    /** The rock shell around a carved space: floor, walls and ceiling of {@code lining}. Call for all spaces first. */
    static void line(ServerLevel level, VillageStyle style, int x0, int z0, int x1, int z1, int y, int height) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                set(level, x, y - 1, z, style.floor());
                set(level, x, y + height, z, style.lining());
                if (x == x0 || x == x1 || z == z0 || z == z1) {
                    for (int dy = 0; dy < height; dy++) set(level, x, y + dy, z, style.lining());
                }
            }
        }
    }

    /** The air of a carved space, inside its lining. */
    static void hollow(ServerLevel level, int x0, int z0, int x1, int z1, int y, int height) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int dy = 0; dy < height; dy++) set(level, x, y + dy, z, Blocks.AIR.defaultBlockState());
            }
        }
    }

    /** A carved room: walls of the style, pillars in the corners and a lamp in the ceiling. Its air is already hollow. */
    static void dress(ServerLevel level, VillageStyle style, Room room) {
        int height = style.height();
        for (int x = room.x0(); x <= room.x1(); x++) {
            for (int z = room.z0(); z <= room.z1(); z++) {
                if (!room.wall(x, z)) continue;
                boolean corner = (x == room.x0() || x == room.x1()) && (z == room.z0() || z == room.z1());
                for (int dy = 0; dy < height; dy++) {
                    set(level, x, room.y() + dy, z, corner ? style.pillar() : style.wall());
                }
            }
        }
    }

    /** The doorway in the front wall, with a door where the style is small enough to have one. */
    static void doorway(ServerLevel level, VillageStyle style, Room room, boolean withDoor) {
        var side = room.front().getClockWise();
        int half = style.doorWidth() / 2;
        for (int offset = -half; offset <= half; offset++) {
            for (int dy = 0; dy < style.doorHeight(); dy++) {
                set(level, room.door().relative(side, offset).above(dy), Blocks.AIR.defaultBlockState());
            }
        }
        if (withDoor && style.hasDoor()) {
            var door = style.door().defaultBlockState().setValue(DoorBlock.FACING, room.front().getOpposite());
            set(level, room.door(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            set(level, room.door().above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }
    }

    /** A bed whose head lies on {@code head} and whose foot is towards {@code footward}; returns the head. */
    static BlockPos bed(ServerLevel level, VillageStyle style, BlockPos head, Direction footward) {
        var state = style.bed().defaultBlockState().setValue(BedBlock.FACING, footward.getOpposite());
        set(level, head.relative(footward), state.setValue(BedBlock.PART, BedPart.FOOT));
        set(level, head, state.setValue(BedBlock.PART, BedPart.HEAD));
        return head.immutable();
    }

    /**
     * Furniture of {@code role}: its station against the back wall and beds in the back corners, heads to the wall.
     * Homes get two beds, workers one (the barracks none: guards keep watch), the guild one for the master and the
     * instructor shares the station.
     */
    static Building furnish(ServerLevel level, VillageStyle style, StarterVillagePlan.Role role, Room room, boolean carved) {
        var front = room.front();
        var back = front.getOpposite();
        var right = front.getClockWise();
        int depth = Math.abs(front.getStepX()) == 1 ? room.x1() - room.x0() : room.z1() - room.z0();
        int width = Math.abs(front.getStepX()) == 1 ? room.z1() - room.z0() : room.x1() - room.x0();
        var backCenter = room.door().relative(back, depth - 1);
        int side = width / 2 - 1;
        var leftCorner = backCenter.relative(right, -side);
        var rightCorner = backCenter.relative(right, side);
        var beds = new ArrayList<BlockPos>();
        BlockPos station = null;
        switch (role) {
            case HOME -> {
                beds.add(bed(level, style, leftCorner, front));
                beds.add(bed(level, style, rightCorner, front));
                set(level, backCenter, Blocks.CHEST.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.ChestBlock.FACING, front));
                station = beds.getFirst();
            }
            default -> {
                station = backCenter.immutable();
                set(level, station, stationBlock(role));
                if (role != StarterVillagePlan.Role.BARRACKS) beds.add(bed(level, style, leftCorner, front));
                set(level, rightCorner, Blocks.BARREL.defaultBlockState());
                if (role == StarterVillagePlan.Role.SMITHY) set(level, rightCorner.relative(front), Blocks.ANVIL.defaultBlockState());
                if (role == StarterVillagePlan.Role.INN) {
                    // Two spare beds for travellers and for workers whose own room has none.
                    beds.add(bed(level, style, rightCorner.relative(front, 2), right.getOpposite()));
                }
            }
        }
        // A lamp hanging from the middle of the ceiling, however high the ceiling is.
        var middle = room.door().relative(back, depth / 2).above(2);
        for (int up = 0; up < 12 && level.getBlockState(middle.above()).isAir(); up++) middle = middle.above();
        if (level.getBlockState(middle).isAir() && !level.getBlockState(middle.above()).isAir()) {
            set(level, middle, style.hangingLight());
        }
        return new Building(role, room, station, List.copyOf(beds), List.of());
    }

    static BlockState stationBlock(StarterVillagePlan.Role role) {
        return switch (role) {
            case SMITHY -> Blocks.SMITHING_TABLE.defaultBlockState();
            case MARKET -> Blocks.BARREL.defaultBlockState();
            case GUILD -> Blocks.LECTERN.defaultBlockState();
            case INN -> Blocks.SMOKER.defaultBlockState();
            case BARRACKS -> Blocks.GRINDSTONE.defaultBlockState();
            case TOWN_HALL -> Blocks.CARTOGRAPHY_TABLE.defaultBlockState();
            case STOREHOUSE -> Blocks.CAULDRON.defaultBlockState();
            case FARM -> Blocks.COMPOSTER.defaultBlockState();
            default -> Blocks.CRAFTING_TABLE.defaultBlockState();
        };
    }

    /**
     * A wheat field beside a farm: farmland watered from pools and wheat planted. Returns the crop positions.
     */
    static List<BlockPos> field(ServerLevel level, VillageStyle style, int x0, int z0, int x1, int z1, int y) {
        var crops = new ArrayList<BlockPos>();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean water = (x - x0) % 4 == 2 && (z - z0) % 4 == 2;
                set(level, x, y - 2, z, style.foundation());
                if (water) {
                    set(level, x, y - 1, z, Blocks.WATER.defaultBlockState());
                    set(level, x, y, z, Blocks.AIR.defaultBlockState());
                    continue;
                }
                set(level, x, y - 1, z, Blocks.FARMLAND.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
                set(level, x, y, z, Blocks.WHEAT.defaultBlockState());
                crops.add(new BlockPos(x, y, z));
            }
        }
        return crops;
    }
}
