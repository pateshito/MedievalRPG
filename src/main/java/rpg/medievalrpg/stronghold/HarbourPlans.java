package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import rpg.medievalrpg.stronghold.Blueprint.Brush;

/**
 * The harbours, drawn with the sea to the south and the floor one block over the water: a quay with its square, a pier
 * between two deep berths, a yard where a ship is being built, houses, and a mole with a lighthouse that is seen from far
 * away. A dock is the small one that a village by the water has: a pier, a hut and a crane.
 */
final class HarbourPlans {
    static final String HARBOUR = "harbour", DOCK = "dock";
    /** How far the great one goes from its middle, and how its ground joins the land. */
    static final int PAD = 46, SLOPE = 9, HALF = 27, BACK = 27, FRONT = 3;
    private static final int DEEP = -6;
    private final Blueprint b;

    private HarbourPlans(int pad, int slope, long seed) {
        b = new Blueprint(pad, slope, seed);
    }

    static Blueprint harbour(long seed) {
        var plan = new HarbourPlans(PAD, SLOPE, seed);
        plan.b.land = new Blueprint.Land(HALF, BACK, FRONT);
        plan.quay();
        plan.basin();
        plan.pier(0, 38, 9);
        plan.lighthouse(24, 37);
        plan.yard(-18);
        plan.house(8, -19, 19, -8, 2, Blocks.WHITE_TERRACOTTA, true);
        plan.house(-10, -25, -4, -17, 1, Blocks.LIGHT_BLUE_TERRACOTTA, false);
        plan.house(-24, -26, -16, -20, 1, Blocks.YELLOW_TERRACOTTA, false);
        plan.market();
        plan.crane(-7, 1);
        plan.crane(13, 1);
        plan.dressing();
        plan.b.sailor(5, 1, -4, true);
        plan.b.sailor(-5, 1, -1, false);
        plan.b.sailor(10, 1, -2, false);
        plan.b.sailor(1, 1, 24, false);
        plan.b.sailor(-14, 1, -6, false);
        return plan.b;
    }

    static Blueprint dock(long seed) {
        var plan = new HarbourPlans(22, 0, seed);
        plan.b.land = new Blueprint.Land(4, 5, 1);
        var b = plan.b;
        b.fill(-4, 0, -5, 4, 0, 1, plan.paving());
        b.fill(-4, -4, 1, 4, -1, 1, plan.wall());
        plan.pier(0, 17, 5);
        // A hut for the tools.
        for (int x : new int[]{-4, -1}) for (int z : new int[]{-5, -2}) b.fill(x, 1, z, x, 3, z, Blueprint.of(Blocks.STRIPPED_SPRUCE_LOG));
        for (int x = -3; x <= -2; x++) b.fill(x, 1, -5, x, 3, -5, Blueprint.of(Blocks.SPRUCE_PLANKS));
        for (int z = -4; z <= -3; z++) b.fill(-4, 1, z, -4, 3, z, Blueprint.of(Blocks.SPRUCE_PLANKS));
        b.gable(-4, -5, -1, -2, 4, false, Blocks.DARK_OAK_STAIRS, Blueprint.of(Blocks.DARK_OAK_PLANKS), Blueprint.of(Blocks.SPRUCE_PLANKS));
        b.put(-3, 1, -4, Blocks.CARTOGRAPHY_TABLE);
        b.put(-2, 1, -4, Blocks.BARREL);
        b.put(-3, 3, -3, Buildings.lantern(false, true));
        plan.crane(3, -1);
        plan.stack(3, -4);
        b.sailor(1, 1, -2, true);
        return b;
    }

    // ---- the ground

    private Brush paving() {
        return b.mix(Blocks.STONE_BRICKS, Blocks.ANDESITE, Blocks.COBBLESTONE, Blocks.POLISHED_ANDESITE, Blocks.MOSSY_COBBLESTONE);
    }

    private Brush wall() {
        return b.mix(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE);
    }

    private void quay() {
        var paving = paving();
        var road = b.mix(Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.COARSE_DIRT);
        for (int x = -HALF; x <= HALF; x++) for (int z = -BACK; z <= FRONT; z++) {
            // The paving ends ragged towards the land.
            double edge = -7 - 1.6 * Math.sin(x * 0.45 + 1) - 2.2 * b.noise(x, 21, z);
            boolean way = Math.abs(x) <= 2 && b.noise(x, 22, z) < 1.25 - Math.abs(x) * 0.2;
            b.put(x, 0, z, z > edge ? paving.at(x, 0, z) : way ? road.at(x, 0, z) : Blocks.GRASS_BLOCK.defaultBlockState());
            if (z <= edge) b.put(x, -1, z, Blocks.DIRT);
        }
        for (int z = BACK + 1; z <= BACK + SLOPE; z++) for (int x = -2; x <= 2; x++) if (b.noise(x, 23, z) > (z - BACK) / (double) SLOPE * 0.8) b.ground(x, -z, road.at(x, 0, z));
        // The front of dressed stone, with a kerb and posts to tie the ropes to.
        b.fill(-HALF, DEEP, FRONT, HALF, -1, FRONT, wall());
        for (int side : new int[]{-HALF, HALF}) b.fill(side, DEEP, -4, side, -1, FRONT, wall());
        for (int x = -HALF; x <= HALF; x++) b.put(x, 0, FRONT, Math.floorMod(x, 5) == 0 ? Blocks.CHISELED_STONE_BRICKS : Blocks.SMOOTH_STONE);
        for (int x = -10; x <= 20; x += 5) if (Math.abs(x) > 3) b.put(x, 1, FRONT, Math.floorMod(x, 10) == 0 ? Blocks.STONE_BRICK_WALL : Blocks.STRIPPED_DARK_OAK_LOG);
    }

    /** Deep water before the quay, whatever the bottom is like. */
    private void basin() {
        for (int x = -HALF + 2; x <= 20; x++) for (int z = FRONT + 1; z <= PAD - 1; z++) for (int y = DEEP; y < 0; y++) b.put(x, y, z, Blocks.WATER);
    }

    // ---- over the water

    /** A pier of planks on piles that ends in a platform {@code wide} to each side. */
    private void pier(int cx, int length, int wide) {
        int from = b.land.front() + 1;
        var boards = b.mix(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS);
        for (int z = from; z <= length; z++) for (int x = -2; x <= 2; x++) b.put(cx + x, 0, z, Math.abs(x) == 2 ? Buildings.log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Z) : boards.at(x, 0, z));
        for (int x = -wide; x <= wide; x++) for (int z = length - 3; z <= length + 1; z++) {
            boolean edge = Math.abs(x) == wide || z == length + 1 || z == length - 3 && Math.abs(x) > 2;
            b.put(cx + x, 0, z, edge ? Buildings.log(Blocks.STRIPPED_SPRUCE_LOG, Math.abs(x) == wide ? Direction.Axis.Z : Direction.Axis.X) : boards.at(x, 0, z));
        }
        int number = 0;
        for (int z = from + 3; z < length - 3; z += 6, number++) for (int s : new int[]{-1, 1}) pile(cx + s * 3, z, (number + (s > 0 ? 1 : 0)) % 2 == 0);
        for (int x : new int[]{-wide, wide}) for (int z : new int[]{length - 3, length + 1}) pile(cx + x, z, z > length);
        for (int x : new int[]{-wide / 2, wide / 2}) for (int y = DEEP; y < 0; y++) b.put(cx + x, y, length + 1, Blocks.SPRUCE_LOG);
        // Out of the water by a ladder.
        for (int y = DEEP; y < 0; y++) b.put(cx, y, length + 1, Blocks.SPRUCE_LOG);
        for (int y = -2; y <= 0; y++) b.put(cx, y, length + 2, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH).setValue(BlockStateProperties.WATERLOGGED, y < 0));
        b.put(cx + wide - 1, 1, length, Blocks.BARREL);
        b.put(cx + wide - 1, 1, length - 1, Blocks.BARREL);
        b.put(cx + wide - 1, 2, length, Blocks.BARREL);
        b.put(cx + wide - 2, 1, length, Blocks.HAY_BLOCK);
        b.put(cx - wide + 1, 1, length, Blocks.COMPOSTER);
        b.put(cx - wide + 1, 1, length - 1, Blocks.BARREL);
    }

    private void pile(int x, int z, boolean lamp) {
        for (int y = DEEP; y <= 1; y++) b.put(x, y, z, Buildings.log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
        if (lamp) {
            b.put(x, 2, z, Blocks.SPRUCE_FENCE);
            b.put(x, 3, z, Blocks.LANTERN);
        } else b.put(x, 2, z, Blocks.SPRUCE_SLAB);
    }

    /** The mole, of rough stone with a path over it, and the light at its end. */
    private void lighthouse(int cx, int cz) {
        var rock = b.mix(Blocks.STONE, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE);
        for (int z = FRONT + 1; z <= cz; z++) for (int x = cx - 4; x <= cx + 4; x++) {
            int off = Math.abs(x - cx);
            double high = off <= 2 ? 0 : off == 3 ? -1 + b.noise(x, 31, z) * 1.6 : -3 + b.noise(x, 32, z) * 2.4;
            for (int y = DEEP; y <= Math.round(high); y++) b.put(x, y, z, off <= 1 && y == 0 ? paving() : rock);
        }
        for (int z = 9; z < cz - 6; z += 7) for (int s : new int[]{-2, 2}) {
            b.put(cx + s, 1, z, Blocks.COBBLESTONE_WALL);
            b.put(cx + s, 2, z, Blocks.LANTERN);
        }
        for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            double far = Math.hypot(x, z) + b.noise(x, 33, z) * 1.4;
            if (far > 8.8) continue;
            for (int y = DEEP; y <= (far > 7.6 ? -2 : far > 6.8 ? -1 : 0); y++) b.put(cx + x, y, cz + z, y == 0 ? paving() : rock);
        }
        int top = 25;
        Brush white = b.mix(Blocks.CALCITE, Blocks.CALCITE, Blocks.POLISHED_DIORITE), red = Blueprint.of(Blocks.RED_TERRACOTTA);
        for (int y = 1; y <= top; y++) {
            double r = 4.6 - 1.7 * y / top;
            b.tube(cx, cz, r, 1.3, y, y, y <= 3 ? wall() : (y - 4) / 5 % 2 == 0 ? white : red);
        }
        // The stairs go round a post.
        for (int y = 1; y <= top + 1; y++) {
            b.put(cx, y, cz, Blocks.STRIPPED_OAK_LOG);
            b.put(cx, y, cz + 1, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        }
        for (int y = 1; y <= 2; y++) for (int z = cz - 5; z <= cz - 3; z++) b.put(cx, y, z, Blocks.AIR);
        door(cx, 1, cz - 5, Direction.NORTH);
        for (int x : new int[]{-1, 1}) b.put(cx + x, 3, cz - 5, Buildings.lantern(false, true));
        for (int x = -1; x <= 1; x++) b.put(cx + x, 4, cz - 5, Blueprint.stairs(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH));
        for (int y = 7; y < top - 2; y += 5) {
            int r = (int) Math.round(4.6 - 1.7 * y / top);
            for (int[] way : new int[][]{{0, -r}, {r, 0}, {-r, 0}, {0, r}}) for (int up = 0; up < 2; up++) for (int in = 0; in < 2; in++) {
                int x = cx + way[0] - Integer.signum(way[0]) * in, z = cz + way[1] - Integer.signum(way[1]) * in;
                if (b.get(x, y + up, z) != null && !b.get(x, y + up, z).is(Blocks.LADDER) && !b.get(x, y + up, z).is(Blocks.STRIPPED_OAK_LOG)) b.put(x, y + up, z, in == 0 ? Blocks.GLASS_PANE : Blocks.AIR);
            }
        }
        // The gallery.
        b.disc(cx, cz, 4.6, top + 1, top + 1, Blueprint.of(Blocks.STONE_BRICKS));
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            double far = Math.hypot(x, z);
            if (far > 5 || far <= 4) continue;
            b.put(cx + x, top + 2, cz + z, Blocks.DARK_OAK_FENCE);
            b.put(cx + x, top, cz + z, Blueprint.hanging(Blocks.STONE_BRICK_STAIRS, Direction.getNearest(-x, 0, -z)));
        }
        b.put(cx, top + 1, cz + 1, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        b.put(cx, top + 1, cz, Blocks.STRIPPED_OAK_LOG);
        // The light, behind glass.
        b.tube(cx, cz, 2.4, 1, top + 2, top + 5, Blueprint.of(Blocks.GLASS));
        for (int[] post : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) b.fill(cx + post[0], top + 2, cz + post[1], cx + post[0], top + 5, cz + post[1], Blueprint.of(Blocks.STRIPPED_DARK_OAK_LOG));
        b.put(cx, top + 2, cz, Blocks.CHISELED_STONE_BRICKS);
        for (int y = top + 3; y <= top + 5; y++) for (int[] at : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, -1}}) b.put(cx + at[0], y, cz + at[1], Blocks.SHROOMLIGHT);
        for (int z = 2; z <= 3; z++) for (int y = top + 2; y <= top + 3; y++) b.put(cx, y, cz + z, Blocks.AIR);
        b.cone(cx, cz, 4.4, top + 6, 5, Blueprint.of(Blocks.WAXED_OXIDIZED_CUT_COPPER));
        b.disc(cx, cz, 1.4, top + 6, top + 6, Blueprint.of(Blocks.WAXED_OXIDIZED_CUT_COPPER));
        b.put(cx, top + 12, cz, Blocks.WAXED_OXIDIZED_CUT_COPPER);
        b.put(cx, top + 13, cz, Blocks.LIGHTNING_ROD);
    }

    // ---- the yard

    /** A ship that is being built under a great roof, at the head of the slip that will take her to the water. */
    private void yard(int cx) {
        int x0 = cx - 7, x1 = cx + 7, z0 = -17, z1 = -3;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) b.put(x, 0, z, b.mix(Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.SPRUCE_PLANKS, Blocks.PACKED_MUD));
        for (int z = z0; z <= z1; z += 7) for (int x : new int[]{x0, x1}) {
            b.fill(x, 1, z, x, 9, z, Blueprint.of(Blocks.STRIPPED_DARK_OAK_LOG));
            int in = x == x0 ? 1 : -1;
            b.put(x + in, 8, z, Blocks.DARK_OAK_FENCE);
            b.put(x + in, 9, z, Blocks.DARK_OAK_PLANKS);
            b.put(x + in * 2, 9, z, Blocks.DARK_OAK_FENCE);
        }
        for (int z = z0; z <= z1; z += 7) b.fill(x0 + 1, 10, z, x1 - 1, 10, z, Blueprint.of(Buildings.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X)));
        for (int x : new int[]{x0, x1}) b.fill(x, 10, z0, x, 10, z1, Blueprint.of(Buildings.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z)));
        // Open at both ends, so that the beams of the roof are seen.
        b.gable(x0, z0, x1, z1, 11, false, Blocks.SPRUCE_STAIRS, Blueprint.of(Blocks.SPRUCE_PLANKS), Blueprint.AIR);
        for (int z : new int[]{z0, z1}) for (int k = 1; k < 7; k++) {
            b.put(cx, 10 + k, z, Blocks.STRIPPED_DARK_OAK_LOG);
            if (k < 6) for (int s : new int[]{-1, 1}) b.put(cx + s * (7 - k), 10 + k, z, Blocks.DARK_OAK_PLANKS);
        }
        for (int z : new int[]{-13, -7}) for (int s : new int[]{-4, 4}) {
            b.put(cx + s, 9, z, Buildings.chain(Direction.Axis.Y));
            b.put(cx + s, 8, z, Buildings.lantern(false, true));
        }
        // The keel on its blocks, the ribs, and as many planks as there are nailed so far.
        for (int z = z0 + 1; z <= z1; z++) {
            if (Math.floorMod(z, 3) == 0) b.put(cx, 1, z, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
            b.put(cx, 2, z, Buildings.log(Blocks.STRIPPED_OAK_LOG, Direction.Axis.Z));
        }
        for (int z = z0 + 2; z <= z1 - 1; z++) {
            double t = Math.abs(z + 11) / 8.0;
            int wide = (int) Math.round(4 * (1 - t * t * 0.7));
            for (int up = 0; up <= 4; up++) {
                int w = (int) Math.round(wide * Math.sqrt((up + 0.6) / 4.6));
                boolean rib = Math.floorMod(z, 3) == 1;
                for (int s : new int[]{-1, 1}) {
                    if (rib) b.put(cx + s * w, 3 + up, z, Blocks.STRIPPED_OAK_WOOD);
                    else if (up <= 1 || up == 2 && z < -9 || up == 3 && z < -13) b.put(cx + s * w, 3 + up, z, Blocks.SPRUCE_PLANKS);
                }
                if (up == 0) for (int x = -w + 1; x < w; x++) if (b.open(cx + x, 3, z)) b.put(cx + x, 3, z, Blocks.SPRUCE_PLANKS);
            }
        }
        for (int y = 3; y <= 9; y++) b.put(cx, y, z1 - (y > 5 ? 0 : 1), Blocks.STRIPPED_OAK_LOG);
        for (int y = 3; y <= 8; y++) b.put(cx, y, z0 + 1, Blocks.STRIPPED_OAK_LOG);
        // Scaffolds, timber and tools.
        for (int z : new int[]{-14, -8}) for (int y = 1; y <= 4; y++) b.put(cx + 5, y, z, Blocks.SCAFFOLDING.defaultBlockState().setValue(BlockStateProperties.STABILITY_DISTANCE, 0));
        for (int z = -14; z <= -8; z++) b.put(cx + 5, 5, z, Blocks.SPRUCE_SLAB);
        for (int k = 0; k < 3; k++) for (int j = 0; j < 3 - k; j++) for (int z = -15; z <= -11; z++) b.put(x0 + 1, 1 + k, z, Buildings.log(k == 1 ? Blocks.OAK_LOG : Blocks.SPRUCE_LOG, Direction.Axis.Z));
        b.put(x0 + 1, 1, -8, Blocks.SMITHING_TABLE);
        b.put(x0 + 1, 1, -7, Blocks.CRAFTING_TABLE);
        b.put(x0 + 1, 1, -5, Buildings.facing(Blocks.ANVIL, Direction.NORTH));
        b.put(x1 - 1, 1, -5, Blocks.BARREL);
        b.put(x1 - 1, 1, -16, Blocks.BARREL);
        b.put(x1 - 1, 2, -16, Blocks.BARREL);
        // The slip.
        for (int z = z1 + 1; z <= FRONT + 7; z++) for (int x = cx - 4; x <= cx + 4; x++) {
            int down = z < 0 ? 0 : -(z + 1) / 2;
            if (down < DEEP) continue;
            for (int y = down + 1; y <= 0; y++) b.put(x, y, z, y < 0 ? Blocks.WATER : Blocks.AIR);
            boolean rail = Math.abs(x - cx) == 2, side = Math.abs(x - cx) == 4;
            b.put(x, down, z, side ? Blocks.STONE_BRICKS.defaultBlockState() : rail ? Buildings.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z) : Blocks.SPRUCE_PLANKS.defaultBlockState());
            for (int y = DEEP; y < down; y++) b.put(x, y, z, Blocks.STONE_BRICKS);
            if (side && z <= FRONT) for (int y = down + 1; y <= 0; y++) b.put(x, y, z, Blocks.STONE_BRICKS);
        }
    }

    // ---- the houses

    /** A house of {@code floors} floors, of stone below and timber above, with its door to the sea. */
    private void house(int x0, int z0, int x1, int z1, int floors, Block plaster, boolean office) {
        var stone = b.mix(Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.MOSSY_STONE_BRICKS);
        var frame = Blueprint.of(Blocks.DARK_OAK_LOG);
        int cx = (x0 + x1) / 2, top = floors * 4;
        b.fill(x0, 0, z0, x1, 0, z1, stone);
        b.fill(x0 + 1, 0, z0 + 1, x1 - 1, 0, z1 - 1, Blueprint.of(Blocks.SPRUCE_PLANKS));
        b.fill(x0, 1, z0, x1, top + 1, z1, Blueprint.AIR);
        for (int f = 0; f < floors; f++) {
            int y = f * 4;
            b.walls(x0, y + 1, z0, x1, y + 4, z1, f == 0 && floors > 1 ? stone : Blueprint.of(plaster));
            if (f == 0 && floors == 1) b.walls(x0, 1, z0, x1, 1, z1, stone);
            b.walls(x0, y + 4, z0, x1, y + 4, z1, (x, h, z) -> Buildings.log(Blocks.DARK_OAK_LOG, x == x0 || x == x1 ? Direction.Axis.Z : Direction.Axis.X));
            if (f > 0) b.fill(x0 + 1, y, z0 + 1, x1 - 1, y, z1 - 1, Blueprint.of(Blocks.SPRUCE_PLANKS));
            for (int x : new int[]{x0, x1}) for (int z : new int[]{z0, z1}) b.fill(x, y + 1, z, x, y + 4, z, frame);
            for (int x = x0 + 2; x < x1 - 1; x += 3) for (int z : new int[]{z0, z1}) {
                if (f == 0 && z == z1 && Math.abs(x - cx) < 2 || x + 1 >= x1) continue;
                b.fill(x, y + 2, z, x + 1, y + 3, z, Blueprint.of(Blocks.GLASS_PANE));
                int out = z == z0 ? -1 : 1;
                if (f > 0 || floors == 1) for (int k = 0; k < 2; k++) {
                    b.put(x + k, y + 1, z + out, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out > 0 ? Direction.SOUTH : Direction.NORTH).setValue(BlockStateProperties.OPEN, true));
                    b.put(x + k, y + 2, z + out, Blocks.AIR);
                }
            }
            for (int z = z0 + 2; z < z1 - 1; z += 3) for (int x : new int[]{x0, x1}) b.fill(x, y + 2, z, x, y + 3, Math.min(z + 1, z1 - 1), Blueprint.of(Blocks.GLASS_PANE));
            b.put(cx, y + 4, (z0 + z1) / 2, Buildings.log(Blocks.DARK_OAK_LOG, Direction.Axis.X));
            b.put(cx, y + 3, (z0 + z1) / 2, Buildings.lantern(false, true));
        }
        b.gable(x0, z0, x1, z1, top + 1, x1 - x0 >= z1 - z0, Blocks.DARK_OAK_STAIRS, Blueprint.of(Blocks.DARK_OAK_PLANKS), Blueprint.of(plaster));
        // The chimney.
        int wall = x1 - 2;
        for (int y = 1; y <= top + 7; y++) b.put(wall, y, z0 + 1, Blocks.BRICKS);
        b.put(wall, top + 8, z0 + 1, Blocks.CAMPFIRE);
        b.put(wall, 1, z0 + 2, Buildings.facing(Blocks.SMOKER, Direction.SOUTH));
        door(cx, 1, z1, Direction.SOUTH);
        for (int s : new int[]{-1, 1}) b.put(cx + s, 3, z1 + 1, Blocks.WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        b.fill(cx - 1, 1, z0 + 3, cx + 1, 1, z1 - 2, Blueprint.of(Blocks.BLUE_CARPET));
        bed(x0 + 1, floors > 1 ? 5 : 1, z0 + 2);
        b.barrel(x0 + 1, 1, z1 - 1, "harbour");
        if (!office) {
            b.put(x0 + 1, 1, z1 - 2, Blocks.CRAFTING_TABLE);
            return;
        }
        // Where the ships are drawn and paid for.
        b.put(x1 - 1, 1, z1 - 2, Blocks.CARTOGRAPHY_TABLE);
        b.put(x1 - 1, 1, z1 - 3, Buildings.facing(Blocks.LECTERN, Direction.WEST));
        b.fill(x1 - 1, 1, z1 - 6, x1 - 1, 2, z1 - 5, Blueprint.of(Blocks.BOOKSHELF));
        b.put(x0 + 2, 1, z1 - 1, Blocks.BARREL);
        b.chest(x0 + 1, 5, z1 - 2, Direction.EAST, "harbour");
        // Up by a straight stair along the wall.
        for (int k = 0; k < 4; k++) {
            b.put(x0 + 1, 1 + k, z0 + 7 - k, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
            for (int y = 1; y < 1 + k; y++) b.put(x0 + 1, y, z0 + 7 - k, Blocks.SPRUCE_PLANKS);
            for (int y = 2 + k; y <= 4; y++) b.put(x0 + 1, y, z0 + 7 - k, Blocks.AIR);
        }
        for (int z = z0 + 5; z <= z0 + 7; z++) b.put(x0 + 2, 5, z, Blocks.SPRUCE_FENCE);
        // A sign of its trade: an anchor over the door.
        b.put(cx, 6, z1 + 1, Buildings.chain(Direction.Axis.Y));
        b.put(cx, 5, z1 + 1, Buildings.facing(Blocks.ANVIL, Direction.EAST));
        b.put(cx, 7, z1 + 1, Blocks.DARK_OAK_PLANKS);
        for (int x : new int[]{x0 + 1, x1 - 1}) b.put(x, 7, z1 + 1, Blocks.BLUE_WALL_BANNER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
    }

    private void door(int x, int y, int z, Direction out) {
        var state = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out.getOpposite()).setValue(BlockStateProperties.DOOR_HINGE, DoorHingeSide.LEFT);
        b.put(x, y, z, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        b.put(x, y + 1, z, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    private void bed(int x, int y, int z) {
        var bed = Blocks.BLUE_BED.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        b.put(x, y, z, bed.setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
        b.put(x, y, z - 1, bed.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
    }

    // ---- what is on the quay

    private void market() {
        stall(6, 0, Blocks.LIGHT_BLUE_WOOL);
        stall(17, -3, Blocks.RED_WOOL);
        stall(-6, -9, Blocks.YELLOW_WOOL);
    }

    /** A stall of fish, under an awning of two colours. */
    private void stall(int cx, int cz, Block cloth) {
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) {
            if (Math.abs(x) == 2 && z != 0) for (int y = 1; y <= (z < 0 ? 3 : 2); y++) b.put(cx + x, y, cz + z, Blocks.SPRUCE_FENCE);
            b.put(cx + x, z > 0 ? 3 : 4, cz + z, Math.floorMod(x, 2) == 0 ? cloth : Blocks.WHITE_WOOL);
        }
        for (int x = -1; x <= 1; x++) b.put(cx + x, 1, cz + 1, x == 0 ? Blocks.COMPOSTER : Blocks.BARREL);
        b.put(cx - 1, 1, cz - 1, Blocks.BLUE_ICE);
        b.put(cx + 1, 2, cz + 1, Blocks.SEA_PICKLE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, false).setValue(BlockStateProperties.PICKLES, 3));
    }

    /** An arm over the water with something heavy hanging from it. */
    private void crane(int cx, int cz) {
        b.fill(cx - 1, 1, cz - 1, cx + 1, 1, cz + 1, Blueprint.of(Blocks.SPRUCE_PLANKS));
        b.fill(cx, 1, cz, cx, 8, cz, Blueprint.of(Blocks.STRIPPED_DARK_OAK_LOG));
        for (int k = -2; k <= 5; k++) b.put(cx, 8, cz + k, Buildings.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z));
        b.put(cx, 7, cz + 1, Blueprint.hanging(Blocks.DARK_OAK_STAIRS, Direction.NORTH));
        b.put(cx, 7, cz - 1, Blueprint.hanging(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        b.put(cx, 7, cz - 2, Blocks.POLISHED_ANDESITE);
        for (int y = 5; y <= 7; y++) b.put(cx, y, cz + 5, Buildings.chain(Direction.Axis.Y));
        b.put(cx, 4, cz + 5, Blocks.BARREL);
        b.put(cx, 9, cz, Blocks.LANTERN);
    }

    private void stack(int x, int z) {
        b.put(x, 1, z, Blocks.BARREL);
        b.put(x + 1, 1, z, Blocks.BARREL);
        b.put(x, 1, z + 1, Blocks.HAY_BLOCK);
        b.put(x, 2, z, Blocks.BARREL);
    }

    private void dressing() {
        stack(-4, 1);
        stack(20, 0);
        stack(-9, -3);
        for (int[] at : new int[][]{{4, -10}, {-4, -13}, {4, -17}, {-4, -21}, {4, -25}, {21, -6}, {-9, -11}}) {
            b.put(at[0], 1, at[1], Blocks.COBBLESTONE_WALL);
            b.put(at[0], 2, at[1], Blocks.SPRUCE_FENCE);
            b.put(at[0], 3, at[1], Blocks.LANTERN);
        }
        // Two boats turned over, to be tarred.
        for (int z : new int[]{-13, -9}) {
            for (int k = -2; k <= 2; k++) {
                b.put(23 + 0, 1, z + k, Math.abs(k) == 2 ? Blocks.SPRUCE_SLAB.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState());
                if (Math.abs(k) < 2) for (int s : new int[]{-1, 1}) b.put(23 + s, 1, z + k, Blueprint.stairs(Blocks.SPRUCE_STAIRS, s < 0 ? Direction.EAST : Direction.WEST));
            }
        }
        tree(24, -21, 6);
        tree(7, -24, 5);
        tree(-13, -22, 5);
        for (int x = -HALF; x <= HALF; x++) for (int z = -BACK; z < -9; z++) {
            var ground = b.get(x, 0, z);
            if (ground == null || !ground.is(Blocks.GRASS_BLOCK) || !b.open(x, 1, z)) continue;
            double n = b.noise(x, 41, z);
            if (n < 0.10) b.put(x, 1, z, Blocks.SHORT_GRASS);
            else if (n < 0.125) b.put(x, 1, z, n < 0.11 ? Blocks.CORNFLOWER : n < 0.118 ? Blocks.OXEYE_DAISY : Blocks.POPPY);
            else if (n < 0.135) b.put(x, 1, z, leaves(Blocks.FLOWERING_AZALEA_LEAVES));
        }
    }

    private static BlockState leaves(Block block) {
        return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    private void tree(int x, int z, int high) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -2; dy <= 2; dy++) {
            if (Math.sqrt(dx * dx + dz * dz + dy * dy * 1.8) + b.noise(x + dx, 50 + dy, z + dz) * 0.9 < 3.1 && b.open(x + dx, high + dy, z + dz)) b.put(x + dx, high + dy, z + dz, leaves(Blocks.OAK_LEAVES));
        }
        b.fill(x, 1, z, x, high, z, Blueprint.of(Blocks.OAK_LOG));
    }
}
