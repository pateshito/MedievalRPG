package rpg.medievalrpg.stronghold;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.storage.loot.LootTable;
import rpg.medievalrpg.Medievalrpg;

import java.util.ArrayList;
import java.util.List;

/**
 * A whole stronghold drawn in memory before the world asks for it, as each chunk only takes its own slice. The origin is
 * the middle of the ground: the floor is at height 0 and people stand at 1. Everything is drawn with the gate to the
 * south and turned as it is drawn. What is not drawn is air above the floor and the land's own ground below it.
 */
final class Blueprint {
    /** The block of a wall or a floor at a place: the same place always gets the same one. */
    interface Brush {
        BlockState at(int x, int y, int z);
    }

    record Chest(BlockPos at, ResourceKey<LootTable> loot) {}

    /** What the block at a place keeps inside, if it is neither a chest nor a banner. */
    record Filled(BlockPos at, CompoundTag tag) {}

    record Post(BlockPos at, Faction faction, Faction.Role role, int reach) {}

    /** Where a dragon sleeps. */
    record Nest(BlockPos at, rpg.medievalrpg.dragon.DragonKind kind, int stage) {}

    record Flag(BlockPos at, Faction faction) {}

    /** Somebody of the sea who lives here: whether they build ships, and which way the water is. */
    record Sailor(BlockPos at, boolean builds, Direction sea) {}

    /** One of the pirates who keeps a treasure. */
    record Corsair(BlockPos at, boolean captain, boolean cursed) {}

    /** The ground of what is built half in the water: so far to each side, to the back and to the front. Beyond it there is only what is drawn. */
    record Land(int half, int back, int front) {}

    /** What lies on a column of the slope around the walls: the ground's top block, if it changes, and what stands on it. */
    record Ground(BlockState skin, List<BlockState> above) {}

    private static final int[] TURN_X = {1, 0, -1, 0}, TURN_Z = {0, -1, 0, 1};
    private final Int2ObjectOpenHashMap<short[]> sections = new Int2ObjectOpenHashMap<>();
    private final List<BlockState> palette = new ArrayList<>();
    private final Object2IntOpenHashMap<BlockState> numbers = new Object2IntOpenHashMap<>();
    final List<Chest> chests = new ArrayList<>();
    /** Dispensers: like the chests, but nobody is meant to open them. */
    final List<Chest> traps = new ArrayList<>();
    final List<Filled> filled = new ArrayList<>();
    final List<Post> posts = new ArrayList<>();
    final List<Nest> nests = new ArrayList<>();
    final List<Flag> flags = new ArrayList<>();
    final List<House> houses = new ArrayList<>();
    final List<Sailor> sailors = new ArrayList<>();
    final List<Corsair> corsairs = new ArrayList<>();
    /** Null for what stands on dry land. */
    @org.jetbrains.annotations.Nullable Land land;
    final Long2ObjectOpenHashMap<Ground> grounds = new Long2ObjectOpenHashMap<>();
    private final Rotation turn;
    private final long seed;
    /** How far the levelled ground goes from the middle, and how much farther the slope that joins it to the land. */
    final int pad, slope;
    int bottom, top;

    Blueprint(int pad, int slope, long seed) {
        this.pad = pad;
        this.slope = slope;
        this.seed = seed;
        turn = Rotation.values()[(int) Math.floorMod(seed >> 7, 4L)];
        palette.add(null);
    }

    /** The seed closest to {@code seed} whose stronghold has its gate towards the {@code way}-th side: south, west, north or east. */
    static long facing(long seed, int way) {
        return seed & ~(3L << 7) | (long) way << 7;
    }

    static int gateX(int way) {
        return TURN_Z[way];
    }

    static int gateZ(int way) {
        return TURN_X[way];
    }

    /** The distance from the middle in the metric whose circles are octagons. */
    static double octagon(double x, double z) {
        x = Math.abs(x);
        z = Math.abs(z);
        return Math.max(Math.max(x, z), (x + z) * Math.sqrt(0.5));
    }

    int reach() {
        return pad + slope;
    }

    // ---- reading and writing

    private int turnX(int x, int z) {
        return x * TURN_X[turn.ordinal()] + z * TURN_Z[turn.ordinal()];
    }

    private int turnZ(int x, int z) {
        return -x * TURN_Z[turn.ordinal()] + z * TURN_X[turn.ordinal()];
    }

    /** Where a column of the finished drawing was before it was turned. */
    int drawnX(int x, int z) {
        return x * TURN_X[turn.ordinal()] - z * TURN_Z[turn.ordinal()];
    }

    int drawnZ(int x, int z) {
        return x * TURN_Z[turn.ordinal()] + z * TURN_X[turn.ordinal()];
    }

    private static int section(int x, int y, int z) {
        return ((x >> 4) + 512) << 20 | ((z >> 4) + 512) << 8 | ((y >> 4) + 64);
    }

    private static int cell(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | x & 15;
    }

    /** The block at a place of the finished, turned stronghold, or null where nothing is drawn. */
    BlockState turned(int x, int y, int z) {
        var found = sections.get(section(x, y, z));
        return found == null ? null : palette.get(found[cell(x, y, z)]);
    }

    BlockState get(int x, int y, int z) {
        return turned(turnX(x, z), y, turnZ(x, z));
    }

    void put(int x, int y, int z, BlockState state) {
        if (state == null) return;
        bottom = Math.min(bottom, y);
        top = Math.max(top, y);
        var turned = state.rotate(turn);
        int number = numbers.computeIfAbsent(turned, ignored -> {
            palette.add(turned);
            return palette.size() - 1;
        });
        int tx = turnX(x, z), tz = turnZ(x, z);
        sections.computeIfAbsent(section(tx, y, tz), ignored -> new short[4096])[cell(tx, y, tz)] = (short) number;
    }

    void put(int x, int y, int z, Block block) {
        put(x, y, z, block.defaultBlockState());
    }

    void put(int x, int y, int z, Brush brush) {
        put(x, y, z, brush.at(x, y, z));
    }

    /** Whether there is nothing in the way at a place above the floor. */
    boolean open(int x, int y, int z) {
        var state = get(x, y, z);
        return state == null || state.isAir();
    }

    BlockPos at(int x, int y, int z) {
        return new BlockPos(turnX(x, z), y, turnZ(x, z));
    }

    void chest(int x, int y, int z, Direction facing, String loot) {
        put(x, y, z, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
        chests.add(new Chest(at(x, y, z), loot(loot)));
    }

    void barrel(int x, int y, int z, String loot) {
        put(x, y, z, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        chests.add(new Chest(at(x, y, z), loot(loot)));
    }

    private static ResourceKey<LootTable> loot(String path) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "chests/stronghold/" + path));
    }

    void trap(int x, int y, int z, BlockState dispenser, String loot) {
        put(x, y, z, dispenser);
        traps.add(new Chest(at(x, y, z), loot(loot)));
    }

    /** A trial spawner: {@code all} monsters of the {@code kinds} for one player, {@code together} at once, and two more for each other player. It leaves a seal of the guilds. */
    void spawner(int x, int y, int z, List<String> kinds, int all, int together) {
        put(x, y, z, Blocks.TRIAL_SPAWNER);
        var monsters = new ListTag();
        for (var kind : kinds) {
            var entity = new CompoundTag();
            entity.putString("id", "minecraft:" + kind);
            var data = new CompoundTag();
            data.put("entity", entity);
            monsters.add(weighed(data));
        }
        var rewards = new ListTag();
        rewards.add(weighed(StringTag.valueOf(Medievalrpg.MODID + ":spawners/guild_seal")));
        var config = new CompoundTag();
        config.putFloat("total_mobs", all);
        config.putFloat("simultaneous_mobs", together);
        config.putFloat("total_mobs_added_per_player", 2);
        config.putFloat("simultaneous_mobs_added_per_player", 1);
        config.putInt("ticks_between_spawn", 30);
        config.putInt("spawn_range", 4);
        config.put("spawn_potentials", monsters);
        config.put("loot_tables_to_eject", rewards);
        var tag = new CompoundTag();
        tag.put("normal_config", config);
        tag.putInt("required_player_range", 9);
        filled.add(new Filled(at(x, y, z), tag));
    }

    private static CompoundTag weighed(Tag data) {
        var entry = new CompoundTag();
        entry.put("data", data);
        entry.putInt("weight", 1);
        return entry;
    }

    /** A vault that opens once for each player, with a key of the founders. */
    void vault(int x, int y, int z, Direction facing, String loot) {
        put(x, y, z, Blocks.VAULT.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
        var key = new CompoundTag();
        key.putString("id", Medievalrpg.MODID + ":founder_key");
        key.putInt("count", 1);
        var config = new CompoundTag();
        config.putString("loot_table", loot(loot).location().toString());
        config.put("key_item", key);
        var tag = new CompoundTag();
        tag.put("config", config);
        filled.add(new Filled(at(x, y, z), tag));
    }

    void post(int x, int y, int z, Faction faction, Faction.Role role, int reach) {
        posts.add(new Post(at(x, y, z), faction, role, reach));
    }

    void house(String role, Faction faction, BlockPos door, Direction front, BlockPos station, List<BlockPos> beds, BlockPos from, BlockPos to) {
        BlockPos a = at(from.getX(), 0, from.getZ()), b = at(to.getX(), 0, to.getZ());
        houses.add(new House(role, faction, at(door.getX(), door.getY(), door.getZ()), turn.rotate(front), at(station.getX(), station.getY(), station.getZ()),
                beds.stream().map(bed -> at(bed.getX(), bed.getY(), bed.getZ())).toList(), BlockPos.min(a, b), BlockPos.max(a, b)));
    }

    void sailor(int x, int y, int z, boolean builds) {
        sailors.add(new Sailor(at(x, y, z), builds, turn.rotate(Direction.SOUTH)));
    }

    void nest(int x, int y, int z, rpg.medievalrpg.dragon.DragonKind kind, int stage) {
        nests.add(new Nest(at(x, y, z), kind, stage));
    }

    /** A banner hanging from the wall behind it. */
    void flag(int x, int y, int z, Direction facing, Faction faction) {
        put(x, y, z, (switch (faction) {
            case ORC -> Blocks.RED_WALL_BANNER;
            case GOBLIN -> Blocks.YELLOW_WALL_BANNER;
            case DARK_ELF -> Blocks.PURPLE_WALL_BANNER;
            case TROLL -> Blocks.GREEN_WALL_BANNER;
            case UNDEAD -> Blocks.LIGHT_GRAY_WALL_BANNER;
            case RATMAN -> Blocks.LIME_WALL_BANNER;
            case LIZARDMAN -> Blocks.CYAN_WALL_BANNER;
            case DEMON -> Blocks.BLACK_WALL_BANNER;
        }).defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
        flags.add(new Flag(at(x, y, z), faction));
    }

    /** Changes the slope outside the levelled ground at a column. */
    void ground(int x, int z, BlockState skin, BlockState... above) {
        grounds.put(BlockPos.asLong(turnX(x, z), 0, turnZ(x, z)), new Ground(skin, List.of(above)));
    }

    // ---- brushes

    /** From 0 to 1, always the same at the same place. */
    double noise(int x, int y, int z) {
        long h = seed ^ x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        return ((h ^ h >>> 32) >>> 11) * 0x1.0p-53;
    }

    /** Blocks mixed at random, more of the first ones: the first gets half of the places, the next half of the rest, and so on. */
    Brush mix(Block... blocks) {
        return (x, y, z) -> {
            double n = noise(x, y, z);
            int k = 0;
            for (double left = 0.5; k < blocks.length - 1 && n > left; left += (1 - left) / 2) k++;
            return blocks[k].defaultBlockState();
        };
    }

    static Brush of(Block block) {
        var state = block.defaultBlockState();
        return (x, y, z) -> state;
    }

    static Brush of(BlockState state) {
        return (x, y, z) -> state;
    }

    static final Brush AIR = of(Blocks.AIR);

    // ---- shapes

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, Brush brush) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) put(x, y, z, brush.at(x, y, z));
        }
    }

    void walls(int x0, int y0, int z0, int x1, int y1, int z1, Brush brush) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                put(x, y, z0, brush);
                put(x, y, z1, brush);
            }
            for (int z = z0; z <= z1; z++) {
                put(x0, y, z, brush);
                put(x1, y, z, brush);
            }
        }
    }

    /** A full cylinder. */
    void disc(int cx, int cz, double radius, int y0, int y1, Brush brush) {
        tube(cx, cz, radius, radius + 1, y0, y1, brush);
    }

    /** A hollow cylinder with a wall of {@code thick} blocks. */
    void tube(int cx, int cz, double radius, double thick, int y0, int y1, Brush brush) {
        int r = (int) Math.ceil(radius);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double far = Math.hypot(x, z);
            if (far > radius + 0.4 || far <= radius + 0.4 - thick) continue;
            for (int y = y0; y <= y1; y++) put(cx + x, y, cz + z, brush);
        }
    }

    /** A pointed roof, hollow when it is wide enough. */
    void cone(int cx, int cz, double radius, int y, int height, Brush brush) {
        for (int k = 0; k <= height; k++) {
            double r = radius * Math.pow(1 - k / (double) (height + 1), 0.85);
            tube(cx, cz, r, Math.max(1.7, radius / height + 1.2), y + k, y + k, brush);
        }
    }

    /** What lies between two octagons. */
    void band(double from, double to, int y0, int y1, Brush brush) {
        int r = (int) Math.ceil(to);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double far = octagon(x, z);
            if (far < from || far >= to) continue;
            for (int y = y0; y <= y1; y++) put(x, y, z, brush);
        }
    }

    /** A straight beam from one place to another. */
    void beam(double x0, double y0, double z0, double x1, double y1, double z1, double radius, Brush brush) {
        int steps = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0))) * 2) + 1;
        for (int k = 0; k <= steps; k++) {
            double t = k / (double) steps;
            ball(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, z0 + (z1 - z0) * t, radius, brush);
        }
    }

    void ball(double cx, double cy, double cz, double radius, Brush brush) {
        for (int x = (int) Math.floor(cx - radius); x <= cx + radius + 0.5; x++) for (int y = (int) Math.floor(cy - radius); y <= cy + radius + 0.5; y++) {
            for (int z = (int) Math.floor(cz - radius); z <= cz + radius + 0.5; z++) {
                double dx = x - cx, dy = y - cy, dz = z - cz;
                if (dx * dx + dy * dy + dz * dz <= (radius + 0.3) * (radius + 0.3)) put(x, y, z, brush);
            }
        }
    }

    /** A horn that leans out and curves back up, thinner towards its tip. */
    void horn(double x, double y, double z, double outX, double outZ, double size, double thick, Brush brush) {
        int steps = (int) (size * 3);
        for (int k = 0; k <= steps; k++) {
            double t = k / (double) steps, out = Math.sin(t * Math.PI * 0.75) * size * 0.45;
            ball(x + outX * out, y + t * size, z + outZ * out, Math.max(0.3, thick * (1 - t)), brush);
        }
    }

    static BlockState stairs(Block block, Direction up) {
        return block.defaultBlockState().setValue(StairBlock.FACING, up);
    }

    static BlockState hanging(Block block, Direction up) {
        return stairs(block, up).setValue(StairBlock.HALF, Half.TOP);
    }

    /**
     * Stairs that go round a square of half side {@code half} from the floor at {@code y0} to that at {@code y1} and cut
     * through what is in the way. The last step joins the upper floor where it happens to be.
     */
    void helix(int cx, int cz, int half, int y0, int y1, Block step, Brush landing) {
        int x = -half, z = -half, y = y0;
        var way = Direction.EAST;
        while (true) {
            // The corner first, level with where one comes from.
            step(cx + x, y, cz + z, landing.at(cx + x, y, cz + z), landing);
            for (int k = 1; k < half * 2; k++) {
                x += way.getStepX();
                z += way.getStepZ();
                y++;
                step(cx + x, y, cz + z, stairs(step, way), landing);
                if (y == y1) return;
            }
            x += way.getStepX();
            z += way.getStepZ();
            way = way.getClockWise();
        }
    }

    private void step(int x, int y, int z, BlockState state, Brush under) {
        put(x, y, z, state);
        if (open(x, y - 1, z)) put(x, y - 1, z, under);
        for (int k = 1; k <= 4; k++) put(x, y + k, z, Blocks.AIR);
    }

    /** A roof of two slopes over a rectangle, its ridge along the longer side, with the gables closed by {@code gable}. */
    void gable(int x0, int z0, int x1, int z1, int y, boolean ridgeX, Block roof, Brush full, Brush gable) {
        int span = ridgeX ? z1 - z0 : x1 - x0;
        for (int k = 0; k * 2 <= span + 2; k++) {
            int a = (ridgeX ? z0 : x0) - 1 + k, b = (ridgeX ? z1 : x1) + 1 - k;
            for (int along = (ridgeX ? x0 : z0) - 1; along <= (ridgeX ? x1 : z1) + 1; along++) {
                if (a == b) put(ridgeX ? along : a, y + k, ridgeX ? a : along, full);
                else {
                    put(ridgeX ? along : a, y + k, ridgeX ? a : along, stairs(roof, ridgeX ? Direction.SOUTH : Direction.EAST));
                    put(ridgeX ? along : b, y + k, ridgeX ? b : along, stairs(roof, ridgeX ? Direction.NORTH : Direction.WEST));
                }
            }
            for (int across = a + 1; across < b; across++) for (int end : new int[] {ridgeX ? x0 : z0, ridgeX ? x1 : z1}) {
                put(ridgeX ? end : across, y + k, ridgeX ? across : end, gable);
            }
        }
    }
}
