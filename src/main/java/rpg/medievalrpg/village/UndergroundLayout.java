package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

import static rpg.medievalrpg.village.ProceduralRooms.Building;
import static rpg.medievalrpg.village.ProceduralRooms.Room;
import static rpg.medievalrpg.village.ProceduralRooms.set;
import static rpg.medievalrpg.village.StarterVillagePlan.Role;

/**
 * A village carved out of the rock: a great hall, four galleries leaving it and rooms on both sides of each gallery,
 * every space lined so that caves, water and lava stay outside. The way in depends on the culture: the dwarves' gate
 * in the side of a mountain, the goblins' sloping tunnel from a mound in the meadow and the dark elves' spiral stair
 * down a shaft. A room is only carved where there is rock enough above it.
 */
final class UndergroundLayout {
    private static final int GALLERY_HEIGHT = 4;
    private static final int SLOT = 10;
    private final ServerLevel level;
    private final Culture.Habitat habitat;
    private final VillageStyle style;
    private final GroundMap ground;
    /**
     * Spaces to carve, by their air: x0, z0, x1, z1, y, height. Each is lined one block around first, all of them, and
     * only then hollowed, so that neighbouring spaces open into each other.
     */
    private final List<int[]> spaces = new ArrayList<>();
    private final List<Room> rooms = new ArrayList<>();
    private final List<Role> roomRoles = new ArrayList<>();
    private final List<BlockPos> lamps = new ArrayList<>();
    private int hallHalf;
    private int hallHeight;
    private int reach;

    UndergroundLayout(ServerLevel level, Culture.Habitat habitat, GroundMap ground) {
        this.level = level;
        this.habitat = habitat;
        this.style = VillageStyle.of(habitat);
        this.ground = ground;
    }

    /**
     * Builds with the hall centred at {@code hall} (the floor people stand on) and the way in towards {@code outward}.
     * {@code gate} is where the way in reaches the open: the mountain foot for a hold, the meadow for a warren and the
     * mouth of the shaft for a cavern. Null, with nothing changed, if the rock cannot hold the hall and the trades.
     */
    ProceduralSettlement.Layout build(BlockPos hall, Direction outward, BlockPos gate, List<Role> roles, int galleryLength) {
        hallHalf = habitat == Culture.Habitat.CAVERN ? 9 : 6;
        hallHeight = habitat == Culture.Habitat.CAVERN ? 10 : 7;
        if (!covered(hall.getX() - hallHalf, hall.getZ() - hallHalf, hall.getX() + hallHalf, hall.getZ() + hallHalf,
                hall.getY() + hallHeight)) {
            return reject(hall, "no rock over the hall");
        }
        spaces.add(new int[]{hall.getX() - hallHalf, hall.getZ() - hallHalf, hall.getX() + hallHalf, hall.getZ() + hallHalf,
                hall.getY(), hallHeight});
        var entry = wayIn(hall, outward, gate);
        if (entry == null) return reject(hall, "no way in");
        // Galleries in the other three directions (and a short one beside the way in), with rooms on both sides.
        var slots = new ArrayList<Room>();
        for (var direction : Direction.Plane.HORIZONTAL) {
            int length = direction == outward ? 0 : galleryLength;
            gallery(hall, direction, length, slots);
        }
        var order = new ArrayList<Role>(roles);
        int civic = (int) roles.stream().filter(role -> role != Role.HOME).count();
        for (var role : order) {
            if (slots.isEmpty()) break;
            var room = slots.removeFirst();
            rooms.add(sized(room, role));
            roomRoles.add(role);
        }
        long placedCivic = roomRoles.stream().filter(role -> role != Role.HOME).count();
        long homes = roomRoles.size() - placedCivic;
        if (placedCivic < civic || homes < Math.max(2, roles.stream().filter(role -> role == Role.HOME).count() / 2)) {
            return reject(hall, "only " + rooms.size() + " of " + roles.size() + " rooms fit");
        }
        // Carve: linings first, then the air, then the rooms' walls and furniture.
        for (var space : spaces) {
            ProceduralRooms.line(level, style, space[0] - 1, space[1] - 1, space[2] + 1, space[3] + 1, space[4], space[5]);
        }
        for (var room : rooms) ProceduralRooms.line(level, style, room.x0(), room.z0(), room.x1(), room.z1(), room.y(), style.height());
        for (var space : spaces) ProceduralRooms.hollow(level, space[0], space[1], space[2], space[3], space[4], space[5]);
        var buildings = new ArrayList<Building>();
        for (int i = 0; i < rooms.size(); i++) {
            var room = rooms.get(i);
            ProceduralRooms.hollow(level, room.x0() + 1, room.z0() + 1, room.x1() - 1, room.z1() - 1, room.y(), style.height());
            ProceduralRooms.dress(level, style, room);
            ProceduralRooms.doorway(level, style, room, habitat != Culture.Habitat.WARREN);
            buildings.add(furnish(roomRoles.get(i), room));
        }
        decorateHall(hall);
        for (var lamp : lamps) {
            if (level.getBlockState(lamp).isAir() && !level.getBlockState(lamp.above()).isAir()) set(level, lamp, style.hangingLight());
        }
        entry.finish().run();
        var patrol = new ArrayList<BlockPos>();
        for (var direction : Direction.Plane.HORIZONTAL) patrol.add(hall.relative(direction, hallHalf - 2));
        int depthBelow = 8;
        int above = Math.max(hallHeight, gate.getY() - hall.getY()) + 10;
        return new ProceduralSettlement.Layout(hall, hall, gate, Math.max(reach, entry.reach()) + 4, depthBelow, above,
                List.copyOf(buildings), patrol);
    }

    /** The way in, planned; {@code finish} decorates its mouth once everything is carved. */
    private record Entry(int reach, Runnable finish) {}

    private Entry wayIn(BlockPos hall, Direction outward, BlockPos gate) {
        return switch (habitat) {
            case CAVERN -> spiral(hall, outward, gate);
            default -> tunnel(hall, outward, gate);
        };
    }

    /**
     * A tunnel from the hall wall out to {@code gate}, three wide: level for a hold (the gate is at the hall's floor),
     * and for a warren level at first, then climbing a block per block to the meadow.
     */
    private Entry tunnel(BlockPos hall, Direction outward, BlockPos gate) {
        int distance = Math.abs((gate.getX() - hall.getX()) * outward.getStepX() + (gate.getZ() - hall.getZ()) * outward.getStepZ());
        int rise = gate.getY() - hall.getY();
        int cells = distance - hallHalf;
        if (cells < 3 || rise < 0 || rise > cells) return null;
        var side = outward.getClockWise();
        var mouth = hall.relative(outward, distance);
        for (int i = 1; i <= cells; i++) {
            var cell = hall.relative(outward, hallHalf + i);
            int y = hall.getY() + Math.max(0, rise - (cells - i));
            var a = cell.relative(side, -1);
            var b = cell.relative(side, 1);
            // Each step of the climb is a short space; the one above it overlaps so the ceiling stays open.
            spaces.add(new int[]{Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()),
                    Math.max(a.getZ(), b.getZ()), y, GALLERY_HEIGHT + 1});
            if (i % 5 == 0) lamps.add(cell.atY(y + GALLERY_HEIGHT));
        }
        int reach = distance + 2;
        return new Entry(reach, () -> {
            // The gate: a frame of trim around the mouth, and for goblins a grassy mound over the last cells.
            var top = mouth.atY(gate.getY());
            for (int offset = -3; offset <= 3; offset++) {
                for (int dy = -1; dy <= GALLERY_HEIGHT + 1; dy++) {
                    if (Math.abs(offset) <= 1 && dy >= 0 && dy < GALLERY_HEIGHT) continue;
                    set(level, top.relative(side, offset).above(dy), style.trim());
                }
            }
            set(level, top.relative(side, -2).above(GALLERY_HEIGHT - 1), style.light());
            set(level, top.relative(side, 2).above(GALLERY_HEIGHT - 1), style.light());
            set(level, top.relative(outward).relative(side, 2).above(1), style.light());
            set(level, top.relative(outward).relative(side, -2).above(1), style.light());
            for (int offset = -1; offset <= 1; offset++) {
                for (int dy = 0; dy < GALLERY_HEIGHT; dy++) {
                    set(level, top.relative(side, offset).above(dy), Blocks.AIR.defaultBlockState());
                    set(level, top.relative(outward).relative(side, offset).above(dy), Blocks.AIR.defaultBlockState());
                }
                set(level, top.relative(outward).relative(side, offset).below(), style.path());
            }
            if (habitat == Culture.Habitat.WARREN) mound(top, outward);
        });
    }

    /** A low grassy hill over the goblins' doorway, so it opens in the side of a mound. */
    private void mound(BlockPos mouth, Direction outward) {
        var center = mouth.relative(outward.getOpposite(), 4);
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                int height = (int) Math.round(GALLERY_HEIGHT + 2 - d * 0.8);
                if (height <= 0) continue;
                int x = center.getX() + dx, z = center.getZ() + dz;
                int g = ground.at(x, z);
                if (g == GroundMap.WET) continue;
                for (int y = g; y < mouth.getY() + height; y++) {
                    var pos = new BlockPos(x, y, z);
                    if (level.getBlockState(pos).isAir() || level.getBlockState(pos).canBeReplaced()) {
                        set(level, pos, y == mouth.getY() + height - 1 ? Blocks.GRASS_BLOCK.defaultBlockState()
                                : Blocks.DIRT.defaultBlockState());
                    }
                }
            }
        }
    }

    /**
     * A shaft beside the hall with a stair winding down its walls: a ring of cells around a solid core, a block lower at
     * every cell, from {@code gate} at the surface to the hall's floor, then a short passage into the hall.
     */
    private Entry spiral(BlockPos hall, Direction outward, BlockPos gate) {
        var core = hall.relative(outward, hallHalf + 6);
        int depth = gate.getY() - hall.getY();
        if (depth < 16) return null;
        // The ring around a 3x3 core: 16 cells, walked clockwise.
        var ring = new ArrayList<int[]>();
        for (int i = -2; i <= 2; i++) ring.add(new int[]{i, -2});
        for (int i = -1; i <= 2; i++) ring.add(new int[]{2, i});
        for (int i = 1; i >= -2; i--) ring.add(new int[]{i, 2});
        for (int i = 1; i >= -1; i--) ring.add(new int[]{-2, i});
        int y = gate.getY();
        int step = 0;
        int[] last = ring.getFirst();
        while (y > hall.getY()) {
            var cell = ring.get(step % ring.size());
            last = cell;
            int x = core.getX() + cell[0], z = core.getZ() + cell[1];
            spaces.add(new int[]{x, z, x, z, y, GALLERY_HEIGHT});
            if (step % 8 == 0) lamps.add(new BlockPos(x, y + GALLERY_HEIGHT - 1, z));
            y--;
            step++;
        }
        // The last cell is at the hall's floor: a passage from it to the hall wall.
        var bottom = new BlockPos(core.getX() + last[0], hall.getY(), core.getZ() + last[1]);
        var toward = outward.getOpposite();
        var side = toward.getClockWise();
        var a = bottom.relative(side, -1);
        int length = Math.abs((bottom.getX() - hall.getX()) * toward.getStepX() + (bottom.getZ() - hall.getZ()) * toward.getStepZ())
                - hallHalf + 1;
        var b = bottom.relative(side, 1).relative(toward, Math.max(1, length));
        spaces.add(new int[]{Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()), hall.getY(), GALLERY_HEIGHT});
        // The core itself is a pillar of trim from top to bottom.
        int top = gate.getY();
        return new Entry(hallHalf + 10, () -> {
            // Nothing of the lining may hang over the mouth of the shaft.
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    for (int py = top; py <= top + GALLERY_HEIGHT + 1; py++) {
                        set(level, core.getX() + dx, py, core.getZ() + dz, Blocks.AIR.defaultBlockState());
                    }
                }
            }
            for (int py = hall.getY(); py <= top; py++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) set(level, core.getX() + dx, py, core.getZ() + dz, style.trim());
                }
            }
            // A ring wall with lamps around the mouth of the shaft.
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != 3) continue;
                    boolean opening = (dx == 0 || dz == 0) && Math.abs(dx + dz) == 3
                            && (dx * outward.getStepX() + dz * outward.getStepZ() == 3);
                    int gx = core.getX() + dx, gz = core.getZ() + dz;
                    if (opening) continue;
                    if (ground.at(gx, gz) == GroundMap.WET) continue;
                    set(level, gx, top, gz, style.wall());
                    if (Math.abs(dx) == 3 && Math.abs(dz) == 3) set(level, gx, top + 1, gz, style.light());
                }
            }
        });
    }

    /** A gallery three wide leaving the hall, and room slots on both sides every {@value #SLOT} blocks. */
    private void gallery(BlockPos hall, Direction direction, int length, List<Room> slots) {
        if (length <= 0) return;
        var side = direction.getClockWise();
        int built = 0;
        for (int i = 1; i <= length; i++) {
            var cell = hall.relative(direction, hallHalf + i);
            if (!covered(cell.getX() - 2, cell.getZ() - 2, cell.getX() + 2, cell.getZ() + 2, hall.getY() + GALLERY_HEIGHT)) break;
            built = i;
        }
        if (built < 6) return;
        var a = hall.relative(direction, hallHalf).relative(side, -1);
        var b = hall.relative(direction, hallHalf + built).relative(side, 1);
        spaces.add(new int[]{Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()),
                Math.max(a.getZ(), b.getZ()), hall.getY(), GALLERY_HEIGHT});
        reach = Math.max(reach, hallHalf + built + 1);
        for (int i = 5; i <= built; i += 6) lamps.add(hall.relative(direction, hallHalf + i).above(GALLERY_HEIGHT - 1));
        for (int i = 4; i + 8 <= built; i += SLOT) {
            for (int sign : new int[]{1, -1}) {
                var door = hall.relative(direction, hallHalf + i + 4).relative(side, 2 * sign);
                var front = sign > 0 ? side.getOpposite() : side;
                var room = Room.facing(door, front, 9, 9);
                if (covered(room.x0(), room.z0(), room.x1(), room.z1(), hall.getY() + style.height())) {
                    slots.add(room);
                    reach = Math.max(reach, hallHalf + i + 10);
                }
            }
        }
    }

    /** A home is a smaller room than a workshop: the same door, two blocks less wide and deep. */
    private Room sized(Room slot, Role role) {
        if (role != Role.HOME) return slot;
        return Room.facing(slot.door(), slot.front(), 7, 7);
    }

    private Building furnish(Role role, Room room) {
        var building = ProceduralRooms.furnish(level, style, role, room, true);
        if (role != Role.FARM) return building;
        // An underground field in the front half of the farm room, under glowing ceiling blocks.
        var front = room.front();
        var back = front.getOpposite();
        var right = front.getClockWise();
        var a = room.door().relative(back, 1).relative(right, -3);
        var b = room.door().relative(back, 4).relative(right, 3);
        int x0 = Math.min(a.getX(), b.getX()), z0 = Math.min(a.getZ(), b.getZ());
        int x1 = Math.max(a.getX(), b.getX()), z1 = Math.max(a.getZ(), b.getZ());
        var crops = new ArrayList<BlockPos>();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean path = x == room.door().getX() || z == room.door().getZ();
                if (path) continue;
                boolean water = (x - x0) % 4 == 1 && (z - z0) % 4 == 1;
                set(level, x, room.y() - 1, z, water ? Blocks.WATER.defaultBlockState() : Blocks.FARMLAND.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
                set(level, x, room.y() - 2, z, style.lining());
                if (!water) {
                    set(level, x, room.y(), z, Blocks.WHEAT.defaultBlockState());
                    crops.add(new BlockPos(x, room.y(), z));
                }
                if ((x + z) % 2 == 0) set(level, x, room.y() + style.height(), z, Blocks.GLOWSTONE.defaultBlockState());
            }
        }
        return new Building(role, room, building.station(), building.beds(), crops);
    }

    private void decorateHall(BlockPos hall) {
        for (int dx : new int[]{-hallHalf + 3, hallHalf - 3}) {
            for (int dz : new int[]{-hallHalf + 3, hallHalf - 3}) {
                for (int dy = 0; dy < hallHeight; dy++) set(level, hall.offset(dx, dy, dz), style.pillar());
            }
        }
        for (int dx = -hallHalf + 1; dx < hallHalf; dx++) {
            for (int dz = -hallHalf + 1; dz < hallHalf; dz++) {
                if ((dx + dz) % 4 == 0 && Math.abs(dx) % 2 == 0) set(level, hall.offset(dx, -1, dz), style.trim());
            }
        }
        var middle = hall.offset(2, 0, 2);
        switch (habitat) {
            case HOLD -> set(level, middle, Blocks.ANVIL.defaultBlockState());
            case WARREN -> set(level, middle, Blocks.CAMPFIRE.defaultBlockState());
            default -> set(level, middle, Blocks.AMETHYST_CLUSTER.defaultBlockState());
        }
        for (int dx = -hallHalf + 2; dx <= hallHalf - 2; dx += 4) {
            for (int dz = -hallHalf + 2; dz <= hallHalf - 2; dz += 4) lamps.add(hall.offset(dx, hallHeight - 1, dz));
        }
    }

    private ProceduralSettlement.Layout reject(BlockPos hall, String reason) {
        com.mojang.logging.LogUtils.getLogger().debug("{} village rejected at {}: {}", habitat.getSerializedName(), hall, reason);
        return null;
    }

    /** Whether every column of the box has its ground at least three blocks above {@code ceiling}. */
    private boolean covered(int x0, int z0, int x1, int z1, int ceiling) {
        for (int x = x0; x <= x1; x += 2) {
            for (int z = z0; z <= z1; z += 2) {
                int g = ground.at(x, z);
                if (g == GroundMap.WET || g < ceiling + 3) return false;
            }
        }
        return true;
    }
}
