package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import rpg.medievalrpg.npc.Conquest;
import rpg.medievalrpg.village.ProceduralRooms.Room;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Works out, block by block, a house like those of any people, for whoever is going to raise it little by little. */
public final class HouseBuilder {
    /** The most the ground may fall under a house, and how far it may be cut into a hill. */
    private static final int SLOPE = 5, HILL = 4;

    private HouseBuilder() {}

    /** How wide and how deep a house of {@code habitat} is, or a workshop. */
    public static int[] size(Culture.Habitat habitat, boolean shop) {
        int more = habitat == Culture.Habitat.PEAK ? 3 : habitat == Culture.Habitat.HOLD || habitat == Culture.Habitat.WARREN || habitat == Culture.Habitat.WORKSHOP ? -1 : 0;
        return shop ? new int[]{9 + Math.max(0, more), 9 + Math.max(0, more)} : new int[]{8 + more, 8 + more};
    }

    private static Room room(Culture.Habitat habitat, BlockPos door, Direction front, boolean shop) {
        var size = size(habitat, shop);
        return Room.facing(door, front, size[0], size[1]);
    }

    /** The corners of the ground it takes. */
    public static int[] ground(Culture.Habitat habitat, BlockPos door, Direction front, boolean shop) {
        return room(habitat, door, front, shop).workArea();
    }

    /** Why it cannot be raised there, as a key, or empty: somebody has built there, there is water or the ground is too steep. */
    public static String why(ServerLevel level, Culture.Habitat habitat, BlockPos door, Direction front, boolean shop) {
        var room = room(habitat, door, front, shop);
        // Whoever comes out has to have somewhere to go.
        for (int up = 0; up < 2; up++) if (level.getBlockState(door.relative(front).above(up)).isSolid()) return "steep";
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
            boolean land = false;
            for (int y = room.y() + 14; y >= room.y() - SLOPE - 1; y--) {
                var pos = new BlockPos(x, y, z);
                if (!level.isLoaded(pos)) return "far";
                var state = level.getBlockState(pos);
                if (state.isAir()) continue;
                if (!state.getFluidState().isEmpty()) return "water";
                if (state.hasBlockEntity() || Conquest.built(state)) return "built";
                if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.getCollisionShape(level, pos).isEmpty()) continue;
                if (y > room.y() + HILL - 1) return "steep";
                land = true;
                break;
            }
            if (!land) return "steep";
        }
        return "";
    }

    /**
     * The blocks of the house whose door is at {@code door}, looking {@code front}, from the ground up. A home has two beds
     * and its things; a workshop has {@code station} at the back and {@code things} along its walls. The world is left as it was.
     */
    public static Map<BlockPos, BlockState> draw(ServerLevel level, Culture.Habitat habitat, BlockPos door, Direction front, boolean shop, List<BlockState> things, int beds, RandomSource random) {
        var room = room(habitat, door, front, shop);
        var style = VillageStyle.of(habitat);
        var before = new LinkedHashMap<BlockPos, BlockState>();
        var after = new HashMap<BlockPos, BlockState>();
        ProceduralRooms.drawing = before;
        try {
            ProceduralRooms.joining(new java.util.ArrayList<>(), () -> {
                RaceHouses.house(level, style, RaceHouses.pick(habitat, random), room, room.y() - SLOPE, true, random);
                ProceduralRooms.doorway(level, style, room, true);
                if (shop) furnish(level, style, room, things, beds);
                else {
                    ProceduralRooms.furnish(level, style, StarterVillagePlan.Role.HOME, room, false);
                    RaceHouses.decorate(level, habitat, StarterVillagePlan.Role.HOME, room, random);
                }
                ProceduralRooms.settle(level);
            });
            before.keySet().forEach(pos -> after.put(pos, level.getBlockState(pos)));
        } finally {
            ProceduralRooms.drawing = null;
            for (var pos : before.keySet()) if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity chest) {
                chest.setLootTable(null, 0);
                chest.clearContent();
            }
            before.forEach((pos, state) -> level.setBlock(pos, state, ProceduralRooms.FLAGS));
        }
        var plan = new LinkedHashMap<BlockPos, BlockState>();
        // Those that hang from others go last, and so do doors and beds; the rest from the ground up.
        var order = new java.util.ArrayList<>(before.keySet());
        order.sort(java.util.Comparator.comparing((BlockPos pos) -> late(after.get(pos))).thenComparing(BlockPos::getY).thenComparing(BlockPos::getX).thenComparing(BlockPos::getZ));
        for (var pos : order) if (after.get(pos) != before.get(pos)) plan.put(pos, after.get(pos));
        return plan;
    }

    private static boolean late(BlockState state) {
        return !state.isAir() && (!state.blocksMotion() || state.hasBlockEntity() || state.is(BlockTags.DOORS) || state.is(BlockTags.BEDS) || state.is(BlockTags.TRAPDOORS));
    }

    /** The first of {@code things} against the wall at the back, where whoever comes in sees it; then beds, and the others around. */
    private static void furnish(ServerLevel level, VillageStyle style, Room room, List<BlockState> things, int beds) {
        var front = room.front();
        var back = front.getOpposite();
        var right = front.getClockWise();
        int depth = RaceHouses.depth(room), width = RaceHouses.width(room), side = width / 2 - 1, other = width - width / 2 - 1;
        var middle = room.door().relative(back, depth - 1);
        put(level, middle, things.getFirst(), front);
        var spots = new java.util.ArrayList<BlockPos>();
        for (int bed = 0; bed < beds; bed++) {
            // Along the side walls, from the back.
            boolean left = bed % 2 == 0;
            var head = middle.relative(right, left ? -other : side).relative(front, bed / 2 * 3);
            ProceduralRooms.bed(level, style, head, front);
        }
        for (int d = depth - 1; d >= 2; d--) {
            spots.add(room.door().relative(back, d).relative(right, side));
            spots.add(room.door().relative(back, d).relative(right, -other));
        }
        for (int s = 1; s < Math.min(side, other); s++) {
            spots.add(middle.relative(right, s));
            spots.add(middle.relative(right, -s));
        }
        int next = 0;
        for (var thing : things.subList(1, things.size())) {
            while (next < spots.size() && !level.getBlockState(spots.get(next)).isAir()) next++;
            if (next >= spots.size()) break;
            var at = spots.get(next++);
            var way = !room.inside(at.relative(right).getX(), at.relative(right).getZ()) ? right.getOpposite() : !room.inside(at.relative(right.getOpposite()).getX(), at.relative(right.getOpposite()).getZ()) ? right : front;
            if (thing.is(BlockTags.FLOWER_POTS)) {
                // Not on the floor: somebody would step on it.
                put(level, at, style.floor().is(BlockTags.PLANKS) ? style.floor() : Blocks.SPRUCE_PLANKS.defaultBlockState(), way);
                at = at.above();
            }
            put(level, at, thing, way);
        }
        var lamp = room.door().relative(back, depth / 2).above(2);
        for (int up = 0; up < 12 && level.getBlockState(lamp.above()).isAir(); up++) lamp = lamp.above();
        if (level.getBlockState(lamp).isAir() && !level.getBlockState(lamp.above()).isAir()) ProceduralRooms.set(level, lamp, style.hangingLight());
    }

    private static void put(ServerLevel level, BlockPos pos, BlockState state, Direction facing) {
        if (state.hasProperty(HorizontalDirectionalBlock.FACING)) state = state.setValue(HorizontalDirectionalBlock.FACING, facing);
        else if (state.hasProperty(BlockStateProperties.FACING)) state = state.setValue(BlockStateProperties.FACING, facing);
        ProceduralRooms.set(level, pos, state);
    }
}
