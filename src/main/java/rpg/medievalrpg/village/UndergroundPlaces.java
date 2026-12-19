package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

import static rpg.medievalrpg.village.ProceduralRooms.set;

/**
 * The special places at the ends of the galleries of an underground village, three of each culture. Dwarves: a forge
 * with a channel of lava behind bars, a chasm crossed by a bridge and a hall of pillars with a long table. Goblins: a
 * mushroom garden, a pond under glowing stone and a heap of junk. Dark elves: a crystal grotto, a dark lake with a
 * walkway and a garden of glowing plants. The space is already carved; this dresses it.
 */
final class UndergroundPlaces {
    private UndergroundPlaces() {}

    /** {@code entered}: the way a visitor walks in (the gallery's direction), so the way across stays clear. */
    static void decorate(ServerLevel level, VillageStyle style, Culture.Habitat habitat, int kind, int x0, int z0, int x1,
                         int z1, int y, int height, Direction entered, RandomSource random) {
        var place = new Place(level, style, x0, z0, x1, z1, y, height, entered, random);
        switch (habitat) {
            case HOLD -> {
                switch (kind) {
                    case 0 -> place.forge();
                    case 1 -> place.chasm(Blocks.LAVA.defaultBlockState());
                    default -> place.pillarHall();
                }
            }
            case WARREN -> {
                switch (kind) {
                    case 0 -> place.mushrooms();
                    case 1 -> place.pond();
                    default -> place.junk();
                }
            }
            default -> {
                switch (kind) {
                    case 0 -> place.crystals();
                    case 1 -> place.lake();
                    default -> place.glowGarden();
                }
            }
        }
    }

    private record Place(ServerLevel level, VillageStyle style, int x0, int z0, int x1, int z1, int y, int height,
                         Direction entered, RandomSource random) {
        BlockPos at(int x, int dy, int z) {
            return new BlockPos(x, y + dy, z);
        }

        boolean walkway(int x, int z) {
            // The straight way from the entrance across the room, three wide.
            int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
            return entered.getAxis() == Direction.Axis.Z ? Math.abs(x - cx) <= 1 : Math.abs(z - cz) <= 1;
        }

        boolean edge(int x, int z) {
            return x == x0 || x == x1 || z == z0 || z == z1;
        }

        /** The far wall from the entrance. */
        boolean far(int x, int z) {
            return switch (entered) {
                case NORTH -> z == z0;
                case SOUTH -> z == z1;
                case WEST -> x == x0;
                default -> x == x1;
            };
        }

        void lamps(BlockState lamp) {
            for (int x = x0 + 2; x <= x1 - 2; x += 4) {
                for (int z = z0 + 2; z <= z1 - 2; z += 4) {
                    var pos = at(x, height - 1, z);
                    if (level.getBlockState(pos).isAir()) set(level, pos, lamp);
                }
            }
        }

        void forge() {
            // Lava in a channel along the far wall, behind iron bars; anvils and furnaces before it.
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (far(x, z)) {
                        set(level, at(x, -1, z), Blocks.LAVA.defaultBlockState());
                        set(level, at(x, -2, z), style.lining());
                    } else if (far(x + entered.getStepX(), z + entered.getStepZ()) && !edge(x, z)) {
                        set(level, at(x, 0, z), Blocks.IRON_BARS.defaultBlockState());
                        set(level, at(x, 1, z), Blocks.IRON_BARS.defaultBlockState());
                    } else if (edge(x, z) && !walkway(x, z) && random.nextInt(3) == 0) {
                        set(level, at(x, 0, z), random.nextBoolean() ? Blocks.BLAST_FURNACE.defaultBlockState()
                                .setValue(HorizontalDirectionalBlock.FACING, entered.getOpposite()) : Blocks.SMITHING_TABLE.defaultBlockState());
                    }
                }
            }
            int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
            set(level, at(cx + 2, 0, cz + 2), Blocks.ANVIL.defaultBlockState());
            set(level, at(cx - 2, 0, cz - 2), Blocks.ANVIL.defaultBlockState());
            set(level, at(cx - 2, 0, cz + 2), Blocks.GRINDSTONE.defaultBlockState());
            for (int dy = 1; dy < height; dy++) set(level, at(cx, dy, cz), dy == height - 1 ? style.lining() : Blocks.CHAIN.defaultBlockState());
            set(level, at(cx, 0, cz), Blocks.LANTERN.defaultBlockState());
        }

        /** A pit across the middle, with {@code bottom} far below and a railed bridge on the way across. */
        void chasm(BlockState bottom) {
            int depth = 8 + random.nextInt(5);
            for (int x = x0 + 2; x <= x1 - 2; x++) {
                for (int z = z0 + 2; z <= z1 - 2; z++) {
                    if (walkway(x, z)) {
                        set(level, at(x, -1, z), style.trim());
                        boolean rail = entered.getAxis() == Direction.Axis.Z ? Math.abs(x - (x0 + x1) / 2) == 1 : Math.abs(z - (z0 + z1) / 2) == 1;
                        if (rail) set(level, at(x, 0, z), Blocks.POLISHED_BLACKSTONE_BRICK_WALL.defaultBlockState());
                        for (int dy = -2; dy > -depth; dy--) set(level, at(x, dy, z), (random.nextInt(4) == 0 ? Blocks.CHAIN : Blocks.AIR).defaultBlockState());
                        continue;
                    }
                    for (int dy = -1; dy > -depth; dy--) set(level, at(x, dy, z), Blocks.AIR.defaultBlockState());
                    set(level, at(x, -depth, z), bottom);
                    set(level, at(x, -depth - 1, z), style.lining());
                }
            }
            // The pit's walls, so nothing outside spills in.
            for (int x = x0 + 1; x <= x1 - 1; x++) {
                for (int z = z0 + 1; z <= z1 - 1; z++) {
                    boolean rim = x == x0 + 1 || x == x1 - 1 || z == z0 + 1 || z == z1 - 1;
                    if (!rim || walkway(x, z)) continue;
                    for (int dy = -1; dy > -depth - 1; dy--) set(level, at(x, dy, z), style.lining());
                }
            }
            lamps(style.hangingLight());
        }

        void pillarHall() {
            for (int x = x0 + 2; x <= x1 - 2; x += 3) {
                for (int z = z0 + 2; z <= z1 - 2; z += 3) {
                    if (walkway(x, z)) continue;
                    for (int dy = 0; dy < height; dy++) set(level, at(x, dy, z), dy == 0 || dy == height - 1 ? style.trim() : style.pillar());
                }
            }
            // A long table down the middle with seats.
            int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
            var along = entered.getAxis() == Direction.Axis.Z ? Direction.SOUTH : Direction.EAST;
            var across = along.getClockWise();
            for (int i = -3; i <= 3; i++) {
                var cell = new BlockPos(cx, y, cz).relative(along, i).relative(across, 3);
                if (!level.getBlockState(cell).isAir()) continue;
                set(level, cell, Blocks.DARK_OAK_FENCE.defaultBlockState());
                set(level, cell.above(), Blocks.RED_CARPET.defaultBlockState());
                var seat = cell.relative(across);
                if (level.getBlockState(seat).isAir()) set(level, seat, Blocks.DARK_OAK_STAIRS.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.StairBlock.FACING, across));
            }
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (far(x, z) && !walkway(x, z) && Math.floorMod(x + z, 2) == 0) {
                        var pos = at(x, 2, z).relative(entered.getOpposite());
                        if (level.getBlockState(pos).isAir()) set(level, pos, Blocks.RED_WALL_BANNER.defaultBlockState()
                                .setValue(HorizontalDirectionalBlock.FACING, entered.getOpposite()));
                    }
                }
            }
            lamps(style.hangingLight());
        }

        void mushrooms() {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (walkway(x, z)) continue;
                    set(level, at(x, -1, z), random.nextBoolean() ? Blocks.MYCELIUM.defaultBlockState() : Blocks.PODZOL.defaultBlockState());
                    if (random.nextInt(3) == 0) set(level, at(x, 0, z), (random.nextBoolean() ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM).defaultBlockState());
                }
            }
            // A few big mushrooms.
            for (int i = 0; i < 3; i++) {
                int x = x0 + 2 + random.nextInt(Math.max(1, x1 - x0 - 3)), z = z0 + 2 + random.nextInt(Math.max(1, z1 - z0 - 3));
                if (walkway(x, z) || walkway(x + 1, z) || walkway(x - 1, z) || walkway(x, z + 1) || walkway(x, z - 1)) continue;
                int stem = Math.min(height - 2, 3 + random.nextInt(2));
                for (int dy = 0; dy < stem; dy++) set(level, at(x, dy, z), Blocks.MUSHROOM_STEM.defaultBlockState());
                var cap = random.nextBoolean() ? Blocks.RED_MUSHROOM_BLOCK : Blocks.BROWN_MUSHROOM_BLOCK;
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) set(level, at(x + dx, stem, z + dz), cap.defaultBlockState());
            }
            lamps(Blocks.SHROOMLIGHT.defaultBlockState());
        }

        void pond() {
            int cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
            for (int x = x0 + 1; x <= x1 - 1; x++) {
                for (int z = z0 + 1; z <= z1 - 1; z++) {
                    // A one-block path of stepping stones down the middle.
                    boolean path = entered.getAxis() == Direction.Axis.Z ? x == cx : z == cz;
                    if (path) {
                        set(level, at(x, -1, z), Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                        continue;
                    }
                    set(level, at(x, -1, z), Blocks.WATER.defaultBlockState());
                    set(level, at(x, -2, z), random.nextBoolean() ? Blocks.CLAY.defaultBlockState() : Blocks.SAND.defaultBlockState());
                    if (random.nextInt(6) == 0) set(level, at(x, 0, z), Blocks.LILY_PAD.defaultBlockState());
                }
            }
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if ((x + z) % 3 == 0) set(level, at(x, height, z), Blocks.GLOWSTONE.defaultBlockState());
                    if (edge(x, z) && !walkway(x, z) && random.nextInt(4) == 0) set(level, at(x, 0, z), Blocks.FERN.defaultBlockState());
                }
            }
            set(level, at(x0 + 1, 0, z0 + 1), Blocks.BARREL.defaultBlockState());
        }

        void junk() {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (walkway(x, z) || random.nextInt(3) > 0) continue;
                    int pile = edge(x, z) ? 1 + random.nextInt(3) : random.nextInt(2);
                    for (int dy = 0; dy < pile && dy < height - 1; dy++) {
                        BlockState state = switch (random.nextInt(7)) {
                            case 0 -> Blocks.BARREL.defaultBlockState();
                            case 1 -> Blocks.CHEST.defaultBlockState();
                            case 2 -> Blocks.HAY_BLOCK.defaultBlockState();
                            case 3 -> Blocks.SCAFFOLDING.defaultBlockState();
                            case 4 -> Blocks.COBWEB.defaultBlockState();
                            case 5 -> Blocks.COMPOSTER.defaultBlockState();
                            default -> Blocks.DECORATED_POT.defaultBlockState();
                        };
                        set(level, at(x, dy, z), state);
                    }
                }
            }
            lamps(Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        }

        void crystals() {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (random.nextInt(3) == 0) set(level, at(x, height, z), Blocks.AMETHYST_BLOCK.defaultBlockState());
                    if (random.nextInt(4) == 0 && level.getBlockState(at(x, height - 1, z)).isAir()) {
                        set(level, at(x, height - 1, z), Blocks.AMETHYST_CLUSTER.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.AmethystClusterBlock.FACING, Direction.DOWN));
                    }
                    if (walkway(x, z)) continue;
                    if (random.nextInt(5) == 0) {
                        set(level, at(x, -1, z), Blocks.BUDDING_AMETHYST.defaultBlockState());
                        set(level, at(x, 0, z), (random.nextBoolean() ? Blocks.AMETHYST_CLUSTER : Blocks.LARGE_AMETHYST_BUD).defaultBlockState());
                    } else if (random.nextInt(9) == 0 && !edge(x, z)) {
                        // A crystal column.
                        int tall = 2 + random.nextInt(Math.max(1, height - 3));
                        for (int dy = 0; dy < tall; dy++) set(level, at(x, dy, z), Blocks.AMETHYST_BLOCK.defaultBlockState());
                    } else if (random.nextInt(3) == 0) {
                        set(level, at(x, -1, z), Blocks.CALCITE.defaultBlockState());
                    }
                }
            }
            lamps(Blocks.SOUL_LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        }

        void lake() {
            for (int x = x0 + 1; x <= x1 - 1; x++) {
                for (int z = z0 + 1; z <= z1 - 1; z++) {
                    if (walkway(x, z)) {
                        set(level, at(x, -1, z), style.trim());
                        for (int dy = -2; dy >= -3; dy--) set(level, at(x, dy, z), Blocks.WATER.defaultBlockState());
                        set(level, at(x, -4, z), style.lining());
                        boolean rail = entered.getAxis() == Direction.Axis.Z ? Math.abs(x - (x0 + x1) / 2) == 1 : Math.abs(z - (z0 + z1) / 2) == 1;
                        if (rail && random.nextInt(3) == 0) set(level, at(x, 0, z), Blocks.SOUL_LANTERN.defaultBlockState());
                        continue;
                    }
                    for (int dy = -1; dy >= -3; dy--) set(level, at(x, dy, z), Blocks.WATER.defaultBlockState());
                    set(level, at(x, -4, z), random.nextBoolean() ? Blocks.MUD.defaultBlockState() : style.lining());
                }
            }
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (!edge(x, z)) continue;
                    for (int dy = -1; dy >= -4; dy--) set(level, at(x, dy, z), style.lining());
                    if (random.nextInt(5) == 0) set(level, at(x, height - 1, z), Blocks.GLOW_LICHEN.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(Direction.UP), true));
                }
            }
        }

        void glowGarden() {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (!walkway(x, z)) {
                        set(level, at(x, -1, z), Blocks.MOSS_BLOCK.defaultBlockState());
                        int roll = random.nextInt(8);
                        if (roll == 0) set(level, at(x, 0, z), Blocks.AZALEA.defaultBlockState());
                        else if (roll == 1) set(level, at(x, 0, z), Blocks.MOSS_CARPET.defaultBlockState());
                        else if (roll == 2) set(level, at(x, 0, z), Blocks.FLOWERING_AZALEA.defaultBlockState());
                    }
                    if (random.nextInt(4) == 0) {
                        // Glow berries hanging from the ceiling.
                        int length = 1 + random.nextInt(Math.max(1, height - 3));
                        set(level, at(x, height, z), Blocks.MOSS_BLOCK.defaultBlockState());
                        for (int i = 1; i <= length; i++) {
                            var pos = at(x, height - i, z);
                            if (!level.getBlockState(pos).isAir()) break;
                            set(level, pos, (i == length ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState()
                                    .setValue(CaveVines.BERRIES, random.nextInt(3) == 0));
                        }
                    } else if (random.nextInt(6) == 0) {
                        set(level, at(x, height, z), Blocks.MOSS_BLOCK.defaultBlockState());
                        var below = at(x, height - 1, z);
                        if (level.getBlockState(below).isAir()) set(level, below, Blocks.SPORE_BLOSSOM.defaultBlockState());
                    }
                }
            }
        }
    }
}
