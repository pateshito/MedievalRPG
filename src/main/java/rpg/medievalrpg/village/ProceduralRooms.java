package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import net.minecraft.world.level.storage.loot.LootTable;

import java.util.ArrayList;
import java.util.List;

/**
 * Rooms of the villages the mod builds without templates: a box with walls, floor and ceiling, a door in the wall that
 * faces {@code front}, and the furniture of its trade. {@link RaceHouses} builds the house around it.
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

    /** Blocks placed since the last {@link #settle} whose shape depends on their neighbours. */
    private static List<BlockPos> joined = new ArrayList<>();

    /** Runs {@code job} keeping the blocks it leaves unjoined in {@code list}, so villages built at once do not mix. */
    static void joining(List<BlockPos> list, Runnable job) {
        var others = joined;
        joined = list;
        try {
            job.run();
        } finally {
            joined = others;
        }
    }

    static void set(ServerLevel level, int x, int y, int z, BlockState state) {
        set(level, new BlockPos(x, y, z), state);
    }

    /** What each block was before, while somebody only wants to know what would be built ({@link HouseBuilder}). */
    static java.util.Map<BlockPos, BlockState> drawing;

    static void set(ServerLevel level, BlockPos pos, BlockState state) {
        if (drawing != null) drawing.putIfAbsent(pos.immutable(), level.getBlockState(pos));
        level.setBlock(pos, state, FLAGS);
        var block = state.getBlock();
        if (block instanceof StairBlock || block instanceof CrossCollisionBlock || block instanceof WallBlock) {
            joined.add(pos.immutable());
        }
    }

    /**
     * Blocks are placed without telling their neighbours, so fences, walls, panes and the corners of stairs stay
     * unjoined until this is called, once, when a village is finished.
     */
    static void settle(ServerLevel level) {
        for (var pos : joined) {
            var state = level.getBlockState(pos);
            var shaped = Block.updateFromNeighbourShapes(state, level, pos);
            if (shaped != state && !shaped.isAir()) level.setBlock(pos, shaped, FLAGS);
        }
        joined.clear();
    }

    /** Fills the chest or barrel at {@code pos} the first time someone opens it, from a table of the culture. */
    static void loot(ServerLevel level, BlockPos pos, Culture.Habitat habitat, String kind, net.minecraft.util.RandomSource random) {
        if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container) {
            container.setLootTable(lootTable(habitat, kind), random.nextLong());
        }
    }

    static ResourceKey<LootTable> lootTable(Culture.Habitat habitat, String kind) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath("medievalrpg",
                "chests/village/" + habitat.getSerializedName() + "/" + kind));
    }

    /** What a building keeps in its chests. */
    static String lootKind(StarterVillagePlan.Role role) {
        return switch (role) {
            case SMITHY -> "smithy";
            case BARRACKS -> "armory";
            case GUILD, TOWN_HALL -> "study";
            case MARKET, STOREHOUSE -> "store";
            case INN, FARM -> "pantry";
            default -> "home";
        };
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
     * A wheat field beside a farm, {@code f} = {x0, z0, x1, z1}: a ditch down the middle, a border of logs and lamps so
     * the wheat grows underground too. Returns the crop positions.
     */
    static List<BlockPos> field(ServerLevel level, VillageStyle style, CavernLook look, int[] f, int y, net.minecraft.util.RandomSource random) {
        int wetX = (f[0] + f[2]) / 2, wetZ = (f[1] + f[3]) / 2;
        boolean alongX = f[2] - f[0] > f[3] - f[1];
        var crops = new ArrayList<BlockPos>();
        for (int x = f[0] - 1; x <= f[2] + 1; x++) {
            for (int z = f[1] - 1; z <= f[3] + 1; z++) {
                boolean edge = x < f[0] || x > f[2] || z < f[1] || z > f[3];
                if (edge) {
                    // A low border of logs with a lamp in every corner and halfway.
                    set(level, x, y - 1, z, look.post().defaultBlockState());
                    boolean corner = (x < f[0] || x > f[2]) && (z < f[1] || z > f[3]);
                    if (corner || (alongX ? x == wetX : z == wetZ)) {
                        set(level, x, y, z, look.rail().defaultBlockState());
                        set(level, x, y + 1, z, Blocks.LANTERN.defaultBlockState());
                    }
                    continue;
                }
                if (alongX ? z == wetZ : x == wetX) {
                    boolean lit = Math.floorMod(alongX ? x - f[0] : z - f[1], 4) == 2;
                    set(level, x, y - 2, z, style.foundation());
                    set(level, x, y - 1, z, lit ? look.glow().defaultBlockState() : Blocks.WATER.defaultBlockState());
                    continue;
                }
                set(level, x, y - 2, z, Blocks.DIRT.defaultBlockState());
                set(level, x, y - 1, z, Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
                set(level, x, y, z, Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, random.nextInt(8)));
                crops.add(new BlockPos(x, y, z));
            }
        }
        return crops;
    }
}
