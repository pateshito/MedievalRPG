package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import rpg.medievalrpg.village.ProceduralRooms.Building;
import rpg.medievalrpg.village.ProceduralRooms.Room;
import rpg.medievalrpg.village.StarterVillagePlan.Role;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * The capital: a round fortress {@value #WALL} blocks from its centre to its walls. A moat and a wall with turrets and
 * four gatehouses hold eight districts, one for each race but all in the one style of the city; an inner wall holds the citadel, on higher ground, and in
 * the middle of it stands the tower. It is far too big for one tick, so it is built as a list of small jobs, run a few
 * milliseconds at a time by {@link Capital}. Running the jobs again over a half-built city gives the same city.
 */
final class CapitalLayout {
    /** Outer face of the outer wall, edge of the levelled ground, and how far the slopes back to the terrain reach. */
    static final int WALL = 125, LEVEL = 137, REACH = 172;
    /** Nobody but the guards, and those with the king's pass, comes closer to the tower than this. */
    static final double TOWER_ZONE = 17.4;
    static final int TOWER_TOP = 160;
    private static final int SIZE = REACH * 2 + 1;
    private static final int WALL_IN = 120, WALL_HIGH = 16, CITADEL = 50, CITADEL_IN = 46, CITADEL_RISE = 6, INNER_HIGH = 26;
    private static final int GARRISON = 23;

    /**
     * Districts clockwise from the south-east; every culture has one but the gnomes, who share that of the dwarves: both
     * are under a block tall and live by the forge.
     */
    private static final Culture.Habitat[] DISTRICTS = {Culture.Habitat.TOWNS, Culture.Habitat.GROVE, Culture.Habitat.LODGE,
            Culture.Habitat.WARREN, Culture.Habitat.CAMP, Culture.Habitat.PEAK, Culture.Habitat.HOLD, Culture.Habitat.CAVERN};

    private static final Block[] STONE = {Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.ANDESITE, Blocks.STONE};
    private static final Block[] KEEP = {Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.ANDESITE};
    private static final Block[] DARK = {Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_BRICKS};
    private static final Block[] ROOF = {Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_OXIDIZED_CUT_COPPER,
            Blocks.WAXED_WEATHERED_CUT_COPPER};
    private static final Block[] PAVING = {Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.ANDESITE, Blocks.CRACKED_STONE_BRICKS};
    private static final Block[] LANE = {Blocks.COBBLESTONE, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.STONE_BRICKS};
    /** Upper storeys are lighter than the stone below them. */
    private static final Block[][] PLASTER = {{Blocks.CALCITE, Blocks.CALCITE, Blocks.WHITE_TERRACOTTA}, {Blocks.CALCITE, Blocks.POLISHED_DIORITE, Blocks.CALCITE}, STONE};
    private static final Block[][] RUGS = {{Blocks.CYAN_CARPET, Blocks.GRAY_CARPET}, {Blocks.GRAY_CARPET, Blocks.YELLOW_CARPET}, {Blocks.LIGHT_GRAY_CARPET, Blocks.CYAN_CARPET}};
    private static final CavernLook CITY = new CavernLook(STONE, STONE, new Block[]{Blocks.GRASS_BLOCK}, PAVING, Blocks.POLISHED_ANDESITE,
            Blocks.CHISELED_STONE_BRICKS, Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICK_WALL,
            Blocks.STONE_BRICKS, Blocks.OCHRE_FROGLIGHT, Blocks.LANTERN, true);

    /** A building and who lives in it; {@code race} is null for a house that stands empty. */
    record Lot(Building building, ResourceLocation race) {}

    /** Where a guard of the garrison stands and never leaves. */
    record Sentry(BlockPos post, ResourceLocation race) {}

    private record Plot(int district, Role role, Room room, RaceHouses.Design design, boolean upper, int[] field, boolean lived) {}

    private final ServerLevel level;
    private final int cx, cz;
    final int y0;
    private final RandomSource random;
    private final GroundMap ground;
    /** For every column: what people stand on, and whether something is built or planned there. */
    private final int[] feet = new int[SIZE * SIZE];
    private final boolean[] busy = new boolean[SIZE * SIZE];
    private final List<Plot> plots = new ArrayList<>();
    final List<Lot> lots = new ArrayList<>();
    final List<Sentry> sentries = new ArrayList<>();
    private final ArrayDeque<Runnable> jobs = new ArrayDeque<>();

    CapitalLayout(ServerLevel level, int cx, int cz, int y0) {
        this.level = level;
        this.cx = cx;
        this.cz = cz;
        this.y0 = y0;
        this.random = RandomSource.create(level.getSeed() ^ 0x43415049L);
        this.ground = new GroundMap(level);
        // Rows and chunks are small enough to take a millisecond or two each.
        for (int row = 0; row < SIZE; row += 8) {
            int from = row;
            jobs.add(() -> survey(from, Math.min(SIZE, from + 8)));
        }
        jobs.add(this::planStreets);
        for (int k = 0; k < DISTRICTS.length; k++) {
            int district = k;
            jobs.add(() -> planDistrict(district));
        }
        for (int x = -REACH; x <= REACH; x += 8) {
            for (int z = -REACH; z <= REACH; z += 8) {
                int fromX = x, fromZ = z;
                jobs.add(() -> columns(fromX, fromZ));
            }
        }
        walls();
        tower();
        citadel();
        jobs.add(() -> {
            // Planned by now: one job for each house.
            var houses = new ArrayList<Runnable>();
            for (var plot : plots) houses.add(() -> raise(plot));
            for (int k = houses.size() - 1; k >= 0; k--) jobs.addFirst(houses.get(k));
        });
        for (int k = 0; k < DISTRICTS.length; k++) {
            int district = k;
            jobs.add(() -> square(district));
            jobs.add(() -> dress(district));
        }
        jobs.add(this::avenues);
        jobs.add(this::garrison);
    }

    BlockPos center() {
        return new BlockPos(cx, y0 + CITADEL_RISE, cz);
    }

    /** Where a visitor sent to the capital appears: on the south avenue. */
    BlockPos spawn() {
        return new BlockPos(cx, y0, cz + 100);
    }

    BlockPos gate() {
        return new BlockPos(cx, y0, cz + WALL + 3);
    }

    /** Works for {@code nanos} at most (one job more); true once the city stands. */
    boolean work(long nanos) {
        long until = System.nanoTime() + nanos;
        while (!jobs.isEmpty()) {
            jobs.poll().run();
            ProceduralRooms.settle(level);
            if (System.nanoTime() > until) break;
        }
        return jobs.isEmpty();
    }

    int left() {
        return jobs.size();
    }

    // ---- geometry

    private static int index(int dx, int dz) {
        return Math.abs(dx) > REACH || Math.abs(dz) > REACH ? -1 : (dx + REACH) * SIZE + dz + REACH;
    }

    private static double r(int dx, int dz) {
        return Math.sqrt((double) dx * dx + dz * dz);
    }

    private static int district(int dx, int dz) {
        return Math.floorMod((int) Math.floor(Math.atan2(dz, dx) / (Math.PI / 4)), 8);
    }

    private static int[] squareOf(int district) {
        double angle = (district + 0.5) * Math.PI / 4;
        return new int[]{(int) Math.round(Math.cos(angle) * 86), (int) Math.round(Math.sin(angle) * 86)};
    }

    private static boolean avenue(int dx, int dz, int half) {
        return Math.min(Math.abs(dx), Math.abs(dz)) <= half;
    }

    /** 0: not a street; 1: paved by the city; 2: paved by the district. */
    private static int street(int dx, int dz) {
        double r = r(dx, dz);
        if (r < 21 || avenue(dx, dz, 4)) return 1;
        if (r >= CITADEL && r <= 60 || r >= 113) return 1;
        if (r < CITADEL) return 0;
        if (Math.abs(Math.abs(dx) - Math.abs(dz)) <= 3) return 1;
        if (Math.abs(r - 86) <= 2.4) return 2;
        // A lane down the middle of the district, from the citadel to the wall.
        double middle = (district(dx, dz) + 0.5) * Math.PI / 4;
        if (Math.abs(dx * Math.sin(middle) - dz * Math.cos(middle)) <= 1.3) return 2;
        var square = squareOf(district(dx, dz));
        return Math.hypot(dx - square[0], dz - square[1]) <= 7.4 ? 2 : 0;
    }

    /** The planned height people walk at inside the levelled ground. */
    private int floor(int dx, int dz) {
        double r = r(dx, dz);
        if (r < 17.6) return y0 + CITADEL_RISE + 3;
        if (r < 18.6) return y0 + CITADEL_RISE + 2;
        if (r < 19.6) return y0 + CITADEL_RISE + 1;
        if (r <= CITADEL) return y0 + CITADEL_RISE;
        // The great stairs up to the four gates of the citadel.
        int along = Math.max(Math.abs(dx), Math.abs(dz));
        if (avenue(dx, dz, 4) && along < CITADEL + 7) return y0 + Math.clamp(CITADEL + 7 - along, 0, CITADEL_RISE);
        return y0;
    }

    private BlockPos at(int dx, int y, int dz) {
        return new BlockPos(cx + dx, y, cz + dz);
    }

    /** {@code along} blocks from the centre towards {@code d}, {@code across} to its right. */
    private BlockPos at(Direction d, int along, int across, int y) {
        var right = d.getClockWise();
        return at(d.getStepX() * along + right.getStepX() * across, y, d.getStepZ() * along + right.getStepZ() * across);
    }

    private void set(BlockPos pos, Block block) {
        ProceduralRooms.set(level, pos, block.defaultBlockState());
    }

    private void set(BlockPos pos, BlockState state) {
        ProceduralRooms.set(level, pos, state);
    }

    private Block mix(Block[] blocks) {
        return blocks[random.nextInt(blocks.length)];
    }

    private static BlockState stairs(Block block, Direction up) {
        return block.defaultBlockState().setValue(StairBlock.FACING, up);
    }

    private BlockState lantern(boolean hanging) {
        return hanging ? RaceHouses.hangingLantern(Blocks.LANTERN) : Blocks.LANTERN.defaultBlockState();
    }

    private static BlockState banner() {
        return Blocks.CYAN_WALL_BANNER.defaultBlockState();
    }

    /** Everybody lives in houses of the capital; only orcs, beastfolk and giants need higher ones. */
    private static VillageStyle styleFor(Culture.Habitat habitat) {
        var stature = VillageStyle.Stature.of(habitat);
        return VillageStyle.capital(stature == VillageStyle.Stature.SMALL ? VillageStyle.Stature.NORMAL : stature);
    }

    private void wallBanner(BlockPos pos, Direction facing, Culture.Habitat habitat) {
        set(pos, RaceHouses.banner(habitat, random).setValue(HorizontalDirectionalBlock.FACING, facing));
    }

    // ---- the ground

    private void survey(int from, int to) {
        for (int row = from; row < to; row++) {
            for (int col = 0; col < SIZE; col++) {
                int dx = row - REACH, dz = col - REACH, i = row * SIZE + col;
                double r = r(dx, dz);
                if (r <= LEVEL) {
                    feet[i] = floor(dx, dz);
                    continue;
                }
                int natural = natural(dx, dz);
                if (natural == GroundMap.WET) {
                    feet[i] = GroundMap.WET;
                    continue;
                }
                int far = (int) (r - LEVEL);
                feet[i] = Math.clamp(natural, y0 - far, y0 + far);
            }
        }
    }

    /** Outside the levelled ground the roads keep one height across. */
    private int natural(int dx, int dz) {
        if (avenue(dx, dz, 4)) {
            if (Math.abs(dx) < Math.abs(dz)) dx = 0;
            else dz = 0;
        }
        return ground.bed(cx + dx, cz + dz);
    }

    private void columns(int fromX, int fromZ) {
        for (int dx = fromX; dx < fromX + 8; dx++) {
            for (int dz = fromZ; dz < fromZ + 8; dz++) {
                double r = r(dx, dz);
                if (r > REACH) continue;
                int i = index(dx, dz);
                if (i < 0 || feet[i] == GroundMap.WET) continue;
                if (r > LEVEL) slope(dx, dz, feet[i], r);
                else column(dx, dz, feet[i], r);
            }
        }
    }

    private void slope(int dx, int dz, int f, double r) {
        int x = cx + dx, z = cz + dz;
        int bed = ground.bed(x, z);
        if (bed == GroundMap.WET) return;
        boolean road = avenue(dx, dz, 4);
        if (f == bed && !road) return;
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        if (f <= level.getSeaLevel() && top > bed && !level.getFluidState(new BlockPos(x, bed, z)).isEmpty() && !road) return;
        var skin = level.getBlockState(new BlockPos(x, bed - 1, z));
        for (int y = f; y < top; y++) clear(x, y, z);
        for (int y = Math.min(bed - 1, f - 1); y < f; y++) set(new BlockPos(x, y, z), y < f - 4 ? Blocks.STONE.defaultBlockState()
                : y < f - 1 ? Blocks.DIRT.defaultBlockState() : road ? mix(PAVING).defaultBlockState() : skin.isSolid() ? skin : Blocks.GRASS_BLOCK.defaultBlockState());
        if (road) step(dx, dz, f);
    }

    /** A stair on the road where the next stretch, in or out, is one higher. */
    private void step(int dx, int dz, int f) {
        var out = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : dz > 0 ? Direction.SOUTH : Direction.NORTH;
        for (var d : new Direction[]{out, out.getOpposite()}) {
            int next = index(dx + d.getStepX(), dz + d.getStepZ());
            if (next >= 0 && feet[next] == f + 1) {
                set(at(dx, f, dz), stairs(Blocks.STONE_BRICK_STAIRS, d));
                return;
            }
        }
    }

    private void clear(int x, int y, int z) {
        var pos = new BlockPos(x, y, z);
        if (!level.getBlockState(pos).isAir()) set(pos, Blocks.AIR);
    }

    private void column(int dx, int dz, int f, double r) {
        int x = cx + dx, z = cz + dz;
        int bed = ground.bed(x, z);
        int top = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), f);
        boolean moat = r > 128 && r < 135;
        for (int y = f; y < top; y++) clear(x, y, z);
        // Solid rock under the city, however deep the valley it fills.
        int from = Math.min(bed == GroundMap.WET ? f - 12 : bed - 1, f - 8);
        for (int y = Math.max(from, level.getMinBuildHeight() + 1); y < f - 1; y++) {
            var pos = new BlockPos(x, y, z);
            boolean soil = y >= f - 3 && street(dx, dz) == 0;
            if (!level.getBlockState(pos).isSolid() || soil) set(pos, soil ? Blocks.DIRT : Blocks.STONE);
        }
        var under = new BlockPos(x, f - 1, z);
        if (moat && !avenue(dx, dz, 5)) {
            for (int y = f - 5; y < f - 1; y++) set(under.atY(y), y == f - 5 ? mix(STONE) : Blocks.WATER);
            clear(x, f - 1, z);
            return;
        }
        if (r > 126 && !avenue(dx, dz, 5)) {
            // The banks of the moat.
            for (int y = f - 6; y < f; y++) set(under.atY(y), r < 129 || r < 136 ? mix(STONE) : Blocks.GRASS_BLOCK);
            return;
        }
        if (moat || r > 126) {
            // The bridge: a deck with a parapet and lamps, over dark arches.
            for (int y = f - 6; y < f - 1; y++) set(under.atY(y), Math.floorMod((int) r, 6) < 3 ? mix(DARK) : Blocks.WATER);
            boolean edge = !avenue(dx, dz, 4);
            set(under, edge ? mix(DARK) : mix(PAVING));
            if (edge) {
                set(under.above(), Blocks.STONE_BRICK_WALL);
                if ((int) r % 4 == 0) {
                    set(under.above(), Blocks.POLISHED_DEEPSLATE);
                    set(under.above(2), lantern(false));
                }
            }
            return;
        }
        if (r >= WALL_IN) {
            wallColumn(dx, dz, r, y0, WALL_HIGH, r > WALL - 1.2, r < WALL_IN + 1);
            return;
        }
        if (r > CITADEL_IN && r <= CITADEL) {
            wallColumn(dx, dz, r, y0, INNER_HIGH, r > CITADEL - 1.2, r < CITADEL_IN + 1);
            return;
        }
        set(under, surface(dx, dz, r));
        // Round steps up to the tower and straight ones up to the gates.
        if (r > 17.6 && r < 20.6) set(under.above(), stairs(Blocks.POLISHED_ANDESITE_STAIRS, CavernPlan.towards(-dx, -dz)));
        else if (f > y0 && r > CITADEL || f == y0 && avenue(dx, dz, 4) && Math.max(Math.abs(dx), Math.abs(dz)) == CITADEL + 7) {
            set(under.above(), stairs(Blocks.STONE_BRICK_STAIRS, CavernPlan.towards(Math.abs(dx) > Math.abs(dz) ? -dx : 0, Math.abs(dx) > Math.abs(dz) ? 0 : -dz)));
        }
    }

    private BlockState surface(int dx, int dz, double r) {
        int street = street(dx, dz);
        if (r < 21) return ((int) r % 5 == 0 ? Blocks.WAXED_OXIDIZED_CUT_COPPER : (int) r % 5 == 3 ? Blocks.POLISHED_DEEPSLATE : Blocks.POLISHED_ANDESITE).defaultBlockState();
        if (street == 1) {
            int in = Math.min(Math.abs(dx), Math.abs(dz));
            if (avenue(dx, dz, 4) && (in == 4 || in == 0)) return (in == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS).defaultBlockState();
            return mix(PAVING).defaultBlockState();
        }
        if (r < CITADEL) {
            // Gardens of the citadel between paved walks.
            boolean walk = Math.abs(r - 24) < 2.2 || Math.abs(r - 43) < 1.6 || avenue(dx, dz, 8);
            return (walk ? mix(PAVING) : Blocks.GRASS_BLOCK).defaultBlockState();
        }
        return (street == 2 ? mix(LANE) : Blocks.GRASS_BLOCK).defaultBlockState();
    }

    /** A column of a ring wall: dark footing, bands, a walk on top between battlements and a parapet. */
    private void wallColumn(int dx, int dz, double r, int from, int high, boolean outer, boolean inner) {
        double arc = Math.atan2(dz, dx) * r;
        for (int y = from - 6; y < from + high; y++) {
            int h = y - from;
            boolean face = outer || inner;
            Block block = h < 3 ? mix(DARK) : h == high - 2 && face ? Blocks.CHISELED_STONE_BRICKS : h % 8 == 7 ? Blocks.POLISHED_ANDESITE : mix(STONE);
            // Pilasters of darker stone every twelve blocks, and a slit between them.
            int along = Math.floorMod((int) Math.floor(arc), 12);
            if (face && along == 0 && h > 2) block = Blocks.POLISHED_DEEPSLATE;
            if (outer && along == 6 && h >= 7 && h <= 9) block = Blocks.IRON_BARS;
            set(at(dx, y, dz), block);
        }
        int walk = from + high;
        if (outer) {
            set(at(dx, walk, dz), mix(STONE));
            set(at(dx, walk + 1, dz), mix(STONE));
            if (Math.floorMod((int) Math.floor(arc), 4) < 2) set(at(dx, walk + 2, dz), Blocks.POLISHED_ANDESITE);
        } else if (inner) {
            set(at(dx, walk, dz), Blocks.STONE_BRICK_WALL);
            if (Math.floorMod((int) Math.floor(arc), 12) == 0) {
                set(at(dx, walk, dz), Blocks.POLISHED_DEEPSLATE);
                set(at(dx, walk + 1, dz), lantern(false));
            }
        }
    }

    // ---- walls, turrets and gates

    private void walls() {
        for (int k = 0; k < 24; k++) {
            if (k % 6 == 0) continue;
            boolean great = k % 6 == 3;
            double angle = k * Math.PI / 12;
            int dx = (int) Math.round(Math.cos(angle) * 122), dz = (int) Math.round(Math.sin(angle) * 122);
            jobs.add(() -> turret(dx, dz, great ? 7 : 5, y0, great ? 34 : 25, great ? 14 : 10, WALL_HIGH, DISTRICTS[district(dx, dz)]));
        }
        for (int k = 0; k < 8; k++) {
            double angle = (k + 0.5) * Math.PI / 4;
            int dx = (int) Math.round(Math.cos(angle) * 48), dz = (int) Math.round(Math.sin(angle) * 48), district = k;
            jobs.add(() -> turret(dx, dz, 5, y0, 36, 12, INNER_HIGH, DISTRICTS[district]));
        }
        for (var d : Direction.Plane.HORIZONTAL) {
            jobs.add(() -> gatehouse(d, WALL_IN - 4, WALL + 2, 12, 4, 10, y0, 24));
            jobs.add(() -> gatehouse(d, CITADEL_IN - 2, CITADEL + 1, 9, 3, 8, y0 + CITADEL_RISE, 26));
            for (int side : new int[]{-1, 1}) {
                var outer = at(d, WALL, side * 11, y0);
                jobs.add(() -> turret(outer.getX() - cx, outer.getZ() - cz, 6, y0, 34, 14, WALL_HIGH, DISTRICTS[random.nextInt(8)]));
                var inner = at(d, CITADEL - 1, side * 9, y0);
                jobs.add(() -> turret(inner.getX() - cx, inner.getZ() - cz, 5, y0, 42, 13, INNER_HIGH, DISTRICTS[random.nextInt(8)]));
            }
        }
    }

    /** A round turret with a ladder inside, doors to the city and to the walk on the wall, and a pointed copper roof. */
    private void turret(int tx, int tz, int radius, int from, int high, int roof, int walk, Culture.Habitat banner) {
        var inward = CavernPlan.towards(-tx, -tz);
        int inside = feet[index(tx + inward.getStepX() * (radius + 1), tz + inward.getStepZ() * (radius + 1))];
        for (int dx = -radius - 1; dx <= radius + 1; dx++) {
            for (int dz = -radius - 1; dz <= radius + 1; dz++) {
                double r = r(dx, dz);
                boolean corbel = r > radius + 0.3;
                if (r > radius + 1.3) continue;
                for (int y = corbel ? from + high - 3 : from - 7; y < from + high; y++) {
                    int h = y - from;
                    var pos = at(tx + dx, y, tz + dz);
                    if (r < radius - 1.6 && h >= 0) {
                        boolean deck = y == inside - 1 || h == walk - 1 || h == high - 1;
                        set(pos, deck || y < inside ? Blocks.SPRUCE_PLANKS : Blocks.AIR);
                        continue;
                    }
                    set(pos, corbel ? Blocks.POLISHED_ANDESITE : h < 3 ? mix(DARK) : h % 8 == 7 ? Blocks.POLISHED_ANDESITE : mix(STONE));
                }
                if (r > radius - 0.4) {
                    set(at(tx + dx, from + high, tz + dz), mix(STONE));
                    if (Math.floorMod(dx + dz, 2) == 0) set(at(tx + dx, from + high + 1, tz + dz), Blocks.POLISHED_ANDESITE);
                }
            }
        }
        // Posts under the roof, so that guards can see out from the top.
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            int p = (int) Math.round((radius - 1.5) * 0.7);
            for (int h = 0; h < 4; h++) set(at(tx + sx * p, from + high + h, tz + sz * p), Blocks.STRIPPED_SPRUCE_LOG);
        }
        cone(tx, tz, from + high + 4, radius + 0.6, roof);
        set(at(tx, from + high + 3, tz), lantern(true));
        for (var d : Direction.Plane.HORIZONTAL) {
            // Lit windows up the shaft.
            for (int h = 10; h < high - 4; h += 8) {
                if (Math.abs(h - walk) < 4) continue;
                set(at(tx + d.getStepX() * radius, from + h, tz + d.getStepZ() * radius), Blocks.YELLOW_STAINED_GLASS);
                set(at(tx + d.getStepX() * radius, from + h + 1, tz + d.getStepZ() * radius), Blocks.YELLOW_STAINED_GLASS);
                set(at(tx + d.getStepX() * (radius - 1), from + h, tz + d.getStepZ() * (radius - 1)), Blocks.OCHRE_FROGLIGHT);
            }
        }
        var ladder = inward.getOpposite();
        int lx = tx + ladder.getStepX() * (radius - 2), lz = tz + ladder.getStepZ() * (radius - 2);
        for (int y = inside; y <= from + high - 1; y++) {
            set(at(lx + ladder.getStepX(), y, lz + ladder.getStepZ()), Blocks.STONE_BRICKS);
            set(at(lx, y, lz), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, inward));
        }
        // In from the city, and out to both sides along the wall.
        opening(tx, tz, inward, radius, inside);
        opening(tx, tz, inward.getClockWise(), radius, from + walk);
        opening(tx, tz, inward.getCounterClockWise(), radius, from + walk);
        if (high - walk > 12) set(at(tx, from + walk + 6, tz), Blocks.AIR);
        set(at(tx, from + walk - 2, tz), lantern(true));
        wallBanner(at(tx + inward.getStepX() * (radius + 1), inside + 5, tz + inward.getStepZ() * (radius + 1)), inward, banner);
        wallBanner(at(tx - inward.getStepX() * (radius + 1), from + high - 5, tz - inward.getStepZ() * (radius + 1)), inward.getOpposite(), banner);
    }

    private void opening(int tx, int tz, Direction d, int radius, int y) {
        for (int k = radius - 2; k <= radius + 1; k++) {
            for (int h = 0; h < 3; h++) {
                var pos = at(tx + d.getStepX() * k, y + h, tz + d.getStepZ() * k);
                if (h < 2 || k < radius + 1) set(pos, Blocks.AIR);
            }
        }
    }

    private void cone(int tx, int tz, int y, double radius, int high) {
        for (int h = 0; h <= high; h++) {
            // A little concave, as steep spires are.
            double t = 1 - (double) h / high, now = (radius + 1) * (0.75 * t + 0.25 * t * t);
            int reach = (int) Math.ceil(now);
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    double r = r(dx, dz);
                    if (r <= now + 0.2 && (r > now - 1.8 || h == 0 && r > radius - 1.5)) set(at(tx + dx, y + h, tz + dz), h == 0 ? Blocks.POLISHED_DEEPSLATE : mix(ROOF));
                }
            }
        }
        for (int h = high; h < high + 3; h++) set(at(tx, y + h, tz), Blocks.POLISHED_DEEPSLATE_WALL);
        set(at(tx, y + high + 3, tz), Blocks.LIGHTNING_ROD);
    }

    /** A gate through a wall: a block of stone with an arched passage and a portcullis drawn up in it. */
    private void gatehouse(Direction d, int near, int far, int half, int way, int arch, int from, int high) {
        for (int along = near; along <= far; along++) {
            for (int across = -half; across <= half; across++) {
                boolean face = along == near || along == far;
                for (int y = y0 - 6; y < from + high; y++) {
                    int h = y - from, side = Math.abs(across);
                    var pos = at(d, along, across, y);
                    boolean open = h >= 0 && side <= way && h < arch - Math.max(0, side - way + 2);
                    if (open) {
                        boolean gate = along == (near + far) / 2 && h >= arch - 4;
                        set(pos, gate ? Blocks.IRON_BARS : Blocks.AIR);
                    } else if (h == -1 && side <= way) {
                        set(pos, side == way ? Blocks.DEEPSLATE_BRICKS : side == 0 ? Blocks.POLISHED_DEEPSLATE : mix(PAVING));
                    } else {
                        boolean frame = face && h >= 0 && side <= way + 1 && h <= arch;
                        set(pos, frame ? Blocks.POLISHED_DEEPSLATE : h < 3 ? mix(DARK) : h % 8 == 7 || h == high - 1 ? Blocks.POLISHED_ANDESITE : mix(STONE));
                    }
                }
                if (face || Math.abs(across) == half) {
                    set(at(d, along, across, from + high), mix(STONE));
                    if (Math.floorMod(along + across, 4) < 2) set(at(d, along, across, from + high + 1), Blocks.POLISHED_ANDESITE);
                }
            }
        }
        for (int along : new int[]{near + 2, far - 2}) set(at(d, along, 0, from + arch - 1), lantern(true));
        // Banners of all the peoples over both mouths, and a row of lit windows.
        for (int k = 0; k < 8; k++) {
            int across = (k < 4 ? k - 4 : k - 3);
            wallBanner(at(d, far + 1, across, from + arch + 4), d, DISTRICTS[k]);
            wallBanner(at(d, near - 1, across, from + arch + 4), d.getOpposite(), DISTRICTS[k]);
        }
        for (int across = -3; across <= 3; across += 3) {
            for (int along : new int[]{near, far}) {
                set(at(d, along, across, from + arch + 7), Blocks.YELLOW_STAINED_GLASS);
                set(at(d, along, across, from + arch + 8), Blocks.YELLOW_STAINED_GLASS);
                set(at(d, along == near ? near + 1 : far - 1, across, from + arch + 7), Blocks.OCHRE_FROGLIGHT);
            }
        }
    }

    // ---- the tower

    /** Stages of the tower: from what height, and how thick it is there. */
    private static final int[][] STAGES = {{0, 14}, {34, 12}, {68, 10}, {98, 7}};
    private static final int SPIRE = 112;

    private static int towerRadius(int h) {
        int radius = 0;
        for (var stage : STAGES) if (h >= stage[0]) radius = stage[1];
        return radius;
    }

    private void tower() {
        int base = y0 + CITADEL_RISE + 3;
        for (int from = -10; from < SPIRE; from += 3) {
            int low = from;
            jobs.add(() -> {
                for (int h = low; h < Math.min(low + 3, SPIRE); h++) towerSlice(base, h);
            });
        }
        jobs.add(() -> cone(0, 0, base + SPIRE, 8, 34));
        jobs.add(() -> {
            // Four small spires around the great one, and gold on top of it.
            for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
                for (int h = 98; h < 108; h++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 || dz == 0) set(at(sx * 7 + dx, base + h, sz * 7 + dz), mix(KEEP));
                }
                cone(sx * 7, sz * 7, base + 108, 1.6, 9);
            }
            for (int h = 146; h < 149; h++) set(at(0, base + h, 0), Blocks.GOLD_BLOCK);
            set(at(0, base + 149, 0), Blocks.LIGHTNING_ROD);
        });
        jobs.add(() -> towerInside(base));
        jobs.add(() -> towerDoor(base));
    }

    private void towerSlice(int base, int h) {
        int radius = towerRadius(Math.max(0, h));
        // A gallery juts out at the top of every stage.
        int next = h >= 98 ? SPIRE : h >= 68 ? 98 : h >= 34 ? 68 : 34;
        int up = next - h;
        double bulge = h < 0 ? 0 : up <= 4 ? 1 + (4 - up) * 0.5 : 0;
        int reach = radius + 5;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double r = r(dx, dz);
                var pos = at(dx, base + h, dz);
                double angle = Math.atan2(dz, dx), arc = angle * radius;
                // Eight buttresses that climb the first stage and lean on it.
                double off = Math.abs(Math.IEEEremainder(angle - Math.PI / 8, Math.PI / 4)) * r;
                boolean buttress = h < 28 && r > radius - 0.5 && r <= radius + 3.2 - Math.max(0, h) * 0.11 && off < 1.6;
                if (r <= radius + bulge + 0.4 && r > radius - 2.6 || buttress) {
                    boolean outside = r > radius - 0.6;
                    Block block = buttress ? (h % 7 == 6 ? Blocks.POLISHED_DEEPSLATE : mix(DARK)) : h < 3 ? mix(DARK) : up == 5 || h % 17 == 16 ? Blocks.CHISELED_STONE_BRICKS
                            : up <= 4 ? Blocks.POLISHED_DEEPSLATE : mix(KEEP);
                    // Tall lit windows between the buttresses.
                    double pane = Math.abs(Math.IEEEremainder(angle, Math.PI / 4)) * r;
                    int row = Math.floorMod(h - 10, 11);
                    if (!buttress && h >= 10 && up > 6 && row < 6 && pane < (row == 5 ? 0.6 : 1.1)) {
                        block = outside ? Blocks.YELLOW_STAINED_GLASS : r > radius - 1.7 ? Blocks.OCHRE_FROGLIGHT : block;
                    }
                    if (h >= 98 && up > 4 && h > 100 && outside && off > 1.4) block = Blocks.YELLOW_STAINED_GLASS;
                    set(pos, block);
                } else if (r <= radius - 2.6) {
                    if (h < 0) {
                        if (h == -1) set(pos, Blocks.POLISHED_ANDESITE);
                    } else set(pos, Blocks.AIR);
                }
                // Battlements around every gallery, standing on the bulge of the stage below.
                for (int k = 1; k < STAGES.length; k++) {
                    int edge = STAGES[k - 1][1] + 2;
                    if (h == STAGES[k][0] && r > edge - 0.6 && r <= edge + 0.9) {
                        set(pos, Blocks.POLISHED_DEEPSLATE);
                        if (Math.floorMod((int) Math.floor(angle * edge), 4) < 2) set(pos.above(), Blocks.POLISHED_DEEPSLATE);
                        else if (Math.floorMod((int) Math.floor(angle * edge), 4) == 2) set(pos.above(), lantern(false));
                    }
                }
            }
        }
    }

    /** Floors, a winding stair around a pillar, and what each floor is for. {@link RoyalHall} makes one room of the top ones. */
    private void towerInside(int base) {
        int[] floors = {15, 26, 38, 49, 60, 72, 83, 94, 101};
        for (int f = 0; f < floors.length; f++) {
            int inner = towerRadius(floors[f] - 1) - 2;
            for (int dx = -inner; dx <= inner; dx++) for (int dz = -inner; dz <= inner; dz++) {
                double r = r(dx, dz);
                if (r <= inner - 0.4 && r > 3.6) set(at(dx, base + floors[f] - 1, dz), (dx + dz) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.POLISHED_ANDESITE);
            }
            furnishFloor(base + floors[f], towerRadius(floors[f]) - 3, f);
        }
        for (int h = 0; h < 104; h++) set(at(0, base + h, 0), h % 6 == 5 ? Blocks.OCHRE_FROGLIGHT : Blocks.POLISHED_DEEPSLATE);
        for (int k = 0; k < 101 * 2; k++) {
            double angle = Math.PI / 2 + k * Math.PI / 9;
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                double r = r(dx, dz);
                if (r < 0.9 || r > 3.4 || Math.abs(Math.IEEEremainder(Math.atan2(dz, dx) - angle, Math.PI * 2)) > Math.PI / 12) continue;
                set(at(dx, base + k / 2, dz), Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, k % 2 == 0 ? SlabType.BOTTOM : SlabType.TOP));
            }
        }
        // The hall of the throne: eight pillars with the banners of the peoples, a carpet and the seat behind the stair.
        for (int k = 0; k < 8; k++) {
            double angle = (k + 0.5) * Math.PI / 4;
            int px = (int) Math.round(Math.cos(angle) * 8), pz = (int) Math.round(Math.sin(angle) * 8);
            for (int h = 0; h < 14; h++) set(at(px, base + h, pz), h == 0 || h == 13 ? Blocks.CHISELED_DEEPSLATE : Blocks.POLISHED_DEEPSLATE);
            var in = CavernPlan.towards(-px, -pz);
            wallBanner(at(px, base + 6, pz).relative(in), in, DISTRICTS[k]);
            set(at(px, base + 3, pz).relative(in), Blocks.WALL_TORCH.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, in));
        }
        for (int z = 4; z <= 11; z++) for (int x = -1; x <= 1; x++) set(at(x, base, z), Blocks.RED_CARPET);
        for (int x = -2; x <= 2; x++) for (int z = -10; z <= -8; z++) set(at(x, base, z), Blocks.CHISELED_STONE_BRICKS);
        set(at(0, base + 1, -9), stairs(Blocks.QUARTZ_STAIRS, Direction.NORTH));
        for (int h = 1; h < 5; h++) for (int x = -1; x <= 1; x++) if (h < 4 || x == 0) set(at(x, base + h, -10), h == 3 && x == 0 ? Blocks.GOLD_BLOCK : Blocks.RED_WOOL);
        for (int x : new int[]{-2, 2}) set(at(x, base + 1, -8), Blocks.CAMPFIRE);
    }

    private void furnishFloor(int y, int radius, int kind) {
        Block[] around = switch (kind % 5) {
            case 0 -> new Block[]{Blocks.TARGET, Blocks.GRINDSTONE, Blocks.CHEST, Blocks.SMITHING_TABLE, Blocks.HAY_BLOCK};
            case 1, 4 -> new Block[]{Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.CHISELED_BOOKSHELF, Blocks.BOOKSHELF, Blocks.CARTOGRAPHY_TABLE};
            case 2 -> new Block[]{Blocks.BREWING_STAND, Blocks.WATER_CAULDRON, Blocks.AMETHYST_BLOCK, Blocks.BARREL, Blocks.ENCHANTING_TABLE};
            default -> new Block[]{Blocks.CHEST, Blocks.GOLD_BLOCK, Blocks.BARREL, Blocks.DECORATED_POT, Blocks.CHEST};
        };
        for (int k = 0; k < 16; k++) {
            double angle = k * Math.PI / 8;
            var pos = at((int) Math.round(Math.cos(angle) * (radius - 0.6)), y, (int) Math.round(Math.sin(angle) * (radius - 0.6)));
            if (!level.getBlockState(pos).isAir()) continue;
            var block = around[random.nextInt(around.length)];
            set(pos, block);
            if (block == Blocks.CHEST || block == Blocks.BARREL) ProceduralRooms.loot(level, pos, Culture.Habitat.TOWNS, kind % 5 == 0 ? "armory" : "treasure", random);
            if (block == Blocks.BOOKSHELF) set(pos.above(), Blocks.BOOKSHELF);
            else if (k % 4 == 0 && level.getBlockState(pos).isSolid()) set(pos.above(), lantern(false));
        }
    }

    /** The only door of the tower, to the south: always open, and always watched. */
    private void towerDoor(int base) {
        for (int z = 11; z <= 17; z++) {
            for (int x = -4; x <= 4; x++) {
                int side = Math.abs(x);
                for (int h = 0; h < 11; h++) {
                    if (side <= 2 && h < 8 - Math.max(0, side - 1)) set(at(x, base + h, z), Blocks.AIR);
                    else if (z >= 14 && z <= 16 && h < 11 - Math.max(0, side - 2) * 2) set(at(x, base + h, z), side == 3 && h < 8 ? Blocks.POLISHED_DEEPSLATE : mix(DARK));
                }
                if (side <= 2) set(at(x, base - 1, z), side == 0 ? Blocks.WAXED_OXIDIZED_CUT_COPPER : Blocks.POLISHED_DEEPSLATE);
            }
        }
        for (int x : new int[]{-3, 3}) set(at(x, base + 3, 17), Blocks.WALL_TORCH.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        for (int x : new int[]{-1, 1}) wallBanner(at(x, base + 9, 17), Direction.SOUTH, Culture.Habitat.TOWNS);
        set(at(0, base + 7, 15), lantern(true));
        // Long banners down the four sides.
        for (var d : Direction.Plane.HORIZONTAL) {
            if (d == Direction.SOUTH) continue;
            for (int h = 6; h <= 24; h += 3) for (int across : new int[]{-3, 3}) {
                for (int along = 16; along > 11; along--) {
                    if (level.getBlockState(at(d, along - 1, across, base + h)).isAir()) continue;
                    if (level.getBlockState(at(d, along, across, base + h)).isAir()) wallBanner(at(d, along, across, base + h), d, DISTRICTS[(h / 3) % 8]);
                    break;
                }
            }
        }
    }

    // ---- the citadel

    private void citadel() {
        var roles = new Role[]{Role.TOWN_HALL, Role.GUILD, Role.BARRACKS, Role.STOREHOUSE};
        var races = new Culture.Habitat[]{Culture.Habitat.TOWNS, Culture.Habitat.TOWNS, Culture.Habitat.PEAK, Culture.Habitat.HOLD};
        int y = y0 + CITADEL_RISE;
        for (int k = 0; k < 4; k++) {
            int sx = k % 2 == 0 ? 1 : -1, sz = k < 2 ? 1 : -1, which = k;
            jobs.add(() -> {
                var style = VillageStyle.capital(VillageStyle.Stature.GIANT);
                var front = sz > 0 ? Direction.NORTH : Direction.SOUTH;
                var room = Room.facing(at(sx * 26, y, sz * 20), front, 15, 13);
                RaceHouses.house(level, style, RaceHouses.capital().get(which % 3), room, y - 1, false, random);
                ProceduralRooms.doorway(level, style, room, true);
                var building = ProceduralRooms.furnish(level, style, roles[which], room, false);
                RaceHouses.decorate(level, style, RUGS[which % RUGS.length], banner(), roles[which], room, random);
                lots.add(new Lot(building, raceOf(races[which])));
            });
        }
        jobs.add(() -> {
            for (var d : Direction.Plane.HORIZONTAL) {
                for (int side : new int[]{-1, 1}) {
                    // Stone guardians along the four approaches, with trees and lamps between them.
                    statue(at(d, 38, side * 7, y), side < 0 ? d.getClockWise() : d.getCounterClockWise());
                    statue(at(d, 30, side * 7, y), side < 0 ? d.getClockWise() : d.getCounterClockWise());
                    for (int along : new int[]{26, 34, 42}) SurfacePlaces.lamp(level, CITY, Culture.Habitat.TOWNS, at(d, along, side * 6, y), side < 0 ? d.getClockWise() : d.getCounterClockWise(), 0);
                }
            }
            for (int k = 0; k < 4; k++) {
                int sx = k % 2 == 0 ? 1 : -1, sz = k < 2 ? 1 : -1;
                for (int[] spot : new int[][]{{38, 13}, {13, 40}}) if (r(spot[0], spot[1]) < 43) {
                    var pos = at(sx * spot[0], y, sz * spot[1]);
                    if (level.getBlockState(pos).isAir()) SurfacePlaces.tree(level, pos, Culture.Habitat.GROVE, 7, false, random);
                }
            }
        });
    }

    private static ResourceLocation raceOf(Culture.Habitat habitat) {
        return Culture.all().values().stream().filter(culture -> culture.habitat() == habitat).map(Culture::race).findFirst().orElse(Culture.HUMAN);
    }

    // ---- the districts

    private static List<Role> trades(Culture.Habitat habitat) {
        return switch (habitat) {
            case TOWNS -> List.of(Role.INN, Role.MARKET);
            case GROVE -> List.of(Role.MARKET, Role.FARM);
            case LODGE -> List.of(Role.INN, Role.FARM);
            case WARREN -> List.of(Role.MARKET, Role.STOREHOUSE);
            case CAMP -> List.of(Role.BARRACKS, Role.SMITHY);
            case PEAK -> List.of(Role.SMITHY, Role.INN);
            case HOLD, WORKSHOP -> List.of(Role.SMITHY, Role.MARKET);
            case CAVERN -> List.of(Role.MARKET, Role.INN);
        };
    }

    /** How far every column is from the nearest street, up to 12. */
    private final int[] away = new int[SIZE * SIZE];
    /** For each district, the columns a door could stand on, as {@code dx, dz}. */
    private final List<List<int[]>> land = new ArrayList<>();

    private void planStreets() {
        Arrays.fill(away, 99);
        var queue = new ArrayDeque<int[]>();
        for (int dx = -112; dx <= 112; dx++) for (int dz = -112; dz <= 112; dz++) {
            int i = index(dx, dz);
            double r = r(dx, dz);
            if (r <= CITADEL || r > 119) continue;
            if (street(dx, dz) != 0) {
                away[i] = 0;
                queue.add(new int[]{dx, dz});
            }
            busy[i] = street(dx, dz) != 0 || avenue(dx, dz, 7);
        }
        while (!queue.isEmpty()) {
            var at = queue.poll();
            int i = index(at[0], at[1]);
            if (away[i] >= 12) continue;
            for (var d : Direction.Plane.HORIZONTAL) {
                int nx = at[0] + d.getStepX(), nz = at[1] + d.getStepZ(), next = index(nx, nz);
                if (next < 0 || away[next] <= away[i] + 1) continue;
                away[next] = away[i] + 1;
                queue.add(new int[]{nx, nz});
            }
        }
        for (int k = 0; k < DISTRICTS.length; k++) land.add(new ArrayList<>());
        for (int dx = -112; dx <= 112; dx++) for (int dz = -112; dz <= 112; dz++) {
            int i = index(dx, dz);
            if (!busy[i] && away[i] >= 2 && away[i] <= 8 && r(dx, dz) >= 61) land.get(district(dx, dz)).add(new int[]{dx, dz});
        }
    }

    private void planDistrict(int k) {
        var habitat = DISTRICTS[k];
        boolean giant = habitat == Culture.Habitat.PEAK;
        for (var role : trades(habitat)) {
            for (int t = 0; t < 6; t++) if (plan(k, role, t, true)) break;
        }
        int lived = giant ? 5 : 6;
        for (int home = 0, misses = 0; home < (giant ? 8 : 20) && misses < 6; ) {
            if (plan(k, Role.HOME, misses, home < lived)) home++;
            else misses++;
        }
    }

    private boolean plan(int district, Role role, int tries, boolean lived) {
        var habitat = DISTRICTS[district];
        var stature = styleFor(habitat).stature();
        boolean giant = habitat == Culture.Habitat.PEAK;
        int width = giant ? 13 : role == Role.HOME ? (random.nextInt(3) == 0 && tries == 0 ? 9 : 7) : 9;
        if (stature == VillageStyle.Stature.TALL && width < 9) width = 9;
        var designs = RaceHouses.capital();
        // Spires are for small houses.
        var design = designs.get(random.nextInt(giant ? 3 : designs.size()));
        int depth = Math.max(7, width + (tries > 1 ? 0 : random.nextInt(3) - 1));
        if (design.shape() == RaceHouses.Roof.SPIRE) depth = width;
        boolean upper = !giant && (role != Role.HOME || random.nextInt(4) > 0);
        int margin = role == Role.HOME && !giant ? 1 : 2;
        var doors = new ArrayList<double[]>();
        for (var column : land.get(district)) {
            int dx = column[0], dz = column[1], i = index(dx, dz);
            if (busy[i]) continue;
            doors.add(new double[]{away[i] * 3 + random.nextDouble() * (role == Role.HOME ? 9 : 5) + (role == Role.HOME ? 0 : Math.abs(r(dx, dz) - 86) * 0.3), dx, dz});
        }
        doors.sort(Comparator.comparingDouble(door -> door[0]));
        for (var door : doors) {
            int dx = (int) door[1], dz = (int) door[2], i = index(dx, dz);
            for (var front : Direction.Plane.HORIZONTAL) {
                int ahead = index(dx + front.getStepX() * 2, dz + front.getStepZ() * 2);
                if (ahead < 0 || away[ahead] >= away[i]) continue;
                var room = Room.facing(at(dx, y0, dz), front, width, depth);
                int[] field = role == Role.FARM ? SurfaceLayout.field(room, random.nextBoolean() ? front.getClockWise() : front.getCounterClockWise()) : null;
                if (!free(room.x0(), room.z0(), room.x1(), room.z1(), margin) || field != null && !free(field[0], field[1], field[2], field[3], 2)) continue;
                claim(room.x0(), room.z0(), room.x1(), room.z1(), 1);
                if (field != null) claim(field[0], field[1], field[2], field[3], 1);
                // The way out to the street stays clear.
                for (int k = 1; k < 9; k++) {
                    int next = index(dx + front.getStepX() * k, dz + front.getStepZ() * k);
                    if (next < 0 || away[next] == 0) break;
                    busy[next] = true;
                }
                plots.add(new Plot(district, role, room, design, upper, field, lived));
                return true;
            }
        }
        return false;
    }

    private boolean free(int x0, int z0, int x1, int z1, int margin) {
        for (int x = x0 - margin; x <= x1 + margin; x++) for (int z = z0 - margin; z <= z1 + margin; z++) {
            int dx = x - cx, dz = z - cz, i = index(dx, dz);
            if (i < 0 || busy[i] || r(dx, dz) < 61 || r(dx, dz) > 113) return false;
        }
        return true;
    }

    private void claim(int x0, int z0, int x1, int z1, int margin) {
        for (int x = x0 - margin; x <= x1 + margin; x++) for (int z = z0 - margin; z <= z1 + margin; z++) busy[index(x - cx, z - cz)] = true;
    }

    private int guests;

    private void raise(Plot plot) {
        var habitat = DISTRICTS[plot.district];
        var style = styleFor(habitat);
        var rug = RUGS[random.nextInt(RUGS.length)];
        var room = plot.room;
        RaceHouses.house(level, style, plot.design, room, y0 - 1, false, plot.upper ? PLASTER[random.nextInt(PLASTER.length)] : null, random);
        ProceduralRooms.doorway(level, style, room, true);
        var building = ProceduralRooms.furnish(level, style, plot.role, room, false);
        RaceHouses.decorate(level, style, rug, banner(), plot.role, room, random);
        if (plot.upper) RaceHouses.upstairs(level, style, room, rug, random);
        var side = room.front().getClockWise();
        int half = style.doorWidth() / 2;
        for (int k = 1; k < 9; k++) {
            var ahead = room.door().relative(room.front(), k);
            if (street(ahead.getX() - cx, ahead.getZ() - cz) != 0) break;
            for (int across = -half; across <= half; across++) {
                var pos = ahead.relative(side, across).below();
                if (level.getBlockState(pos).isSolid()) set(pos, mix(LANE));
            }
        }
        if (plot.field != null) {
            var crops = ProceduralRooms.field(level, style, CITY, plot.field, y0, random);
            building = new Building(plot.role, room, building.station(), building.beds(), crops);
        }
        // Every other house of the dwarves' district is a gnome's, and so is its smithy.
        boolean guest = habitat == Culture.Habitat.HOLD && (plot.role == Role.SMITHY || plot.role == Role.HOME && guests++ % 2 == 0);
        lots.add(new Lot(building, plot.lived ? raceOf(guest ? Culture.Habitat.WORKSHOP : habitat) : null));
    }

    /** The square of a district, each with one of the monuments of the city. */
    private void square(int district) {
        var middle = squareOf(district);
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            double r = r(dx, dz);
            if (r <= 7.4) set(at(middle[0] + dx, y0 - 1, middle[1] + dz), r > 6.4 ? CITY.plazaRing() : (dx == 0 || dz == 0) ? CITY.plazaMark() : CITY.plaza());
        }
        var c = at(middle[0], y0, middle[1]);
        var inward = CavernPlan.towards(-middle[0], -middle[1]);
        switch (district % 4) {
            case 0 -> CavernPlaces.fountain(level, CITY, Culture.Habitat.TOWNS, c, random);
            case 1 -> CavernPlaces.giant(level, CITY, c, inward, random);
            case 2 -> CavernPlaces.brazier(level, CITY, c, Blocks.CAMPFIRE);
            default -> obelisk(c);
        }
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
            var pos = c.offset(sx * 5, 0, sz * 5);
            if (level.getBlockState(pos).isAir()) SurfacePlaces.lamp(level, CITY, Culture.Habitat.TOWNS, pos, sx > 0 ? Direction.WEST : Direction.EAST, 2);
        }
    }

    /** A needle of dark stone with a copper tip and the banners of the peoples. */
    private void obelisk(BlockPos c) {
        for (int h = 0; h < 13; h++) {
            int reach = h == 0 ? 2 : h < 9 ? 1 : 0;
            for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
                set(c.offset(dx, h, dz), h == 12 ? Blocks.WAXED_OXIDIZED_CUT_COPPER : h == 11 ? Blocks.OCHRE_FROGLIGHT : h == 0 || h == 8 ? Blocks.CHISELED_STONE_BRICKS : Blocks.POLISHED_DEEPSLATE);
            }
        }
        for (var d : Direction.Plane.HORIZONTAL) for (int k = 0; k < 2; k++) {
            wallBanner(c.relative(d, 2).above(k == 0 ? 6 : 3), d, DISTRICTS[d.get2DDataValue() * 2 + k]);
        }
    }

    /** Lamps by the streets; trees, flowers and the clutter of the people in what is left. */
    private void dress(int district) {
        var habitat = Culture.Habitat.TOWNS;
        var lit = new ArrayList<int[]>();
        for (int dx = -112; dx <= 112; dx++) for (int dz = -112; dz <= 112; dz++) {
            int i = index(dx, dz);
            double r = r(dx, dz);
            if (busy[i] || r < 61 || r > 112 || district(dx, dz) != district) continue;
            var pos = at(dx, y0, dz);
            if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) continue;
            Direction road = null;
            for (var d : Direction.Plane.HORIZONTAL) if (street(dx + d.getStepX(), dz + d.getStepZ()) != 0) road = d;
            if (road != null) {
                int lx = dx, lz = dz;
                if (lit.stream().noneMatch(other -> Math.hypot(other[0] - lx, other[1] - lz) < 11)) {
                    SurfacePlaces.lamp(level, CITY, habitat, pos, road, 2);
                    lit.add(new int[]{dx, dz});
                } else if (random.nextInt(12) == 0) prop(pos, road);
                continue;
            }
            int roll = random.nextInt(200);
            if (roll < 3 && roomy(dx, dz, 3)) grow(pos);
            else if (roll < 9) prop(pos, Direction.NORTH);
            else if (roll < 45) plant(pos);
        }
    }

    private boolean roomy(int dx, int dz, int margin) {
        for (int x = dx - margin; x <= dx + margin; x++) for (int z = dz - margin; z <= dz + margin; z++) {
            int i = index(x, z);
            if (i < 0 || busy[i] || !level.getBlockState(at(x, y0 + 3, z)).isAir()) return false;
        }
        return true;
    }

    /** Street furniture: benches, planters, hedges, barrels and hay. */
    private void prop(BlockPos pos, Direction facing) {
        switch (random.nextInt(6)) {
            case 0, 1 -> set(pos, stairs(Blocks.DARK_OAK_STAIRS, facing.getOpposite()));
            case 2 -> {
                set(pos, Blocks.MOSS_BLOCK);
                set(pos.above(), random.nextBoolean() ? Blocks.FLOWERING_AZALEA : Blocks.AZALEA);
            }
            case 3 -> set(pos, Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
            case 4 -> {
                set(pos, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
                ProceduralRooms.loot(level, pos, Culture.Habitat.TOWNS, "home", random);
            }
            default -> set(pos, Blocks.HAY_BLOCK);
        }
    }

    /** A stone guard with a halberd of the city's green copper. */
    private void statue(BlockPos foot, Direction facing) {
        CavernPlaces.guardian(level, CITY, foot, facing);
        for (var pos : BlockPos.betweenClosed(foot.offset(-3, 0, -3), foot.offset(3, 8, 3))) {
            var state = level.getBlockState(pos);
            if (state.is(Blocks.WAXED_CUT_COPPER)) set(pos.immutable(), Blocks.WAXED_OXIDIZED_CUT_COPPER);
            else if (state.is(Blocks.WAXED_CUT_COPPER_STAIRS)) set(pos.immutable(), Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS.withPropertiesOf(state));
        }
    }

    private void grow(BlockPos pos) {
        switch (random.nextInt(4)) {
            case 0 -> SurfacePlaces.tree(level, pos, Culture.Habitat.GROVE, 5 + random.nextInt(3), false, random);
            case 1 -> cypress(pos, 7 + random.nextInt(4));
            default -> oak(pos, 5 + random.nextInt(3));
        }
    }

    private void cypress(BlockPos foot, int high) {
        var leaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int h = 1; h <= high; h++) {
            set(foot.above(h), h == high ? leaves : Blocks.SPRUCE_LOG.defaultBlockState());
            if (h < high) for (var d : Direction.Plane.HORIZONTAL) if (level.getBlockState(foot.above(h).relative(d)).isAir()) set(foot.above(h).relative(d), leaves);
        }
        set(foot, Blocks.SPRUCE_LOG);
    }

    private void oak(BlockPos foot, int high) {
        var leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        var crown = foot.above(high);
        for (var pos : BlockPos.betweenClosed(crown.offset(-3, -2, -3), crown.offset(3, 3, 3))) {
            double far = Math.sqrt(pos.distSqr(crown)) + random.nextDouble() * 0.7;
            if (far < 3.1 && level.getBlockState(pos).isAir()) set(pos.immutable(), leaves);
        }
        for (int h = 0; h <= high; h++) set(foot.above(h), Blocks.OAK_LOG);
    }

    private void plant(BlockPos pos) {
        Block[] plants = {Blocks.SHORT_GRASS, Blocks.FERN, Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.ALLIUM};
        var state = mix(plants).defaultBlockState();
        if (state.canSurvive(level, pos)) set(pos, state);
    }

    /** Trees and lamps down both sides of the four avenues, and market stalls around the citadel. */
    private void avenues() {
        for (var d : Direction.Plane.HORIZONTAL) {
            for (int along = 63; along < 113; along += 6) {
                for (int side : new int[]{-1, 1}) {
                    var pos = at(d, along, side * 6, y0);
                    if (!level.getBlockState(pos).isAir()) continue;
                    if ((along - 63) % 12 == 0) oak(pos, 5);
                    else SurfacePlaces.lamp(level, CITY, Culture.Habitat.TOWNS, pos, side < 0 ? d.getClockWise() : d.getCounterClockWise(), 2);
                }
            }
        }
        Block[] wools = {Blocks.CYAN_WOOL, Blocks.GRAY_WOOL, Blocks.YELLOW_WOOL};
        Block[] goods = {Blocks.BARREL, Blocks.HAY_BLOCK, Blocks.MELON, Blocks.PUMPKIN, Blocks.DECORATED_POT, Blocks.COMPOSTER};
        for (int k = 0; k < 24; k++) {
            double angle = (k + 0.5) * Math.PI / 12;
            int sx = (int) Math.round(Math.cos(angle) * 57.5), sz = (int) Math.round(Math.sin(angle) * 57.5);
            if (avenue(sx, sz, 7) || Math.abs(Math.abs(sx) - Math.abs(sz)) < 7) continue;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                var pos = at(sx + dx, y0, sz + dz);
                if (dx != 0 && dz != 0) for (int h = 0; h < 3; h++) set(pos.above(h), Blocks.SPRUCE_FENCE);
                else if (dx == 0 && dz != 0) set(pos, mix(goods));
                set(pos.above(3), (dx + dz) % 2 == 0 ? wools[k % wools.length] : Blocks.WHITE_WOOL);
            }
            set(at(sx, y0 + 2, sz), lantern(true));
        }
    }

    // ---- the garrison

    private void garrison() {
        var guards = new Culture.Habitat[]{Culture.Habitat.PEAK, Culture.Habitat.TOWNS, Culture.Habitat.CAMP, Culture.Habitat.HOLD, Culture.Habitat.GROVE, Culture.Habitat.LODGE};
        // Giants at the door of the tower, and a guard at each of its other sides.
        for (int x : new int[]{-4, 4}) sentry(at(x, 0, 20), Culture.Habitat.PEAK);
        for (int x : new int[]{-1, 1}) sentry(at(x, 0, 19), Culture.Habitat.TOWNS);
        for (var d : new Direction[]{Direction.EAST, Direction.WEST, Direction.NORTH}) sentry(at(d, 22, 0, 0), guards[2 + d.get2DDataValue() % 3]);
        int next = 0;
        for (var d : Direction.Plane.HORIZONTAL) {
            for (int side : new int[]{-1, 1}) {
                sentry(at(d, CITADEL_IN - 4, side * 3, 0), guards[next++ % guards.length]);
                sentry(at(d, WALL_IN - 6, side * 4, 0), guards[next++ % guards.length]);
            }
        }
        if (sentries.size() != GARRISON) throw new IllegalStateException("garrison of " + sentries.size());
    }

    private void sentry(BlockPos column, Culture.Habitat habitat) {
        int dx = column.getX() - cx, dz = column.getZ() - cz;
        sentries.add(new Sentry(column.atY(feet[index(dx, dz)]), raceOf(habitat)));
    }

    /** Ground for the city: the usual height of the terrain, clear of the sea. */
    static int groundLevel(ServerLevel level, int cx, int cz) {
        var ground = new GroundMap(level);
        var heights = new ArrayList<Integer>();
        for (int dx = -LEVEL; dx <= LEVEL; dx += 6) for (int dz = -LEVEL; dz <= LEVEL; dz += 6) {
            if (r(dx, dz) > LEVEL) continue;
            int y = ground.bed(cx + dx, cz + dz);
            if (y != GroundMap.WET) heights.add(Math.max(y, level.getSeaLevel()));
        }
        if (heights.isEmpty()) return GroundMap.WET;
        heights.sort(null);
        return Math.clamp(heights.get(heights.size() / 2), level.getSeaLevel() + 2, level.getMaxBuildHeight() - TOWER_TOP - 20);
    }

    /** Whether no culture was left without a district. */
    static boolean coversEveryCulture() {
        return Arrays.stream(Culture.Habitat.values())
                .allMatch(habitat -> habitat == Culture.Habitat.WORKSHOP || Arrays.asList(DISTRICTS).contains(habitat));
    }
}
