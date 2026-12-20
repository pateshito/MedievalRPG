package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static rpg.medievalrpg.village.ProceduralRooms.Building;
import static rpg.medievalrpg.village.ProceduralRooms.Room;
import static rpg.medievalrpg.village.ProceduralRooms.set;
import static rpg.medievalrpg.village.StarterVillagePlan.Role;

/**
 * A village around a round plaza, with ring roads and spokes leading out of it, and houses on rings just outside each
 * ring road, facing the plaza across a short path: the elves' grove (the trees around are kept), the orcs' palisaded
 * camp, the beastfolk lodges and, on a mountain top cut flat, the giants' halls. Streets rise or fall a block per block
 * at most.
 */
final class SurfaceLayout {
    private final ServerLevel level;
    private final Culture.Habitat habitat;
    private final VillageStyle style;
    private final GroundMap ground;
    private final RandomSource random;
    private final Set<Long> taken = new HashSet<>();
    private final Set<Long> paths = new HashSet<>();
    /** Height of every planned path cell, so a new path can join an old one at the right level. */
    private final java.util.Map<Long, Integer> pathHeights = new java.util.HashMap<>();
    private final List<Building> buildings = new ArrayList<>();
    private BlockPos center;
    private int plazaRadius;
    private int reach;

    SurfaceLayout(ServerLevel level, Culture.Habitat habitat, GroundMap ground, RandomSource random) {
        this.level = level;
        this.habitat = habitat;
        this.style = VillageStyle.of(habitat);
        this.ground = ground;
        this.random = random;
    }

    /** Builds around {@code x, z}; null, with nothing changed, when the plaza does not fit there. */
    ProceduralSettlement.Layout build(int x, int z, List<Role> roles) {
        int s = style.scale();
        plazaRadius = (4 + random.nextInt(4)) * s;
        var summit = habitat == Culture.Habitat.PEAK ? planSummit(x, z) : List.<int[]>of();
        if (summit == null) return reject(x, z, "no summit");
        int y0 = ground.at(x, z);
        if (y0 == GroundMap.WET) return reject(x, z, "wet centre");
        for (int dx = -plazaRadius; dx <= plazaRadius; dx++) {
            for (int dz = -plazaRadius; dz <= plazaRadius; dz++) {
                if (dx * dx + dz * dz > plazaRadius * plazaRadius) continue;
                int g = ground.at(x + dx, z + dz);
                // On a summit cut flat, lower edges are filled up to the plaza.
                int below = habitat == Culture.Habitat.PEAK ? 14 : 5;
                if (g == GroundMap.WET || g - y0 > 5 || y0 - g > below) return reject(x, z, "uneven plaza");
            }
        }
        center = new BlockPos(x, y0, z);
        var plans = plan(roles);
        long civic = roles.stream().filter(role -> role != Role.HOME).count();
        long homes = plans.stream().filter(plan -> plan.role == Role.HOME).count();
        if (plans.stream().filter(plan -> plan.role != Role.HOME).count() < civic
                || homes < Math.max(2, roles.stream().filter(role -> role == Role.HOME).count() / 2)) {
            return reject(x, z, "only " + plans.size() + " of " + roles.size() + " buildings fit");
        }
        cutSummit(summit);
        plaza();
        lay(plans);
        for (var plan : plans) raise(plan);
        streetDecor();
        if (habitat == Culture.Habitat.CAMP) palisade();
        var patrol = new ArrayList<BlockPos>();
        for (var direction : Direction.Plane.HORIZONTAL) patrol.add(center.relative(direction, plazaRadius + 2));
        var gate = buildings.stream().map(building -> building.room().step())
                .max(java.util.Comparator.comparingDouble(pos -> pos.distSqr(center))).orElse(center);
        return new ProceduralSettlement.Layout(center, center, gate, reach + 6, 12, 24 + 8 * s, List.copyOf(buildings),
                patrol);
    }

    private record Plan(Role role, Room room, int lowest, List<BlockPos> path, List<Integer> heights, int[] field, int ring) {}

    /** Streets of the village: ring roads around the plaza and spokes from it, each cell with its height. */
    private final java.util.Map<Long, int[]> streets = new java.util.LinkedHashMap<>();
    private int pitch;
    private int gap;

    /**
     * Plans the streets, then a slot for each building, inner rings first; nothing is built yet. House rings sit just
     * outside a ring road and face it across a short path, so no path has to cross another ring of houses.
     */
    private List<Plan> plan(List<Role> roles) {
        int s = style.scale();
        pitch = (15 + random.nextInt(5) + Math.max(0, style.stature().room)) * s;
        gap = 3 * s;
        int rings = 6;
        for (int dx = -plazaRadius - 1; dx <= plazaRadius + 1; dx++) {
            for (int dz = -plazaRadius - 1; dz <= plazaRadius + 1; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 <= (plazaRadius + 1) * (plazaRadius + 1)) taken.add(key(center.getX() + dx, center.getZ() + dz));
                if (d2 <= plazaRadius * plazaRadius) {
                    paths.add(key(center.getX() + dx, center.getZ() + dz));
                    pathHeights.put(key(center.getX() + dx, center.getZ() + dz), center.getY());
                }
            }
        }
        int width = s == 1 ? 0 : 1;
        int spokes = 4 + random.nextInt(4);
        double offset = random.nextDouble() * Math.PI * 2;
        int outer = plazaRadius + rings * pitch + pitch / 2;
        for (int i = 0; i < spokes; i++) {
            double angle = offset + i * Math.PI * 2 / spokes;
            Integer previous = center.getY();
            for (int r = plazaRadius + 1; r <= outer; r++) {
                int x = (int) Math.round(center.getX() + Math.cos(angle) * r), z = (int) Math.round(center.getZ() + Math.sin(angle) * r);
                int g = ground.at(x, z);
                if (g == GroundMap.WET) break;
                int h = Math.clamp(g, previous - 1, previous + 1);
                previous = h;
                for (int w = -width; w <= width; w++) {
                    street((int) Math.round(x - Math.sin(angle) * w), (int) Math.round(z + Math.cos(angle) * w), h, r);
                }
            }
        }
        for (int ring = 1; ring <= rings; ring++) {
            int radius = plazaRadius + ring * pitch;
            for (int w = -width; w <= width; w++) {
                int r = radius + w;
                Integer previous = null;
                for (double angle = offset; angle < offset + Math.PI * 2; angle += 0.5 / r) {
                    int x = (int) Math.round(center.getX() + Math.cos(angle) * r), z = (int) Math.round(center.getZ() + Math.sin(angle) * r);
                    var known = streets.get(key(x, z));
                    if (known != null) {
                        previous = known[2];
                        continue;
                    }
                    int g = ground.at(x, z);
                    if (g == GroundMap.WET) {
                        previous = null;
                        continue;
                    }
                    int h = previous == null ? g : Math.clamp(g, previous - 1, previous + 1);
                    previous = h;
                    street(x, z, h, radius);
                }
            }
        }
        var plans = new ArrayList<Plan>();
        var slots = new ArrayList<int[]>();
        for (int ring = 0; ring < rings; ring++) {
            // The door a short path away from the ring road (the plaza's rim for the first ring).
            int radius = plazaRadius + ring * pitch + gap + 1;
            int count = (int) (2 * Math.PI * radius / 3);
            for (int i = 0; i < count; i++) {
                double angle = offset + (i + 0.5) * Math.PI * 2 / count;
                slots.add(new int[]{(int) Math.round(center.getX() + Math.cos(angle) * radius),
                        (int) Math.round(center.getZ() + Math.sin(angle) * radius), ring});
            }
        }
        // Farms want the outskirts: they are placed last, so they take the first free slots past the houses.
        var order = new ArrayList<>(roles);
        order.sort(java.util.Comparator.comparing(role -> role == Role.FARM));
        for (var role : order) {
            for (var slot : slots) {
                var plan = fit(role, slot[0], slot[1], slot[2]);
                if (plan != null) {
                    plans.add(plan);
                    slots.remove(slot);
                    break;
                }
            }
        }
        return plans;
    }

    private void street(int x, int z, int h, int radius) {
        long key = key(x, z);
        if (streets.containsKey(key)) return;
        streets.put(key, new int[]{x, z, h, radius});
        paths.add(key);
        pathHeights.put(key, h);
    }

    /** Lays the streets that lead to houses: ring roads up to the outermost ring used, spokes a ring further out. */
    private void lay(List<Plan> plans) {
        int used = plans.stream().mapToInt(Plan::ring).max().orElse(0);
        int ringLimit = plazaRadius + used * pitch + style.scale();
        int spokeLimit = plazaRadius + (used + 1) * pitch;
        for (var cell : streets.values()) {
            boolean ring = cell[3] % pitch == plazaRadius % pitch && cell[3] > plazaRadius
                    && Math.abs(Math.hypot(cell[0] - center.getX(), cell[1] - center.getZ()) - cell[3]) <= style.scale() + 0.5;
            int distance = (int) Math.round(Math.hypot(cell[0] - center.getX(), cell[1] - center.getZ()));
            if (ring ? distance <= ringLimit : distance <= spokeLimit) {
                grade(cell[0], cell[1], cell[2], style.path(), style.height());
                reach = Math.max(reach, distance);
            }
        }
    }

    /** A building whose door is at {@code dx, dz}, facing the plaza, on house ring {@code ring}; null if it does not fit. */
    private Plan fit(Role role, int doorX, int doorZ, int ring) {
        int s = style.scale();
        // Sized to the people: low small rooms for dwarves and goblins, roomier for orcs and beastfolk, twice for
        // giants; no two houses quite the same.
        int width = (role == Role.HOME ? 7 : role == Role.FARM ? 5 : 9) * s - (s == 2 ? 1 : 0) + style.stature().room
                + (role == Role.FARM ? 0 : random.nextInt(2) * s);
        int depth = Math.max(5, width + (role == Role.FARM ? 0 : (random.nextInt(3) - 1) * s));
        int dx = center.getX() - doorX, dz = center.getZ() - doorZ;
        var front = Math.abs(dx) >= Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST)
                : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        var door = new BlockPos(doorX, 0, doorZ);
        var room = Room.facing(door, front, width, depth);
        int[] field = null;
        if (role == Role.FARM) {
            var side = front.getClockWise();
            var a = new BlockPos(room.x0(), 0, room.z0()).relative(side, width + 1);
            var b = new BlockPos(room.x1(), 0, room.z1()).relative(side, width + 1);
            int fx0 = Math.min(a.getX(), b.getX()), fz0 = Math.min(a.getZ(), b.getZ());
            field = new int[]{fx0 - 1, fz0 - 1, fx0 + 7, fz0 + 7};
        }
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        var heights = new ArrayList<Integer>();
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
            for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                if (taken.contains(key(x, z)) || paths.contains(key(x, z))) return null;
                int g = ground.at(x, z);
                if (g == GroundMap.WET) return null;
                low = Math.min(low, g);
                high = Math.max(high, g);
                heights.add(g);
            }
        }
        if (high - low > 8 * s) return null;
        if (field != null) {
            for (int x = field[0] - 1; x <= field[2] + 1; x++) {
                for (int z = field[1] - 1; z <= field[3] + 1; z++) {
                    if (taken.contains(key(x, z)) || paths.contains(key(x, z)) || ground.at(x, z) == GroundMap.WET) return null;
                }
            }
        }
        heights.sort(null);
        int floor = heights.get(heights.size() / 2);
        room = new Room(room.x0(), room.z0(), room.x1(), room.z1(), floor, front, door.atY(floor));
        // The path, straight from the door towards the plaza; it ends at the plaza rim or where it meets another path.
        // It rises or falls at most a block per block.
        var start = room.step();
        double ex = center.getX() - start.getX(), ez = center.getZ() - start.getZ();
        double length = Math.hypot(ex, ez);
        int steps = (int) Math.ceil(length - plazaRadius);
        if (steps < 1) return null;
        var cells = new ArrayList<BlockPos>();
        int endHeight = center.getY();
        for (int i = 0; i <= steps; i++) {
            int px = (int) Math.round(start.getX() + ex / length * i), pz = (int) Math.round(start.getZ() + ez / length * i);
            if (!cells.isEmpty() && cells.getLast().getX() == px && cells.getLast().getZ() == pz) continue;
            if (room.inside(px, pz) || room.wall(px, pz) && i > 0) return null;
            if (ground.at(px, pz) == GroundMap.WET) return null;
            var joined = pathHeights.get(key(px, pz));
            if (joined != null && !cells.isEmpty()) {
                endHeight = joined;
                break;
            }
            if (taken.contains(key(px, pz)) && (px - center.getX()) * (px - center.getX())
                    + (pz - center.getZ()) * (pz - center.getZ()) > (plazaRadius + 1) * (plazaRadius + 1)) {
                return null;
            }
            cells.add(new BlockPos(px, 0, pz));
        }
        int run = cells.size();
        if (Math.abs(endHeight - floor) > run) return null;
        var path = new ArrayList<BlockPos>();
        var pathHeights = new ArrayList<Integer>();
        for (int i = 0; i < run; i++) {
            path.add(cells.get(i));
            pathHeights.add((int) Math.round(floor + (endHeight - floor) * (double) (i + 1) / run));
        }
        for (int x = room.x0() - 2; x <= room.x1() + 2; x++) {
            for (int z = room.z0() - 2; z <= room.z1() + 2; z++) taken.add(key(x, z));
        }
        if (field != null) {
            for (int x = field[0] - 1; x <= field[2] + 1; x++) {
                for (int z = field[1] - 1; z <= field[3] + 1; z++) taken.add(key(x, z));
            }
        }
        for (int i = 0; i < path.size(); i++) {
            var cell = path.get(i);
            paths.add(key(cell.getX(), cell.getZ()));
            this.pathHeights.put(key(cell.getX(), cell.getZ()), pathHeights.get(i));
        }
        return new Plan(role, room, low, path, pathHeights, field, ring);
    }

    private void raise(Plan plan) {
        var room = plan.room;
        RaceHouses.house(level, style, habitat, room, plan.lowest, random);
        ProceduralRooms.doorway(level, style, room, true);
        var building = ProceduralRooms.furnish(level, style, plan.role, room, false);
        RaceHouses.decorate(level, habitat, plan.role, room, random);
        if (plan.field != null) {
            int[] f = plan.field;
            for (int x = f[0] - 1; x <= f[2] + 1; x++) {
                for (int z = f[1] - 1; z <= f[3] + 1; z++) {
                    grade(x, z, room.y(), x == f[0] - 1 || x == f[2] + 1 || z == f[1] - 1 || z == f[3] + 1
                            ? style.path() : Blocks.DIRT.defaultBlockState(), 3);
                }
            }
            var crops = ProceduralRooms.field(level, style, f[0], f[1], f[2], f[3], room.y());
            building = new Building(building.role(), room, building.station(), building.beds(), crops);
        }
        buildings.add(building);
        for (int i = 0; i < plan.path.size(); i++) {
            var cell = plan.path.get(i);
            int y = plan.heights.get(i);
            int width = style.scale() == 1 ? 0 : 1;
            var side = room.front().getClockWise();
            for (int w = -width; w <= width; w++) {
                var at = cell.relative(side, w);
                if (room.wall(at.getX(), at.getZ()) || room.inside(at.getX(), at.getZ())) continue;
                grade(at.getX(), at.getZ(), y, style.path(), style.height());
            }
        }
        int extent = (int) Math.ceil(Math.max(Math.hypot(room.x0() - center.getX(), room.z0() - center.getZ()),
                Math.hypot(room.x1() - center.getX(), room.z1() - center.getZ())));
        if (plan.field != null) {
            extent = Math.max(extent, (int) Math.ceil(Math.hypot(plan.field[2] - center.getX(), plan.field[3] - center.getZ())));
            extent = Math.max(extent, (int) Math.ceil(Math.hypot(plan.field[0] - center.getX(), plan.field[1] - center.getZ())));
        }
        reach = Math.max(reach, extent);
    }

    /** Column {@code x, z} made walkable at {@code y}: filled below, {@code surface} on top, cleared above. */
    private void grade(int x, int z, int y, BlockState surface, int clear) {
        int g = ground.at(x, z);
        for (int fill = Math.min(g, y - 1) - 1; fill < y - 1; fill++) set(level, x, fill, z, style.foundation());
        set(level, x, y - 1, z, surface);
        for (int up = y; up < y + clear; up++) set(level, x, up, z, Blocks.AIR.defaultBlockState());
        // Earth or trees left hanging over the path would block it.
        for (int up = y + clear; up < Math.max(g, y) + 6; up++) {
            var pos = new BlockPos(x, up, z);
            var state = level.getBlockState(pos);
            if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.canBeReplaced()
                    || up < g + 1) {
                set(level, pos, Blocks.AIR.defaultBlockState());
            }
        }
    }

    private void plaza() {
        int y = center.getY();
        for (int dx = -plazaRadius; dx <= plazaRadius; dx++) {
            for (int dz = -plazaRadius; dz <= plazaRadius; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > plazaRadius * plazaRadius) continue;
                var surface = d2 > (plazaRadius - 1) * (plazaRadius - 1) ? style.trim() : style.path();
                if (habitat == Culture.Habitat.GROVE) surface = (dx + dz) % 2 == 0 ? style.path() : Blocks.GRASS_BLOCK.defaultBlockState();
                grade(center.getX() + dx, center.getZ() + dz, y, surface, 4 * style.scale() + 2);
            }
        }
        centrepiece(y);
    }

    /** What stands in the middle of the plaza: one of a few, by culture. */
    private void centrepiece(int y) {
        var middle = center.offset(plazaRadius / 2 + 1, 0, 0);
        int s = style.scale();
        int kind = random.nextInt(3);
        switch (habitat) {
            case CAMP -> {
                if (kind == 0) {
                    // A fire pit ringed with stone.
                    for (var d : Direction.Plane.HORIZONTAL) set(level, center.relative(d), Blocks.COBBLESTONE_WALL.defaultBlockState());
                    set(level, center, Blocks.CAMPFIRE.defaultBlockState());
                } else if (kind == 1) {
                    totem(center, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), Blocks.SKELETON_SKULL.defaultBlockState(), 4);
                } else {
                    // A fighting ring of sand behind a low mud wall, a skull on a post at each side.
                    for (int dx = -3; dx <= 3; dx++) {
                        for (int dz = -3; dz <= 3; dz++) {
                            int d2 = dx * dx + dz * dz;
                            if (d2 > 10) continue;
                            if (d2 > 6 && dz != 3 && dz != -3) set(level, center.offset(dx, 0, dz), Blocks.MUD_BRICKS.defaultBlockState());
                            else if (d2 <= 6) set(level, center.offset(dx, -1, dz), Blocks.SAND.defaultBlockState());
                        }
                    }
                    for (var d : new Direction[]{Direction.EAST, Direction.WEST}) {
                        set(level, center.relative(d, 3).above(), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
                        set(level, center.relative(d, 3).above(2), Blocks.SKELETON_SKULL.defaultBlockState());
                    }
                }
            }
            case LODGE -> {
                if (kind == 0) totem(center, Blocks.JUNGLE_LOG.defaultBlockState(), Blocks.CARVED_PUMPKIN.defaultBlockState(), 5);
                else if (kind == 1) {
                    for (var d : Direction.Plane.HORIZONTAL) set(level, center.relative(d, 2), Blocks.CAMPFIRE.defaultBlockState());
                    set(level, center, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                } else pond(Blocks.LILY_PAD.defaultBlockState());
            }
            case GROVE -> {
                if (kind == 0) {
                    for (int dy = 0; dy < 3; dy++) set(level, middle.above(dy), style.pillar());
                    set(level, middle.above(3), style.light());
                } else if (kind == 1) {
                    // An old birch in a ring of flowers.
                    for (int dy = 0; dy < 6; dy++) set(level, center.above(dy), Blocks.BIRCH_LOG.defaultBlockState());
                    for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 4; dy <= 7; dy++) {
                        if (dx * dx + dz * dz + (dy - 5) * (dy - 5) > 6) continue;
                        var pos = center.offset(dx, dy, dz);
                        if (level.getBlockState(pos).isAir()) set(level, pos, Blocks.BIRCH_LEAVES.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
                    }
                    for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                        if ((dx != 0 || dz != 0) && dx * dx + dz * dz <= 5 && random.nextBoolean()) {
                            set(level, center.offset(dx, 0, dz), (random.nextBoolean() ? Blocks.ALLIUM : Blocks.LILY_OF_THE_VALLEY).defaultBlockState());
                        }
                    }
                } else pond(Blocks.LILY_PAD.defaultBlockState());
            }
            case PEAK -> {
                if (kind == 0) {
                    // A giant's statue: a plinth and a figure of stone.
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(level, center.offset(dx, 0, dz), Blocks.STONE_BRICKS.defaultBlockState());
                    for (int dy = 1; dy <= 5; dy++) set(level, center.above(dy), dy == 5 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.POLISHED_ANDESITE.defaultBlockState());
                    set(level, center.offset(1, 4, 0), Blocks.POLISHED_ANDESITE.defaultBlockState());
                    set(level, center.offset(-1, 4, 0), Blocks.POLISHED_ANDESITE.defaultBlockState());
                } else if (kind == 1) {
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(level, center.offset(dx, 0, dz), Blocks.STONE_BRICKS.defaultBlockState());
                    set(level, center.above(), Blocks.CAMPFIRE.defaultBlockState());
                } else {
                    for (int dy = 0; dy < 2 * s; dy++) set(level, middle.above(dy), style.pillar());
                    set(level, middle.above(2 * s), style.light());
                }
            }
            default -> {
                for (int dy = 0; dy < 2 * s; dy++) set(level, middle.above(dy), style.pillar());
                set(level, middle.above(2 * s), style.light());
            }
        }
    }

    private void totem(BlockPos at, BlockState log, BlockState head, int height) {
        for (int dy = 0; dy < height; dy++) set(level, at.above(dy), log);
        set(level, at.above(height), head);
        set(level, at.above(height - 2).east(), Blocks.RED_WALL_BANNER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.EAST));
        set(level, at.above(height - 2).west(), Blocks.RED_WALL_BANNER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.WEST));
    }

    private void pond(BlockState top) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx * dx + dz * dz > 5) continue;
                set(level, center.offset(dx, -2, dz), style.foundation());
                set(level, center.offset(dx, -1, dz), Blocks.WATER.defaultBlockState());
                if (random.nextInt(3) == 0) set(level, center.offset(dx, 0, dz), top);
            }
        }
    }

    /** Lamps, barrels, flowers and the like along the streets, on the free ground beside them. */
    private void streetDecor() {
        var cells = new ArrayList<>(streets.values());
        int every = 9 + random.nextInt(6);
        int counter = random.nextInt(every);
        for (var cell : cells) {
            if (++counter % every != 0) continue;
            for (var d : Direction.Plane.HORIZONTAL) {
                int x = cell[0] + d.getStepX(), z = cell[1] + d.getStepZ();
                long key = key(x, z);
                if (paths.contains(key) || taken.contains(key)) continue;
                int g = ground.at(x, z);
                if (g == GroundMap.WET || Math.abs(g - cell[2]) > 1) continue;
                if (Math.hypot(x - center.getX(), z - center.getZ()) > reach) continue;
                var pos = new BlockPos(x, g, z);
                if (!level.getBlockState(pos).isAir() && !level.getBlockState(pos).canBeReplaced()) continue;
                decorAt(pos);
                taken.add(key);
                break;
            }
        }
    }

    private void decorAt(BlockPos pos) {
        int roll = random.nextInt(5);
        int s = style.scale();
        if (roll <= 1) {
            for (int dy = 0; dy < 2 * s; dy++) set(level, pos.above(dy), style.pillar());
            set(level, pos.above(2 * s), style.light());
            return;
        }
        BlockState state = switch (habitat) {
            case CAMP -> roll == 2 ? Blocks.SKELETON_SKULL.defaultBlockState() : roll == 3 ? Blocks.BARREL.defaultBlockState() : Blocks.HAY_BLOCK.defaultBlockState();
            case LODGE -> roll == 2 ? Blocks.HAY_BLOCK.defaultBlockState() : roll == 3 ? Blocks.POTTED_BAMBOO.defaultBlockState() : Blocks.COMPOSTER.defaultBlockState();
            case GROVE -> roll == 2 ? Blocks.FLOWERING_AZALEA.defaultBlockState() : roll == 3 ? Blocks.POTTED_ALLIUM.defaultBlockState() : Blocks.MOSSY_COBBLESTONE_WALL.defaultBlockState();
            case PEAK -> roll == 2 ? Blocks.STONE_BRICK_WALL.defaultBlockState() : roll == 3 ? Blocks.BARREL.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
            default -> Blocks.BARREL.defaultBlockState();
        };
        set(level, pos, state);
    }

    /** The orcs' log wall around the camp, broken where paths leave. */
    private void palisade() {
        int radius = reach + 3;
        for (double angle = 0; angle < Math.PI * 2; angle += 0.5 / radius) {
            int x = (int) Math.round(center.getX() + Math.cos(angle) * radius);
            int z = (int) Math.round(center.getZ() + Math.sin(angle) * radius);
            boolean gap = false;
            for (int dx = -2; dx <= 2 && !gap; dx++) {
                for (int dz = -2; dz <= 2 && !gap; dz++) gap = paths.contains(key(x + dx, z + dz)) || taken.contains(key(x + dx, z + dz));
            }
            int g = ground.at(x, z);
            if (gap || g == GroundMap.WET) continue;
            for (int dy = 0; dy < 4; dy++) set(level, x, g + dy, z, dy == 3 ? Blocks.SPRUCE_FENCE.defaultBlockState()
                    : Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
        }
        reach = radius;
    }

    /**
     * Giants: plans a level top {@code 6} blocks below the summit's highest point. Only the ground map learns the new
     * heights; the rock is cut by {@link #cutSummit} once the whole village fits, so a rejected site stays untouched.
     * Returns the columns to cut as {x, z, from, to}, or null when there is no summit.
     */
    private List<int[]> planSummit(int x, int z) {
        int top = ground.at(x, z);
        if (top == GroundMap.WET) return null;
        int target = top - 6;
        int radius = 30;
        var cuts = new ArrayList<int[]>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                int g = ground.at(x + dx, z + dz);
                if (g == GroundMap.WET || g <= target) continue;
                cuts.add(new int[] {x + dx, z + dz, target, g + 3});
            }
        }
        for (var cut : cuts) ground.assume(cut[0], cut[1], cut[2]);
        return cuts;
    }

    private void cutSummit(List<int[]> cuts) {
        for (var cut : cuts) {
            for (int y = cut[2]; y < cut[3]; y++) set(level, cut[0], y, cut[1], Blocks.AIR.defaultBlockState());
            set(level, cut[0], cut[2] - 1, cut[1], Blocks.STONE.defaultBlockState());
        }
    }

    private ProceduralSettlement.Layout reject(int x, int z, String reason) {
        com.mojang.logging.LogUtils.getLogger().debug("{} village rejected at {}, {}: {}", habitat.getSerializedName(), x, z, reason);
        return null;
    }

    private static long key(int x, int z) {
        return ChunkPos.asLong(x, z);
    }
}
