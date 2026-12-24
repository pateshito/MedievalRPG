package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import rpg.medievalrpg.stronghold.Blueprint.Brush;
import rpg.medievalrpg.stronghold.Faction.Role;

/** What the undead, the ratmen, the lizardmen and the demons build, and the towers every bastion has. */
final class Dwellings {
    private final Blueprint b;
    private final Buildings works;
    final Brush crypt, mud, temple, hell, copper;

    Dwellings(Blueprint b, Buildings works) {
        this.b = b;
        this.works = works;
        crypt = b.mix(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.TUFF_BRICKS);
        mud = b.mix(Blocks.PACKED_MUD, Blocks.MUD_BRICKS, Blocks.BROWN_TERRACOTTA, Blocks.GREEN_TERRACOTTA);
        temple = b.mix(Blocks.MOSSY_STONE_BRICKS, Blocks.MUD_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.PRISMARINE_BRICKS);
        hell = b.mix(Blocks.NETHER_BRICKS, Blocks.RED_NETHER_BRICKS, Blocks.CRACKED_NETHER_BRICKS, Blocks.BLACKSTONE);
        copper = b.mix(Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_OXIDIZED_COPPER, Blocks.WAXED_WEATHERED_CUT_COPPER);
    }

    private static BlockState leaves(Block block) {
        return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    // ---- for all of them

    /** A round tower one climbs from inside, its door towards {@code door}, with a roof if {@code roof} is not null. */
    void watchtower(int cx, int cz, int radius, int height, Brush wall, Brush trim, Direction door, Brush roof, Faction faction) {
        var back = door.getOpposite();
        b.disc(cx, cz, radius, 0, height, wall);
        b.tube(cx, cz, radius + 1, 1, 0, 2, wall);
        b.disc(cx, cz, radius - 1.2, 1, height - 1, Blueprint.AIR);
        b.fill(cx + back.getStepX(), 1, cz + back.getStepZ(), cx + back.getStepX(), height, cz + back.getStepZ(), wall);
        works.ladder(cx, 1, height, cz, door);
        works.door(cx, 1, cz, door, radius + 1, 3, 0);
        works.door(cx, 1, cz, door, radius, 3, 0);
        b.tube(cx, cz, radius + 1, 1, height, height, trim);
        for (int x = -radius - 1; x <= radius + 1; x++) for (int z = -radius - 1; z <= radius + 1; z++) {
            double far = Math.hypot(x, z);
            if (far <= radius + 1.4 && far > radius + 0.4 && (x + z & 1) == 0) b.fill(cx + x, height + 1, cz + z, cx + x, height + 1 + (x & 1), cz + z, wall);
        }
        b.post(cx + door.getStepX() * 2, height + 1, cz + door.getStepZ() * 2, faction, Role.ARCHER, 3);
        if (roof == null) return;
        int at = radius - 1;
        for (int x : new int[] {-at, at}) for (int z : new int[] {-at, at}) b.fill(cx + x, height + 1, cz + z, cx + x, height + 4, cz + z, trim);
        b.cone(cx, cz, radius + 1.2, height + 5, radius * 3, roof);
    }

    /** A hut on legs with a ladder to its door. */
    void hut(int cx, int cz, int half, int y, Direction front, Brush walls, Block legs, Block roof, Brush full, Faction faction, String loot) {
        for (int x : new int[] {-half, half}) for (int z : new int[] {-half, half}) b.fill(cx + x, 0, cz + z, cx + x, y + 4, cz + z, Blueprint.of(legs));
        b.fill(cx - half - 1, y, cz - half - 1, cx + half + 1, y, cz + half + 1, full);
        b.walls(cx - half, y + 1, cz - half, cx + half, y + 4, cz + half, walls);
        for (int x : new int[] {-half, half}) for (int z : new int[] {-half, half}) b.fill(cx + x, y + 1, cz + z, cx + x, y + 4, cz + z, Blueprint.of(legs));
        b.fill(cx - half + 1, y + 1, cz - half + 1, cx + half - 1, y + 4, cz + half - 1, Blueprint.AIR);
        b.gable(cx - half, cz - half, cx + half, cz + half, y + 5, front.getAxis() == Direction.Axis.Z, roof, full, walls);
        works.door(cx, y + 1, cz, front, half, 3, 0);
        for (int k = 1; k <= y; k++) b.put(cx + front.getStepX() * half, k, cz + front.getStepZ() * half, legs);
        works.ladder(cx + front.getStepX() * (half + 1), 1, y, cz + front.getStepZ() * (half + 1), front);
        if (loot != null) b.barrel(cx - half + 1, y + 1, cz - half + 1, loot);
        b.post(cx, y + 1, cz, faction, b.noise(cx, 9, cz) < 0.5 ? Role.ARCHER : Role.SOLDIER, 10);
    }

    // ---- the undead

    void grave(int x, int z) {
        double n = b.noise(x, 6, z);
        b.fill(x, 0, z, x, 0, z + 1, Blueprint.of(n < 0.5 ? Blocks.PODZOL : Blocks.COARSE_DIRT));
        b.put(x, 1, z - 1, n < 0.3 ? Blocks.MOSSY_COBBLESTONE_WALL : n < 0.6 ? Blocks.STONE_BRICK_WALL : Blocks.CHISELED_STONE_BRICKS);
        if (n > 0.6) b.put(x, 2, z - 1, Blocks.STONE_BRICK_SLAB);
        if (n > 0.85) b.put(x, 1, z, Blocks.WITHER_ROSE);
        else if (n > 0.7) b.put(x, 1, z, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 2).setValue(BlockStateProperties.LIT, true));
    }

    /** Rows of graves in a rectangle, some of them missing. */
    void graves(int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x += 3) for (int z = z0; z <= z1; z += 5) if (b.noise(x, 8, z) < 0.8) grave(x, z);
    }

    /** A little house for somebody important, who no longer lies in it. */
    void tomb(int cx, int cz, Direction front, String loot, Role role) {
        b.fill(cx - 3, 0, cz - 3, cx + 3, 0, cz + 3, Blueprint.of(Blocks.POLISHED_ANDESITE));
        b.walls(cx - 3, 1, cz - 3, cx + 3, 5, cz + 3, crypt);
        b.fill(cx - 2, 1, cz - 2, cx + 2, 5, cz + 2, Blueprint.AIR);
        for (int x : new int[] {-3, 3}) for (int z : new int[] {-3, 3}) b.fill(cx + x, 1, cz + z, cx + x, 6, cz + z, Blueprint.of(Blocks.POLISHED_DEEPSLATE));
        b.gable(cx - 3, cz - 3, cx + 3, cz + 3, 6, front.getAxis() == Direction.Axis.X, Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS, copper, crypt);
        works.door(cx, 1, cz, front, 3, 3, 1);
        var back = front.getOpposite();
        var side = front.getClockWise();
        for (int k = -1; k <= 1; k++) b.put(cx + back.getStepX() * 2 + side.getStepX() * k, 1, cz + back.getStepZ() * 2 + side.getStepZ() * k, k == 0 ? Blocks.CHISELED_DEEPSLATE : Blocks.POLISHED_DEEPSLATE);
        b.put(cx + back.getStepX() * 2, 2, cz + back.getStepZ() * 2, Blocks.SOUL_LANTERN);
        b.chest(cx + side.getStepX() * 2, 1, cz + side.getStepZ() * 2, side.getOpposite(), loot);
        b.post(cx - side.getStepX(), 1, cz - side.getStepZ(), Faction.UNDEAD, role, 14);
    }

    /** A church of the dead: a long nave with tall blue windows, its altar to the north. */
    void chapel(int x0, int z0, int x1, int z1, int height) {
        b.fill(x0, 0, z0, x1, 0, z1, b.mix(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_TUFF));
        b.walls(x0, 1, z0, x1, height, z1, crypt);
        b.fill(x0 + 1, 1, z0 + 1, x1 - 1, height, z1 - 1, Blueprint.AIR);
        b.gable(x0, z0, x1, z1, height + 1, false, Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS, copper, crypt);
        for (int z = z0; z <= z1; z += 4) for (int side : new int[] {-1, 1}) {
            int x = side < 0 ? x0 : x1;
            b.fill(x + side, 0, z, x + side, height - 2, z, crypt);
            b.put(x + side, height - 1, z, Blueprint.stairs(Blocks.STONE_BRICK_STAIRS, side < 0 ? Direction.EAST : Direction.WEST));
            if (z + 2 < z1) for (int y = 3; y <= height - 2; y++) b.put(x, y, z + 2, Blocks.CYAN_STAINED_GLASS_PANE);
        }
        int mid = (x0 + x1) / 2;
        // The rose window over the door.
        for (int x = -2; x <= 2; x++) for (int y = -2; y <= 2; y++) if (Math.abs(x) + Math.abs(y) < 4) {
            b.put(mid + x, height + 1 + y, z1, x == 0 || y == 0 ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.CYAN_STAINED_GLASS);
        }
        for (int x = -2; x <= 2; x++) b.fill(mid + x, 1, z1, mid + x, 6 - Math.abs(x), z1, Blueprint.AIR);
        for (int z = z0 + 5; z < z1 - 2; z += 4) {
            for (int y = height + 4; y > height - 2; y--) if (b.open(mid, y, z)) b.put(mid, y, z, Buildings.chain(Direction.Axis.Y));
            b.put(mid, height - 2, z, Buildings.lantern(true, true));
        }
    }

    /** A thin tower with a green copper needle and a bell nobody rings. */
    void belfry(int cx, int cz, int half, int height) {
        b.fill(cx - half, 0, cz - half, cx + half, height, cz + half, crypt);
        b.walls(cx - half - 1, 0, cz - half - 1, cx + half + 1, 2, cz + half + 1, crypt);
        b.fill(cx - half + 1, height - 5, cz - half, cx + half - 1, height - 1, cz + half, Blueprint.AIR);
        b.fill(cx - half, height - 5, cz - half + 1, cx + half, height - 1, cz + half - 1, Blueprint.AIR);
        b.put(cx, height - 1, cz, Blocks.BELL.defaultBlockState().setValue(BlockStateProperties.BELL_ATTACHMENT, net.minecraft.world.level.block.state.properties.BellAttachType.CEILING));
        b.put(cx, height - 5, cz, Blocks.SOUL_CAMPFIRE);
        b.walls(cx - half - 1, height, cz - half - 1, cx + half + 1, height, cz + half + 1, Blueprint.of(Blocks.POLISHED_DEEPSLATE));
        for (int k = 0; k <= half * 5; k++) {
            int r = (int) Math.round(half * (1 - k / (half * 5.0 + 1)));
            b.fill(cx - r, height + 1 + k, cz - r, cx + r, height + 1 + k, cz + r, copper);
        }
        b.put(cx, height + 2 + half * 5, cz, Blocks.LIGHTNING_ROD);
    }

    void deadTree(int cx, int cz, int height) {
        var bark = Blueprint.of(Blocks.STRIPPED_DARK_OAK_WOOD);
        b.fill(cx, 0, cz, cx, height, cz, bark);
        for (int k = 0; k < 5; k++) {
            double angle = b.noise(cx, k, cz) * Math.PI * 2, y = height * (0.5 + k * 0.12);
            b.beam(cx, y, cz, cx + Math.cos(angle) * 3.5, y + 2.5, cz + Math.sin(angle) * 3.5, 0.2, bark);
        }
    }

    // ---- the ratmen

    /** A hill full of holes, with lamps of glowing filth. */
    void mound(int cx, int cz, int radius, int height, Direction mouth) {
        works.den(cx, cz, radius, height, mouth, mud, b.mix(Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.GRAVEL), Blueprint.of(Blocks.STRIPPED_SPRUCE_LOG));
        for (int k = 0; k < radius; k++) {
            double angle = b.noise(cx, k, cz) * Math.PI * 2, y = 1 + b.noise(cx, k, cz + 1) * height * 0.6;
            double r = radius * Math.sqrt(Math.max(0, 1 - y * y / (height * height)));
            // Holes to look out from, and pipes that let the smoke out.
            if (k % 3 == 0) b.ball(cx + Math.sin(angle) * r, y + 1, cz + Math.cos(angle) * r, 0.8, Blueprint.of(Blocks.VERDANT_FROGLIGHT));
            else if (k % 3 == 1) b.fill((int) (cx + Math.sin(angle) * r * 0.8), (int) y + 2, (int) (cz + Math.cos(angle) * r * 0.8), (int) (cx + Math.sin(angle) * r * 0.8), height + 2 + k % 4,
                    (int) (cz + Math.cos(angle) * r * 0.8), Blueprint.of(Blocks.WAXED_WEATHERED_COPPER));
        }
    }

    /** A copper cauldron as wide as a house, full of something that glows. */
    void vat(int cx, int cz, int radius) {
        for (int x : new int[] {-radius, radius}) for (int z : new int[] {-radius, radius}) b.fill(cx + x * 2 / 3, 1, cz + z * 2 / 3, cx + x * 2 / 3, 2, cz + z * 2 / 3, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.put(cx, 1, cz, Blocks.CAMPFIRE);
        b.disc(cx, cz, radius, 3, 3, Blueprint.of(Blocks.WAXED_WEATHERED_COPPER));
        b.tube(cx, cz, radius, 1, 3, 6, b.mix(Blocks.WAXED_WEATHERED_COPPER, Blocks.WAXED_EXPOSED_COPPER));
        b.disc(cx, cz, radius - 1, 4, 4, Blueprint.of(Blocks.VERDANT_FROGLIGHT));
        b.disc(cx, cz, radius - 1, 5, 5, Blueprint.of(Blocks.LIME_STAINED_GLASS));
        b.put(cx + radius - 1, 6, cz, Blocks.SLIME_BLOCK);
    }

    /** A pipe from one place to another, high enough to walk under. */
    void pipe(double x0, double y0, double z0, double x1, double y1, double z1) {
        b.beam(x0, y0, z0, x1, y1, z1, 0.7, b.mix(Blocks.WAXED_WEATHERED_COPPER, Blocks.WAXED_EXPOSED_COPPER, Blocks.WAXED_OXIDIZED_COPPER));
    }

    /** A mast of planks that leans, with a great bell under its roof. */
    void leaningBell(int cx, int cz, int height, int lean) {
        for (int x : new int[] {-2, 2}) for (int z : new int[] {-2, 2}) b.beam(cx + x * 1.5, 0, cz + z * 1.5, cx + x + lean, height, cz + z, 0.4, Blueprint.of(Blocks.STRIPPED_SPRUCE_LOG));
        for (int y = 5; y < height - 4; y += 5) {
            int at = cx + lean * y / height;
            b.walls(at - 3, y, cz - 3, at + 3, y, cz + 3, works.scrap);
        }
        int at = cx + lean;
        b.fill(at - 3, height, cz - 3, at + 3, height, cz + 3, works.scrap);
        b.ball(at, height - 3, cz, 1.6, Blueprint.of(Blocks.GOLD_BLOCK));
        b.disc(at, cz, 2, height - 5, height - 5, Blueprint.of(Blocks.GOLD_BLOCK));
        b.put(at, height - 6, cz, Blocks.VERDANT_FROGLIGHT);
        b.cone(at, cz, 4, height + 1, 7, b.mix(Blocks.MANGROVE_PLANKS, Blocks.WAXED_WEATHERED_COPPER, Blocks.SPRUCE_PLANKS));
    }

    // ---- the lizardmen

    /** Steps as tall as a house with a temple over them; stairs {@code wide} blocks to each side go up its south. */
    void pyramid(int cx, int cz, int[] halves, int step, int wide) {
        int y = 0;
        for (int half : halves) {
            b.fill(cx - half, y, cz - half, cx + half, y + step, cz + half, temple);
            b.walls(cx - half, y + step, cz - half, cx + half, y + step, cz + half, Blueprint.of(Blocks.DARK_PRISMARINE));
            for (int x : new int[] {-half, half}) for (int z : new int[] {-half, half}) b.put(cx + x, y + step + 1, cz + z, Blocks.OCHRE_FROGLIGHT);
            for (int k = -half + 3; k <= half - 3; k += 4) for (int side : new int[] {-half, half}) {
                b.put(cx + k, y + step / 2 + 1, cz + side, Blocks.GOLD_BLOCK);
                b.put(cx + side, y + step / 2 + 1, cz + k, Blocks.GOLD_BLOCK);
            }
            y += step;
        }
        int top = halves[halves.length - 1];
        for (int k = 0; k < y; k++) {
            int z = cz + top + 1 + k, h = y - k;
            b.fill(cx - wide - 1, 0, z, cx + wide + 1, h, z, temple);
            for (int x = -wide; x <= wide; x++) {
                b.put(cx + x, h, z, Blueprint.stairs(Blocks.MUD_BRICK_STAIRS, Direction.NORTH));
                b.fill(cx + x, h + 1, z, cx + x, h + 4, z, Blueprint.AIR);
            }
            for (int side : new int[] {-1, 1}) b.put(cx + side * (wide + 1), h + 1, z, Blocks.DARK_PRISMARINE_SLAB);
        }
        // The temple: six columns and a roof with a comb.
        int half = top - 1;
        for (int x : new int[] {-half, half}) for (int z = -half; z <= half; z += half) b.fill(cx + x, y + 1, cz + z, cx + x, y + 5, cz + z, Blueprint.of(Blocks.PRISMARINE_BRICKS));
        b.fill(cx - half, y + 1, cz - half, cx + half, y + 5, cz - half, temple);
        b.fill(cx - half - 1, y + 6, cz - half - 1, cx + half + 1, y + 6, cz + half + 1, Blueprint.of(Blocks.DARK_PRISMARINE));
        for (int k = 1; k <= 3; k++) b.fill(cx - half + k, y + 6 + k, cz - half + k, cx + half - k, y + 6 + k, cz + half - k, temple);
        for (int x = -half + 2; x <= half - 2; x++) b.fill(cx + x, y + 10, cz, cx + x, y + 11 + (half - Math.abs(x)) / 2 + (x & 1), cz, Blueprint.of(x % 2 == 0 ? Blocks.GOLD_BLOCK : Blocks.DARK_PRISMARINE));
        b.put(cx, y + 5, cz, Buildings.lantern(false, true));
    }

    /** Still water with lilies on it, one block deep. */
    void pool(int cx, int cz, double radius) {
        b.disc(cx, cz, radius + 1, -1, 0, b.mix(Blocks.MUD, Blocks.MOSS_BLOCK, Blocks.MUD));
        b.disc(cx, cz, radius, 0, 0, Blueprint.of(Blocks.WATER));
        int r = (int) radius;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (Math.hypot(x, z) <= radius - 0.5 && b.noise(cx + x, 4, cz + z) < 0.18) b.put(cx + x, 1, cz + z, Blocks.LILY_PAD);
    }

    void palm(int cx, int cz, int height) {
        double lean = b.noise(cx, 1, cz) * 3 - 1.5;
        b.beam(cx, 0, cz, cx + lean, height, cz, 0.2, Blueprint.of(Blocks.JUNGLE_LOG));
        for (int k = 0; k < 8; k++) {
            double angle = k * Math.PI / 4;
            for (int out = 1; out <= 4; out++) b.put((int) Math.round(cx + lean + Math.sin(angle) * out), height + (out < 3 ? 1 : out == 3 ? 0 : -1), (int) Math.round(cz + Math.cos(angle) * out), leaves(Blocks.JUNGLE_LEAVES));
        }
        b.put((int) Math.round(cx + lean), height + 1, cz, leaves(Blocks.JUNGLE_LEAVES));
    }

    /** A stone serpent that rises and looks down on who comes in from the south. */
    void serpent(double x, double z, int height) {
        for (double t = 0; t <= 1; t += 0.02) {
            double sway = Math.sin(t * Math.PI * 2) * 1.6;
            b.ball(x + sway, t * height, z + Math.sin(t * Math.PI) * -1.5, 1.4 - t * 0.4, (int) (t * height) % 4 == 0 ? Blueprint.of(Blocks.GOLD_BLOCK) : Blueprint.of(Blocks.PRISMARINE_BRICKS));
        }
        b.ball(x, height + 1, z + 1, 2, Blueprint.of(Blocks.DARK_PRISMARINE));
        b.ball(x, height + 0.5, z + 3, 1.2, Blueprint.of(Blocks.DARK_PRISMARINE));
        for (int side : new int[] {-1, 1}) {
            b.put((int) Math.round(x + side * 2), height + 2, (int) z + 2, Blocks.OCHRE_FROGLIGHT);
            b.put((int) Math.round(x + side), height - 1, (int) z + 4, Blocks.BONE_BLOCK);
        }
    }

    // ---- the demons

    /** A spike of black rock with fire in its cracks. */
    void spike(double cx, double cz, double radius, int height, double leanX, double leanZ) {
        for (int y = 0; y <= height; y++) {
            double t = y / (double) height, x = cx + leanX * t * t, z = cz + leanZ * t * t;
            b.disc((int) Math.round(x), (int) Math.round(z), radius * (1 - t), y, y, (bx, by, bz) -> {
                double n = b.noise(bx, by, bz);
                return (n < 0.05 ? Blocks.SHROOMLIGHT : n < 0.14 ? Blocks.MAGMA_BLOCK : n < 0.5 ? Blocks.BLACKSTONE : n < 0.75 ? Blocks.SMOOTH_BASALT : Blocks.POLISHED_BASALT).defaultBlockState();
            });
        }
    }

    /** A pit of lava with a rim, so that nobody walks into it by mistake. */
    void lavaPit(int cx, int cz, int radius) {
        b.disc(cx, cz, radius + 1, -2, 0, Blueprint.of(Blocks.BLACKSTONE));
        b.disc(cx, cz, radius, -1, 0, Blueprint.of(Blocks.LAVA));
        b.tube(cx, cz, radius + 1, 1, 1, 1, Blueprint.of(Blocks.NETHER_BRICK_WALL));
    }

    /** A door to where they come from: a frame of black glass with fire behind it, seen from the south. */
    void portal(int cx, int z, int half, int height) {
        b.fill(cx - half - 2, 0, z - 1, cx + half + 2, height + 2, z, b.mix(Blocks.OBSIDIAN, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN));
        for (int x = -half; x <= half; x++) for (int y = 1; y <= height - Math.abs(x) / 2; y++) {
            double swirl = Math.sin(Math.hypot(x, y - height / 2.0) * 1.1 + Math.atan2(y - height / 2.0, x) * 2);
            b.put(cx + x, y, z, swirl > 0.3 ? Blocks.ORANGE_STAINED_GLASS : swirl > -0.4 ? Blocks.RED_STAINED_GLASS : Blocks.BLACK_STAINED_GLASS);
            b.put(cx + x, y, z - 1, Blocks.SHROOMLIGHT);
        }
        for (int side : new int[] {-1, 1}) b.horn(cx + side * (half + 1), height + 2, z, side, 0, height * 0.9, 1.6, Blueprint.of(Blocks.BLACKSTONE));
        b.fill(cx - 1, height + 2, z, cx + 1, height + 4, z, Blueprint.of(Blocks.GILDED_BLACKSTONE));
    }

    void crimsonTree(int cx, int cz, int height) {
        b.disc(cx, cz, 2, 0, 0, Blueprint.of(Blocks.CRIMSON_NYLIUM));
        b.fill(cx, 1, cz, cx, height, cz, Blueprint.of(Blocks.CRIMSON_STEM));
        for (int k = 0; k <= 3; k++) b.disc(cx, cz, 3.2 - k * 0.9, height - 1 + k, height - 1 + k, b.mix(Blocks.NETHER_WART_BLOCK, Blocks.NETHER_WART_BLOCK, Blocks.SHROOMLIGHT));
        for (int k = 0; k < 6; k++) {
            int x = cx + (int) (b.noise(cx, k, cz) * 6) - 3, z = cz + (int) (b.noise(cx, k, cz + 1) * 6) - 3;
            if (b.open(x, height - 2, z) && !b.open(x, height - 1, z)) b.put(x, height - 2, z, Blocks.NETHER_WART_BLOCK);
        }
    }
}
