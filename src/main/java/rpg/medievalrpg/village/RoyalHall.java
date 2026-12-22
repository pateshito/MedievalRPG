package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The hall of the king, at the top of the tower. {@link CapitalLayout} leaves a stair up the whole tower and three
 * small floors at the top; this turns the last {@value #TOP} − {@value #FLOOR} blocks into one tall room where the
 * stair ends. It only changes the inside, so it is also worked into the towers of capitals built before the king.
 */
public final class RoyalHall {
    /** Heights over the floor of the tower's ground hall: the king's floor, where the walls close in, and the spire. */
    static final int FLOOR = 83, NARROW = 98, TOP = 112;
    /** The ground hall of the tower over the centre of the capital. */
    static final int BASE = 3;
    /** How far from the middle the room is open: below {@link #NARROW}, and above it. */
    private static final double WIDE = 7.4, SLIM = 4.4;
    /** The last steps of the stair, in half blocks: the floor stays open over them. */
    private static final int LAST_STEP = FLOOR * 2 - 1, OPEN_STEPS = 11;

    private RoyalHall() {}

    /** Where the king stands, before his throne; {@code center} is the centre of the capital. */
    public static BlockPos post(BlockPos center) {
        return center.offset(0, BASE + FLOOR, -4);
    }

    /** Where someone who climbed the stair comes out, more or less. */
    public static BlockPos arrival(BlockPos center) {
        return center.offset(0, BASE + FLOOR, 5);
    }

    /** Whether the whole room is in loaded chunks. */
    public static boolean loaded(ServerLevel level, BlockPos center) {
        return level.hasChunksAt(center.offset(-9, 0, -9), center.offset(9, 0, 9)) && level.isPositionEntityTicking(post(center));
    }

    /** Whether the stair comes up through the floor at {@code dx, dz}. */
    static boolean opening(int dx, int dz) {
        double r = Math.sqrt(dx * dx + dz * dz);
        if (r < 0.9 || r > 3.4) return false;
        for (int step = LAST_STEP - OPEN_STEPS + 1; step <= LAST_STEP; step++) if (onStep(dx, dz, step)) return true;
        return false;
    }

    /** The same steps as {@code CapitalLayout.towerInside}. */
    private static boolean onStep(int dx, int dz, int step) {
        double angle = Math.PI / 2 + step * Math.PI / 9;
        return Math.abs(Math.IEEEremainder(Math.atan2(dz, dx) - angle, Math.PI * 2)) <= Math.PI / 12;
    }

    /** The steps by which one leaves the stair: no rail there. */
    private static boolean exit(int dx, int dz) {
        for (int step = LAST_STEP - 1; step <= LAST_STEP + 2; step++) if (onStep(dx, dz, step)) return true;
        return false;
    }

    /** Makes the room. Doing it again gives the same room. */
    public static void build(ServerLevel level, BlockPos center) {
        var random = RandomSource.create(center.asLong());
        int base = center.getY() + BASE;
        // Emptied from the top down, so that nothing hanging or standing is left to fall.
        for (int h = TOP - 1; h >= FLOOR; h--) {
            double open = h < NARROW ? WIDE : SLIM;
            for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
                if (Math.sqrt(dx * dx + dz * dz) > open) continue;
                var pos = at(center, dx, base + h, dz);
                if (level.getBlockState(pos).isAir()) continue;
                var container = level.getBlockEntity(pos);
                // A chest nobody opened would roll its loot on being removed, and spill it over the floor.
                if (container instanceof RandomizableContainer chest) chest.setLootTable(null);
                Clearable.tryClear(container);
                set(level, pos, Blocks.AIR);
            }
        }
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            double r = Math.sqrt(dx * dx + dz * dz);
            if (r > 7.6) continue;
            var pos = at(center, dx, base + FLOOR - 1, dz);
            // The last steps are as high as the floor, which stays open around them.
            if (opening(dx, dz)) continue;
            boolean ring = Math.abs(r - 6) < 0.5;
            set(level, pos, ring ? Blocks.WAXED_OXIDIZED_CUT_COPPER : (dx + dz) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.POLISHED_ANDESITE);
            boolean edge = Direction.Plane.HORIZONTAL.stream().anyMatch(d -> opening(dx(d, pos, center), dz(d, pos, center)));
            if (edge && !exit(dx, dz)) set(level, pos.above(), Blocks.POLISHED_DEEPSLATE_WALL);
        }
        throne(level, center, base + FLOOR);
        for (int k = 0; k < 8; k++) {
            double angle = (k + 0.5) * Math.PI / 4;
            int px = (int) Math.round(Math.cos(angle) * 6.6), pz = (int) Math.round(Math.sin(angle) * 6.6);
            for (int h = 0; h < 10; h++) {
                set(level, at(center, px, base + FLOOR + h, pz), h == 0 || h == 9 ? Blocks.CHISELED_DEEPSLATE : h == 5 ? Blocks.OCHRE_FROGLIGHT : Blocks.POLISHED_DEEPSLATE);
            }
            var in = CavernPlan.towards(-px, -pz);
            var hung = at(center, px, base + FLOOR + 4, pz).relative(in);
            if (level.getBlockState(hung).isAir()) set(level, hung, RaceHouses.banner(Culture.Habitat.values()[k % Culture.Habitat.values().length], random)
                    .setValue(HorizontalDirectionalBlock.FACING, in));
        }
        // A crown of lamps where the walls close in.
        for (int k = 0; k < 8; k++) {
            double angle = k * Math.PI / 4;
            var lamp = at(center, (int) Math.round(Math.cos(angle) * 5.5), base + NARROW - 1, (int) Math.round(Math.sin(angle) * 5.5));
            if (!level.getBlockState(lamp.above()).isAir()) set(level, lamp, RaceHouses.hangingLantern(Blocks.LANTERN));
        }
        ProceduralRooms.settle(level);
    }

    private static int dx(Direction d, BlockPos pos, BlockPos center) {
        return pos.getX() + d.getStepX() - center.getX();
    }

    private static int dz(Direction d, BlockPos pos, BlockPos center) {
        return pos.getZ() + d.getStepZ() - center.getZ();
    }

    private static void throne(ServerLevel level, BlockPos center, int y) {
        for (int x = -2; x <= 2; x++) set(level, at(center, x, y, -7), Blocks.CHISELED_STONE_BRICKS);
        for (int x = -1; x <= 1; x++) set(level, at(center, x, y, -6), Blocks.CHISELED_STONE_BRICKS);
        for (int x = -1; x <= 1; x++) set(level, at(center, x, y, -5), stairs(Direction.NORTH));
        set(level, at(center, 0, y + 1, -6), Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        for (int h = 1; h < 6; h++) for (int x = -1; x <= 1; x++) {
            if (h == 5 && x != 0) continue;
            set(level, at(center, x, y + h, -7), h >= 4 || x != 0 ? Blocks.GOLD_BLOCK : Blocks.RED_WOOL);
        }
        for (int x : new int[]{-2, 2}) set(level, at(center, x, y + 1, -7), Blocks.LANTERN);
    }

    private static BlockState stairs(Direction facing) {
        return Blocks.POLISHED_DEEPSLATE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    private static BlockPos at(BlockPos center, int dx, int y, int dz) {
        return new BlockPos(center.getX() + dx, y, center.getZ() + dz);
    }

    private static void set(ServerLevel level, BlockPos pos, Block block) {
        set(level, pos, block.defaultBlockState());
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        ProceduralRooms.set(level, pos, state);
    }
}
