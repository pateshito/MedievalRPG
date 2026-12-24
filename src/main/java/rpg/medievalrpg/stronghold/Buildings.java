package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import rpg.medievalrpg.stronghold.Blueprint.Brush;
import rpg.medievalrpg.stronghold.Faction.Role;

/** What the evil peoples build, mostly in the forts: the city of the great fortress is of a make of its own. */
final class Buildings {
    final Blueprint b;
    final Brush logs, hide, darkStone, scrap, boulder, elfStone, bone;

    Buildings(Blueprint b) {
        this.b = b;
        logs = (x, y, z) -> (b.noise(x, 0, z) < 0.6 ? Blocks.DARK_OAK_LOG : Blocks.SPRUCE_LOG).defaultBlockState();
        hide = b.mix(Blocks.BROWN_WOOL, Blocks.BROWN_TERRACOTTA, Blocks.TERRACOTTA);
        darkStone = b.mix(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.CRACKED_DEEPSLATE_BRICKS);
        // Boards nailed on in patches of three by two, whatever was at hand.
        scrap = (x, y, z) -> {
            double n = b.noise(Math.floorDiv(x + z, 3), Math.floorDiv(y, 2), Math.floorDiv(x - z, 3));
            return (n < 0.3 ? Blocks.SPRUCE_PLANKS : n < 0.5 ? Blocks.OAK_PLANKS : n < 0.62 ? Blocks.MANGROVE_PLANKS : n < 0.74 ? Blocks.STRIPPED_SPRUCE_LOG
                    : n < 0.84 ? Blocks.JUNGLE_PLANKS : n < 0.93 ? Blocks.WEATHERED_COPPER : Blocks.HAY_BLOCK).defaultBlockState();
        };
        boulder = b.mix(Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.TUFF_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.COBBLED_DEEPSLATE);
        elfStone = b.mix(Blocks.DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE);
        bone = Blueprint.of(Blocks.BONE_BLOCK);
    }

    // ---- small things

    static BlockState lantern(boolean soul, boolean hanging) {
        return (soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState().setValue(LanternBlock.HANGING, hanging);
    }

    static BlockState chain(Direction.Axis axis) {
        return Blocks.CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    static BlockState log(Block block, Direction.Axis axis) {
        return block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    static BlockState facing(Block block, Direction facing) {
        return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    /** A pole with the skull of somebody who came too close. */
    void pike(int x, int y, int z, int height) {
        for (int k = 0; k < height; k++) b.put(x, y + k, z, Blocks.DARK_OAK_FENCE);
        b.put(x, y + height, z, Blocks.SKELETON_SKULL.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, (int) (b.noise(x, y, z) * 16)));
    }

    /** A bowl of fire on a stone foot. */
    void brazier(int x, int y, int z, boolean soul) {
        b.put(x, y, z, Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
        b.put(x, y + 1, z, Blocks.CHISELED_POLISHED_BLACKSTONE);
        b.put(x, y + 2, z, soul ? Blocks.SOUL_CAMPFIRE : Blocks.CAMPFIRE);
    }

    void bonfire(int x, int z) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) b.put(x + dx, 1, z + dz, dx == 0 || dz == 0 ? Blocks.CAMPFIRE : Blocks.COBBLED_DEEPSLATE_SLAB);
        b.put(x - 2, 1, z, Blocks.DARK_OAK_FENCE);
        b.put(x + 2, 1, z, Blocks.DARK_OAK_FENCE);
        b.put(x - 2, 2, z, Blocks.DARK_OAK_FENCE);
        b.put(x + 2, 2, z, Blocks.DARK_OAK_FENCE);
        for (int k = -2; k <= 2; k++) b.put(x + k, 3, z, log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.X));
        for (int k : new int[] {-4, 4}) for (int j = -1; j <= 1; j++) b.put(x + j, 1, z + k, log(Blocks.SPRUCE_LOG, Direction.Axis.X));
    }

    void bones(int x, int z, int size) {
        for (int dx = -size; dx <= size; dx++) for (int dz = -size; dz <= size; dz++) {
            double n = b.noise(x + dx, 5, z + dz) + (Math.abs(dx) + Math.abs(dz)) * 0.22 / size;
            if (n > 0.62 || !b.open(x + dx, 1, z + dz)) continue;
            b.put(x + dx, 1, z + dz, n < 0.12 ? Blocks.SKELETON_SKULL.defaultBlockState() : log(Blocks.BONE_BLOCK, n < 0.35 ? Direction.Axis.X : Direction.Axis.Z));
        }
    }

    /** An iron cage big enough for one. */
    void cage(int x, int y, int z) {
        b.fill(x - 1, y, z - 1, x + 1, y, z + 1, Blueprint.of(Blocks.POLISHED_BLACKSTONE));
        b.walls(x - 1, y + 1, z - 1, x + 1, y + 3, z + 1, Blueprint.of(Blocks.IRON_BARS));
        b.fill(x, y + 1, z, x, y + 3, z, Blueprint.AIR);
        b.fill(x - 1, y + 4, z - 1, x + 1, y + 4, z + 1, Blueprint.of(Blocks.POLISHED_BLACKSTONE_SLAB));
        b.put(x, y + 1, z, Blocks.SKELETON_SKULL);
    }

    void ladder(int x, int y0, int y1, int z, Direction facing) {
        for (int y = y0; y <= y1; y++) b.put(x, y, z, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing));
    }

    /** An opening three wide in the wall that faces {@code side}, {@code out} blocks from the middle. */
    void door(int cx, int y, int cz, Direction side, int out, int height, int half) {
        for (int k = -half; k <= half; k++) for (int h = 0; h < height; h++) for (int deep = 0; deep < 2; deep++) {
            int x = cx + side.getStepX() * (out - deep) + side.getClockWise().getStepX() * k, z = cz + side.getStepZ() * (out - deep) + side.getClockWise().getStepZ() * k;
            b.put(x, y + h, z, Blocks.AIR);
        }
    }

    // ---- orcs

    void tent(int cx, int cz, int half, int length, boolean alongX) {
        for (int k = 0; k <= half; k++) for (int along = -length; along <= length; along++) for (int side : new int[] {-1, 1}) {
            int across = side * (half - k);
            b.put(cx + (alongX ? along : across), 1 + k, cz + (alongX ? across : along), hide);
            if (k < half && Math.abs(along) < length) b.put(cx + (alongX ? along : across), 2 + k, cz + (alongX ? across : along), hide);
        }
        for (int end : new int[] {-length - 1, length + 1}) for (int y = 1; y <= half + 2; y++) {
            b.put(cx + (alongX ? end : 0), y, cz + (alongX ? 0 : end), y > half ? Blocks.BONE_BLOCK : Blocks.SPRUCE_FENCE);
        }
        b.put(cx, 1, cz, Blocks.RED_CARPET);
        b.barrel(cx + (alongX ? 1 : half - 2), 1, cz + (alongX ? half - 2 : 1), "barracks");
    }

    void forge(int cx, int cz) {
        smithy(cx, cz);
        b.post(cx, 1, cz + 1, Faction.ORC, Role.SOLDIER, 12);
    }

    /** A forge under a roof, with nobody in it. */
    void smithy(int cx, int cz) {
        b.fill(cx - 4, 0, cz - 3, cx + 4, 0, cz + 3, b.mix(Blocks.POLISHED_BLACKSTONE, Blocks.DEEPSLATE_TILES));
        for (int x : new int[] {-4, 4}) for (int z : new int[] {-3, 3}) b.fill(cx + x, 1, cz + z, cx + x, 4, cz + z, logs);
        b.gable(cx - 4, cz - 3, cx + 4, cz + 3, 5, true, Blocks.DEEPSLATE_TILE_STAIRS, Blueprint.of(Blocks.DEEPSLATE_TILES), Blueprint.of(Blocks.DARK_OAK_PLANKS));
        b.fill(cx - 1, 1, cz - 3, cx + 1, 10, cz - 3, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.fill(cx - 1, 1, cz - 2, cx + 1, 1, cz - 2, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.put(cx, 1, cz - 2, Blocks.LAVA_CAULDRON);
        b.put(cx - 2, 1, cz - 2, facing(Blocks.BLAST_FURNACE, Direction.SOUTH));
        b.put(cx + 2, 1, cz, facing(Blocks.ANVIL, Direction.SOUTH));
        b.put(cx - 2, 1, cz + 1, Blocks.SMITHING_TABLE);
        b.put(cx + 3, 1, cz - 2, Blocks.GRINDSTONE);
        b.chest(cx + 3, 1, cz - 1, Direction.WEST, "smithy");
    }

    /** A watchtower on four legs. */
    void lookout(int cx, int cz, int height, Faction faction) {
        for (int x : new int[] {-2, 2}) for (int z : new int[] {-2, 2}) b.fill(cx + x, 0, cz + z, cx + x, height + 3, cz + z, logs);
        b.fill(cx - 3, height, cz - 3, cx + 3, height, cz + 3, Blueprint.of(Blocks.SPRUCE_PLANKS));
        b.walls(cx - 3, height + 1, cz - 3, cx + 3, height + 1, cz + 3, Blueprint.of(Blocks.SPRUCE_FENCE));
        for (int k = 0; k <= 3; k++) b.fill(cx - 3 + k, height + 4 + k, cz - 3 + k, cx + 3 - k, height + 4 + k, cz + 3 - k, hide);
        b.fill(cx, 1, cz - 1, cx, height, cz - 1, Blueprint.of(Blocks.SPRUCE_LOG));
        ladder(cx, 1, height, cz, Direction.SOUTH);
        b.put(cx + 1, height + 3, cz + 1, lantern(false, true));
        b.post(cx + 1, height + 1, cz + 1, faction, Role.ARCHER, 3);
    }

    // ---- goblins

    /** Boxes piled up on each other by people who never saw a plumb line. */
    void crooked(int cx, int cz, int[] halves, int storey, String[] loot, Role[] roles) {
        int x = 0, z = 0, base = 0;
        for (int floor = 0; floor < halves.length; floor++) {
            int half = halves[floor];
            if (floor > 0) {
                int lean = half - 2;
                x = Math.clamp(x + (int) (b.noise(cx, floor, cz) * 5) - 2, -lean, lean);
                z = Math.clamp(z + (int) (b.noise(cx, floor, cz + 1) * 5) - 2, -lean, lean);
            }
            int ox = cx + x, oz = cz + z;
            b.fill(ox - half, base, oz - half, ox + half, base, oz + half, b.mix(Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.MANGROVE_PLANKS));
            b.fill(ox - half + 1, base + 1, oz - half + 1, ox + half - 1, base + storey - 1, oz + half - 1, Blueprint.AIR);
            b.walls(ox - half, base + 1, oz - half, ox + half, base + storey - 1, oz + half, scrap);
            for (int a : new int[] {-half, half}) for (int c : new int[] {-half, half}) {
                b.fill(ox + a, base + 1, oz + c, ox + a, base + storey - 1, oz + c, Blueprint.of(Blocks.STRIPPED_SPRUCE_LOG));
                if (floor > 0 && b.open(ox + a, base - 1, oz + c)) b.put(ox + a, base - 1, oz + c, Blocks.SPRUCE_FENCE);
            }
            for (var side : Direction.Plane.HORIZONTAL) {
                int shift = (int) (b.noise(ox, floor, oz + side.get2DDataValue()) * 3) - 1;
                int wx = ox + side.getStepX() * half + side.getClockWise().getStepX() * shift, wz = oz + side.getStepZ() * half + side.getClockWise().getStepZ() * shift;
                b.put(wx, base + 3, wz, Blocks.YELLOW_STAINED_GLASS_PANE);
                if (storey > 5) b.put(wx, base + 2, wz, Blocks.YELLOW_STAINED_GLASS_PANE);
                b.put(wx + side.getStepX(), base + 4, wz + side.getStepZ(), Blocks.SPRUCE_TRAPDOOR.defaultBlockState()
                        .setValue(TrapDoorBlock.FACING, side).setValue(TrapDoorBlock.HALF, Half.BOTTOM));
            }
            if (floor < loot.length && loot[floor] != null) b.chest(ox - half + 1, base + 1, oz - half + 1, Direction.SOUTH, loot[floor]);
            b.put(ox + half - 1, base + storey - 1, oz + half - 1, lantern(false, true));
            if (floor < roles.length && roles[floor] != null) b.post(ox + half - 1, base + 1, oz - half + 1, Faction.GOBLIN, roles[floor], 10);
            base += storey;
        }
        int half = halves[halves.length - 1];
        b.fill(cx + x - half - 1, base, cz + z - half - 1, cx + x + half + 1, base, cz + z + half + 1, Blueprint.of(Blocks.MANGROVE_PLANKS));
        b.cone(cx + x, cz + z, half + 0.6, base + 1, half + 4, b.mix(Blocks.MANGROVE_PLANKS, Blocks.WEATHERED_COPPER, Blocks.SPRUCE_PLANKS));
        for (int k = 0; k < 4; k++) b.put(cx + x, base + half + 5 + k, cz + z, Blocks.SPRUCE_FENCE);
        // The mast that holds it all, with the way up.
        b.fill(cx, 1, cz - 1, cx, base - 1, cz - 1, Blueprint.of(Blocks.SPRUCE_LOG));
        ladder(cx, 1, (halves.length - 1) * storey, cz, Direction.SOUTH);
    }

    /** A hut on stilts. */
    void shack(int cx, int cz, int half, int y, Direction front, String loot) {
        shack(cx, cz, half, y, front, loot, Faction.GOBLIN);
    }

    void shack(int cx, int cz, int half, int y, Direction front, String loot, Faction faction) {
        for (int x : new int[] {-half, half}) for (int z : new int[] {-half, half}) b.fill(cx + x, 0, cz + z, cx + x, y + 4, cz + z, Blueprint.of(Blocks.STRIPPED_SPRUCE_LOG));
        b.fill(cx - half - 1, y, cz - half - 1, cx + half + 1, y, cz + half + 1, b.mix(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS));
        b.walls(cx - half, y + 1, cz - half, cx + half, y + 4, cz + half, scrap);
        b.fill(cx - half + 1, y + 1, cz - half + 1, cx + half - 1, y + 4, cz + half - 1, Blueprint.AIR);
        b.gable(cx - half, cz - half, cx + half, cz + half, y + 5, front.getAxis() == Direction.Axis.Z, b.noise(cx, 1, cz) < 0.5 ? Blocks.MANGROVE_STAIRS : Blocks.SPRUCE_STAIRS,
                Blueprint.of(Blocks.SPRUCE_PLANKS), scrap);
        door(cx, y + 1, cz, front, half, 3, 0);
        int lx = cx + front.getStepX() * (half + 1), lz = cz + front.getStepZ() * (half + 1);
        ladder(lx, 1, y, lz, front);
        for (int k = 1; k <= y; k++) b.put(cx + front.getStepX() * half, k, cz + front.getStepZ() * half, Blocks.STRIPPED_SPRUCE_LOG);
        if (loot != null) b.barrel(cx - half + 1, y + 1, cz - half + 1, loot);
        b.put(cx + half - 1, y + 4, cz + half - 1, lantern(false, true));
        b.post(cx, y + 1, cz, faction, b.noise(cx, 9, cz) < 0.5 ? Role.ARCHER : Role.SOLDIER, 10);
    }

    /** Rubbish they think is worth a fortune. */
    void junk(int cx, int cz, int size) {
        Block[] things = {Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.COMPOSTER, Blocks.CAULDRON, Blocks.DRIED_KELP_BLOCK, Blocks.WEATHERED_COPPER, Blocks.CARVED_PUMPKIN,
                Blocks.OAK_PLANKS, Blocks.COBWEB, Blocks.MELON};
        for (int x = -size; x <= size; x++) for (int z = -size; z <= size; z++) {
            int height = (int) ((size + 1 - Math.hypot(x, z)) * (0.4 + b.noise(cx + x, 2, cz + z)));
            for (int y = 1; y <= height; y++) if (b.open(cx + x, y, cz + z)) b.put(cx + x, y, cz + z, things[(int) (b.noise(cx + x, y, cz + z) * things.length)]);
        }
    }

    /** Planks hung between two huts, with ropes at both sides. */
    void bridge(int x0, int z0, int x1, int z1, int y) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        boolean alongX = Math.abs(x1 - x0) >= Math.abs(z1 - z0);
        for (int k = 0; k <= steps; k++) {
            int x = x0 + Math.round((x1 - x0) * k / (float) steps), z = z0 + Math.round((z1 - z0) * k / (float) steps);
            for (int side = -1; side <= 1; side++) {
                int px = x + (alongX ? 0 : side), pz = z + (alongX ? side : 0);
                b.put(px, y, pz, Blocks.SPRUCE_PLANKS);
                for (int h = 1; h <= 3; h++) b.put(px, y + h, pz, h == 1 && side != 0 && k > 0 && k < steps ? Blocks.SPRUCE_FENCE : Blocks.AIR);
            }
        }
    }

    // ---- dark elves

    Brush needle() {
        return b.mix(Blocks.PURPLE_TERRACOTTA, Blocks.DEEPSLATE_TILES, Blocks.PURPLE_CONCRETE, Blocks.CRACKED_DEEPSLATE_TILES);
    }

    /** A dead tree with crystals instead of leaves. */
    void crystalTree(int cx, int cz, int height) {
        b.disc(cx, cz, 2, 0, 0, Blueprint.of(Blocks.SOUL_SOIL));
        b.fill(cx, 1, cz, cx, height, cz, Blueprint.of(Blocks.DARK_OAK_WOOD));
        for (int k = 0; k < 5; k++) {
            double angle = b.noise(cx, k, cz) * Math.PI * 2, y = height * (0.5 + k * 0.12);
            double tx = cx + Math.cos(angle) * 4, tz = cz + Math.sin(angle) * 4;
            b.beam(cx, y, cz, tx, y + 2.5, tz, 0.3, Blueprint.of(Blocks.DARK_OAK_WOOD));
            b.ball(tx, y + 3, tz, 0.9, b.mix(Blocks.AMETHYST_BLOCK, Blocks.AMETHYST_BLOCK, Blocks.CRYING_OBSIDIAN));
        }
        b.put(cx + 1, 1, cz, Blocks.COBWEB);
        b.put(cx + 1, height, cz, Blocks.COBWEB);
    }

    /** Where they call upon what should be left alone. */
    void altar(int cx, int cz) {
        b.disc(cx, cz, 5, 0, 0, b.mix(Blocks.POLISHED_BLACKSTONE, Blocks.DEEPSLATE_TILES));
        b.disc(cx, cz, 3, 1, 1, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.tube(cx, cz, 4, 1, 1, 1, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICK_SLAB));
        b.put(cx, 2, cz, Blocks.CRYING_OBSIDIAN);
        b.put(cx, 3, cz, Blocks.PURPLE_CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 4).setValue(BlockStateProperties.LIT, true));
        for (int x : new int[] {-5, 5}) for (int z : new int[] {-5, 5}) {
            for (int y = 1; y <= 7; y++) b.put(cx + x, y, cz + z, y == 4 ? Blocks.CHISELED_POLISHED_BLACKSTONE : Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
            b.put(cx + x, 8, cz + z, Blocks.SOUL_CAMPFIRE);
        }
        b.post(cx, 2, cz + 2, Faction.DARK_ELF, Role.SHAMAN, 12);
        b.post(cx + 4, 1, cz + 3, Faction.DARK_ELF, Role.SOLDIER, 14);
    }

    // ---- trolls

    /** A cave above the ground: boulders piled into a dome. */
    void den(int cx, int cz, int radius, int height, Direction mouth) {
        den(cx, cz, radius, height, mouth, boulder, b.mix(Blocks.GRAVEL, Blocks.PACKED_MUD, Blocks.COBBLESTONE), bone);
    }

    void den(int cx, int cz, int radius, int height, Direction mouth, Brush rock, Brush soil, Brush tusks) {
        for (int x = -radius - 1; x <= radius + 1; x++) for (int z = -radius - 1; z <= radius + 1; z++) for (int y = 0; y <= height; y++) {
            double lump = b.noise(Math.floorDiv(cx + x, 3), Math.floorDiv(y, 3), Math.floorDiv(cz + z, 3)) * 0.16;
            double far = Math.sqrt((x * x + z * z) / (double) (radius * radius) + y * y / (double) (height * height)) + lump;
            if (far > 1.08) continue;
            double inner = Math.sqrt((x * x + z * z) / Math.pow(radius - 2.6, 2) + y * y / Math.pow(height - 2.6, 2));
            if (y == 0) b.put(cx + x, 0, cz + z, inner < 1 ? soil : rock);
            else b.put(cx + x, y, cz + z, inner < 1 ? Blueprint.AIR : rock);
        }
        int wide = radius > 8 ? 2 : 1, tall = radius > 8 ? 6 : 4;
        for (int out = radius - 4; out <= radius + 2; out++) for (int k = -wide; k <= wide; k++) for (int y = 1; y <= tall - Math.abs(k) / 2; y++) {
            b.put(cx + mouth.getStepX() * out + mouth.getClockWise().getStepX() * k, y, cz + mouth.getStepZ() * out + mouth.getClockWise().getStepZ() * k, Blocks.AIR);
        }
        // Two tusks at the mouth.
        for (int side : new int[] {-1, 1}) {
            double x = cx + mouth.getStepX() * (radius + 1) + mouth.getClockWise().getStepX() * side * (wide + 1.5), z = cz + mouth.getStepZ() * (radius + 1) + mouth.getClockWise().getStepZ() * side * (wide + 1.5);
            b.horn(x, 0, z, mouth.getStepX(), mouth.getStepZ(), tall + 3, 1, tusks);
        }
        b.put(cx, 1, cz, Blocks.CAMPFIRE);
        b.put(cx + mouth.getClockWise().getStepX() * 2, 1, cz + mouth.getClockWise().getStepZ() * 2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
    }

    void boulderPile(int cx, int cz, double size) {
        b.ball(cx, size * 0.4, cz, size, boulder);
        b.ball(cx + size, size * 0.2, cz + size * 0.5, size * 0.6, boulder);
    }

    /** Two standing stones with a third across. */
    void trilithon(double angle, double radius, int height, boolean crossed) {
        for (int side : new int[] {-1, 1}) {
            double at = angle + side * 3.2 / radius;
            double x = Math.sin(at) * radius, z = Math.cos(at) * radius;
            for (int y = 0; y <= height; y++) b.ball(x + Math.sin(at) * y * 0.06, y, z + Math.cos(at) * y * 0.06, 1.1, boulder);
        }
        if (crossed) {
            double a = angle - 4.4 / radius, c = angle + 4.4 / radius;
            b.beam(Math.sin(a) * radius, height + 1.5, Math.cos(a) * radius, Math.sin(c) * radius, height + 1.5, Math.cos(c) * radius, 1.1, boulder);
        }
    }

    // ---- great works

    /** A skull as tall as a gate, its open mouth the way in, looking south. */
    void skullGate(int cx, int y, int z, double size, int mouthHalf, int mouthHeight) {
        var ivory = b.mix(Blocks.BONE_BLOCK, Blocks.CALCITE, Blocks.SMOOTH_SANDSTONE);
        for (int x = (int) -size - 1; x <= size + 1; x++) for (int dy = -2; dy <= size * 2.2; dy++) {
            double skull = Math.hypot(x / size, (dy - size * 1.15) / (size * 0.95)), jaw = Math.abs(x) - size * 0.68;
            if (skull > 1 && !(dy < size && jaw <= 0 && dy >= -2)) continue;
            int bulge = (int) Math.round(2.5 * Math.sqrt(Math.max(0, 1 - Math.min(1, skull) * Math.min(1, skull))));
            for (int out = -1; out <= bulge; out++) b.put(cx + x, y + dy, z + out, ivory);
            // Eyes of fire, and the hole of the nose.
            double eye = Math.hypot((Math.abs(x) - size * 0.42) / (size * 0.27), (dy - size * 1.15 - Math.abs(x) * 0.15) / (size * 0.24));
            boolean nose = Math.abs(x) <= (size * 0.95 - dy) * 0.35 && dy > size * 0.62 && dy < size * 0.95;
            if (eye <= 1 || nose) for (int out = 0; out <= bulge; out++) {
                b.put(cx + x, y + dy, z + out, out == 0 ? eye <= 0.6 ? Blocks.SHROOMLIGHT : Blocks.BLACK_CONCRETE : Blocks.AIR);
            }
        }
        for (int side : new int[] {-1, 1}) b.horn(cx + side * size * 0.8, y + size * 1.6, z, side, 0, size * 1.6, size * 0.22, Blueprint.of(Blocks.BLACKSTONE));
        for (int x = -mouthHalf; x <= mouthHalf; x++) for (int dy = 0; dy < mouthHeight; dy++) for (int out = -2; out <= 4; out++) b.put(cx + x, y + dy, z + out, Blocks.AIR);
        // Fangs hang into the mouth, but high enough for a troll.
        for (int x = -mouthHalf; x <= mouthHalf; x += 2) b.put(cx + x, y + mouthHeight - 1, z + 1, Blocks.BONE_BLOCK);
    }
}
