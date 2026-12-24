package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.RandomSupport;
import rpg.medievalrpg.stronghold.Blueprint.Brush;
import rpg.medievalrpg.stronghold.DarkCity.Crown;
import rpg.medievalrpg.stronghold.Faction.Role;

/**
 * The great fortress, almost as wide as the capital: a moat of lava, a wall, a city of four quarters, a second wall and, in
 * the middle, the black keep. Its lord waits in the hall of the ground floor and the best of what they have stolen is
 * under it. The seed decides the city, how the towers end and how tall they are, and what crowns the keep.
 */
final class FortressPlan {
    static final int PAD = 115, SLOPE = 20;
    /** The outer and the inner wall: where each begins and ends, and its height. */
    private static final int OUTER = 95, OUTER_END = 101, OUTER_HEIGHT = 18, INNER = 40, INNER_END = 45, INNER_HEIGHT = 26;
    /** Half the width of the keep, and the height of its floors. */
    private static final int KEEP = 20, HALL = 16, BARRACKS = 26, SANCTUM = 36, ROOF = 48;
    private static final int VAULT = -13;

    private final Blueprint b;
    private final Buildings works;
    private final Brush stone, trim;
    /** What makes this fortress unlike the others: drawn once, before anything else. */
    private final RandomSource random;
    private final DarkCity city;
    private final Crown bastions, inner, gate, keepStairs, keepOthers;

    private FortressPlan(long seed) {
        b = new Blueprint(PAD, SLOPE, seed);
        works = new Buildings(b);
        random = RandomSource.create(RandomSupport.mixStafford13(seed));
        city = new DarkCity(b, works, random);
        stone = city.stone;
        bastions = city.any(Crown.values());
        inner = city.any(Crown.values());
        gate = city.any(Crown.values());
        keepStairs = city.any(Crown.values());
        keepOthers = city.any(Crown.values());
        trim = Blueprint.of(Blocks.POLISHED_BLACKSTONE);
    }

    static Blueprint draw(long seed) {
        var plan = new FortressPlan(seed);
        plan.ground();
        plan.outerWall();
        plan.city.build();
        plan.innerWall();
        plan.keep();
        plan.vault();
        return plan.b;
    }

    // ---- the ground

    private void ground() {
        b.band(0, PAD + 0.01, 0, 0, b.mix(Blocks.BLACKSTONE, Blocks.COBBLED_DEEPSLATE, Blocks.SOUL_SOIL, Blocks.DEEPSLATE_TILES));
        // Nothing grows on that soil, so no tree hides the gate.
        FortPlans.approach(b, 4, 18, b.mix(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.GRAVEL), Blocks.SOUL_SOIL);
        // The moat, with a bed and sides of its own so that it leaks nowhere.
        b.band(OUTER_END + 2, PAD - 2, -6, 0, Blueprint.of(Blocks.BLACKSTONE));
        b.band(OUTER_END + 3, PAD - 3, -4, -2, Blueprint.of(Blocks.LAVA));
        b.band(OUTER_END + 3, PAD - 3, -1, 0, Blueprint.AIR);
        // The avenues, from wall to wall.
        var paving = b.mix(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE);
        for (int k = -OUTER; k <= OUTER; k++) for (int wide = -4; wide <= 4; wide++) {
            b.put(k, 0, wide, paving);
            b.put(wide, 0, k, paving);
        }
        b.band(INNER_END, INNER_END + 6, 0, 0, paving);
        b.band(0, INNER, 0, 0, paving);
        for (int k = INNER_END + 8; k < OUTER - 4; k += 9) for (int side : new int[] {-6, 6}) {
            works.brazier(k, 1, side, false);
            works.brazier(-k, 1, side, false);
            works.brazier(side, 1, k, false);
            works.brazier(side, 1, -k, false);
        }
    }

    // ---- the walls

    private void outerWall() {
        b.band(OUTER, OUTER_END, 0, OUTER_HEIGHT, stone);
        b.band(OUTER_END - 1, OUTER_END + 1, 0, 3, stone);
        b.band(OUTER, OUTER_END + 1, OUTER_HEIGHT, OUTER_HEIGHT, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        int r = OUTER_END + 2, period = 4 + random.nextInt(4), tooth = period / 2, spikes = 7 + random.nextInt(5);
        boolean bones = random.nextInt(3) > 0;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double far = Blueprint.octagon(x, z);
            // Teeth along the edge, and every so often a long one of bone.
            if (far >= OUTER_END && far < OUTER_END + 1) {
                int along = Math.floorMod(Math.abs(x) > Math.abs(z) ? z : x, period);
                if (along < tooth) b.fill(x, OUTER_HEIGHT + 1, z, x, OUTER_HEIGHT + (along == tooth / 2 ? 3 : 2), z, stone);
            }
            if (far >= OUTER && far < OUTER + 1) b.put(x, OUTER_HEIGHT + 1, z, Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
            if (far >= OUTER_END && far < OUTER_END + 1 && Math.floorMod(Math.abs(x) > Math.abs(z) ? z : x, spikes) == 4) {
                double out = Math.hypot(x, z);
                b.beam(x, 13, z, x + x / out * 4, 15.5, z + z / out * 4, 0.3, bones ? works.bone : Blueprint.of(Blocks.POLISHED_BASALT));
            }
        }
        // Buttresses.
        for (int side = 0; side < 8; side++) for (int k = -30; k <= 30; k += 12) {
            double angle = side * Math.PI / 4, x = Math.sin(angle) * OUTER_END + Math.cos(angle) * k, z = Math.cos(angle) * OUTER_END - Math.sin(angle) * k;
            if (z > 90 && Math.abs(x) < 20) continue;
            b.beam(x, 0, z, x, 12, z, 1.1, stone);
        }
        for (int k = 0; k < 8; k++) {
            double angle = (k + 0.5) * Math.PI / 4, far = 98 / Math.cos(Math.PI / 8);
            bastion((int) Math.round(Math.sin(angle) * far), (int) Math.round(Math.cos(angle) * far), 8, 26 + random.nextInt(11), city.archer(Math.sin(angle), Math.cos(angle)));
        }
        // Ways up to the wall, one in each quarter's stretch.
        for (int side = 0; side < 4; side++) for (int k = 0; k < OUTER_HEIGHT; k++) for (int wide = 0; wide < 3; wide++) {
            int along = 14 + k, out = OUTER - 1 - wide;
            var up = new Direction[] {Direction.EAST, Direction.NORTH, Direction.WEST, Direction.SOUTH}[side];
            int x = up.getStepX() * along + up.getClockWise().getStepX() * out, z = up.getStepZ() * along + up.getClockWise().getStepZ() * out;
            b.put(x, k + 1, z, Blueprint.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, up));
            if (k > 0) b.fill(x, 1, z, x, k, z, stone);
            if (k == OUTER_HEIGHT - 1) for (int more = 1; more <= 3; more++) b.fill(x + up.getStepX() * more, 1, z + up.getStepZ() * more, x + up.getStepX() * more, OUTER_HEIGHT, z + up.getStepZ() * more, stone);
            if (k >= OUTER_HEIGHT - 1) for (int more = 0; more <= 3; more++) {
                int px = up.getStepX() * (along + more) + up.getClockWise().getStepX() * OUTER, pz = up.getStepZ() * (along + more) + up.getClockWise().getStepZ() * OUTER;
                b.put(px, OUTER_HEIGHT + 1, pz, Blocks.AIR);
            }
        }
        gate();
        for (int side = 0; side < 8; side++) for (int k : new int[] {-22, 22}) {
            double angle = side * Math.PI / 4;
            int x = (int) Math.round(Math.sin(angle) * 98 + Math.cos(angle) * k), z = (int) Math.round(Math.cos(angle) * 98 - Math.sin(angle) * k);
            b.post(x, OUTER_HEIGHT + 1, z, city.archer(x, z), Role.ARCHER, 12);
        }
    }

    /** A round tower at a corner of the outer wall, which ends as all of its kind do. */
    private void bastion(int cx, int cz, int radius, int height, Faction faction) {
        b.disc(cx, cz, radius, 0, height, stone);
        b.tube(cx, cz, radius + 1, 1.2, 0, 4, stone);
        for (int y : new int[] {10, height - 4}) b.tube(cx, cz, radius + 1, 1.2, y, y, trim);
        double out = Math.hypot(cx, cz);
        city.crown(cx, cz, radius, height, bastions, true);
        // The way along the wall goes through it, and a ladder leads from there to the top.
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            double wall = Blueprint.octagon(cx + x, cz + z);
            if (Math.hypot(x, z) <= radius + 1.5 && wall >= OUTER + 1 && wall < OUTER_END - 1) b.fill(cx + x, OUTER_HEIGHT + 1, cz + z, cx + x, OUTER_HEIGHT + 4, cz + z, Blueprint.AIR);
        }
        int lx = cx - (int) Math.round(cx / out * 2), lz = cz - (int) Math.round(cz / out * 2);
        b.fill(lx, OUTER_HEIGHT + 1, lz, lx, height, lz, Blueprint.AIR);
        b.fill(lx, OUTER_HEIGHT + 1, lz - 1, lx, height, lz - 1, stone);
        works.ladder(lx, OUTER_HEIGHT + 1, height, lz, Direction.SOUTH);
        b.post(cx + 2, height + 1, cz, faction, Role.ARCHER, 5);
        b.post(cx - 2, height + 1, cz, faction, Role.ARCHER, 5);
    }

    private void gate() {
        int high = 30 + random.nextInt(11);
        for (int side : new int[] {-1, 1}) {
            int x = side * 16;
            b.disc(x, 99, 8, 0, high, stone);
            b.tube(x, 99, 9, 1.2, 0, 4, stone);
            b.tube(x, 99, 9, 1.2, 24, 24, trim);
            city.crown(x, 99, 8, high, gate, false);
            b.horn(x + side * 8, high - 6, 99, side, 0, 16, 1.8, works.bone);
            for (int z = 96; z <= 98; z++) b.fill(x - 9, OUTER_HEIGHT + 1, z, x + 9, OUTER_HEIGHT + 4, z, Blueprint.AIR);
            b.flag(x, 20, 108, Direction.SOUTH, Faction.ORC);
            b.fill(x, 19, 107, x, 21, 107, stone);
        }
        b.fill(-8, 0, 94, 8, 24, 103, stone);
        b.fill(-9, 24, 93, 9, 24, 104, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.fill(-8, OUTER_HEIGHT + 1, 96, 8, OUTER_HEIGHT + 4, 98, Blueprint.AIR);
        // One walks into the skull's mouth.
        works.skullGate(0, 1, 104, 11, 4, 9);
        b.fill(-4, 1, 92, 4, 9, 109, Blueprint.AIR);
        for (int x = -4; x <= 4; x++) {
            b.fill(x, 8, 99, x, 9, 99, Blueprint.of(Blocks.IRON_BARS));
            if ((x & 1) == 0) b.put(x, 9, 105, Blocks.BONE_BLOCK);
        }
        // The bridge over the lava.
        b.fill(-5, 0, 102, 5, 0, PAD, b.mix(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS));
        b.fill(-5, -1, 102, 5, -1, PAD - 2, Blueprint.of(Blocks.POLISHED_BLACKSTONE));
        for (int side : new int[] {-5, 5}) {
            b.fill(side, 1, 109, side, 1, PAD, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICK_WALL));
            works.brazier(side, 1, PAD, false);
            for (int k = 0; k < 9; k++) b.put(side, 11 - k, 106 + k, Buildings.chain(Direction.Axis.Y));
        }
        for (int side : new int[] {-1, 1}) {
            b.post(side * 3, 1, 90, Faction.TROLL, Role.GUARD, 14);
            b.post(side * 2, 1, 107, Faction.ORC, Role.GUARD, 12);
            b.post(side * 5, OUTER_HEIGHT + 1, 97, Faction.DARK_ELF, Role.ARCHER, 8);
        }
    }

    private void innerWall() {
        b.band(INNER, INNER_END, 0, INNER_HEIGHT, stone);
        b.band(INNER, INNER_END + 1, INNER_HEIGHT, INNER_HEIGHT, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        for (int y : new int[] {8, 17}) b.band(INNER_END - 0.5, INNER_END + 0.8, y, y, trim);
        for (int x = -47; x <= 47; x++) for (int z = -47; z <= 47; z++) {
            double far = Blueprint.octagon(x, z);
            int along = Math.floorMod(Math.abs(x) > Math.abs(z) ? z : x, 4);
            if (far >= INNER_END && far < INNER_END + 1 && along < 2) b.fill(x, INNER_HEIGHT + 1, z, x, INNER_HEIGHT + 2, z, stone);
        }
        int even = 30 + random.nextInt(9), odd = 30 + random.nextInt(9);
        for (int k = 0; k < 8; k++) {
            int high = k % 2 == 0 ? even : odd;
            double angle = (k + 0.5) * Math.PI / 4, far = 43 / Math.cos(Math.PI / 8);
            int x = (int) Math.round(Math.sin(angle) * far), z = (int) Math.round(Math.cos(angle) * far);
            b.disc(x, z, 5, 0, high, stone);
            city.crown(x, z, 5, high, inner, false);
            for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
                double wall = Blueprint.octagon(x + dx, z + dz);
                if (wall >= INNER + 1 && wall < INNER_END - 1) b.fill(x + dx, INNER_HEIGHT + 1, z + dz, x + dx, INNER_HEIGHT + 4, z + dz, Blueprint.AIR);
            }
        }
        // Two flights inside lead to the top.
        for (int side : new int[] {-1, 1}) for (int k = 0; k < INNER_HEIGHT; k++) for (int wide = 0; wide < 2; wide++) {
            int x = side * (INNER - 1 - wide), z = 13 - k;
            b.put(x, k + 1, z, Blueprint.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH));
            if (k > 0) b.fill(x, 1, z, x, k, z, stone);
            if (k == INNER_HEIGHT - 1) b.fill(x, 1, z - 3, x, INNER_HEIGHT, z - 1, stone);
        }
        // The inner gate, under a smaller skull.
        b.fill(-7, 0, 38, 7, 30, 46, stone);
        b.fill(-6, INNER_HEIGHT + 1, 41, 6, INNER_HEIGHT + 3, 43, Blueprint.AIR);
        b.fill(-8, INNER_HEIGHT + 1, 41, 8, INNER_HEIGHT + 3, 43, Blueprint.AIR);
        works.skullGate(0, 1, 47, 8, 3, 7);
        b.fill(-3, 1, 36, 3, 7, 53, Blueprint.AIR);
        for (int side : new int[] {-1, 1}) {
            b.flag(side * 9, 13, 47, Direction.SOUTH, Faction.ORC);
            b.fill(side * 9, 0, 45, side * 9, 15, 46, stone);
            b.post(side * 2, 1, 50, Faction.ORC, Role.GUARD, 12);
            b.post(side * 5, 1, 33, Faction.TROLL, Role.GUARD, 14);
            b.post(side * 20, INNER_HEIGHT + 1, 42, Faction.DARK_ELF, Role.ARCHER, 10);
            b.post(side * 42, INNER_HEIGHT + 1, 5, Faction.ORC, Role.ARCHER, 10);
            b.post(side * 12, INNER_HEIGHT + 1, -42, Faction.GOBLIN, Role.ARCHER, 10);
        }
    }

    // ---- the black keep

    private void keep() {
        int k = KEEP;
        b.fill(-k, 0, -k, k, ROOF, k, stone);
        // A foot that grows out of the ground, and bands that mark the floors.
        for (int out = 1; out <= 3; out++) b.walls(-k - out, 0, -k - out, k + out, 7 - out * 2, k + out, stone);
        for (int y : new int[] {HALL, BARRACKS, SANCTUM, ROOF}) b.walls(-k - 1, y, -k - 1, k + 1, y, k + 1, trim);
        for (int at = -12; at <= 12; at += 8) for (int side : new int[] {-k - 1, k + 1}) {
            b.fill(at, 0, side, at, ROOF - 2, side, Blueprint.of(Buildings.log(Blocks.POLISHED_BASALT, Direction.Axis.Y)));
            b.fill(side, 0, at, side, ROOF - 2, at, Blueprint.of(Buildings.log(Blocks.POLISHED_BASALT, Direction.Axis.Y)));
        }
        int in = k - 3;
        b.fill(-in, 1, -in, in, HALL - 1, in, Blueprint.AIR);
        b.fill(-in, HALL + 1, -in, in, BARRACKS - 1, in, Blueprint.AIR);
        b.fill(-in, BARRACKS + 1, -in, in, SANCTUM - 1, in, Blueprint.AIR);
        b.fill(-in, SANCTUM + 1, -in, in, ROOF - 1, in, Blueprint.AIR);
        // Tall windows that burn from inside.
        for (int at : new int[] {-9, -8, -7, 0, 7, 8, 9}) for (int side : new int[] {-1, 1}) for (int[] rows : new int[][] {{6, 12}, {HALL + 3, HALL + 6}, {BARRACKS + 3, BARRACKS + 6}, {SANCTUM + 3, SANCTUM + 8}}) {
            for (int y = rows[0]; y <= rows[1]; y++) for (int deep = k - 2; deep <= k; deep++) {
                var glass = deep == k - 1 ? city.glass : Blocks.AIR;
                b.put(at, y, side * deep, glass);
                b.put(side * deep, y, at, glass);
            }
        }
        int tall = random.nextInt(12), low = random.nextInt(12);
        for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) keepTower(x * (k + 1), z * (k + 1), x == z, ROOF + 10 + (x == z ? tall : low));
        crown();
        int first = random.nextInt(7), second = random.nextInt(7);
        hall(in);
        barracks(in);
        sanctum(in);
        chambers(in);
        for (int side : new int[] {-1, 1}) {
            city.ornament(side * 30, 12, first);
            city.ornament(side * 30, -14, second);
            works.brazier(side * 7, 1, 30, false);
            works.brazier(side * 28, 1, 24, false);
            works.bones(side * 31, 0, 2);
            b.post(side * 10, 1, 28, Faction.ORC, Role.GUARD, 16);
            b.post(side * 28, 1, 5, Faction.DARK_ELF, Role.GUARD, 18);
            b.post(side * 14, 1, -31, Faction.GOBLIN, Role.SOLDIER, 18);
            b.post(side * 17, 1, -31, Faction.GOBLIN, Role.SOLDIER, 18);
        }
    }

    /** The stairs of the keep go up in two of its corner towers; the others are for show and for archers. */
    private void keepTower(int cx, int cz, boolean stairs, int height) {
        int radius = 6;
        b.disc(cx, cz, radius, 0, height, stone);
        b.tube(cx, cz, radius + 1, 1.2, 0, 5, stone);
        for (int y : new int[] {HALL, BARRACKS, SANCTUM, ROOF}) b.tube(cx, cz, radius + 1, 1.2, y, y, trim);
        city.crown(cx, cz, radius, height, stairs ? keepStairs : keepOthers, false);
        if (!stairs) return;
        b.disc(cx, cz, 4, 1, ROOF + 6, Blueprint.AIR);
        b.disc(cx, cz, 1, 0, ROOF + 6, stone);
        b.disc(cx, cz, 4, 0, 0, Blueprint.of(Blocks.POLISHED_DEEPSLATE));
        // The treads are two wide: a square inside another would leave no wall, so the rest of the ring is floor at each storey.
        int sx = -Integer.signum(cx), sz = -Integer.signum(cz);
        for (int y : new int[] {0, HALL, BARRACKS, SANCTUM, ROOF}) {
            if (y > 0) b.disc(cx, cz, 4, y, y, Blueprint.of(Blocks.POLISHED_DEEPSLATE));
        }
        b.helix(cx, cz, 3, 0, ROOF, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        for (int y : new int[] {0, HALL, BARRACKS, SANCTUM, ROOF}) {
            // A passage from the stairs to the corner of each floor.
            for (int k = 2; k <= 7; k++) for (int wide = -1; wide <= 1; wide++) for (int h = 1; h <= 3; h++) {
                int x = cx + sx * k + sx * wide, z = cz + sz * k - sz * wide;
                if (Math.max(Math.abs(x), Math.abs(z)) >= KEEP - 3 && Math.max(Math.abs(x - cx), Math.abs(z - cz)) > 3) {
                    b.put(x, y + h, z, Blocks.AIR);
                    b.put(x + sx, y + h, z, Blocks.AIR);
                    if (y > 0) {
                        b.put(x, y, z, Blocks.POLISHED_DEEPSLATE);
                        b.put(x + sx, y, z, Blocks.POLISHED_DEEPSLATE);
                    }
                }
            }
        }
        for (int y = 5; y < ROOF; y += 7) b.put(cx + 1, y, cz - 2, Blocks.SHROOMLIGHT);
    }

    /** Over the roof, a narrower tower with something on top that can be seen from afar. */
    private void crown() {
        int k = KEEP;
        for (int at = -k - 1; at <= k + 1; at++) for (int side : new int[] {-k - 1, k + 1}) if (Math.floorMod(at, 4) < 2) {
            b.fill(at, ROOF + 1, side, at, ROOF + 3, side, stone);
            b.fill(side, ROOF + 1, at, side, ROOF + 3, at, stone);
        }
        int high = 24 + random.nextInt(11);
        for (int y = ROOF + 1; y <= ROOF + high; y++) {
            double half = 11 - (y - ROOF) * 0.16;
            int r = (int) Math.round(half);
            b.fill(-r, y, -r, r, y, r, stone);
        }
        for (int side : new int[] {-1, 1}) {
            for (int y = ROOF + 5; y <= ROOF + high - 6; y++) for (int at : new int[] {-3, 0, 3}) {
                int r = (int) Math.round(11 - (y - ROOF) * 0.16);
                b.put(at, y, side * r, y % 6 == 0 ? Blocks.POLISHED_BLACKSTONE : city.glass);
                b.put(at, y, side * (r - 1), Blocks.SHROOMLIGHT);
                b.put(side * r, y, at, y % 6 == 0 ? Blocks.POLISHED_BLACKSTONE : city.glass);
                b.put(side * (r - 1), y, at, Blocks.SHROOMLIGHT);
            }
        }
        int top = ROOF + high;
        b.fill(-8, top, -8, 8, top + 1, 8, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        switch (random.nextInt(4)) {
            case 0 -> eye(top);
            case 1 -> flame(top);
            case 2 -> {
                b.ball(0, top + 12, -2, 8.2, works.bone);
                b.disc(0, -1, 6, top + 2, top + 9, works.bone);
                works.skullGate(0, top + 2, 4, 9, 0, 0);
            }
            default -> spires(top);
        }
        for (int side : new int[] {-1, 1}) {
            b.post(side * 15, ROOF + 1, 15, Faction.DARK_ELF, Role.ARCHER, 8);
            b.post(side * 15, ROOF + 1, 0, Faction.ORC, Role.ARCHER, 8);
        }
    }

    /** Two horns with an eye of fire between them. */
    private void eye(int top) {
        for (int side : new int[] {-1, 1}) {
            // Two great prongs, bent towards each other at the tip.
            for (double t = 0; t <= 1; t += 0.01) {
                double out = 6 + Math.sin(t * Math.PI) * 6 - t * 1.5;
                b.ball(side * out, top + t * 30, 0, 2.6 * (1 - t) + 0.4, Blueprint.of(Blocks.BLACKSTONE));
            }
            b.horn(side * 6, top, 6, side * 0.6, 0.8, 11, 1.2, Blueprint.of(Blocks.BLACKSTONE));
            b.horn(side * 6, top, -6, side * 0.6, -0.8, 11, 1.2, Blueprint.of(Blocks.BLACKSTONE));
        }
        for (int x = -7; x <= 7; x++) for (int y = -5; y <= 5; y++) for (int z = -2; z <= 2; z++) {
            double lid = Math.abs(x) / 7.0 + Math.pow(Math.abs(y) / 4.6, 1.4) + Math.abs(z) * 0.14;
            if (lid > 1) continue;
            boolean pupil = Math.abs(x) <= (y == 0 ? 1 : 0) || Math.abs(x) <= 1 && Math.abs(y) <= 2;
            b.put(x, top + 13 + y, z, pupil ? Blocks.BLACK_CONCRETE : lid < 0.55 ? Blocks.SHROOMLIGHT : lid < 0.8 ? Blocks.ORANGE_STAINED_GLASS : Blocks.RED_STAINED_GLASS);
        }
    }

    /** A claw that holds a fire as tall as a house. */
    private void flame(int top) {
        for (int k = 0; k < 6; k++) {
            double angle = k * Math.PI / 3;
            b.horn(Math.sin(angle) * 6, top + 1, Math.cos(angle) * 6, Math.sin(angle), Math.cos(angle), 17, 1.5, Blueprint.of(Blocks.BLACKSTONE));
        }
        for (int y = 0; y <= 20; y++) {
            double t = y / 20.0, r = 4.6 * Math.pow(Math.sin(Math.PI * Math.min(1, 0.22 + t * 0.78)), 0.8), x = Math.sin(y * 0.6) * t * 1.6, z = Math.cos(y * 0.5) * t * 1.6;
            b.disc((int) Math.round(x), (int) Math.round(z), r, top + 2 + y, top + 2 + y, (bx, by, bz) -> {
                double far = Math.hypot(bx - x, bz - z);
                return (far < r - 1.6 ? Blocks.SHROOMLIGHT : b.noise(bx, by, bz) < 0.45 + t * 0.4 ? Blocks.RED_STAINED_GLASS : Blocks.ORANGE_STAINED_GLASS).defaultBlockState();
            });
        }
    }

    /** A needle among four smaller ones. */
    private void spires(int top) {
        b.disc(0, 0, 5, top + 2, top + 12, stone);
        for (int y = top + 4; y <= top + 9; y++) for (var way : Direction.Plane.HORIZONTAL) for (int s = -1; s <= 1; s++) {
            b.put(way.getStepX() * 5 + way.getClockWise().getStepX() * s, y, way.getStepZ() * 5 + way.getClockWise().getStepZ() * s, city.glass);
            b.put(way.getStepX() * 4 + way.getClockWise().getStepX() * s, y, way.getStepZ() * 4 + way.getClockWise().getStepZ() * s, Blocks.SHROOMLIGHT);
        }
        b.tube(0, 0, 6, 1.2, top + 12, top + 13, trim);
        b.cone(0, 0, 5.6, top + 13, 26, city.roof);
        for (int x : new int[] {-6, 6}) for (int z : new int[] {-6, 6}) {
            b.disc(x, z, 2, top + 1, top + 8, stone);
            b.cone(x, z, 2.6, top + 9, 13, city.roof);
        }
    }

    /** The hall of the throne. */
    private void hall(int in) {
        b.fill(-in, 0, -in, in, 0, in, b.mix(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE));
        // The door, with stairs from the court.
        for (int z = KEEP - 3; z <= KEEP + 4; z++) for (int x = -4; x <= 4; x++) b.fill(x, 1, z, x, 10 - Math.abs(x) / 2, z, Blueprint.AIR);
        for (int side : new int[] {-1, 1}) {
            for (int y = 0; y <= 13; y++) b.put(side * 6, y, KEEP + 4, Blueprint.of(Blocks.POLISHED_BASALT));
            b.flag(side * 6, 11, KEEP + 5, Direction.SOUTH, Faction.ORC);
            b.horn(side * 6, 13, KEEP + 4, side, 0, 8, 1.2, works.bone);
        }
        // A carpet between two channels of lava, covered where one has to cross.
        for (int z = -9; z <= in; z++) for (int x = -2; x <= 2; x++) b.put(x, 0, z, Math.abs(x) == 2 ? Blocks.GILDED_BLACKSTONE : Blocks.RED_NETHER_BRICKS);
        for (int side : new int[] {-1, 1}) {
            for (int z = -8; z <= 12; z++) {
                int x = side * 11;
                b.fill(x - 1, -2, z, x + 1, -2, z, Blueprint.of(Blocks.POLISHED_BLACKSTONE));
                b.fill(x - 1, -1, z, x + 1, -1, z, Blueprint.of(Blocks.POLISHED_BLACKSTONE));
                if (z > -8 && z < 12) {
                    b.put(x, -1, z, Blocks.LAVA);
                    b.put(x, 0, z, Blocks.IRON_BARS);
                }
            }
            for (int z = -8; z <= 14; z += 6) {
                int x = side * 7;
                b.fill(x, 1, z, x, HALL - 1, z, Blueprint.of(Buildings.log(Blocks.POLISHED_BASALT, Direction.Axis.Y)));
                for (var way : Direction.Plane.HORIZONTAL) {
                    b.put(x + way.getStepX(), 1, z + way.getStepZ(), Blueprint.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, way.getOpposite()));
                    b.put(x + way.getStepX(), HALL - 1, z + way.getStepZ(), Blueprint.hanging(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, way.getOpposite()));
                }
                b.flag(x - side, 9, z, side > 0 ? Direction.WEST : Direction.EAST, Faction.ORC);
            }
        }
        for (int z = -4; z <= 12; z += 8) {
            for (int y = HALL - 1; y >= HALL - 4; y--) b.put(0, y, z, Buildings.chain(Direction.Axis.Y));
            b.fill(-1, HALL - 5, z, 1, HALL - 5, z, Blueprint.of(Blocks.POLISHED_BLACKSTONE_SLAB));
            b.fill(0, HALL - 5, z - 1, 0, HALL - 5, z + 1, Blueprint.of(Blocks.SHROOMLIGHT));
            b.put(-1, HALL - 6, z, Buildings.lantern(false, true));
            b.put(1, HALL - 6, z, Buildings.lantern(false, true));
        }
        // Three steps up, the throne of bones and gold.
        for (int s = 0; s < 3; s++) {
            b.fill(-7 + s, 1 + s, -in, 7 - s, 1 + s, -10 - s, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
            for (int x = -7 + s; x <= 7 - s; x++) b.put(x, 1 + s, -10 - s, Blueprint.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH));
        }
        b.fill(-2, 4, -16, 2, 4, -15, Blueprint.of(Blocks.GILDED_BLACKSTONE));
        b.fill(-2, 5, -16, 2, 9, -16, works.bone);
        b.fill(-2, 5, -15, -2, 5, -15, works.bone);
        b.fill(2, 5, -15, 2, 5, -15, works.bone);
        b.put(0, 10, -16, Blocks.GOLD_BLOCK);
        for (int side : new int[] {-1, 1}) {
            b.horn(side * 2, 8, -16, side, 0, 6, 0.8, works.bone);
            b.put(side, 10, -16, Blocks.WITHER_SKELETON_SKULL);
            b.flag(side * 5, 9, -in, Direction.SOUTH, Faction.ORC);
            works.brazier(side * 5, 4, -14, false);
            for (int z = -6; z <= 14; z += 10) works.brazier(side * 16, 1, z, false);
            b.chest(side * 15, 1, 3, side > 0 ? Direction.WEST : Direction.EAST, "barracks");
            b.post(side * 4, 1, -6, Faction.TROLL, Role.GUARD, 16);
            b.post(side * 4, 1, 4, side > 0 ? Faction.ORC : Faction.DARK_ELF, Role.GUARD, 16);
            b.post(side * 4, 1, 12, Faction.ORC, Role.GUARD, 16);
        }
        b.post(0, 4, -13, Faction.DEMON, Role.WARLORD, 20);
    }

    /** Lamps that hang from the ceiling at {@code y}, one over each quarter of a floor. */
    private void lamps(int y, int out, int drop) {
        for (int x : new int[] {-out, out}) for (int z : new int[] {-out, out}) {
            for (int k = 1; k < drop; k++) b.put(x, y - k, z, Buildings.chain(Direction.Axis.Y));
            b.put(x, y - drop, z, Blocks.SHROOMLIGHT);
            for (var way : Direction.Plane.HORIZONTAL) b.put(x + way.getStepX(), y - drop, z + way.getStepZ(), Blueprint.hanging(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, way.getOpposite()));
            b.put(x, y - drop - 1, z, Buildings.lantern(false, true));
        }
    }

    private void barracks(int in) {
        b.fill(-in, HALL, -in, in, HALL, in, b.mix(Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_PLANKS));
        int y = HALL + 1;
        for (int side : new int[] {-1, 1}) for (int z = -10; z <= 10; z += 4) {
            // Bunks along the walls.
            for (int level = 0; level < 2; level++) {
                b.fill(side * in, y + level * 3, z, side * (in - 2), y + level * 3, z + 1, Blueprint.of(Blocks.DARK_OAK_SLAB));
                b.fill(side * (in - 1), y + 1 + level * 3, z, side * (in - 2), y + 1 + level * 3, z + 1, Blueprint.of(Blocks.RED_CARPET));
            }
            b.fill(side * (in - 2), y, z + 2, side * (in - 2), y + 4, z + 2, Blueprint.of(Blocks.DARK_OAK_FENCE));
        }
        for (int z = -8; z <= 8; z++) for (int x : new int[] {-1, 0, 1}) if (Math.abs(z) % 8 != 4) b.put(x, y, z, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, x == 0 ? Direction.NORTH : x > 0 ? Direction.EAST : Direction.WEST));
        for (int z = -8; z <= 8; z++) b.put(0, y, z, Blocks.DARK_OAK_PLANKS);
        for (int z = -8; z <= 8; z += 4) b.put(0, y + 1, z, Buildings.lantern(false, false));
        for (int side : new int[] {-1, 1}) {
            b.chest(side * 6, y, -in, Direction.SOUTH, "armory");
            b.chest(side * 8, y, -in, Direction.SOUTH, "smithy");
            b.chest(side * 6, y, in, Direction.NORTH, "barracks");
            b.barrel(side * 8, y, in, "pantry");
            b.post(side * 5, y, -5, Faction.ORC, Role.SOLDIER, 14);
            b.post(side * 5, y, 5, Faction.GOBLIN, Role.SOLDIER, 14);
            b.post(side * 7, y, 0, Faction.ORC, Role.GUARD, 14);
        }
        lamps(BARRACKS, 7, 2);
        b.put(-2, y, -in, Blocks.SMITHING_TABLE);
        b.put(2, y, -in, Blueprint.of(Buildings.facing(Blocks.ANVIL, Direction.SOUTH)));
    }

    private void sanctum(int in) {
        b.fill(-in, BARRACKS, -in, in, BARRACKS, in, b.mix(Blocks.POLISHED_BLACKSTONE, Blocks.DEEPSLATE_TILES));
        int y = BARRACKS + 1;
        for (int side : new int[] {-1, 1}) for (int z = -10; z <= 10; z += 5) {
            b.fill(side * 9, y, z, side * 13, y + 4, z, Blueprint.of(Blocks.BOOKSHELF));
            b.put(side * 9, y + 5, z, Blocks.PURPLE_CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true));
        }
        b.disc(0, 0, 5, y - 1, y - 1, Blueprint.of(Blocks.CRYING_OBSIDIAN));
        b.disc(0, 0, 4, y - 1, y - 1, Blueprint.of(Blocks.POLISHED_BLACKSTONE));
        b.disc(0, 0, 1, y, y, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.put(0, y + 1, 0, Blocks.SOUL_CAMPFIRE);
        b.put(-4, y, -in, Blocks.ENCHANTING_TABLE);
        b.put(4, y, -in, Blocks.BREWING_STAND);
        for (int side : new int[] {-1, 1}) {
            b.chest(side * 2, y, -in, Direction.SOUTH, "shaman");
            b.post(side * 5, y, -3, Faction.DARK_ELF, Role.SHAMAN, 14);
            b.post(side * 5, y, 5, Faction.DARK_ELF, Role.GUARD, 14);
        }
        lamps(SANCTUM, 6, 2);
        b.post(0, y, -8, Faction.ORC, Role.SHAMAN, 14);
        b.chest(0, y, in, Direction.NORTH, "dark_elf_treasure");
    }

    /** Where the lord sleeps and keeps what he wants at hand. */
    private void chambers(int in) {
        b.fill(-in, SANCTUM, -in, in, SANCTUM, in, b.mix(Blocks.DARK_OAK_PLANKS, Blocks.POLISHED_BLACKSTONE));
        int y = SANCTUM + 1;
        b.fill(-8, SANCTUM, -8, 8, SANCTUM, 8, b.mix(Blocks.RED_WOOL, Blocks.RED_WOOL, Blocks.BLACK_WOOL));
        for (int x : new int[] {-9, 9}) for (int z : new int[] {-9, 9}) {
            b.fill(x, y, z, x, ROOF - 1, z, Blueprint.of(Buildings.log(Blocks.POLISHED_BASALT, Direction.Axis.Y)));
            b.put(x, y + 5, z + 1, Buildings.lantern(false, false));
            b.put(x, y + 4, z + 1, Blueprint.hanging(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH));
        }
        b.fill(-3, y, -in, 3, y, -in + 4, Blueprint.of(Blocks.DARK_OAK_PLANKS));
        b.fill(-3, y + 1, -in, 3, y + 1, -in + 3, Blueprint.of(Blocks.RED_WOOL));
        b.fill(-3, y + 1, -in, 3, y + 3, -in, works.bone);
        for (int side : new int[] {-1, 1}) {
            b.horn(side * 3, y + 3, -in + 1, side, 0, 5, 0.7, works.bone);
            b.chest(side * 5, y, -in, Direction.SOUTH, "orc_treasure");
            b.chest(side * in, y, 0, side > 0 ? Direction.WEST : Direction.EAST, side > 0 ? "troll_treasure" : "goblin_treasure");
            b.flag(side * 7, y + 5, -in, Direction.SOUTH, Faction.ORC);
            b.post(side * 5, y, 3, Faction.TROLL, Role.GUARD, 14);
            b.post(side * 6, y, -8, Faction.ORC, Role.GUARD, 14);
        }
        lamps(ROOF, 5, 4);
        b.post(0, y, -4, Faction.DARK_ELF, Role.GUARD, 14);
    }

    // ---- what is under it

    /** A flight behind the throne leads down to the cells and, past them, to the vault. */
    private void vault() {
        int floor = VAULT, in = KEEP - 3;
        // The cells: a long corridor under the hall. The rock around is drawn too, so that no cave opens into it.
        b.fill(-15, floor - 1, -18, 15, floor + 7, 18, stone);
        b.fill(-13, floor + 1, -3, 13, floor + 5, 3, Blueprint.AIR);
        for (int x = -12; x <= 12; x += 6) for (int side : new int[] {-1, 1}) {
            b.fill(x - 2, floor + 1, side * 5, x + 2, floor + 4, side * 9, Blueprint.AIR);
            b.fill(x - 2, floor + 1, side * 4, x + 2, floor + 4, side * 4, Blueprint.of(Blocks.IRON_BARS));
            if ((x + 12) / 6 % 2 == 0) b.fill(x, floor + 1, side * 4, x, floor + 2, side * 4, Blueprint.AIR);
            b.put(x - 1, floor + 1, side * 8, Blocks.SKELETON_SKULL);
            b.put(x + 1, floor + 1, side * 8, Buildings.log(Blocks.BONE_BLOCK, Direction.Axis.X));
            b.put(x + 2, floor + 4, side * 9, Blocks.COBWEB);
        }
        for (int x = -9; x <= 9; x += 6) b.put(x, floor + 5, 0, Buildings.lantern(true, true));
        // The vault, to the south, behind a door of iron bars with trolls before it.
        b.fill(-9, floor + 1, 11, 9, floor + 6, 17, Blueprint.AIR);
        b.fill(-9, floor, 11, 9, floor, 17, b.mix(Blocks.GILDED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.fill(-1, floor + 1, 4, 1, floor + 4, 11, Blueprint.AIR);
        for (int x = -8; x <= 8; x += 4) b.chest(x, floor + 1, 17, Direction.NORTH, "vault");
        for (int side : new int[] {-1, 1}) {
            b.put(side * 6, floor + 1, 17, Blocks.GOLD_BLOCK);
            b.put(side * 2, floor + 1, 17, Blocks.GOLD_BLOCK);
            b.put(side * 2, floor + 2, 17, Blocks.GOLD_BLOCK);
            b.fill(side * 9, floor + 1, 12, side * 9, floor + 6, 12, trim);
            b.put(side * 8, floor + 1, 12, Blocks.RAW_GOLD_BLOCK);
            b.put(side * 8, floor + 1, 13, Blocks.EMERALD_BLOCK);
            b.put(side * 5, floor + 6, 14, Buildings.lantern(false, true));
            b.put(side * 5, floor + 6, 16, Buildings.lantern(false, true));
            b.put(side * 2, floor + 6, 15, Buildings.lantern(false, true));
            for (int x = 6; x <= 12; x += 6) b.put(side * x, floor + 5, 0, Buildings.lantern(false, true));
            b.post(side * 4, floor + 1, 14, Faction.TROLL, Role.GUARD, 12);
            b.post(side * 8, floor + 1, 0, Faction.ORC, Role.GUARD, 14);
            b.post(side * 4, floor + 1, 1, Faction.GOBLIN, Role.SOLDIER, 14);
        }
        // The flight, along the back wall of the hall, hidden by the throne.
        for (int k = 0; k < -floor; k++) {
            int x = 9 - k;
            for (int z = -in; z <= -in + 1; z++) {
                for (int h = 1; h <= 4; h++) if (-k + h <= 3) b.put(x, -k + h, z, Blocks.AIR);
                b.put(x, -k, z, Blueprint.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.EAST));
                b.put(x, -k - 1, z, stone);
            }
            for (int h = -1; h <= 4; h++) for (int z : new int[] {-in - 1, -in + 2}) if (-k + h < 0) b.put(x, -k + h, z, stone);
        }
        b.fill(-8, floor, -in - 1, -3, floor, -in + 2, stone);
        b.fill(-6, floor + 1, -in, -4, floor + 4, -in + 1, Blueprint.AIR);
        b.fill(-6, floor + 1, -in, -5, floor + 4, -4, Blueprint.AIR);
        b.fill(-6, floor + 1, -4, -5, floor + 4, -4, Blueprint.AIR);
        b.put(-6, floor + 4, -12, Buildings.lantern(true, true));
    }
}
