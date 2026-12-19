package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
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
 * A village carved out of the rock, different every time: a great hall of a random size, galleries leaving it that
 * wind, branch and go down stairs to lower levels, rooms of different sizes on both sides, and special places at the
 * ends of some galleries (the dwarves' forges, chasms and pillared halls; the goblins' mushroom gardens, ponds and junk
 * heaps; the dark elves' crystal grottoes, lakes and glowing gardens). Every space is lined so that caves, water and
 * lava stay outside. The way in depends on the culture: the dwarves' gate in the side of a mountain, the goblins'
 * sloping tunnel from a mound in the meadow and the dark elves' spiral stair down a shaft. Nothing is carved where
 * there is not rock enough above it.
 */
final class UndergroundLayout {
    private static final int GALLERY_HEIGHT = 4;
    private static final int SLOT = 10;
    private final ServerLevel level;
    private final Culture.Habitat habitat;
    private final VillageStyle style;
    private final GroundMap ground;
    private final RandomSource random;
    /**
     * Spaces to carve, by their air: x0, z0, x1, z1, y, height. Each is lined one block around first, all of them, and
     * only then hollowed, so that neighbouring spaces open into each other.
     */
    private final List<int[]> spaces = new ArrayList<>();
    private final List<Room> rooms = new ArrayList<>();
    private final List<Role> roomRoles = new ArrayList<>();
    private final List<BlockPos> lamps = new ArrayList<>();
    /** Columns already planned: the air of spaces and the whole of rooms, walls included. */
    private final Set<Long> occupied = new HashSet<>();
    /** Special places, decorated once everything is carved. */
    private final List<Runnable> features = new ArrayList<>();
    private final List<Room> slots = new ArrayList<>();
    private final List<long[]> placeBoxes = new ArrayList<>();
    private final List<End> ends = new ArrayList<>();
    private int hallHalf;
    private int hallHeight;
    private int reach;
    private int featureBudget;
    private BlockPos hallCentre;

    UndergroundLayout(ServerLevel level, Culture.Habitat habitat, GroundMap ground, RandomSource random) {
        this.level = level;
        this.habitat = habitat;
        this.style = VillageStyle.of(habitat);
        this.ground = ground;
        this.random = random;
    }

    /**
     * Builds with the hall centred at {@code hall} (the floor people stand on) and the way in towards {@code outward}.
     * {@code gate} is where the way in reaches the open: the mountain foot for a hold, the meadow for a warren and the
     * mouth of the shaft for a cavern. Null, with nothing changed, if the rock cannot hold the hall and the trades.
     */
    ProceduralSettlement.Layout build(BlockPos hall, Direction outward, BlockPos gate, List<Role> roles, int galleryLength) {
        boolean cavern = habitat == Culture.Habitat.CAVERN;
        hallCentre = hall;
        hallHalf = cavern ? 8 + random.nextInt(3) : 5 + random.nextInt(3);
        hallHeight = cavern ? 9 + random.nextInt(4) : 6 + random.nextInt(3);
        featureBudget = galleryLength >= 60 ? 4 : 2;
        if (!covered(hall.getX() - hallHalf, hall.getZ() - hallHalf, hall.getX() + hallHalf, hall.getZ() + hallHalf,
                hall.getY() + hallHeight)) {
            return reject(hall, "no rock over the hall");
        }
        addSpace(hall.getX() - hallHalf, hall.getZ() - hallHalf, hall.getX() + hallHalf, hall.getZ() + hallHalf,
                hall.getY(), hallHeight);
        var entry = wayIn(hall, outward, gate);
        if (entry == null) return reject(hall, "no way in");
        // Galleries leave the hall in the other directions, in a random order; most of them, at least two.
        var directions = new ArrayList<Direction>();
        for (var direction : Direction.Plane.HORIZONTAL) if (direction != outward) directions.add(direction);
        java.util.Collections.shuffle(directions, new java.util.Random(random.nextLong()));
        int started = 0;
        for (var direction : directions) {
            if (started >= 2 && random.nextInt(4) == 0) continue;
            int offset = random.nextInt(3) - 1;
            var start = hall.relative(direction, hallHalf + 1).relative(direction.getClockWise(), offset * (hallHalf / 2));
            branch(start, direction, hall.getY(), galleryLength, 0);
            started++;
        }
        // Not enough rooms yet: the galleries left out are tried too.
        for (var direction : directions) {
            if (slots.size() >= roles.size()) break;
            branch(hall.relative(direction, hallHalf + 1), direction, hall.getY(), galleryLength / 2, 1);
        }
        java.util.Collections.shuffle(slots, new java.util.Random(random.nextLong()));
        // Trades nearest the hall, homes further in.
        slots.sort(java.util.Comparator.comparingDouble(room -> room.door().distSqr(hall)));
        var order = new ArrayList<Role>(roles);
        order.sort(java.util.Comparator.comparing(role -> role == Role.HOME));
        int civic = (int) roles.stream().filter(role -> role != Role.HOME).count();
        for (var role : order) {
            if (slots.isEmpty()) break;
            var room = slots.removeFirst();
            rooms.add(sized(room, role));
            roomRoles.add(role);
        }
        // Slots left over give their rock back, for the special places.
        for (var unused : slots) {
            for (int x = unused.x0(); x <= unused.x1(); x++) for (int z = unused.z0(); z <= unused.z1(); z++) occupied.remove(key(x, z));
        }
        places(hall);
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
            RaceHouses.dressCarved(level, style, habitat, room, random);
            ProceduralRooms.doorway(level, style, room, habitat != Culture.Habitat.WARREN || random.nextBoolean());
            buildings.add(furnish(roomRoles.get(i), room));
            RaceHouses.decorate(level, habitat, roomRoles.get(i), room, random);
        }
        decorateHall(hall);
        features.forEach(Runnable::run);
        for (var lamp : lamps) {
            if (level.getBlockState(lamp).isAir() && !level.getBlockState(lamp.above()).isAir()) set(level, lamp, style.hangingLight());
        }
        entry.finish().run();
        if (System.getenv("MEDIEVALRPG_DEVVILLAGE") != null) savePlan(hall);
        com.mojang.logging.LogUtils.getLogger().debug("{} village: hall {}x{}, {} spaces, {} rooms, {} special places, {} levels down",
                habitat.getSerializedName(), hallHalf * 2 + 1, hallHeight, spaces.size(), rooms.size(), placeBoxes.size(),
                lowest(hall) / 5);
        var patrol = new ArrayList<BlockPos>();
        for (var direction : Direction.Plane.HORIZONTAL) patrol.add(hall.relative(direction, hallHalf - 2));
        int depthBelow = 8 + lowest(hall);
        int above = Math.max(hallHeight, gate.getY() - hall.getY()) + 10;
        return new ProceduralSettlement.Layout(hall, hall, gate, Math.max(reach, entry.reach()) + 4, depthBelow, above,
                List.copyOf(buildings), patrol);
    }

    /**
     * Development aid: the plan seen from above in run/screenshots/dev_plan.png. Spaces grey, lighter the higher they
     * are; rooms brown with their door white; special places purple; the hall's centre red.
     */
    private void savePlan(BlockPos hall) {
        int radius = reach + 4, scale = 4, size = radius * 2 + 1;
        var image = new java.awt.image.BufferedImage(size * scale, size * scale, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.util.function.BiConsumer<long[], Integer> paint = (box, colour) -> {
            for (long x = box[0]; x <= box[2]; x++) {
                for (long z = box[1]; z <= box[3]; z++) {
                    int px = (int) (x - hall.getX() + radius), pz = (int) (z - hall.getZ() + radius);
                    if (px < 0 || pz < 0 || px >= size || pz >= size) continue;
                    for (int i = 0; i < scale; i++) for (int j = 0; j < scale; j++) image.setRGB(px * scale + i, pz * scale + j, colour);
                }
            }
        };
        for (var space : spaces) {
            int grey = Math.max(60, Math.min(230, 170 + (space[4] - hall.getY()) * 6));
            paint.accept(new long[]{space[0], space[1], space[2], space[3]}, (grey << 16) | (grey << 8) | grey);
        }
        for (var place : placeBoxes) paint.accept(place, 0x8040C0);
        for (var room : rooms) {
            paint.accept(new long[]{room.x0(), room.z0(), room.x1(), room.z1()}, 0x6E4B2A);
            paint.accept(new long[]{room.x0() + 1, room.z0() + 1, room.x1() - 1, room.z1() - 1}, 0xA0522D);
            paint.accept(new long[]{room.door().getX(), room.door().getZ(), room.door().getX(), room.door().getZ()}, 0xFFFFFF);
        }
        paint.accept(new long[]{hall.getX(), hall.getZ(), hall.getX(), hall.getZ()}, 0xFF0000);
        try {
            var out = new java.io.File("screenshots");
            out.mkdirs();
            javax.imageio.ImageIO.write(image, "png", new java.io.File(out, "dev_plan.png"));
        } catch (java.io.IOException exception) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not save the village plan", exception);
        }
    }

    /** How far below the hall the lowest space reaches. */
    private int lowest(BlockPos hall) {
        int low = 0;
        for (var space : spaces) low = Math.max(low, hall.getY() - space[4]);
        return low;
    }

    private static long key(int x, int z) {
        return ChunkPos.asLong(x, z);
    }

    private void addSpace(int x0, int z0, int x1, int z1, int y, int height) {
        spaces.add(new int[]{Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1), y, height});
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) occupied.add(key(x, z));
        }
        reach = Math.max(reach, (int) Math.ceil(Math.max(Math.hypot(x0 - hallCentre.getX(), z0 - hallCentre.getZ()),
                Math.hypot(x1 - hallCentre.getX(), z1 - hallCentre.getZ()))) + 2);
    }

    /** Whether the box (and the lining around it) is free, leaving out the rows next to where it is entered from. */
    private boolean free(int x0, int z0, int x1, int z1, Direction from, int skip) {
        int ax = Math.min(x0, x1) - 1, bx = Math.max(x0, x1) + 1, az = Math.min(z0, z1) - 1, bz = Math.max(z0, z1) + 1;
        for (int x = ax; x <= bx; x++) {
            for (int z = az; z <= bz; z++) {
                if (from != null) {
                    // Distance from the side it is entered by.
                    int along = switch (from) {
                        case NORTH -> z - az;
                        case SOUTH -> bz - z;
                        case WEST -> x - ax;
                        default -> bx - x;
                    };
                    if (along < skip) continue;
                }
                if (occupied.contains(key(x, z))) return false;
            }
        }
        return true;
    }

    /**
     * A winding gallery from {@code start} (the first cell past where it leaves), heading {@code direction}: straight
     * runs with rooms on both sides, turns, side branches, now and then a stair down to a lower level, and maybe a
     * special place at its end.
     */
    private void branch(BlockPos start, Direction direction, int y, int budget, int depth) {
        var pos = start.atY(y);
        int walked = 0;
        boolean descended = false;
        while (walked < budget) {
            if (walked > 0 && !descended && depth < 2 && random.nextInt(5) == 0) {
                var below = stair(pos, direction);
                if (below != null) {
                    pos = below;
                    descended = true;
                    walked += 6;
                    continue;
                }
            }
            int length = Math.min(8 + random.nextInt(14), budget - walked);
            int built = segment(pos, direction, length);
            if (built < 4) {
                // Blocked: try turning before giving up.
                ends.add(new End(pos.relative(direction.getOpposite()), direction));
                boolean turned = false;
                for (var sideways : random.nextBoolean() ? new Direction[]{direction.getClockWise(), direction.getCounterClockWise()}
                        : new Direction[]{direction.getCounterClockWise(), direction.getClockWise()}) {
                    var from = pos.relative(direction.getOpposite()).relative(sideways, 2);
                    int tried = segment(from, sideways, Math.min(10, budget - walked));
                    if (tried >= 4) {
                        direction = sideways;
                        pos = from.relative(sideways, tried);
                        walked += tried;
                        turned = true;
                        break;
                    }
                }
                if (!turned) break;
                continue;
            }
            var end = pos.relative(direction, built - 1);
            walked += built;
            ends.add(new End(end, direction));
            if (built < length) return;
            // A side branch now and then, and a turn or straight on.
            if (depth < 2 && random.nextInt(3) == 0) {
                var sideways = random.nextBoolean() ? direction.getClockWise() : direction.getCounterClockWise();
                branch(end.relative(sideways, 2), sideways, end.getY(), (budget - walked) / 2 + 8, depth + 1);
            }
            int turn = random.nextInt(5);
            if (turn <= 1) direction = direction.getClockWise();
            else if (turn <= 3) direction = direction.getCounterClockWise();
            pos = turn <= 3 ? end.relative(direction, 2) : end.relative(direction);
        }
    }

    /** The last cell of a run of gallery and the way it was going: where a special place may open. */
    private record End(BlockPos cell, Direction direction) {}

    /** A straight run of gallery from {@code pos}: as long as it is free and under rock, up to {@code length}. */
    private int segment(BlockPos pos, Direction direction, int length) {
        var side = direction.getClockWise();
        int built = 0;
        for (int i = 0; i < length; i++) {
            var cell = pos.relative(direction, i);
            var a = cell.relative(side, -1);
            var b = cell.relative(side, 1);
            if (!covered(cell.getX() - 2, cell.getZ() - 2, cell.getX() + 2, cell.getZ() + 2, cell.getY() + GALLERY_HEIGHT)) break;
            if (!free(a.getX(), a.getZ(), b.getX(), b.getZ(), i == 0 ? direction.getOpposite() : null, 2)) break;
            built = i + 1;
        }
        if (built < 4) return built;
        var a = pos.relative(side, -1);
        var b = pos.relative(direction, built - 1).relative(side, 1);
        addSpace(a.getX(), a.getZ(), b.getX(), b.getZ(), pos.getY(), GALLERY_HEIGHT);
        for (int i = 3; i < built; i += 6) lamps.add(pos.relative(direction, i).above(GALLERY_HEIGHT - 1));
        // Rooms on both sides, of different sizes.
        for (int i = 1; i + 7 <= built; i += SLOT) {
            for (int sign : new int[]{1, -1}) {
                if (random.nextInt(6) == 0) continue;
                int width = 7 + random.nextInt(3) + Math.min(0, style.stature().room);
                int depth = 7 + random.nextInt(4) + style.stature().room;
                var door = pos.relative(direction, i + width / 2).relative(side, 2 * sign);
                var front = sign > 0 ? side.getOpposite() : side;
                var room = Room.facing(door, front, width, depth);
                if (!covered(room.x0(), room.z0(), room.x1(), room.z1(), pos.getY() + style.height())) continue;
                if (!roomFree(room)) continue;
                for (int x = room.x0(); x <= room.x1(); x++) for (int z = room.z0(); z <= room.z1(); z++) occupied.add(key(x, z));
                slots.add(room);
                reach = Math.max(reach, (int) Math.ceil(Math.max(Math.hypot(room.x0() - hallCentre.getX(), room.z0() - hallCentre.getZ()),
                        Math.hypot(room.x1() - hallCentre.getX(), room.z1() - hallCentre.getZ()))) + 2);
            }
        }
        return built;
    }

    private boolean roomFree(Room room) {
        for (int x = room.x0(); x <= room.x1(); x++) {
            for (int z = room.z0(); z <= room.z1(); z++) if (occupied.contains(key(x, z))) return false;
        }
        return true;
    }

    /** Six steps down, a block a step, as a short space each; returns where the gallery goes on, or null. */
    private BlockPos stair(BlockPos pos, Direction direction) {
        var side = direction.getClockWise();
        int steps = 6;
        for (int i = 0; i < steps; i++) {
            var cell = pos.relative(direction, i).below(i);
            var a = cell.relative(side, -1);
            var b = cell.relative(side, 1);
            if (!covered(cell.getX() - 2, cell.getZ() - 2, cell.getX() + 2, cell.getZ() + 2, cell.getY() + GALLERY_HEIGHT + 1)) return null;
            if (!free(a.getX(), a.getZ(), b.getX(), b.getZ(), i == 0 ? direction.getOpposite() : null, 2)) return null;
            if (cell.getY() < level.getMinBuildHeight() + 8) return null;
        }
        for (int i = 0; i < steps; i++) {
            var cell = pos.relative(direction, i).below(i);
            var a = cell.relative(side, -1);
            var b = cell.relative(side, 1);
            // Each step overlaps the one above it, so the ceiling stays open.
            addSpace(a.getX(), a.getZ(), b.getX(), b.getZ(), cell.getY(), GALLERY_HEIGHT + 1);
            if (i == 3) lamps.add(cell.above(GALLERY_HEIGHT));
        }
        return pos.relative(direction, steps).below(steps - 1);
    }

    /**
     * Special places of the culture opening off the ends of the galleries (straight on or to a side), the far ends
     * first, through a short passage, wherever there is room and rock for them.
     */
    private void places(BlockPos hall) {
        var order = new ArrayList<>(ends);
        java.util.Collections.shuffle(order, new java.util.Random(random.nextLong()));
        order.sort(java.util.Comparator.comparingDouble(end -> -end.cell().distSqr(hall)));
        for (var end : order) {
            if (featureBudget <= 0) return;
            var tries = new Direction[]{end.direction(), end.direction().getClockWise(), end.direction().getCounterClockWise()};
            for (var direction : tries) {
                // From the gallery's last cell: past its side wall when turning, past its end when straight on.
                var entrance = end.cell().relative(direction, direction == end.direction() ? 1 : 2);
                if (feature(entrance, direction)) break;
            }
        }
    }

    /** A special place reached by a two-block passage from {@code entrance}, heading {@code direction}. */
    private boolean feature(BlockPos entrance, Direction direction) {
        if (featureBudget <= 0) return false;
        int half = 4 + random.nextInt(3);
        int height = habitat == Culture.Habitat.CAVERN ? 7 + random.nextInt(3) : 5 + random.nextInt(2);
        var side = direction.getClockWise();
        var passageEnd = entrance.relative(direction, 1);
        var a = entrance.relative(side, -1);
        var b = passageEnd.relative(side, 1);
        var centre = passageEnd.relative(direction, half + 1);
        int x0 = centre.getX() - half, z0 = centre.getZ() - half, x1 = centre.getX() + half, z1 = centre.getZ() + half;
        if (!covered(x0, z0, x1, z1, entrance.getY() + height)) return false;
        if (!covered(a.getX(), a.getZ(), b.getX(), b.getZ(), entrance.getY() + GALLERY_HEIGHT)) return false;
        if (!free(a.getX(), a.getZ(), b.getX(), b.getZ(), direction.getOpposite(), 2)) return false;
        if (!free(x0, z0, x1, z1, null, 0)) return false;
        addSpace(a.getX(), a.getZ(), b.getX(), b.getZ(), entrance.getY(), GALLERY_HEIGHT);
        addSpace(x0, z0, x1, z1, entrance.getY(), height);
        featureBudget--;
        placeBoxes.add(new long[]{x0, z0, x1, z1});
        if (System.getenv("MEDIEVALRPG_DEVVILLAGE") != null) {
            // Development aid: where the screenshots look at a special place from, standing in its passage.
            System.setProperty("medievalrpg.devplace", entrance.getX() + " " + (entrance.getY() + 1) + " " + entrance.getZ()
                    + " " + direction.toYRot());
        }
        int kind = random.nextInt(3);
        int y = entrance.getY();
        features.add(() -> UndergroundPlaces.decorate(level, style, habitat, kind, x0, z0, x1, z1, y, height, direction, random));
        return true;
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
            addSpace(a.getX(), a.getZ(), b.getX(), b.getZ(), y, GALLERY_HEIGHT + 1);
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
            addSpace(x, z, x, z, y, GALLERY_HEIGHT);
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
        addSpace(a.getX(), a.getZ(), b.getX(), b.getZ(), hall.getY(), GALLERY_HEIGHT);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) occupied.add(key(core.getX() + dx, core.getZ() + dz));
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

    /** A home is a smaller room than a workshop: the same door, two blocks less wide and deep. */
    private Room sized(Room slot, Role role) {
        if (role != Role.HOME) return slot;
        int width = Math.max(6, RaceHouses.width(slot) - 1);
        int depth = Math.max(6, RaceHouses.depth(slot) - 1);
        return Room.facing(slot.door(), slot.front(), width, depth);
    }

    /** The great hall: pillars, a patterned floor, lamps and a centrepiece that changes from village to village. */
    private void decorateHall(BlockPos hall) {
        int inset = 2;
        boolean ring = random.nextBoolean() && hallHalf >= 7;
        for (int dx = -hallHalf + inset; dx <= hallHalf - inset; dx++) {
            for (int dz = -hallHalf + inset; dz <= hallHalf - inset; dz++) {
                boolean corner = Math.abs(dx) == hallHalf - inset && Math.abs(dz) == hallHalf - inset;
                boolean ringed = ring && (Math.abs(dx) == hallHalf - inset || Math.abs(dz) == hallHalf - inset)
                        && Math.floorMod(dx + dz, 4) == 0;
                if (corner || ringed) {
                    for (int dy = 0; dy < hallHeight; dy++) set(level, hall.offset(dx, dy, dz), style.pillar());
                }
            }
        }
        int pattern = random.nextInt(3);
        for (int dx = -hallHalf + 1; dx < hallHalf; dx++) {
            for (int dz = -hallHalf + 1; dz < hallHalf; dz++) {
                boolean mark = switch (pattern) {
                    case 0 -> (dx + dz) % 4 == 0 && Math.abs(dx) % 2 == 0;
                    case 1 -> Math.max(Math.abs(dx), Math.abs(dz)) % 3 == 0;
                    default -> Math.abs(dx) == Math.abs(dz);
                };
                if (mark) set(level, hall.offset(dx, -1, dz), style.trim());
            }
        }
        int kind = random.nextInt(3);
        switch (habitat) {
            case HOLD -> {
                if (kind == 0) {
                    set(level, hall, Blocks.ANVIL.defaultBlockState());
                    set(level, hall.east(), Blocks.BLAST_FURNACE.defaultBlockState());
                } else if (kind == 1) {
                    // A statue of a dwarf king: a plinth, a body and a golden crown.
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(level, hall.offset(dx, 0, dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    set(level, hall.above(), Blocks.DEEPSLATE_BRICKS.defaultBlockState());
                    set(level, hall.above(2), Blocks.CHISELED_DEEPSLATE.defaultBlockState());
                    set(level, hall.above(3), Blocks.GOLD_BLOCK.defaultBlockState());
                } else {
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(level, hall.offset(dx, 0, dz),
                            dx == 0 && dz == 0 ? Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3)
                                    : Blocks.POLISHED_BLACKSTONE_BRICK_WALL.defaultBlockState());
                }
            }
            case WARREN -> {
                if (kind == 0) set(level, hall, Blocks.CAMPFIRE.defaultBlockState());
                else if (kind == 1) {
                    for (int dy = 0; dy < 3; dy++) set(level, hall.above(dy), Blocks.MUSHROOM_STEM.defaultBlockState());
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(level, hall.offset(dx, 3, dz), Blocks.RED_MUSHROOM_BLOCK.defaultBlockState());
                } else {
                    for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (random.nextInt(3) > 0) set(level, hall.offset(dx, 0, dz), Blocks.BARREL.defaultBlockState());
                    set(level, hall.above(), Blocks.CHEST.defaultBlockState());
                }
            }
            default -> {
                if (kind == 0) {
                    set(level, hall, Blocks.BUDDING_AMETHYST.defaultBlockState());
                    set(level, hall.above(), Blocks.AMETHYST_CLUSTER.defaultBlockState());
                } else if (kind == 1) {
                    set(level, hall, Blocks.SOUL_CAMPFIRE.defaultBlockState());
                } else {
                    for (int dy = 0; dy < hallHeight - 3; dy++) set(level, hall.above(dy), dy % 3 == 2 ? Blocks.AMETHYST_BLOCK.defaultBlockState() : Blocks.CRYING_OBSIDIAN.defaultBlockState());
                }
            }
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
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x += 2) {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z += 2) {
                int g = ground.at(x, z);
                if (g == GroundMap.WET || g < ceiling + 3) return false;
            }
        }
        return true;
    }
}
