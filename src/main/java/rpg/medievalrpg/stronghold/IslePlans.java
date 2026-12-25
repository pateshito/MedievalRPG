package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import rpg.medievalrpg.sea.ShipKind;
import rpg.medievalrpg.stronghold.Blueprint.Brush;

/**
 * The islands where the pirates hide what they rob, raised from the bottom of the deep sea; the water comes up to height -1.
 * On each there is a treasure, and somebody or something that keeps it: a camp under the palms, a rock like a skull with those
 * who died there, a galleon broken on a reef, and a mountain of fire.
 */
final class IslePlans {
    static final String PREFIX = "isle_";
    static final String[] ALL = {"isle_palms", "isle_skull", "isle_reef", "isle_fire"};
    /** How far from the middle they reach, under the water. */
    static final int REACH = 45;
    private static final int DEEPEST = -30;
    private final Blueprint b;

    private IslePlans(long seed) {
        b = new Blueprint(REACH, 0, seed);
        // Only what is drawn, down to the bottom: nothing is levelled around it.
        b.land = new Blueprint.Land(-1000, 0, 0);
    }

    static Blueprint draw(String plan, long seed) {
        var isle = new IslePlans(seed);
        switch (plan) {
            case "isle_palms" -> isle.palms();
            case "isle_skull" -> isle.skull();
            case "isle_reef" -> isle.reef();
            case "isle_fire" -> isle.fire();
            default -> throw new IllegalArgumentException(plan);
        }
        return isle.b;
    }

    // ---- the ground

    private interface Height {
        double at(int x, int z);
    }

    /** What covers the ground at a height, so many blocks under its top. */
    private interface Soil {
        BlockState at(int x, int y, int z, int top, int under);
    }

    /** From -1 to 1, without steps, changing over some {@code size} blocks. */
    private double wave(double x, double z, double size, int layer) {
        x = x / size + 1000;
        z = z / size + 1000;
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double u = x - x0, v = z - z0;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        double a = b.noise(x0, layer, z0) * (1 - u) + b.noise(x0 + 1, layer, z0) * u, c = b.noise(x0, layer, z0 + 1) * (1 - u) + b.noise(x0 + 1, layer, z0 + 1) * u;
        return (a * (1 - v) + c * v) * 2 - 1;
    }

    /** How far a place is from the middle, along a coast that goes in and out. */
    private double far(int x, int z, double rough) {
        double angle = Math.atan2(z, x);
        return Math.hypot(x, z) * (1 + rough * wave(Math.cos(angle) * 10, Math.sin(angle) * 10, 5, 60)) + wave(x, z, 6, 61) * 1.2;
    }

    /** Raises the ground: {@code thick} blocks of its soil in each column, and the last of them goes on down to the bottom of the sea. */
    private int[][] raise(Height height, Soil soil, int thick) {
        var tops = new int[REACH * 2 + 1][REACH * 2 + 1];
        for (int x = -REACH; x <= REACH; x++) for (int z = -REACH; z <= REACH; z++) {
            int top = (int) Math.floor(height.at(x, z));
            tops[x + REACH][z + REACH] = top;
            if (top < DEEPEST || Math.hypot(x, z) > REACH) continue;
            for (int under = 0; under <= thick; under++) b.put(x, top - under, z, under == thick ? Blocks.STONE.defaultBlockState() : soil.at(x, top - under, z, top, under));
        }
        return tops;
    }

    /** The slope under the water that everything here stands on, for a coast at {@code coast} from the middle. */
    private static double shelf(double far, double coast) {
        double out = far - coast;
        // A beach, a shallow, and then the deep.
        return out < 7 ? -1 - out * 0.45 : -4.1 - (out - 7) * 1.7;
    }

    private void palm(int x, int y, int z, int high, int leanX, int leanZ) {
        int at = 0;
        double px = x, pz = z;
        for (; at < high; at++) {
            b.put((int) Math.round(px), y + at, (int) Math.round(pz), Blocks.JUNGLE_LOG);
            double bend = at / (double) high * 0.7;
            // It never leans so much that a block hangs from its corner.
            if (at > 1) {
                double nx = px + leanX * bend, nz = pz + leanZ * bend;
                if (Math.round(nx) != Math.round(px) || Math.round(nz) != Math.round(pz)) b.put((int) Math.round(nx), y + at, (int) Math.round(nz), Blocks.JUNGLE_LOG);
                px = nx;
                pz = nz;
            }
        }
        int cx = (int) Math.round(px), cz = (int) Math.round(pz), top = y + high;
        var leaf = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        b.put(cx, top, cz, leaf);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0) continue;
            int length = dx != 0 && dz != 0 ? 3 : 4;
            for (int k = 1; k <= length; k++) {
                int down = k <= 1 ? 0 : k == length ? 2 : 1;
                leaf(cx + dx * k, top - down, cz + dz * k, leaf);
                if (k == 2 || k == length - 1) leaf(cx + dx * k, top - down + 1, cz + dz * k, leaf);
            }
        }
        for (int s : new int[]{-1, 1}) if (b.open(cx + s, top - 1, cz)) b.put(cx + s, top - 1, cz, Blocks.COCOA.defaultBlockState().setValue(BlockStateProperties.AGE_2, 2).setValue(BlockStateProperties.HORIZONTAL_FACING, s > 0 ? Direction.WEST : Direction.EAST));
    }

    private void leaf(int x, int y, int z, BlockState leaf) {
        if (b.open(x, y, z)) b.put(x, y, z, leaf);
    }

    /** What is buried: a chest three blocks down, under a cross that somebody laid out. */
    private void buried(int x, int top, int z, String loot, Block mark) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = top - 4; y <= top; y++) b.put(x + dx, y, z + dz, y < top - 1 ? Blocks.SANDSTONE : Blocks.SAND);
        b.chest(x, top - 3, z, Direction.SOUTH, loot);
        b.put(x, top - 2, z, Blocks.AIR);
        for (int k = -2; k <= 2; k++) for (int s : new int[]{-1, 1}) b.put(x + k, top, z + k * s, mark);
    }

    private void corsair(int x, int y, int z, boolean captain, boolean cursed) {
        b.corsairs.add(new Blueprint.Corsair(b.at(x, y, z), captain, cursed));
    }

    // ---- a camp under the palms

    private void palms() {
        Height height = (x, z) -> {
            double far = far(x, z, 0.22), coast = 21;
            if (far > coast) return shelf(far, coast);
            // A bay to the south, where the boats are.
            double bay = Math.hypot(x - 1, z - 23) - 8;
            double land = Math.min(3.6, (coast - far) * 0.36) + wave(x, z, 9, 62) * 0.7 * Math.min(1, (coast - far) / 6);
            if (z < -4) land += Math.max(0, 5 - Math.hypot(x + 4, z + 11) * 0.55);
            return bay < 0 ? Math.min(land, bay * 0.5) : Math.min(land, bay * 0.5 + 0.4);
        };
        var tops = raise(height, (x, y, z, top, under) -> top >= 2 && far(x, z, 0.22) < 15.5 ? under == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState()
                : top < -8 && b.noise(x, 63, z) < 0.3 ? Blocks.GRAVEL.defaultBlockState() : under < 2 ? Blocks.SAND.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState(), 4);
        int[][] trees = {{-13, 6, 7, -1, 1}, {-15, 3, 6, -1, 0}, {14, 4, 8, 1, 0}, {11, 9, 6, 1, 1}, {-9, -7, 8, -1, 0}, {6, -14, 7, 0, -1}, {13, -8, 7, 1, -1}, {-3, -15, 6, -1, -1}, {0, -6, 9, 1, 0}, {-12, -13, 5, -1, -1}};
        for (var tree : trees) {
            int top = top(tops, tree[0], tree[1]);
            if (top >= 1) palm(tree[0], top + 1, tree[1], tree[2], tree[3], tree[4]);
        }
        // The camp: a fire, two tents of old sails, a table of boxes.
        int y = floor(tops, 1, 4, 6);
        b.put(1, y, 4, Blocks.CAMPFIRE);
        for (int s : new int[]{-1, 1}) b.put(1 + s * 2, y, 4 + s, Buildings.log(Blocks.STRIPPED_JUNGLE_LOG, Direction.Axis.Z));
        tent(-6, y, 2, Blocks.RED_WOOL);
        tent(8, y, 0, Blocks.WHITE_WOOL);
        b.barrel(5, y, 6, "isle/camp");
        b.put(6, y, 6, Blocks.BARREL);
        b.put(5, y + 1, 6, Buildings.lantern(false, false));
        b.put(-3, y, 7, Blocks.CARTOGRAPHY_TABLE);
        for (int k = 0; k < 5; k++) b.put(1, y + k, 0, k == 4 ? Blocks.BLACK_WOOL.defaultBlockState() : Blocks.SPRUCE_FENCE.defaultBlockState());
        for (int k = 1; k <= 2; k++) for (int h = 3; h <= 4; h++) b.put(1 + k, y + h, 0, k == 1 && h == 3 ? Blocks.WHITE_WOOL : Blocks.BLACK_WOOL);
        // A little landing in the bay.
        for (int z = 12; z <= 21; z++) for (int x = 0; x <= 2; x++) if (top(tops, x, z) < 1) b.put(x, 0, z, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
        for (int z : new int[]{15, 20}) for (int x : new int[]{-1, 3}) {
            for (int down = Math.min(-1, top(tops, x, z) + 1); down <= 1; down++) b.put(x, down, z, Blocks.SPRUCE_LOG);
        }
        b.put(-1, 2, 20, Buildings.lantern(false, false));
        // What they came for lies behind the hill, and only the cross tells.
        int tx = -4, tz = -14, top = top(tops, tx, tz);
        buried(tx, top, tz, "isle/treasure", Blocks.RED_TERRACOTTA);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) clear(tx + dx, top + 1, tz + dz, 3);
        b.put(tx + 3, Math.max(top(tops, tx + 3, tz), top) + 1, tz, Blocks.SKELETON_SKULL);
        corsair(-1, y, 5, true, false);
        corsair(3, y, 7, false, false);
        corsair(-3, y, 3, false, false);
        corsair(4, y, 2, false, false);
        corsair(-1, y, 1, false, false);
        scatter(tops, 64);
    }

    private void tent(int x, int y, int z, Block cloth) {
        for (int dz = 0; dz < 4; dz++) for (int k = 0; k <= 2; k++) for (int s : new int[]{-1, 1}) b.put(x + s * (2 - k), y + k, z + dz, cloth);
        for (int dz : new int[]{0, 3}) b.put(x, y + 1, z + dz, Blocks.AIR);
        b.put(x, y, z + 1, Blocks.HAY_BLOCK);
        b.put(x, y, z + 2, Blocks.BROWN_CARPET);
    }

    /** Grass, flowers and dead bushes where nothing else is. */
    private void scatter(int[][] tops, int layer) {
        for (int x = -24; x <= 24; x++) for (int z = -24; z <= 24; z++) {
            int top = top(tops, x, z);
            if (top < 0 || b.get(x, top + 1, z) != null) continue;
            var ground = b.get(x, top, z);
            double n = b.noise(x, layer, z);
            if (ground.is(Blocks.GRASS_BLOCK)) {
                if (n < 0.3) b.put(x, top + 1, z, n < 0.02 ? Blocks.BLUE_ORCHID : n < 0.04 ? Blocks.ORANGE_TULIP : n < 0.08 ? Blocks.FERN : Blocks.SHORT_GRASS);
            } else if (ground.is(Blocks.SAND) && top > 0 && n < 0.02) b.put(x, top + 1, z, Blocks.DEAD_BUSH);
        }
    }

    private int top(int[][] tops, int x, int z) {
        return tops[Math.clamp(x + REACH, 0, REACH * 2)][Math.clamp(z + REACH, 0, REACH * 2)];
    }

    /** Levels a clearing and gives the height people stand at in it. */
    private int floor(int[][] tops, int cx, int cz, int radius) {
        int y = Math.max(1, top(tops, cx, cz));
        for (int x = -radius - 5; x <= radius + 5; x++) for (int z = -radius; z <= radius; z++) if (Math.hypot(x * radius / (radius + 5.0), z) <= radius + 0.3) {
            for (int up = y + 1; up <= Math.max(y + 1, top(tops, cx + x, cz + z)); up++) b.put(cx + x, up, cz + z, Blocks.AIR);
            for (int fill = Math.min(y, top(tops, cx + x, cz + z)); fill < y; fill++) b.put(cx + x, fill, cz + z, Blocks.SANDSTONE);
            b.put(cx + x, y, cz + z, b.noise(cx + x, 65, cz + z) < 0.25 ? Blocks.COARSE_DIRT : Blocks.SAND);
            tops[cx + x + REACH][cz + z + REACH] = y;
        }
        return y + 1;
    }

    private void clear(int x, int y, int z, int high) {
        for (int k = 0; k < high; k++) if (b.get(x, y + k, z) != null && !b.get(x, y + k, z).is(Blocks.JUNGLE_LOG)) b.put(x, y + k, z, Blocks.AIR);
    }

    // ---- the skull

    private void skull() {
        var pale = b.mix(Blocks.CALCITE, Blocks.POLISHED_DIORITE, Blocks.CALCITE, Blocks.POLISHED_ANDESITE);
        var tops = raise((x, z) -> {
            double far = far(x, z, 0.18), coast = 20;
            return far > coast ? shelf(far, coast) : Math.min(1.9, (coast - far) * 0.5) + (far < 17 ? wave(x, z, 5, 70) * 0.6 : 0);
        }, (x, y, z, top, under) -> top < 0 ? b.noise(x, 71, z) < 0.5 ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE.defaultBlockState()
                : b.noise(x, 72, z) < 0.22 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : b.noise(x, 73, z) < 0.45 ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE.defaultBlockState(), 5);
        // The head, longer than it is wide, and the jaw under it. It looks to the south.
        for (int x = -15; x <= 15; x++) for (int y = -3; y <= 27; y++) for (int z = -19; z <= 12; z++) {
            // Bone where it does not show: no spring breaks out of that.
            if (bone(x, y, z)) b.put(x, y, z, bone(x + 1, y, z) && bone(x - 1, y, z) && bone(x, y, z + 1) && bone(x, y, z - 1) && bone(x, y + 1, z) ? Blueprint.of(Blocks.BONE_BLOCK) : pale);
        }
        // Hollow: a hall as tall as it is.
        var dark = b.mix(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.COBBLESTONE);
        for (int x = -11; x <= 11; x++) for (int y = 2; y <= 23; y++) for (int z = -16; z <= 9; z++) {
            boolean hall = sphere(x, y - 11, z + 4, 9.6, 10.6, 10.6) <= 1 || y <= 6 && sphere(x, y - 3, z + 3, 8.4, 5, 9.6) <= 1;
            // Its walls are never thinner than two blocks.
            if (hall && bone(x + 2, y, z) && bone(x - 2, y, z) && bone(x, y, z - 2) && bone(x, y + 2, z) && (z > 2 || bone(x, y, z + 2))) b.put(x, y, z, Blocks.AIR);
        }
        for (int x = -11; x <= 11; x++) for (int z = -16; z <= 9; z++) if (b.get(x, 2, z) != null && b.get(x, 2, z).isAir()) for (int y = 0; y <= 1; y++) b.put(x, y, z, y == 1 ? dark.at(x, y, z) : Blocks.STONE.defaultBlockState());
        // The eyes, with a cold fire in each, the nose, and the teeth of the way in.
        for (int s : new int[]{-1, 1}) {
            for (int z = 2; z <= 14; z++) for (int x = -4; x <= 4; x++) for (int y = -4; y <= 4; y++) if (Math.hypot(x / 3.4, y / 3.1) <= 1 && b.get(s * 5 + x, 15 + y, z) != null) b.put(s * 5 + x, 15 + y, z, Blocks.AIR);
            for (int x = -3; x <= 3; x++) for (int z = 3; z <= 5; z++) b.put(s * 5 + x, 11, z, dark);
            for (int x = -1; x <= 1; x++) {
                b.put(s * 5 + x, 11, 4, Blocks.SOUL_SOIL);
                b.put(s * 5 + x, 12, 4, Blocks.SOUL_FIRE);
            }
            // Seen from far away at night.
            for (int y : new int[]{14, 16}) b.put(s * 5, y, 5, Blocks.LIGHT);
            b.put(s * 5, 18, 4, Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
        for (int y = 9; y <= 12; y++) for (int x = -1; x <= 1; x++) if (Math.abs(x) <= (12 - y) / 2) for (int z = 4; z <= 13; z++) if (b.get(x, y, z) != null) b.put(x, y, z, Blocks.AIR);
        for (int x = -6; x <= 6; x++) for (int z = 4; z <= 13; z++) {
            for (int y = 2; y <= 6; y++) if (b.get(x, y, z) != null && Math.abs(x) <= 5) b.put(x, y, z, Blocks.AIR);
            if (Math.abs(x) <= 5 && z <= 12) b.put(x, 1, z, dark);
        }
        for (int x = -5; x <= 5; x++) {
            int front = (int) Math.round(10 - x * x * 0.14);
            boolean tooth = Math.floorMod(x, 2) == 1;
            b.put(x, 6, front, Blocks.BONE_BLOCK);
            b.put(x, 5, front, tooth ? Blocks.BONE_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState());
            if (tooth && Math.abs(x) > 1) b.put(x, 2, front, Blocks.BONE_BLOCK);
        }
        // Cracks, and what grows over it.
        for (int k = 0; k < 14; k++) b.put(3 + (int) Math.round(Math.sin(k * 0.8) * 1.6) + k / 5, 26 - k / 2, -4 + k, Blocks.BLACKSTONE);
        for (int x = -13; x <= 13; x++) for (int z = -18; z <= 8; z++) for (int y = 27; y > 12; y--) if (b.get(x, y, z) != null) {
            if (!b.get(x, y, z).isAir() && b.noise(x, 74, z) < 0.35 && wave(x, z, 5, 75) > 0) {
                b.put(x, y, z, Blocks.MOSS_BLOCK);
                if (b.noise(x, 76, z) < 0.5) b.put(x, y + 1, z, Blocks.MOSS_CARPET);
            }
            break;
        }
        // Within: a way of bones to the throne, chains with lights, and the hoard behind.
        for (int z = 8; z >= -8; z--) for (int x = -1; x <= 1; x++) b.put(x, 1, z, x == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.BONE_BLOCK);
        for (int z : new int[]{3, -3}) for (int s : new int[]{-1, 1}) {
            for (int y = 2; y <= 4; y++) b.put(s * 5, y, z, Blocks.BONE_BLOCK);
            b.put(s * 5, 5, z, Blocks.SOUL_LANTERN);
        }
        for (int[] at : new int[][]{{0, -4}, {-5, -8}, {5, -8}}) {
            int roof = 12;
            while (roof < 26 && b.open(at[0], roof, at[1])) roof++;
            for (int y = roof - 1; y > 11; y--) b.put(at[0], y, at[1], Blocks.CHAIN);
            b.put(at[0], 11, at[1], Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
        b.fill(-3, 2, -11, 3, 2, -8, dark);
        for (int x = -3; x <= 3; x++) b.put(x, 2, -7, Blueprint.stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
        b.put(0, 3, -10, Blueprint.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH));
        for (int s : new int[]{-1, 1}) {
            b.put(s, 3, -10, Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
            b.put(s, 4, -10, Blocks.SKELETON_SKULL.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, 0));
            b.put(s * 3, 3, -9, Blocks.GOLD_BLOCK);
        }
        for (int y = 3; y <= 6; y++) for (int x = -1; x <= 1; x++) if (y < 6 || x == 0) b.put(x, y, -11, Blocks.POLISHED_BLACKSTONE_BRICKS);
        b.chest(2, 3, -11, Direction.SOUTH, "isle/treasure");
        b.chest(-2, 3, -11, Direction.SOUTH, "isle/hoard");
        for (int[] pile : new int[][]{{-6, -9}, {6, -7}, {-7, -2}}) {
            b.put(pile[0], 2, pile[1], Blocks.RAW_GOLD_BLOCK);
            b.put(pile[0] + (pile[0] < 0 ? 1 : -1), 2, pile[1], Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE);
        }
        corsair(0, 3, -8, true, true);
        for (int[] at : new int[][]{{-3, 0}, {3, 0}, {-3, -5}, {3, -5}, {-2, 6}}) corsair(at[0], 2, at[1], false, true);
        // Stakes with those who came before, along the beach.
        for (int[] at : new int[][]{{-4, 16}, {4, 16}, {-7, 14}, {7, 14}}) {
            int top = top(tops, at[0], at[1]);
            if (top < 0) continue;
            b.put(at[0], top + 1, at[1], Blocks.DARK_OAK_FENCE);
            b.put(at[0], top + 2, at[1], Blocks.DARK_OAK_FENCE);
            b.put(at[0], top + 3, at[1], Blocks.SKELETON_SKULL);
        }
        for (int z = 11; z <= 17; z++) for (int x = -1; x <= 1; x++) if (top(tops, x, z) >= 0) {
            for (int y = 2; y <= 4; y++) if (b.get(x, y, z) != null) b.put(x, y, z, Blocks.AIR);
            if (z < 14) b.put(x, 1, z, Blocks.GRAVEL);
        }
    }

    /** Whether a place is within the skull: the head, the jaw, the cheeks and the neck it stands on, which closes the back. */
    private static boolean bone(int x, int y, int z) {
        return sphere(x, y - 15, z + 4, 12.6, 11.4, 13.6) <= 1 || sphere(x, y - 5, z - 1, 8.4, 6.6, 9.6) <= 1 || sphere(Math.abs(x) - 8, y - 9, z - 4, 3.6, 3.2, 4.2) <= 1
                || y <= 9 && sphere(x, 0, z + 5, 10.6 - Math.max(0, y) * 0.05, 1, 11.6) <= 1;
    }

    private static double sphere(double x, double y, double z, double a, double c, double e) {
        return x * x / (a * a) + y * y / (c * c) + z * z / (e * e);
    }

    // ---- the wreck

    private void reef() {
        Block[] corals = {Blocks.TUBE_CORAL_BLOCK, Blocks.BRAIN_CORAL_BLOCK, Blocks.BUBBLE_CORAL_BLOCK, Blocks.FIRE_CORAL_BLOCK, Blocks.HORN_CORAL_BLOCK};
        Block[] fans = {Blocks.TUBE_CORAL, Blocks.BRAIN_CORAL, Blocks.BUBBLE_CORAL, Blocks.FIRE_CORAL, Blocks.HORN_CORAL, Blocks.SEAGRASS};
        // A ring of rocks just under the water, open to the south, and banks of sand within.
        var tops = raise((x, z) -> {
            double far = far(x, z, 0.16);
            double ring = -0.2 - Math.abs(far - 24) * 0.7 + wave(x, z, 4, 80) * 1.7, inside = -4.2 + wave(x, z, 8, 81) * 1.2;
            if (z > 12 && Math.abs(x) < 9) ring -= 7;
            // Where it struck.
            double bank = 1.4 - Math.hypot(x * 0.8, (z + 4) * 0.42) * 0.55;
            return far > 26 ? Math.min(ring, shelf(far, 25)) : Math.max(Math.max(ring, inside), bank);
        }, (x, y, z, top, under) -> {
            double far = far(x, z, 0.16);
            if (top >= 0 || Math.abs(far - 24) > 4) return under < 2 ? Blocks.SAND.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
            return b.noise(x, 82, z) < 0.35 ? corals[(int) (Math.floor(wave(x, z, 6, 83) * 2.5 + 2.5)) % 5].defaultBlockState() : b.noise(x, 84, z) < 0.5 ? Blocks.STONE.defaultBlockState() : Blocks.SANDSTONE.defaultBlockState();
        }, 4);
        // The ship lies on it with its back broken, leaning to one side.
        var ship = ShipPlans.draw(new ShipPlans.Look(ShipKind.GALLEON, 1, 3, DyeColor.WHITE, false));
        var wreck = new java.util.HashMap<BlockPos, BlockState>();
        for (var entry : ship.blocks().entrySet()) {
            var at = entry.getKey();
            var state = entry.getValue();
            boolean wool = state.is(net.minecraft.tags.BlockTags.WOOL), deep = at.getY() < 0;
            if (at.getZ() >= 3 && at.getZ() <= 5 && b.noise(at.getX(), 85 + at.getY(), at.getZ()) < 0.9) continue;
            // The cloth hangs in tatters, longer near the yards it is tied to; the masts and the yards hold.
            if (wool && wave(at.getX() + at.getZ() * 3, at.getY() * 1.7, 2.6, 130) > -0.12) continue;
            if (!wool && !state.is(net.minecraft.tags.BlockTags.LOGS) && wave(at.getX() * 1.3 + at.getZ(), at.getY() * 2 + at.getZ() * 0.4, 2.8, 131) > (at.getY() > ship.deck() ? 0.42 : deep ? 0.6 : 0.5)) continue;
            if (state.is(Blocks.LANTERN) || state.is(Blocks.BARREL) || state.is(net.minecraft.tags.BlockTags.TRAPDOORS) || state.getBlock() instanceof rpg.medievalrpg.sea.ShipPartBlock || state.is(Blocks.LECTERN) || state.is(net.minecraft.tags.BlockTags.WOOL_CARPETS)) continue;
            var place = lean(at.getX(), at.getY(), at.getZ());
            if (state.is(Blocks.STRIPPED_SPRUCE_LOG) && at.getY() > 14 && at.getZ() > 5) continue;
            wreck.put(place, state.is(Blocks.OAK_PLANKS) && b.noise(at.getX(), 86, at.getZ()) < 0.3 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : state);
        }
        // Whatever hangs from nothing has fallen.
        var held = new java.util.HashSet<BlockPos>();
        var queue = new java.util.ArrayDeque<BlockPos>();
        for (var at : wreck.keySet()) if (at.getY() <= 0 && held.add(at)) queue.add(at);
        while (!queue.isEmpty()) {
            var at = queue.poll();
            for (var next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) if (wreck.containsKey(next) && !held.contains(next)) {
                held.add(next.immutable());
                queue.add(next.immutable());
            }
        }
        for (var at : held) b.put(at.getX(), at.getY(), at.getZ(), wreck.get(at));
        // Dry where one breathes and wet where one does not: what is under the water and was hollow is full of it.
        for (int x = -12; x <= 12; x++) for (int z = -22; z <= 24; z++) for (int y = -6; y < 0; y++) if (b.get(x, y, z) != null && b.get(x, y, z).isAir()) b.put(x, y, z, Blocks.WATER);
        // What it carried: some in the cabin, some that fell out of its belly.
        var cabin = lean(3, ship.deck() + 1, -14);
        b.put(cabin.getX(), cabin.getY() - 1, cabin.getZ(), Blocks.SPRUCE_PLANKS);
        b.chest(cabin.getX(), cabin.getY(), cabin.getZ(), Direction.NORTH, "isle/treasure");
        b.put(cabin.getX(), cabin.getY() + 1, cabin.getZ(), Blocks.AIR);
        for (int[] at : new int[][]{{8, 5}, {-9, 3}}) {
            int top = top(tops, at[0], at[1]);
            b.put(at[0], top + 1, at[1], Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, top + 1 < 0));
            b.chests.add(new Blueprint.Chest(b.at(at[0], top + 1, at[1]), loot(at[0] > 0 ? "isle/hoard" : "isle/camp")));
        }
        for (int[] at : new int[][]{{1, -9}, {-2, -3}, {2, 0}, {0, 8}}) {
            var spot = lean(at[0], ship.deck() + 1, at[1]);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (b.open(spot.getX() + dx, spot.getY() - 1, spot.getZ() + dz)) b.put(spot.getX() + dx, spot.getY() - 1, spot.getZ() + dz, Blocks.SPRUCE_PLANKS);
            for (int up = 0; up < 2; up++) b.put(spot.getX(), spot.getY() + up, spot.getZ(), Blocks.AIR);
            corsair(spot.getX(), spot.getY(), spot.getZ(), at[1] == -9, true);
        }
        for (int x = -REACH; x <= REACH; x++) for (int z = -REACH; z <= REACH; z++) {
            int top = top(tops, x, z);
            if (top >= -1 || top < -12 || b.get(x, top + 1, z) != null) continue;
            double n = b.noise(x, 87, z);
            var ground = b.get(x, top, z);
            if (ground == null) continue;
            if (n < 0.2) {
                var one = fans[(int) (b.noise(x, 88, z) * fans.length)].defaultBlockState();
                b.put(x, top + 1, z, one.hasProperty(BlockStateProperties.WATERLOGGED) ? one.setValue(BlockStateProperties.WATERLOGGED, true) : one);
            } else if (n > 0.985) b.put(x, top + 1, z, Blocks.SEA_PICKLE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true).setValue(BlockStateProperties.PICKLES, 3));
        }
    }

    /** Where a piece of the ship has gone: leaning to its left, the bow up on the bank and the stern lower. */
    private static BlockPos lean(int x, int y, int z) {
        int off = z > 4 ? 3 : 0;
        return new BlockPos(x - Math.floorDiv(y, 5) + off, y + 1 + Math.floorDiv(x + 1, 4) + Math.floorDiv(z + 8, 9) - (z > 4 ? 3 : 0), z + (z > 4 ? 2 : 0));
    }

    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> loot(String path) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(rpg.medievalrpg.Medievalrpg.MODID, "chests/stronghold/" + path));
    }

    // ---- the mountain of fire

    private static final int CRATER = 7, LAKE = 17;

    private void fire() {
        Height height = (x, z) -> {
            double far = far(x, z, 0.2), coast = 24;
            if (far > coast) return shelf(far, coast);
            double beach = Math.min(1.6, (coast - far) * 0.5), cone = 27 - far * 1.42 + wave(x, z, 5, 90) * 1.8 + Math.abs(wave(x, z, 3, 91)) * 1.4;
            return Math.max(beach, Math.min(24 + wave(x, z, 3, 92), cone));
        };
        Brush rock = b.mix(Blocks.BLACKSTONE, Blocks.BASALT, Blocks.SMOOTH_BASALT, Blocks.TUFF, Blocks.MAGMA_BLOCK);
        var tops = raise(height, (x, y, z, top, under) -> top <= 1 ? b.noise(x, 93, z) < 0.6 ? Blocks.BLACK_CONCRETE_POWDER.defaultBlockState() : Blocks.GRAVEL.defaultBlockState()
                : top < 6 && b.noise(x, 94, z) < 0.3 && under == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : rock.at(x, y, z), 5);
        // Solid to its heart, and the powder does not hang over the deep.
        for (int x = -24; x <= 24; x++) for (int z = -24; z <= 24; z++) for (int y = -4; y <= top(tops, x, z) - 5; y++) b.put(x, y, z, rock);
        for (int x = -REACH; x <= REACH; x++) for (int z = -REACH; z <= REACH; z++) if (b.get(x, top(tops, x, z), z) != null && b.get(x, top(tops, x, z), z).is(Blocks.BLACK_CONCRETE_POWDER) && top(tops, x, z) < 0) for (int k = 0; k < 5; k++) b.put(x, top(tops, x, z) - k, z, k == 0 ? Blocks.GRAVEL : Blocks.BLACKSTONE);
        // The crater and its lake.
        for (int x = -CRATER - 3; x <= CRATER + 3; x++) for (int z = -CRATER - 3; z <= CRATER + 3; z++) {
            double far = Math.hypot(x, z) + wave(x, z, 3, 95) * 0.8;
            for (int y = LAKE - 3; y <= 30; y++) {
                double wide = CRATER - 1 + Math.max(0, y - LAKE) * 0.3;
                if (far > wide) {
                    if (y <= LAKE && far < wide + 2.5) b.put(x, y, z, Blocks.BLACKSTONE);
                    continue;
                }
                b.put(x, y, z, y == LAKE - 3 ? Blocks.OBSIDIAN : y <= LAKE ? Blocks.LAVA : Blocks.AIR);
            }
        }
        // Streams down its sides, already cold but for their middle.
        for (double angle : new double[]{0.5, 2.4, 4.0}) for (double far = CRATER + 1; far < 23; far += 0.4) {
            double turn = angle + Math.sin(far * 0.4) * 0.12;
            int x = (int) Math.round(Math.cos(turn) * far), z = (int) Math.round(Math.sin(turn) * far), top = top(tops, x, z);
            for (int dx = 0; dx <= 1; dx++) if (top(tops, x + dx, z) >= 0) b.put(x + dx, top(tops, x + dx, z), z, dx == 0 && top > 1 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE);
        }
        // The way in, from the south, to a hall under the lake.
        for (int z = 4; z <= 24; z++) {
            int cx = (int) Math.round(Math.sin(z * 0.35) * 2);
            for (int x = -2; x <= 2; x++) for (int y = 2; y <= 5; y++) if (Math.abs(x) < 2 || y < 5 && y > 2) if (b.get(cx + x, y, z) != null) b.put(cx + x, y, z, Blocks.AIR);
            for (int x = -1; x <= 1; x++) if (top(tops, cx + x, z) >= 1) b.put(cx + x, 1, z, b.noise(x, 96, z) < 0.3 ? Blocks.GRAVEL : Blocks.POLISHED_BASALT);
            if (z % 6 == 0 && b.get(cx + 2, 4, z) != null && top(tops, cx, z) > 7) b.put(cx, 5, z, Buildings.lantern(true, true));
        }
        for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) for (int y = 0; y <= 11; y++) {
            double hall = sphere(x, y - 2, z, 11.5, 8.6, 11.5) + wave(x, z, 4, 97) * 0.08;
            if (hall <= 1 && y >= 1) b.put(x, y, z, Blocks.AIR);
            if (hall <= 1.02 && y == 1) {
                // A lake of fire with a way over it.
                double far = Math.hypot(x, z);
                boolean way = Math.abs(x) <= 1 && z > 0 || far < 4.4 || far > 10 && z > 0;
                b.put(x, 0, z, way ? Blocks.POLISHED_BLACKSTONE : Blocks.LAVA);
                b.put(x, 1, z, way ? b.noise(x, 98, z) < 0.3 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.AIR);
                b.put(x, -1, z, Blocks.OBSIDIAN);
            }
        }
        // Fire that runs down from the lake above.
        for (int[] at : new int[][]{{-4, -5}, {5, -3}}) for (int y = LAKE - 3; y > 0; y--) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if ((dx != 0 || dz != 0) && y > 9 && !b.open(at[0] + dx, y, at[1] + dz)) b.put(at[0] + dx, y, at[1] + dz, Blocks.BLACKSTONE);
            // Falling, so that it does not spread where it passes.
            b.put(at[0], y, at[1], Blocks.LAVA.defaultBlockState().setValue(BlockStateProperties.LEVEL, 8));
        }
        for (int s : new int[]{-1, 1}) {
            for (int y = 2; y <= 4; y++) b.put(s * 3, y, 2, Blocks.POLISHED_BASALT);
            b.put(s * 3, 5, 2, Blocks.SHROOMLIGHT);
        }
        b.fill(-1, 2, -2, 1, 2, -1, Blueprint.of(Blocks.GILDED_BLACKSTONE));
        b.chest(0, 3, -1, Direction.SOUTH, "isle/treasure");
        b.chest(-2, 2, 1, Direction.EAST, "isle/hoard");
        b.post(2, 2, 1, Faction.DEMON, Faction.Role.CAPTAIN, 8);
        b.post(0, 2, 3, Faction.DEMON, Faction.Role.GUARD, 8);
        b.post(-2, 2, 14, Faction.DEMON, Faction.Role.SOLDIER, 8);
        b.post(-1, 2, 7, Faction.DEMON, Faction.Role.SOLDIER, 8);
        // Smoke over it, and dead trees around.
        for (int[] at : new int[][]{{9, 0}, {-8, 3}, {2, -9}}) b.put(at[0], top(tops, at[0], at[1]) + 1, at[1], Blocks.CAMPFIRE);
        for (int[] at : new int[][]{{17, 8}, {-16, 10}, {12, -16}, {-18, -7}}) {
            int top = top(tops, at[0], at[1]);
            if (top < 0) continue;
            for (int k = 1; k <= 5; k++) b.put(at[0], top + k, at[1], Blocks.STRIPPED_DARK_OAK_LOG);
            b.put(at[0] + 1, top + 4, at[1], Buildings.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X));
            b.put(at[0] - 1, top + 3, at[1], Buildings.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.X));
        }
    }
}
