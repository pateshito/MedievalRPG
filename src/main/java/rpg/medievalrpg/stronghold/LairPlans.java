package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import rpg.medievalrpg.dragon.DragonKind;
import rpg.medievalrpg.dragon.DragonStage;
import rpg.medievalrpg.stronghold.Blueprint.Brush;

/**
 * The lairs of the dragons: a ring of crags, open to the sky and with one way in on foot, around a wide floor where the
 * dragon sleeps before its hoard. Each element has its own rock and what grows or flows in it, and each stage of its life
 * is as large as the dragon needs and holds what it has had time to gather.
 */
final class LairPlans {
    static final String PREFIX = "lair_";
    static final int SLOPE = 14;
    /** For each stage, how large it is beside the last one, whose measures are those below. */
    private static final double[] SIZE = {0, 0.5, 0.66, 0.82, 1};
    private static final int FULL_PAD = 42, FULL_FLOOR = 26;
    /** Where the open floor ends and the crags begin, and where these end. */
    private final int floor, pad, stage;
    private final Blueprint b;
    private final DragonKind kind;
    private final double first, second, third;

    private LairPlans(DragonKind kind, int stage, long seed) {
        this.stage = stage;
        pad = pad(stage);
        floor = at(FULL_FLOOR);
        b = new Blueprint(pad, SLOPE, seed);
        this.kind = kind;
        first = b.noise(1, 0, 0) * 6.28;
        second = b.noise(2, 0, 0) * 6.28;
        third = b.noise(3, 0, 0) * 6.28;
    }

    static int pad(int stage) {
        return (int) Math.round(FULL_PAD * SIZE[stage]);
    }

    /** That of a plan: those of the last one, the only ones there were, have no number. */
    static int stage(String plan) {
        char last = plan.charAt(plan.length() - 1);
        return last >= '1' && last <= '3' ? last - '0' : DragonStage.LAST;
    }

    /** The name of the plan of a stage, that is also that of its structure. */
    static String plan(DragonKind kind, int stage) {
        return PREFIX + kind.getSerializedName() + (stage == DragonStage.LAST ? "" : "_" + stage);
    }

    /** What in the largest one is so far from the middle, here. */
    private int at(int far) {
        return (int) Math.round(far * SIZE[stage]);
    }

    /** Whether that is where it lies, that has to be clear. */
    private boolean nest(int x, int z, int far) {
        return Math.hypot(x, z - at(-4)) < at(far) + (stage == DragonStage.LAST ? 0 : 1);
    }

    static Blueprint draw(DragonKind kind, int stage, long seed) {
        var plan = new LairPlans(kind, stage, seed);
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
        plan.b.nest(0, 1, plan.at(-4), kind, stage);
        return plan.b;
    }

    private Brush rock() {
        return switch (kind) {
            case FIRE -> b.mix(Blocks.BLACKSTONE, Blocks.BASALT, Blocks.DEEPSLATE, Blocks.SMOOTH_BASALT, Blocks.MAGMA_BLOCK);
            case ICE -> b.mix(Blocks.PACKED_ICE, Blocks.SNOW_BLOCK, Blocks.STONE, Blocks.BLUE_ICE);
            case VENOM -> b.mix(Blocks.MOSSY_COBBLESTONE, Blocks.PACKED_MUD, Blocks.STONE, Blocks.GREEN_TERRACOTTA, Blocks.MOSSY_STONE_BRICKS);
            case STORM -> b.mix(Blocks.STONE, Blocks.TUFF, Blocks.ANDESITE, Blocks.CALCITE);
        };
    }

    /** Nothing here lets a tree grow: the land would shut the crater. */
    private Brush ground() {
        return switch (kind) {
            case FIRE -> b.mix(Blocks.BLACKSTONE, Blocks.PACKED_MUD, Blocks.BASALT, Blocks.GRAVEL, Blocks.MAGMA_BLOCK);
            case ICE -> b.mix(Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.SNOW_BLOCK, Blocks.STONE);
            case VENOM -> b.mix(Blocks.GREEN_TERRACOTTA, Blocks.MOSSY_COBBLESTONE, Blocks.PACKED_MUD, Blocks.GREEN_CONCRETE_POWDER);
            case STORM -> b.mix(Blocks.STONE, Blocks.TUFF, Blocks.CALCITE, Blocks.CRACKED_STONE_BRICKS, Blocks.GRAVEL);
        };
    }

    private void floor() {
        var ground = ground();
        for (int x = -pad; x <= pad; x++) for (int z = -pad; z <= pad; z++) if (Blueprint.octagon(x, z) <= pad) {
            b.put(x, 0, z, ground);
            b.put(x, -1, z, ground);
        }
        // The path that comes in, and what is left of the ground beyond.
        for (int z = pad + 1; z <= pad + SLOPE; z++) for (int x = -4; x <= 4; x++) if (b.noise(x, 5, z) > 0.35 + Math.abs(x) * 0.09) b.ground(x, z, ground.at(x, 0, z));
    }

    /** Smooth, from about -1 to 1, all around the ring. */
    private double wave(double angle) {
        return 0.5 * Math.sin(angle * 3 + first) + 0.32 * Math.sin(angle * 7 + second) + 0.18 * Math.sin(angle * 13 + third);
    }

    private double height(int x, int z) {
        double far = Math.hypot(x, z), angle = Math.atan2(z, x), edge = floor + 1.6 * SIZE[stage] * Math.sin(angle * 5 + third);
        double in = (far - edge) / (pad + 0.5 - edge);
        if (in <= 0 || in > 1) return 0;
        double most = (kind == DragonKind.STORM ? 21 : kind == DragonKind.VENOM ? 14 : 17) * (0.3 + 0.7 * SIZE[stage]) * (1 + 0.45 * wave(angle));
        double up = in < 0.36 ? Math.sin(in / 0.36 * Math.PI / 2) : 1 - Math.pow((in - 0.36) / 0.64, 1.4);
        // The way in is to the south.
        double gate = z < 0 ? 1 : Math.clamp((Math.abs(x) - 5.4 * (0.4 + 0.6 * SIZE[stage]) + b.noise(x / 2, 8, z / 2)) / 4, 0, 1);
        return most * up * gate + (gate > 0.5 ? (b.noise(x, 9, z) - 0.5) * 2 : 0);
    }

    private void crags() {
        var rock = rock();
        for (int x = -pad; x <= pad; x++) for (int z = -pad; z <= pad; z++) {
            if (Blueprint.octagon(x, z) > pad) continue;
            int high = (int) Math.round(height(x, z));
            for (int y = 1; y <= high; y++) b.put(x, y, z, rock);
            if (high < 2) continue;
            var cap = switch (kind) {
                case ICE -> Blocks.SNOW_BLOCK.defaultBlockState();
                case VENOM -> (Math.hypot(x, z) > at(38) ? Blocks.MOSS_BLOCK : Blocks.GREEN_TERRACOTTA).defaultBlockState();
                default -> null;
            };
            if (cap != null) b.put(x, high, z, cap);
            if (kind == DragonKind.VENOM && Math.hypot(x, z) <= at(38) && b.noise(x, 7, z) < 0.6) b.put(x, high + 1, z, Blocks.MOSS_CARPET);
        }
        // Peaks that stand over the rest.
        for (int k = 0; k < 9; k++) {
            double angle = Math.toRadians(-205 + k * 29 + b.noise(k, 11, 0) * 14);
            int x = (int) Math.round(Math.cos(angle) * at(34)), z = (int) Math.round(Math.sin(angle) * at(34)), top = (int) height(x, z);
            if (z > at(16) && Math.abs(x) < at(12)) continue;
            spike(x, Math.max(1, top - 3), z, (3.2 + b.noise(k, 12, 0) * 1.4) * (0.3 + 0.7 * SIZE[stage]), at(kind == DragonKind.STORM ? 14 : 9) + (int) (b.noise(k, 13, 0) * 6), kind == DragonKind.ICE ? b.mix(Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SNOW_BLOCK) : rock, x * 0.05, z * 0.05);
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
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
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
        pool(at(-19), at(6), 4.6 * SIZE[stage], lava, bed);
        pool(at(18), at(-10), 5 * SIZE[stage], lava, bed);
        pool(at(17), at(13), 3.6 * SIZE[stage], lava, bed);
        // It runs down from the crags into the pools.
        for (int[] fall : new int[][]{{-27, 6}, {27, -11}}) for (int k = 0; k < 8; k++) {
            int x = at(fall[0]) - Integer.signum(fall[0]) * k, z = at(fall[1]), high = (int) height(x, z);
            if (high >= 1) for (int y = Math.max(1, high - 4); y <= high; y++) b.put(x, y, z, y == high ? Blocks.MAGMA_BLOCK.defaultBlockState() : bed);
        }
        for (int k = 0; k < 14; k++) {
            double angle = k * 0.45 + first;
            int x = (int) (Math.cos(angle) * at(23)), z = (int) (Math.sin(angle) * at(23));
            if (!flat(x, z) || z > at(14) && Math.abs(x) < 7 || !b.open(x, 1, z) || b.get(x, 0, z).is(Blocks.LAVA)) continue;
            if (k % 3 == 0) dead(x, z, Blocks.POLISHED_BASALT, at(6 + k % 5));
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
        pool(at(-18), at(8), 5.4 * SIZE[stage], Blocks.BLUE_ICE.defaultBlockState(), Blocks.PACKED_ICE.defaultBlockState());
        pool(at(18), at(3), 6 * SIZE[stage], Blocks.ICE.defaultBlockState(), Blocks.WATER.defaultBlockState());
        for (int k = 0; k < 17; k++) {
            double angle = k * 0.38 + second, far = 20 + b.noise(k, 41, 0) * 3.5;
            int x = (int) (Math.cos(angle) * far * SIZE[stage]), z = (int) (Math.sin(angle) * far * SIZE[stage]);
            if (z > at(12) && Math.abs(x) < Math.max(5, at(8)) || z < at(-11) && Math.abs(x) < at(14)) continue;
            spike(x, 1, z, (0.8 + b.noise(k, 42, 0) * 1.1) * (0.5 + 0.5 * SIZE[stage]), at(4) + (int) (b.noise(k, 43, 0) * at(8)), b.mix(Blocks.PACKED_ICE, Blocks.BLUE_ICE), -x * 0.06, -z * 0.06);
        }
        // Light shut in the ice.
        for (int[] lamp : new int[][]{{-22, -13}, {22, -14}, {-21, 16}, {21, 17}}) {
            int x = at(lamp[0]), z = at(lamp[1]);
            spike(x, 1, z, 1.5, 6, Blueprint.of(Blocks.PACKED_ICE), 0, 0);
            b.put(x, 2, z, Blocks.SEA_LANTERN);
            b.put(x, 4, z, Blocks.SEA_LANTERN);
        }
    }

    private void venom() {
        var water = Blocks.WATER.defaultBlockState();
        var bed = Blocks.CLAY.defaultBlockState();
        pool(at(-18), at(5), 6 * SIZE[stage], water, bed);
        pool(at(16), at(12), 5 * SIZE[stage], water, bed);
        pool(at(18), at(-12), 4.2 * SIZE[stage], water, bed);
        for (int[] cap : new int[][]{{-22, -12, 12, 0}, {22, 0, 15, 1}, {-13, 20, 9, 1}, {15, -20, 8, 0}, {-23, 14, 7, 0}}) mushroom(at(cap[0]), at(cap[1]), Math.max(5, at(cap[2])), cap[3] == 0);
        for (int x = -floor; x <= floor; x++) for (int z = -floor; z <= floor; z++) {
            if (!flat(x, z) || !b.open(x, 1, z) || nest(x, z, 11)) continue;
            var under = b.get(x, 0, z);
            double n = b.noise(x, 51, z);
            if (under != null && under.is(Blocks.WATER)) {
                if (n < 0.16) b.put(x, 1, z, Blocks.LILY_PAD);
            } else if (n < 0.05) b.put(x, 1, z, Blocks.RED_MUSHROOM);
            else if (n < 0.1) b.put(x, 1, z, Blocks.BROWN_MUSHROOM);
            else if (n < 0.5) b.put(x, 1, z, Blocks.MOSS_CARPET);
            else if (n < 0.51) b.put(x, 0, z, Blocks.OCHRE_FROGLIGHT);
            else if (n < 0.525) b.put(x, 0, z, Blocks.VERDANT_FROGLIGHT);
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
            int x = (int) Math.round(Math.cos(angle) * at(22)), z = (int) Math.round(Math.sin(angle) * at(22)), high = 4 + (int) (b.noise(k, 61, 0) * at(11));
            if (z > at(12) && Math.abs(x) < 7 || z < at(-13) && Math.abs(x) < at(14)) continue;
            for (int y = 1; y <= high; y++) b.put(x, y, z, pillar);
            for (var way : Direction.Plane.HORIZONTAL) b.put(x + way.getStepX(), 1, z + way.getStepZ(), Blueprint.stairs(Blocks.QUARTZ_STAIRS, way.getOpposite()));
            if (high > 7) {
                b.put(x, high + 1, z, Blocks.WAXED_OXIDIZED_CUT_COPPER);
                b.put(x, high + 2, z, Blocks.LIGHTNING_ROD);
            }
        }
        b.tube(0, 0, at(18), 1, 0, 0, b.mix(Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_WEATHERED_CUT_COPPER, Blocks.CALCITE));
        for (int k = 0; k < 16; k++) {
            int x = (int) (b.noise(k, 62, 0) * at(46)) - at(23), z = (int) (b.noise(k, 63, 0) * at(46)) - at(23);
            if (!flat(x, z) || !b.open(x, 1, z) || nest(x, z, 10)) continue;
            b.put(x, 0, z, Blocks.AMETHYST_BLOCK);
            b.put(x, 1, z, Blocks.AMETHYST_CLUSTER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        }
        for (int[] lamp : new int[][]{{-19, -12}, {19, -12}, {-16, 16}, {16, 16}}) b.put(at(lamp[0]), 0, at(lamp[1]), Blocks.SEA_LANTERN);
    }

    // ---- what it guards

    private void hoard() {
        // Worth a journey, though not all that glitters is gold.
        var glitter = b.mix(Blocks.YELLOW_TERRACOTTA, Blocks.YELLOW_CONCRETE, Blocks.WAXED_CUT_COPPER);
        Brush gold = (x, y, z) -> b.noise(x, y + 90, z) < 0.022 ? (b.noise(x, y + 91, z) < 0.6 ? Blocks.GOLD_BLOCK : Blocks.RAW_GOLD_BLOCK).defaultBlockState() : glitter.at(x, y, z);
        for (int[] heap : new int[][]{{0, -20, 8, 5}, {-11, -18, 5, 3}, {11, -18, 5, 4}, {-11, 4, 2, 1}, {12, 1, 2, 1}}) {
            int wide = Math.max(2, at(heap[2])), tall = Math.max(1, at(heap[3]));
            for (int x = -wide; x <= wide; x++) for (int z = -wide; z <= wide; z++) {
                double far = Math.hypot(x, z) / (wide + 0.4);
                int px = at(heap[0]) + x, pz = at(heap[1]) + z;
                // Nothing where it lies.
                if (far > 1 || height(px, pz) >= tall || Math.abs(px) <= at(7) && pz > at(-12) && pz <= at(6)) continue;
                int high = (int) Math.round((1 - far * far) * tall + b.noise(px, 71, pz) * 0.7);
                for (int y = 1; y <= high; y++) if (b.open(px, y, pz)) b.put(px, y, pz, gold);
                if (high >= 1 && b.open(px, high + 1, pz) && b.noise(px, 72, pz) < 0.05) b.put(px, high + 1, pz, Blocks.GOLD_BLOCK.defaultBlockState());
            }
        }
        // Around where it sleeps, thin as a carpet.
        for (int x = -9; x <= 9; x++) for (int z = -13; z <= 5; z++) if (Math.hypot(x, z - at(-4)) < 8.6 * SIZE[stage] && b.noise(x, 73, z) < 0.55) b.put(x, 0, z, gold);
        // The young have had less time: one chest of each at first, and the second ones later.
        String age = stage == DragonStage.LAST ? "" : "_" + stage;
        chest(at(-4), at(-18), Direction.SOUTH, "hoard" + age);
        if (stage >= 3) chest(at(4), at(-18), Direction.SOUTH, "hoard" + age);
        chest(at(12), at(-17), Direction.WEST, "hoard_" + kind.getSerializedName() + age);
        if (stage == DragonStage.LAST) chest(at(-12), at(-17), Direction.EAST, "hoard_" + kind.getSerializedName());
        for (int x : new int[]{-1, 1}) {
            int z = at(-17), y = top(x, z);
            b.put(x, y, z, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true));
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
        for (int k = 0; k < 16; k++) {
            int x = (int) (b.noise(k, 81, 0) * at(40)) - at(20), z = (int) (b.noise(k, 82, 0) * at(32)) - at(8);
            var under = b.get(x, 0, z);
            if (!flat(x, z) || !b.open(x, 1, z) || nest(x, z, 12) || under == null || !under.getFluidState().isEmpty()) continue;
            if (k % 3 == 0) b.put(x, 1, z, Blocks.SKELETON_SKULL.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, k * 5 % 16));
            else b.put(x, 1, z, Blocks.BONE_BLOCK.defaultBlockState().setValue(BlockStateProperties.AXIS, k % 2 == 0 ? Direction.Axis.X : Direction.Axis.Z));
        }
        // The ribs of something large, by the way in.
        for (int k = 0; k < at(6); k++) for (int side : new int[]{-1, 1}) {
            int z = at(23) - k * 2, high = Math.max(4, at(8)) - k / 2;
            for (int y = 1; y <= high; y++) {
                // They lean over the path.
                int x = side * (y < high - 3 ? 8 : y < high - 1 ? 7 : y < high ? 6 : 5) - side * (stage == 1 ? 2 : stage == 2 ? 1 : 0);
                if (b.open(x, y, z)) b.put(x, y, z, Blocks.BONE_BLOCK);
            }
        }
    }
}
