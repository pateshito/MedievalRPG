package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

import java.util.List;

import static rpg.medievalrpg.village.ProceduralRooms.Room;
import static rpg.medievalrpg.village.ProceduralRooms.set;

/**
 * The houses of the cultures the mod builds: several designs per race, each with its own walls, roof and details, and
 * interiors dressed differently from house to house. Rooms are as high as their people need ({@link VillageStyle#height}).
 */
final class RaceHouses {
    private RaceHouses() {}

    enum Roof { GABLE, HIP, CONE, FLAT, TENT }

    enum Feature { NONE, TRUNK, CHIMNEY, SKULLS, VINES, FLOWERS, TORCHES, BANNERS }

    /**
     * A house design. {@code base}: the lowest course of the walls; {@code band}: the top course; {@code stairs}: the
     * slopes of a gable or a tent (null for full blocks); {@code roofAlt}: every other layer of a tent or cone.
     */
    record Design(BlockState wall, BlockState base, BlockState band, BlockState pillar, BlockState roof, BlockState roofAlt,
                  BlockState stairs, BlockState window, Roof shape, Feature... features) {
        boolean has(Feature feature) {
            for (var f : features) if (f == feature) return true;
            return false;
        }
    }

    private static BlockState b(Block block) {
        return block.defaultBlockState();
    }

    private static BlockState leaves(Block block) {
        return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    static List<Design> designs(Culture.Habitat habitat) {
        return switch (habitat) {
            case GROVE -> List.of(
                    new Design(b(Blocks.BIRCH_PLANKS), b(Blocks.MOSSY_STONE_BRICKS), b(Blocks.STRIPPED_BIRCH_WOOD), b(Blocks.BIRCH_LOG),
                            leaves(Blocks.AZALEA_LEAVES), leaves(Blocks.FLOWERING_AZALEA_LEAVES), null, b(Blocks.GLASS_PANE),
                            Roof.CONE, Feature.TRUNK, Feature.FLOWERS),
                    new Design(b(Blocks.STRIPPED_BIRCH_WOOD), b(Blocks.BIRCH_PLANKS), b(Blocks.BIRCH_PLANKS), b(Blocks.STRIPPED_OAK_LOG),
                            b(Blocks.MOSS_BLOCK), b(Blocks.MOSS_BLOCK), b(Blocks.BIRCH_STAIRS), b(Blocks.GLASS_PANE),
                            Roof.GABLE, Feature.VINES, Feature.FLOWERS),
                    new Design(b(Blocks.BIRCH_PLANKS), b(Blocks.STONE_BRICKS), b(Blocks.STRIPPED_BIRCH_WOOD), b(Blocks.BIRCH_LOG),
                            leaves(Blocks.FLOWERING_AZALEA_LEAVES), leaves(Blocks.AZALEA_LEAVES), null, b(Blocks.WHITE_STAINED_GLASS_PANE),
                            Roof.HIP, Feature.TORCHES, Feature.FLOWERS),
                    new Design(b(Blocks.WHITE_TERRACOTTA), b(Blocks.BIRCH_PLANKS), b(Blocks.STRIPPED_BIRCH_WOOD), b(Blocks.BIRCH_LOG),
                            b(Blocks.BIRCH_PLANKS), b(Blocks.BIRCH_PLANKS), b(Blocks.BIRCH_STAIRS), b(Blocks.GLASS_PANE),
                            Roof.GABLE, Feature.TRUNK));
            case CAMP -> List.of(
                    new Design(b(Blocks.BROWN_WOOL), b(Blocks.PACKED_MUD), b(Blocks.BROWN_WOOL), b(Blocks.STRIPPED_SPRUCE_LOG),
                            b(Blocks.BROWN_WOOL), b(Blocks.RED_WOOL), null, b(Blocks.SPRUCE_FENCE),
                            Roof.TENT, Feature.SKULLS, Feature.BANNERS),
                    new Design(b(Blocks.MUD_BRICKS), b(Blocks.PACKED_MUD), b(Blocks.STRIPPED_SPRUCE_LOG), b(Blocks.SPRUCE_LOG),
                            b(Blocks.SPRUCE_PLANKS), b(Blocks.SPRUCE_PLANKS), null, b(Blocks.SPRUCE_FENCE),
                            Roof.FLAT, Feature.SKULLS, Feature.TORCHES),
                    new Design(b(Blocks.PACKED_MUD), b(Blocks.MUD_BRICKS), b(Blocks.STRIPPED_SPRUCE_WOOD), b(Blocks.SPRUCE_LOG),
                            b(Blocks.SPRUCE_PLANKS), b(Blocks.DARK_OAK_PLANKS), null, b(Blocks.SPRUCE_FENCE),
                            Roof.CONE, Feature.CHIMNEY, Feature.BANNERS),
                    new Design(b(Blocks.SPRUCE_PLANKS), b(Blocks.COBBLESTONE), b(Blocks.STRIPPED_SPRUCE_LOG), b(Blocks.SPRUCE_LOG),
                            b(Blocks.RED_WOOL), b(Blocks.BLACK_WOOL), null, b(Blocks.SPRUCE_FENCE),
                            Roof.TENT, Feature.TORCHES));
            case LODGE -> List.of(
                    new Design(b(Blocks.BAMBOO_PLANKS), b(Blocks.JUNGLE_PLANKS), b(Blocks.STRIPPED_JUNGLE_LOG), b(Blocks.JUNGLE_LOG),
                            b(Blocks.HAY_BLOCK), b(Blocks.HAY_BLOCK), null, b(Blocks.BAMBOO_FENCE),
                            Roof.CONE, Feature.VINES),
                    new Design(b(Blocks.STRIPPED_JUNGLE_LOG), b(Blocks.MUD_BRICKS), b(Blocks.JUNGLE_PLANKS), b(Blocks.JUNGLE_LOG),
                            b(Blocks.HAY_BLOCK), b(Blocks.HAY_BLOCK), null, b(Blocks.BAMBOO_FENCE),
                            Roof.GABLE, Feature.SKULLS),
                    new Design(b(Blocks.MUD_BRICKS), b(Blocks.MOSSY_COBBLESTONE), b(Blocks.STRIPPED_JUNGLE_LOG), b(Blocks.JUNGLE_LOG),
                            b(Blocks.JUNGLE_PLANKS), b(Blocks.JUNGLE_PLANKS), b(Blocks.JUNGLE_STAIRS), b(Blocks.BAMBOO_FENCE),
                            Roof.GABLE, Feature.VINES, Feature.TORCHES),
                    new Design(b(Blocks.BAMBOO_MOSAIC), b(Blocks.PACKED_MUD), b(Blocks.BAMBOO_PLANKS), b(Blocks.BAMBOO_BLOCK),
                            b(Blocks.HAY_BLOCK), b(Blocks.MOSS_BLOCK), null, b(Blocks.BAMBOO_FENCE),
                            Roof.HIP, Feature.FLOWERS));
            case PEAK -> List.of(
                    new Design(b(Blocks.STONE_BRICKS), b(Blocks.COBBLESTONE), b(Blocks.STRIPPED_SPRUCE_LOG), b(Blocks.SPRUCE_LOG),
                            b(Blocks.DARK_OAK_PLANKS), b(Blocks.DARK_OAK_PLANKS), b(Blocks.DARK_OAK_STAIRS), b(Blocks.GLASS_PANE),
                            Roof.GABLE, Feature.CHIMNEY, Feature.BANNERS),
                    new Design(b(Blocks.POLISHED_ANDESITE), b(Blocks.STONE_BRICKS), b(Blocks.CHISELED_STONE_BRICKS), b(Blocks.STONE_BRICKS),
                            b(Blocks.DEEPSLATE_TILES), b(Blocks.DEEPSLATE_TILES), b(Blocks.DEEPSLATE_TILE_STAIRS), b(Blocks.GLASS_PANE),
                            Roof.HIP, Feature.TORCHES),
                    new Design(b(Blocks.SPRUCE_LOG), b(Blocks.COBBLESTONE), b(Blocks.STRIPPED_SPRUCE_WOOD), b(Blocks.STRIPPED_SPRUCE_LOG),
                            b(Blocks.SPRUCE_PLANKS), b(Blocks.SPRUCE_PLANKS), b(Blocks.SPRUCE_STAIRS), b(Blocks.GLASS_PANE),
                            Roof.GABLE, Feature.SKULLS, Feature.CHIMNEY),
                    new Design(b(Blocks.COBBLESTONE), b(Blocks.MOSSY_COBBLESTONE), b(Blocks.STONE_BRICKS), b(Blocks.STONE_BRICKS),
                            b(Blocks.STONE_BRICKS), b(Blocks.CHISELED_STONE_BRICKS), null, b(Blocks.IRON_BARS),
                            Roof.FLAT, Feature.BANNERS, Feature.TORCHES));
            default -> List.of(new Design(b(Blocks.STONE_BRICKS), b(Blocks.COBBLESTONE), b(Blocks.STRIPPED_SPRUCE_LOG),
                    b(Blocks.SPRUCE_LOG), b(Blocks.SPRUCE_PLANKS), b(Blocks.SPRUCE_PLANKS), b(Blocks.SPRUCE_STAIRS),
                    b(Blocks.GLASS_PANE), Roof.GABLE));
        };
    }

    /** A house of a random design of the culture, standing on {@code room}; returns the height of its ceiling. */
    static void house(ServerLevel level, VillageStyle style, Culture.Habitat habitat, Room room, int lowestGround,
                      RandomSource random) {
        var options = designs(habitat);
        var design = options.get(random.nextInt(options.size()));
        int top = room.y() + style.height();
        int windowStep = 2 + random.nextInt(2);
        for (int x = room.x0(); x <= room.x1(); x++) {
            for (int z = room.z0(); z <= room.z1(); z++) {
                for (int y = Math.min(lowestGround, room.y() - 1) - 1; y < room.y() - 1; y++) {
                    set(level, x, y, z, style.foundation());
                }
                set(level, x, room.y() - 1, z, room.wall(x, z) ? design.base() : style.floor());
                boolean corner = (x == room.x0() || x == room.x1()) && (z == room.z0() || z == room.z1());
                int along = x == room.x0() || x == room.x1() ? z : x;
                for (int y = room.y(); y < top; y++) {
                    BlockState state;
                    if (!room.wall(x, z)) state = Blocks.AIR.defaultBlockState();
                    else if (corner) state = design.pillar();
                    else if (y == room.y()) state = design.base();
                    else if (y == top - 1 && style.height() > 3) state = design.band();
                    else if (windowRow(style, room, y) && Math.floorMod(along, windowStep) == 0) state = design.window();
                    else state = design.wall();
                    set(level, x, y, z, state);
                }
            }
        }
        // Trees and snow over the house go first, so the roof and its details stay.
        clearAbove(level, room, top);
        // The ceiling, a block out past the walls.
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
            for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                boolean edge = !room.inside(x, z);
                set(level, x, top, z, edge && design.shape() != Roof.TENT ? design.band() : design.roof());
            }
        }
        int peak = switch (design.shape()) {
            case GABLE -> gable(level, design, room, top, false);
            case TENT -> gable(level, design, room, top, true);
            case CONE -> cone(level, design, room, top);
            case FLAT -> flat(level, design, room, top, random);
            case HIP -> hip(level, design, room, top);
        };
        features(level, style, design, room, top, peak, random);
    }

    /** Windows sit a block above the floor, and in tall rooms a second row near the ceiling. */
    private static boolean windowRow(VillageStyle style, Room room, int y) {
        int up = y - room.y();
        return up == 1 || (style.height() >= 7 && up == style.height() - 3);
    }

    /** A roof sloping on the two long sides to a ridge, the gable ends walled up; a tent's slopes are its walls' cloth. */
    private static int gable(ServerLevel level, Design design, Room room, int top, boolean tent) {
        boolean alongX = room.x1() - room.x0() >= room.z1() - room.z0();
        int lo = (alongX ? room.z0() : room.x0()) - 1, hi = (alongX ? room.z1() : room.x1()) + 1;
        int from = (alongX ? room.x0() : room.z0()) - 1, to = (alongX ? room.x1() : room.z1()) + 1;
        int k = 0;
        for (; lo + k <= hi - k; k++) {
            int y = top + 1 + k;
            for (int along = from; along <= to; along++) {
                for (int across : new int[]{lo + k, hi - k}) {
                    boolean ridge = lo + k >= hi - k - 1;
                    BlockState state;
                    if (tent) {
                        state = k % 2 == 0 ? design.roof() : design.roofAlt();
                    } else if (design.stairs() != null && !ridge) {
                        Direction up = across == lo + k ? (alongX ? Direction.SOUTH : Direction.EAST) : (alongX ? Direction.NORTH : Direction.WEST);
                        state = design.stairs().setValue(StairBlock.FACING, up).setValue(StairBlock.HALF, Half.BOTTOM);
                    } else {
                        state = design.roof();
                    }
                    set(level, alongX ? along : across, y, alongX ? across : along, state);
                }
                // The gable ends: wall under the slope, inside the house's outline.
                if ((along == from + 1 || along == to - 1)) {
                    for (int across = lo + k + 1; across <= hi - k - 1; across++) {
                        set(level, alongX ? along : across, y, alongX ? across : along, tent ? design.roofAlt() : design.wall());
                    }
                }
            }
        }
        return top + k;
    }

    /** Rings that step in to a point, every ring of full blocks. */
    private static int hip(ServerLevel level, Design design, Room room, int top) {
        int k = 1;
        for (; ; k++) {
            int ax = room.x0() - 1 + k, bx = room.x1() + 1 - k, az = room.z0() - 1 + k, bz = room.z1() + 1 - k;
            if (ax > bx || az > bz) break;
            for (int x = ax; x <= bx; x++) {
                for (int z = az; z <= bz; z++) {
                    if (x == ax || x == bx || z == az || z == bz || bx - ax < 2 || bz - az < 2) {
                        set(level, x, top + k, z, k % 2 == 0 ? design.roofAlt() : design.roof());
                    }
                }
            }
        }
        return top + k;
    }

    /** A round roof: rings shrinking upwards around the middle, a post on the tip. */
    private static int cone(ServerLevel level, Design design, Room room, int top) {
        double cx = (room.x0() + room.x1()) / 2.0, cz = (room.z0() + room.z1()) / 2.0;
        double radius = Math.max(room.x1() - room.x0(), room.z1() - room.z0()) / 2.0 + 1.5;
        int layers = (int) Math.ceil(radius * 0.9);
        for (int k = 1; k <= layers; k++) {
            double outer = radius * (1 - (k - 1) / (double) layers);
            double inner = radius * (1 - k / (double) layers);
            for (int x = (int) Math.floor(cx - outer); x <= Math.ceil(cx + outer); x++) {
                for (int z = (int) Math.floor(cz - outer); z <= Math.ceil(cz + outer); z++) {
                    double d = Math.hypot(x - cx, z - cz);
                    if (d <= outer && (d > inner - 0.5 || k == layers)) {
                        set(level, x, top + k, z, k % 2 == 0 ? design.roofAlt() : design.roof());
                    }
                }
            }
        }
        var tip = new BlockPos((int) Math.round(cx), top + layers + 1, (int) Math.round(cz));
        set(level, tip, design.pillar());
        return tip.getY();
    }

    /** A flat roof with a low wall around it, crenellated now and then. */
    private static int flat(ServerLevel level, Design design, Room room, int top, RandomSource random) {
        boolean crenels = random.nextBoolean();
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
            for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                boolean rim = x == room.x0() - 1 || x == room.x1() + 1 || z == room.z0() - 1 || z == room.z1() + 1;
                if (rim && (!crenels || (x + z) % 2 == 0)) set(level, x, top + 1, z, design.roofAlt());
            }
        }
        return top + 1;
    }

    private static void features(ServerLevel level, VillageStyle style, Design design, Room room, int top, int peak,
                                 RandomSource random) {
        var front = room.front();
        var side = front.getClockWise();
        if (design.has(Feature.TRUNK)) {
            // A living-looking trunk standing through the house, its crown over the roof.
            int cx = (room.x0() + room.x1()) / 2, cz = (room.z0() + room.z1()) / 2;
            var back = room.door().relative(front.getOpposite(), Math.max(2, depth(room) - 2));
            if (room.inside(back.getX(), back.getZ())) {
                cx = back.getX();
                cz = back.getZ();
            }
            for (int y = room.y(); y <= peak + 2; y++) set(level, cx, y, cz, design.pillar());
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dy = 0; dy <= 2; dy++) {
                        if (dx * dx + dz * dz + dy * dy * 2 > 7) continue;
                        var pos = new BlockPos(cx + dx, peak + 2 + dy, cz + dz);
                        if (level.getBlockState(pos).isAir()) set(level, pos, leaves(random.nextInt(4) == 0
                                ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
                    }
                }
            }
        }
        if (design.has(Feature.CHIMNEY)) {
            var corner = new BlockPos(random.nextBoolean() ? room.x0() : room.x1(), 0, random.nextBoolean() ? room.z0() : room.z1());
            for (int y = top; y <= peak + 1; y++) set(level, corner.getX(), y, corner.getZ(), design.base());
            set(level, corner.getX(), peak + 2, corner.getZ(), Blocks.CAMPFIRE.defaultBlockState());
        }
        if (design.has(Feature.TORCHES) || design.has(Feature.BANNERS)) {
            for (int sign : new int[]{-1, 1}) {
                var beside = room.door().relative(side, sign * (style.doorWidth() / 2 + 1)).above(Math.min(2, style.doorHeight())).relative(front);
                if (level.getBlockState(beside).isAir()) {
                    if (design.has(Feature.BANNERS)) {
                        set(level, beside.relative(front.getOpposite()), design.band());
                        set(level, beside, (random.nextBoolean() ? Blocks.RED_WALL_BANNER : Blocks.BLACK_WALL_BANNER)
                                .defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front));
                        break;
                    }
                    set(level, beside, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, front));
                }
            }
        }
        if (design.has(Feature.SKULLS)) {
            for (var corner : new int[][]{{room.x0() - 1, room.z0() - 1}, {room.x1() + 1, room.z1() + 1},
                    {room.x0() - 1, room.z1() + 1}, {room.x1() + 1, room.z0() - 1}}) {
                if (random.nextInt(3) == 0) continue;
                var pos = new BlockPos(corner[0], top + 1, corner[1]);
                if (level.getBlockState(pos).isAir()) set(level, pos, random.nextBoolean() ? Blocks.SKELETON_SKULL.defaultBlockState()
                        : Blocks.BONE_BLOCK.defaultBlockState());
            }
        }
        if (design.has(Feature.VINES)) {
            for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
                for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                    boolean rim = x == room.x0() - 1 || x == room.x1() + 1 || z == room.z0() - 1 || z == room.z1() + 1;
                    if (!rim || random.nextInt(3) != 0) continue;
                    var dir = x == room.x0() - 1 ? Direction.EAST : x == room.x1() + 1 ? Direction.WEST
                            : z == room.z0() - 1 ? Direction.SOUTH : Direction.NORTH;
                    int length = 1 + random.nextInt(2);
                    for (int dy = 1; dy <= length; dy++) {
                        var pos = new BlockPos(x, top - dy, z);
                        if (!level.getBlockState(pos).isAir()) break;
                        set(level, pos, Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.UP, true));
                    }
                }
            }
        }
        if (design.has(Feature.FLOWERS)) {
            Block[] pots = {Blocks.POTTED_AZALEA, Blocks.POTTED_FLOWERING_AZALEA, Blocks.POTTED_FERN, Blocks.POTTED_ALLIUM,
                    Blocks.POTTED_LILY_OF_THE_VALLEY, Blocks.POTTED_BLUE_ORCHID};
            for (int sign : new int[]{-1, 1}) {
                var pos = room.door().relative(side, sign * (width(room) / 2 + 1)).relative(front);
                if (level.getBlockState(pos).isAir() && !level.getBlockState(pos.below()).isAir()) {
                    set(level, pos, pots[random.nextInt(pots.length)].defaultBlockState());
                }
            }
        }
    }

    /** Clears trees and snow left over the roof. */
    private static void clearAbove(ServerLevel level, Room room, int from) {
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
            for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                for (int y = from; y < from + 32; y++) {
                    var pos = new BlockPos(x, y, z);
                    var state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    // Leaves set by hand (a neighbour's roof) are persistent; a tree's are not.
                    boolean planted = state.getBlock() instanceof LeavesBlock && state.getValue(LeavesBlock.PERSISTENT);
                    if (!planted && (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.canBeReplaced()
                            || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW))) {
                        set(level, pos, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    static int depth(Room room) {
        return Math.abs(room.front().getStepX()) == 1 ? room.x1() - room.x0() : room.z1() - room.z0();
    }

    static int width(Room room) {
        return Math.abs(room.front().getStepX()) == 1 ? room.z1() - room.z0() : room.x1() - room.x0();
    }

    /**
     * Dresses a furnished room so no two look alike: a carpet in the middle, things in the front corners and along the
     * side walls according to the trade, never in the way from the door to the station or the beds.
     */
    static void decorate(ServerLevel level, Culture.Habitat habitat, StarterVillagePlan.Role role, Room room, RandomSource random) {
        var front = room.front();
        var back = front.getOpposite();
        var right = front.getClockWise();
        int depth = depth(room), width = width(room);
        int half = width / 2 - 1;
        Block[] carpets = switch (habitat) {
            case GROVE -> new Block[]{Blocks.LIME_CARPET, Blocks.GREEN_CARPET, Blocks.WHITE_CARPET, Blocks.MOSS_CARPET};
            case CAMP -> new Block[]{Blocks.RED_CARPET, Blocks.BROWN_CARPET, Blocks.BLACK_CARPET};
            case LODGE -> new Block[]{Blocks.ORANGE_CARPET, Blocks.YELLOW_CARPET, Blocks.BROWN_CARPET, Blocks.MOSS_CARPET};
            case HOLD -> new Block[]{Blocks.RED_CARPET, Blocks.GRAY_CARPET, Blocks.BLUE_CARPET};
            case WARREN -> new Block[]{Blocks.GREEN_CARPET, Blocks.BROWN_CARPET, Blocks.MOSS_CARPET};
            case CAVERN -> new Block[]{Blocks.PURPLE_CARPET, Blocks.BLACK_CARPET, Blocks.MAGENTA_CARPET};
            default -> new Block[]{Blocks.WHITE_CARPET, Blocks.GRAY_CARPET, Blocks.LIGHT_BLUE_CARPET};
        };
        if (random.nextInt(4) > 0 && depth >= 5) {
            var carpet = carpets[random.nextInt(carpets.length)].defaultBlockState();
            int span = Math.max(0, half - 1);
            for (int d = 2; d <= depth - 3; d++) {
                for (int s = -span; s <= span; s++) {
                    var pos = room.door().relative(back, d).relative(right, s);
                    if (level.getBlockState(pos).isAir() && !level.getBlockState(pos.below()).isAir()) set(level, pos, carpet);
                }
            }
        }
        List<Block> props = switch (role) {
            case SMITHY -> List.of(Blocks.BLAST_FURNACE, Blocks.ANVIL, Blocks.GRINDSTONE, Blocks.FURNACE, Blocks.CAULDRON);
            case MARKET -> List.of(Blocks.BARREL, Blocks.CHEST, Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.COMPOSTER);
            case GUILD -> List.of(Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.CHISELED_BOOKSHELF, Blocks.CARTOGRAPHY_TABLE);
            case INN -> List.of(Blocks.BARREL, Blocks.SMOKER, Blocks.CAMPFIRE, Blocks.CHEST, Blocks.CAULDRON);
            case BARRACKS -> List.of(Blocks.TARGET, Blocks.FLETCHING_TABLE, Blocks.SMITHING_TABLE, Blocks.CHEST);
            case TOWN_HALL -> List.of(Blocks.BOOKSHELF, Blocks.LECTERN, Blocks.CHEST, Blocks.BELL);
            case STOREHOUSE -> List.of(Blocks.BARREL, Blocks.BARREL, Blocks.CHEST, Blocks.HAY_BLOCK);
            case FARM -> List.of(Blocks.HAY_BLOCK, Blocks.COMPOSTER, Blocks.BARREL);
            default -> List.of(Blocks.CRAFTING_TABLE, Blocks.BOOKSHELF, Blocks.FLOWER_POT, Blocks.LOOM, Blocks.BARREL,
                    Blocks.POTTED_FERN, Blocks.POTTED_RED_TULIP, Blocks.FURNACE);
        };
        // Front corners and the middle of the side walls, away from the beds in the back corners.
        int[][] spots = {{1, -half}, {1, half}, {depth / 2, -half}, {depth / 2, half}};
        for (int[] spot : spots) {
            if (spot[0] < 1 || spot[0] >= depth - 2 || half < 1 || random.nextInt(4) == 0) continue;
            var pos = room.door().relative(back, spot[0]).relative(right, spot[1]);
            if (!level.getBlockState(pos).isAir() && !level.getBlockState(pos).is(BlockTags.WOOL_CARPETS)
                    && !level.getBlockState(pos).is(Blocks.MOSS_CARPET)) continue;
            var block = props.get(random.nextInt(props.size()));
            BlockState state = block.defaultBlockState();
            if (state.hasProperty(HorizontalDirectionalBlock.FACING)) {
                state = state.setValue(HorizontalDirectionalBlock.FACING, spot[1] < 0 ? right : right.getOpposite());
            }
            if (block == Blocks.CAMPFIRE) state = state.setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false);
            set(level, pos, state);
            if ((block == Blocks.BOOKSHELF || block == Blocks.CHISELED_BOOKSHELF) && level.getBlockState(pos.above()).isAir()
                    && random.nextBoolean()) {
                set(level, pos.above(), Blocks.BOOKSHELF.defaultBlockState());
            }
        }
    }

    /** Walls of a carved room in one of several finishes: plain, banded, with a stone wainscot or with posts. */
    static void dressCarved(ServerLevel level, VillageStyle style, Culture.Habitat habitat, Room room, RandomSource random) {
        int finish = random.nextInt(4);
        int height = style.height();
        BlockState accent = switch (habitat) {
            case HOLD -> random.nextBoolean() ? b(Blocks.POLISHED_BLACKSTONE_BRICKS) : b(Blocks.CHISELED_DEEPSLATE);
            case WARREN -> random.nextBoolean() ? b(Blocks.MUD_BRICKS) : b(Blocks.STRIPPED_OAK_WOOD);
            case CAVERN -> random.nextBoolean() ? b(Blocks.AMETHYST_BLOCK) : b(Blocks.POLISHED_DEEPSLATE);
            default -> style.trim();
        };
        BlockState floorAlt = switch (habitat) {
            case HOLD -> b(Blocks.DEEPSLATE_TILES);
            case WARREN -> b(Blocks.COARSE_DIRT);
            case CAVERN -> b(Blocks.POLISHED_BLACKSTONE_BRICKS);
            default -> style.floor();
        };
        boolean checker = random.nextBoolean();
        for (int x = room.x0(); x <= room.x1(); x++) {
            for (int z = room.z0(); z <= room.z1(); z++) {
                if (room.inside(x, z)) {
                    if (checker && (x + z) % 2 == 0) set(level, x, room.y() - 1, z, floorAlt);
                    continue;
                }
                boolean corner = (x == room.x0() || x == room.x1()) && (z == room.z0() || z == room.z1());
                int along = x == room.x0() || x == room.x1() ? z : x;
                for (int dy = 0; dy < height; dy++) {
                    BlockState state = style.wall();
                    if (corner) state = style.pillar();
                    else if (finish == 1 && dy == height - 1) state = accent;
                    else if (finish == 2 && dy == 0) state = accent;
                    else if (finish == 3 && Math.floorMod(along, 3) == 0) state = style.pillar();
                    set(level, x, room.y() + dy, z, state);
                }
            }
        }
    }
}
