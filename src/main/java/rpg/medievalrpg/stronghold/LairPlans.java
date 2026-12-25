package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import rpg.medievalrpg.dragon.DragonKind;
import rpg.medievalrpg.stronghold.Blueprint.Brush;

/**
 * The lairs of the dragons: a ring of crags, open to the sky and with one way in on foot, around a wide floor where the
 * dragon sleeps before its hoard. Each element has its own rock and what grows or flows in it.
 */
final class LairPlans {
    static final String PREFIX = "lair_";
    static final int PAD = 31, SLOPE = 13;
    /** Where the open floor ends and the crags begin. */
    private static final int FLOOR = 18;
    private final Blueprint b;
    private final DragonKind kind;
    private final double first, second, third;

    private LairPlans(DragonKind kind, long seed) {
        b = new Blueprint(PAD, SLOPE, seed);
        this.kind = kind;
        first = b.noise(1, 0, 0) * 6.28;
        second = b.noise(2, 0, 0) * 6.28;
        third = b.noise(3, 0, 0) * 6.28;
    }

    static Blueprint draw(DragonKind kind, long seed) {
        var plan = new LairPlans(kind, seed);
        plan.floor();
        plan.crags();
        switch (kind) {
            case FIRE -> plan.fire();
            case ICE -> plan.ice();
            case VENOM -> plan.venom();
            case STORM -> plan.storm();
        }
        plan.hoard();
        plan.remains();
        plan.b.nest(0, 1, -3, kind);
        return plan.b;
    }

    private Brush rock() {
        return switch (kind) {
            case FIRE -> b.mix(Blocks.BLACKSTONE, Blocks.BASALT, Blocks.DEEPSLATE, Blocks.SMOOTH_BASALT, Blocks.MAGMA_BLOCK);
            case ICE -> b.mix(Blocks.PACKED_ICE, Blocks.SNOW_BLOCK, Blocks.STONE, Blocks.BLUE_ICE);
            case VENOM -> b.mix(Blocks.MOSSY_COBBLESTONE, Blocks.MUD, Blocks.STONE, Blocks.MOSS_BLOCK, Blocks.ROOTED_DIRT);
            case STORM -> b.mix(Blocks.STONE, Blocks.TUFF, Blocks.ANDESITE, Blocks.CALCITE);
        };
    }

    private Brush ground() {
        return switch (kind) {
            case FIRE -> b.mix(Blocks.BLACKSTONE, Blocks.COARSE_DIRT, Blocks.BASALT, Blocks.GRAVEL, Blocks.MAGMA_BLOCK);
            case ICE -> b.mix(Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.SNOW_BLOCK, Blocks.STONE);
            case VENOM -> b.mix(Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.PODZOL, Blocks.MOSSY_COBBLESTONE);
            case STORM -> b.mix(Blocks.STONE, Blocks.TUFF, Blocks.CALCITE, Blocks.CRACKED_STONE_BRICKS, Blocks.GRAVEL);
        };
    }

    private void floor() {
        var ground = ground();
        for (int x = -PAD; x <= PAD; x++) for (int z = -PAD; z <= PAD; z++) if (Blueprint.octagon(x, z) <= PAD) {
            b.put(x, 0, z, ground);
            b.put(x, -1, z, ground);
        }
        // The path that comes in, and what is left of the ground beyond.
        for (int z = PAD + 1; z <= PAD + SLOPE; z++) for (int x = -3; x <= 3; x++) if (b.noise(x, 5, z) > 0.35 + Math.abs(x) * 0.12) b.ground(x, z, ground.at(x, 0, z));
    }

    /** Smooth, from about -1 to 1, all around the ring. */
    private double wave(double angle) {
        return 0.5 * Math.sin(angle * 3 + first) + 0.32 * Math.sin(angle * 7 + second) + 0.18 * Math.sin(angle * 13 + third);
    }

    private double height(int x, int z) {
        double far = Math.hypot(x, z), angle = Math.atan2(z, x), edge = FLOOR + 1.6 * Math.sin(angle * 5 + third);
        double in = (far - edge) / (PAD + 0.5 - edge);
        if (in <= 0 || in > 1) return 0;
        double most = (kind == DragonKind.STORM ? 17 : kind == DragonKind.VENOM ? 10 : 13) * (1 + 0.45 * wave(angle));
        double up = in < 0.36 ? Math.sin(in / 0.36 * Math.PI / 2) : 1 - Math.pow((in - 0.36) / 0.64, 1.4);
        // The way in is to the south.
        double gate = z < 0 ? 1 : Math.clamp((Math.abs(x) - 4.2 + b.noise(x / 2, 8, z / 2)) / 4, 0, 1);
        return most * up * gate + (gate > 0.5 ? (b.noise(x, 9, z) - 0.5) * 2 : 0);
    }

    private void crags() {
        var rock = rock();
        for (int x = -PAD; x <= PAD; x++) for (int z = -PAD; z <= PAD; z++) {
            if (Blueprint.octagon(x, z) > PAD) continue;
            int high = (int) Math.round(height(x, z));
            for (int y = 1; y <= high; y++) b.put(x, y, z, rock);
            if (high < 2) continue;
            var cap = switch (kind) {
                case ICE -> Blocks.SNOW_BLOCK.defaultBlockState();
                case VENOM -> Blocks.MOSS_BLOCK.defaultBlockState();
                default -> null;
            };
            if (cap != null) b.put(x, high, z, cap);
        }
        // Peaks that stand over the rest.
        for (int k = 0; k < 7; k++) {
            double angle = Math.toRadians(-205 + k * 38 + b.noise(k, 11, 0) * 14);
            int x = (int) Math.round(Math.cos(angle) * 24), z = (int) Math.round(Math.sin(angle) * 24), at = (int) height(x, z);
            if (z > 12 && Math.abs(x) < 9) continue;
            spike(x, Math.max(1, at - 3), z, 2.6 + b.noise(k, 12, 0), (kind == DragonKind.STORM ? 14 : 9) + (int) (b.noise(k, 13, 0) * 6), kind == DragonKind.ICE ? b.mix(Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SNOW_BLOCK) : rock, x * 0.07, z * 0.07);
        }
    }

    /** A crag that grows thinner and leans towards {@code leanX}, {@code leanZ}. */
    private void spike(int x, int y, int z, double wide, int high, Brush brush, double leanX, double leanZ) {
        for (int k = 0; k <= high; k++) {
            double t = k / (double) high;
            b.ball(x + leanX * t * t * 2, y + k, z + leanZ * t * t * 2, Math.max(0.3, wide * (1 - t) * (0.9 + 0.2 * b.noise(x, k, z))), brush);
        }
    }

    private boolean flat(int x, int z) {
        return height(x, z) < 1;
    }

    /** A pool sunk in the floor. */
    private void pool(int cx, int cz, double radius, BlockState what, BlockState bed) {
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            double far = Math.hypot(x, z) + b.noise(cx + x, 21, cz + z) * 0.9;
            if (far > radius || !flat(cx + x, cz + z)) continue;
            b.put(cx + x, -1, cz + z, bed);
            b.put(cx + x, 0, cz + z, what);
        }
    }

    // ---- each element

    private void fire() {
        var lava = Blocks.LAVA.defaultBlockState();
        var bed = Blocks.BLACKSTONE.defaultBlockState();
        pool(-13, 4, 3.4, lava, bed);
        pool(12, -7, 3.8, lava, bed);
        pool(12, 9, 2.6, lava, bed);
        // It runs down from the crags into the pools.
        for (int[] fall : new int[][]{{-18, 4}, {18, -8}}) for (int k = 0; k < 6; k++) {
            int x = fall[0] - Integer.signum(fall[0]) * k, high = (int) height(x, fall[1]);
            if (high >= 1) for (int y = Math.max(1, high - 4); y <= high; y++) b.put(x, y, fall[1], y == high ? Blocks.MAGMA_BLOCK.defaultBlockState() : bed);
        }
        for (int k = 0; k < 9; k++) {
            double angle = k * 0.7 + first;
            int x = (int) (Math.cos(angle) * 16), z = (int) (Math.sin(angle) * 16);
            if (!flat(x, z) || z > 10 && Math.abs(x) < 5 || !b.open(x, 1, z) || b.get(x, 0, z).is(Blocks.LAVA)) continue;
            if (k % 3 == 0) dead(x, z, Blocks.POLISHED_BASALT, 5 + k % 4);
            else {
                b.put(x, 0, z, Blocks.NETHERRACK);
                b.put(x, 1, z, Blocks.FIRE);
            }
        }
    }

    /** What is left of a tree. */
    private void dead(int x, int z, Block trunk, int high) {
        for (int y = 1; y <= high; y++) b.put(x, y, z, trunk);
        for (var way : Direction.Plane.HORIZONTAL) if (b.noise(x + way.getStepX(), 31, z + way.getStepZ()) > 0.45) {
            int y = high - 1 - (int) (b.noise(x + way.getStepX(), 32, z + way.getStepZ()) * 2);
            for (int k = 1; k <= 2; k++) b.put(x + way.getStepX() * k, y + k - 1, z + way.getStepZ() * k, trunk.defaultBlockState().setValue(BlockStateProperties.AXIS, way.getAxis()));
        }
    }

    private void ice() {
        pool(-12, 6, 4, Blocks.BLUE_ICE.defaultBlockState(), Blocks.PACKED_ICE.defaultBlockState());
        pool(12, 2, 4.4, Blocks.ICE.defaultBlockState(), Blocks.WATER.defaultBlockState());
        for (int k = 0; k < 12; k++) {
            double angle = k * 0.55 + second, far = 13.5 + b.noise(k, 41, 0) * 3.5;
            int x = (int) (Math.cos(angle) * far), z = (int) (Math.sin(angle) * far);
            if (z > 8 && Math.abs(x) < 6 || z < -8 && Math.abs(x) < 9) continue;
            spike(x, 1, z, 0.8 + b.noise(k, 42, 0) * 1.1, 3 + (int) (b.noise(k, 43, 0) * 6), b.mix(Blocks.PACKED_ICE, Blocks.BLUE_ICE), -x * 0.06, -z * 0.06);
        }
        // Light shut in the ice.
        for (int[] lamp : new int[][]{{-15, -9}, {15, -10}, {-15, 11}, {15, 12}}) {
            spike(lamp[0], 1, lamp[1], 1.5, 6, Blueprint.of(Blocks.PACKED_ICE), 0, 0);
            b.put(lamp[0], 2, lamp[1], Blocks.SEA_LANTERN);
            b.put(lamp[0], 4, lamp[1], Blocks.SEA_LANTERN);
        }
    }

    private void venom() {
        var water = Blocks.WATER.defaultBlockState();
        var bed = Blocks.MUD.defaultBlockState();
        pool(-12, 3, 4.4, water, bed);
        pool(11, 8, 3.6, water, bed);
        pool(12, -8, 3, water, bed);
        for (int[] cap : new int[][]{{-15, -9, 9, 0}, {15, 0, 11, 1}, {-9, 14, 7, 1}, {9, -14, 6, 0}}) mushroom(cap[0], cap[1], cap[2], cap[3] == 0);
        for (int x = -FLOOR; x <= FLOOR; x++) for (int z = -FLOOR; z <= FLOOR; z++) {
            if (!flat(x, z) || !b.open(x, 1, z) || Math.hypot(x, z + 3) < 6) continue;
            var under = b.get(x, 0, z);
            double n = b.noise(x, 51, z);
            if (under != null && under.is(Blocks.WATER)) {
                if (n < 0.16) b.put(x, 1, z, Blocks.LILY_PAD);
            } else if (n < 0.05) b.put(x, 1, z, Blocks.RED_MUSHROOM);
            else if (n < 0.1) b.put(x, 1, z, Blocks.BROWN_MUSHROOM);
            else if (n < 0.24) b.put(x, 1, z, Blocks.MOSS_CARPET);
            else if (n < 0.27 && under != null && under.is(Blocks.MOSS_BLOCK)) b.put(x, 1, z, Blocks.AZALEA);
            else if (n < 0.275) b.put(x, 0, z, Blocks.OCHRE_FROGLIGHT);
            else if (n < 0.285) b.put(x, 0, z, Blocks.VERDANT_FROGLIGHT);
        }
    }

    private void mushroom(int x, int z, int high, boolean red) {
        for (int y = 1; y < high; y++) b.put(x, y, z, Blocks.MUSHROOM_STEM);
        var cap = red ? Blocks.RED_MUSHROOM_BLOCK : Blocks.BROWN_MUSHROOM_BLOCK;
        b.disc(x, z, red ? 2 : 3, high, high, Blueprint.of(cap));
        if (red) b.tube(x, z, 3, 1, high - 2, high - 1, Blueprint.of(cap));
        b.put(x, high - 1, z, Blocks.SHROOMLIGHT);
    }

    private void storm() {
        // What was a temple of those who prayed to the storm.
        var pillar = b.mix(Blocks.QUARTZ_PILLAR, Blocks.CALCITE);
        for (int k = 0; k < 8; k++) {
            double angle = Math.toRadians(22.5 + k * 45);
            int x = (int) Math.round(Math.cos(angle) * 15), z = (int) Math.round(Math.sin(angle) * 15), high = 3 + (int) (b.noise(k, 61, 0) * 8);
            if (z > 8 && Math.abs(x) < 5 || z < -9 && Math.abs(x) < 9) continue;
            for (int y = 1; y <= high; y++) b.put(x, y, z, pillar);
            for (var way : Direction.Plane.HORIZONTAL) b.put(x + way.getStepX(), 1, z + way.getStepZ(), Blueprint.stairs(Blocks.QUARTZ_STAIRS, way.getOpposite()));
            if (high > 7) {
                b.put(x, high + 1, z, Blocks.WAXED_OXIDIZED_CUT_COPPER);
                b.put(x, high + 2, z, Blocks.LIGHTNING_ROD);
            }
        }
        b.tube(0, 0, 12, 1, 0, 0, b.mix(Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_WEATHERED_CUT_COPPER, Blocks.CALCITE));
        for (int k = 0; k < 10; k++) {
            int x = (int) (b.noise(k, 62, 0) * 32) - 16, z = (int) (b.noise(k, 63, 0) * 32) - 16;
            if (!flat(x, z) || !b.open(x, 1, z) || Math.hypot(x, z + 3) < 7) continue;
            b.put(x, 0, z, Blocks.AMETHYST_BLOCK);
            b.put(x, 1, z, Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        }
        for (int[] lamp : new int[][]{{-13, -8}, {13, -8}, {-11, 11}, {11, 11}}) b.put(lamp[0], 0, lamp[1], Blocks.SEA_LANTERN);
    }

    // ---- what it guards

    private void hoard() {
        // Worth a journey, though not all that glitters is gold.
        var glitter = b.mix(Blocks.YELLOW_TERRACOTTA, Blocks.YELLOW_CONCRETE, Blocks.WAXED_CUT_COPPER);
        Brush gold = (x, y, z) -> b.noise(x, y + 90, z) < 0.045 ? (b.noise(x, y + 91, z) < 0.6 ? Blocks.GOLD_BLOCK : Blocks.RAW_GOLD_BLOCK).defaultBlockState() : glitter.at(x, y, z);
        for (int[] heap : new int[][]{{0, -14, 6, 4}, {-8, -12, 4, 2}, {8, -12, 4, 3}, {-5, 3, 2, 1}, {6, 1, 2, 1}}) {
            for (int x = -heap[2]; x <= heap[2]; x++) for (int z = -heap[2]; z <= heap[2]; z++) {
                double far = Math.hypot(x, z) / (heap[2] + 0.4);
                int px = heap[0] + x, pz = heap[1] + z;
                if (far > 1 || height(px, pz) >= heap[3]) continue;
                int high = (int) Math.round((1 - far * far) * heap[3] + b.noise(px, 71, pz) * 0.7);
                for (int y = 1; y <= high; y++) if (b.open(px, y, pz)) b.put(px, y, pz, gold);
                if (high >= 1 && b.open(px, high + 1, pz) && b.noise(px, 72, pz) < 0.12) b.put(px, high + 1, pz, Blocks.GOLD_BLOCK.defaultBlockState());
            }
        }
        // Around where it sleeps, thin as a carpet.
        for (int x = -5; x <= 5; x++) for (int z = -8; z <= 2; z++) if (Math.hypot(x, z + 3) < 5.4 && b.noise(x, 73, z) < 0.55) b.put(x, 0, z, gold);
        chest(-3, -13, Direction.SOUTH, "hoard");
        chest(3, -13, Direction.SOUTH, "hoard");
        chest(-9, -12, Direction.EAST, "hoard_" + kind.getSerializedName());
        chest(9, -12, Direction.WEST, "hoard_" + kind.getSerializedName());
        for (int x : new int[]{-1, 1}) {
            int y = top(x, -12);
            b.put(x, y, -12, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true));
        }
    }

    private int top(int x, int z) {
        int y = 1;
        while (!b.open(x, y, z)) y++;
        return y;
    }

    private void chest(int x, int z, Direction facing, String loot) {
        int y = top(x, z);
        b.chest(x, y, z, facing, "lair/" + loot);
        b.put(x, y + 1, z, Blocks.AIR);
    }

    /** Those who came before. */
    private void remains() {
        for (int k = 0; k < 9; k++) {
            int x = (int) (b.noise(k, 81, 0) * 26) - 13, z = (int) (b.noise(k, 82, 0) * 22) - 4;
            var under = b.get(x, 0, z);
            if (!flat(x, z) || !b.open(x, 1, z) || Math.hypot(x, z + 3) < 6 || under == null || !under.getFluidState().isEmpty()) continue;
            if (k % 3 == 0) b.put(x, 1, z, Blocks.SKELETON_SKULL.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, k * 5 % 16));
            else b.put(x, 1, z, Blocks.BONE_BLOCK.defaultBlockState().setValue(BlockStateProperties.AXIS, k % 2 == 0 ? Direction.Axis.X : Direction.Axis.Z));
        }
        // The ribs of something large, by the way in.
        for (int k = 0; k < 4; k++) for (int side : new int[]{-1, 1}) {
            int x = 8 * side + (side > 0 ? 0 : 0), z = 12;
            if (!flat(x, z)) continue;
            for (int y = 1; y <= 3 - k % 2; y++) if (b.open(x + side * (k % 2), y, z - k)) b.put(x + side * (k % 2), y, z - k, Blocks.BONE_BLOCK);
        }
    }
}
