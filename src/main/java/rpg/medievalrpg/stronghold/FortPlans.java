package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import rpg.medievalrpg.stronghold.Blueprint.Brush;
import rpg.medievalrpg.stronghold.Faction.Role;

/** The small forts, one kind for each of the evil peoples. Their captain and the best chest are in the keep, to the north. */
final class FortPlans {
    static final int PAD = 31, SLOPE = 18;

    private FortPlans() {}

    static Blueprint draw(Faction faction, long seed) {
        var b = new Blueprint(PAD, SLOPE, seed);
        var works = new Buildings(b);
        switch (faction) {
            case ORC -> orc(b, works);
            case GOBLIN -> goblin(b, works);
            case DARK_ELF -> darkElf(b, works);
            case TROLL -> troll(b, works);
            case UNDEAD -> UnholyForts.undead(b, works);
            case RATMAN -> UnholyForts.ratman(b, works);
            case LIZARDMAN -> UnholyForts.lizardman(b, works);
            case DEMON -> UnholyForts.demon(b, works);
        }
        return b;
    }

    static void floor(Blueprint b, Block... blocks) {
        b.band(0, PAD + 0.01, 0, 0, b.mix(blocks));
    }

    /** The way to the gate and what lies on the slopes: dead land, and heads on pikes. */
    static void approach(Blueprint b, int half, Brush road, Block dead) {
        approach(b, half, 0, road, dead);
    }

    /** The land around the walls: a road to the gate, with nothing alive for {@code bare} blocks at each side of its middle. */
    static void approach(Blueprint b, int half, int bare, Brush road, Block dead) {
        int from = b.pad + 1, to = b.reach();
        for (int x = -to; x <= to; x++) for (int z = -to; z <= to; z++) {
            double far = Blueprint.octagon(x, z);
            if (far <= b.pad || far > to) continue;
            double fade = (far - b.pad) / b.slope, n = b.noise(x, 3, z);
            if (z > 0 && Math.abs(x) <= half) {
                if (n > fade * 0.6) b.ground(x, z, road.at(x, 0, z));
                else if (bare > 0) b.ground(x, z, dead.defaultBlockState());
            } else if (z > 0 && Math.abs(x) <= bare || n < 0.45 * (1 - fade)) b.ground(x, z, dead.defaultBlockState());
            else if (n > 0.996) b.ground(x, z, null, Blocks.DARK_OAK_FENCE.defaultBlockState(), Blocks.SKELETON_SKULL.defaultBlockState());
        }
        for (int z = from + 2; z < to - 2; z += 5) for (int x : new int[] {-half - 2, half + 2}) {
            b.ground(x, z, null, Blocks.DARK_OAK_FENCE.defaultBlockState(), Blocks.DARK_OAK_FENCE.defaultBlockState(),
                    Blocks.SKELETON_SKULL.defaultBlockState().setValue(BlockStateProperties.ROTATION_16, 0));
        }
    }

    // ---- orcs: a palisade, tents and a hall of black stone

    private static void orc(Blueprint b, Buildings works) {
        floor(b, Blocks.PACKED_MUD, Blocks.GRAVEL, Blocks.MUD_BRICKS, Blocks.COBBLED_DEEPSLATE);
        approach(b, 2, b.mix(Blocks.GRAVEL, Blocks.PACKED_MUD), Blocks.COARSE_DIRT);
        // Sharpened trunks, no two of the same height.
        for (int x = -27; x <= 27; x++) for (int z = -27; z <= 27; z++) {
            double far = Blueprint.octagon(x, z);
            if (far < 24 || far >= 26) continue;
            int height = (far >= 25 ? 9 : 7) + (int) (b.noise(x, 1, z) * 2);
            b.fill(x, 0, z, x, height, z, works.logs);
            if (far >= 25 && b.noise(x, 2, z) < 0.5) b.put(x, height + 1, z, Blocks.DARK_OAK_FENCE);
        }
        b.band(21, 24, 6, 6, Blueprint.of(Blocks.SPRUCE_PLANKS));
        for (int x = -22; x <= 22; x++) for (int z = -22; z <= 22; z++) {
            double far = Blueprint.octagon(x, z);
            if (far >= 21 && far < 22 && (x + z) % 5 == 0) b.fill(x, 1, z, x, 5, z, works.logs);
        }
        for (int side : new int[] {-1, 1}) for (int k = 0; k < 6; k++) for (int wide = 0; wide < 2; wide++) {
            int x = side * (20 - wide), z = 3 - k;
            b.put(x, 1 + k, z, Blueprint.stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
            if (k > 0) b.fill(x, 1, z, x, k, z, Blueprint.of(Blocks.SPRUCE_PLANKS));
        }
        for (int side : new int[] {-1, 1}) for (int wide = 0; wide < 2; wide++) for (int k = 1; k <= 3; k++) b.put(side * (20 - wide), 6, -2 - k, Blocks.SPRUCE_PLANKS);
        // The gate between two towers, under a great skull.
        for (int side : new int[] {-1, 1}) {
            int x = side * 6;
            b.fill(x - 2, 0, 21, x + 2, 12, 26, works.logs);
            b.fill(x - 1, 7, 21, x + 1, 9, 25, Blueprint.AIR);
            b.fill(x - 3, 12, 20, x + 3, 12, 27, Blueprint.of(Blocks.DARK_OAK_PLANKS));
            b.walls(x - 3, 13, 20, x + 3, 13, 27, Blueprint.of(Blocks.DARK_OAK_FENCE));
            // The way along the palisade goes through them, and a ladder leads from there to the top.
            b.fill(x - 2, 7, 23, x + 2, 9, 24, Blueprint.AIR);
            b.fill(x, 7, 21, x, 12, 21, works.logs);
            works.ladder(x, 7, 12, 22, Direction.SOUTH);
            b.post(x, 13, 24, Faction.ORC, Role.ARCHER, 3);
            b.flag(x, 6, 27, Direction.SOUTH, Faction.ORC);
            works.brazier(side * 5, 1, 28, false);
        }
        b.fill(-3, 6, 21, 3, 9, 26, works.logs);
        b.fill(-3, 7, 21, 3, 9, 24, Blueprint.AIR);
        b.fill(-3, 1, 20, 3, 5, 28, Blueprint.AIR);
        works.skullGate(0, 6, 27, 4, -1, 0);
        // The hall: soldiers below, the captain above.
        b.fill(-9, 0, -18, 9, 0, -4, Blueprint.of(Blocks.DARK_OAK_PLANKS));
        b.walls(-9, 1, -18, 9, 5, -4, works.darkStone);
        b.fill(-9, 6, -18, 9, 6, -4, Blueprint.of(Blocks.DARK_OAK_PLANKS));
        b.walls(-9, 7, -18, 9, 11, -4, Blueprint.of(Blocks.SPRUCE_PLANKS));
        for (int x = -9; x <= 9; x += 3) for (int z : new int[] {-18, -4}) {
            b.fill(x, 1, z, x, 11, z, works.logs);
            if (x < 9 && x != 0 && x != -3) b.fill(x + 1, 9, z, x + 2, 9, z, Blueprint.of(Blocks.IRON_BARS));
        }
        for (int z = -18; z <= -4; z += 7) for (int x : new int[] {-9, 9}) {
            b.fill(x, 1, z, x, 11, z, works.logs);
            if (z < -4) b.fill(x, 9, z + 3, x, 9, z + 4, Blueprint.of(Blocks.IRON_BARS));
        }
        b.gable(-9, -18, 9, -4, 12, true, Blocks.DEEPSLATE_TILE_STAIRS, Blueprint.of(Blocks.DEEPSLATE_TILES), Blueprint.of(Blocks.SPRUCE_PLANKS));
        for (int end : new int[] {-1, 1}) for (int side : new int[] {-1, 1}) b.horn(end * 10, 19, -11, 0, side, 8, 1.2, works.bone);
        works.skullGate(0, 7, -3, 2.6, -1, 0);
        works.door(0, 1, -11, Direction.SOUTH, 7, 4, 1);
        for (int x : new int[] {-4, 4}) {
            b.flag(x, 4, -3, Direction.SOUTH, Faction.ORC);
            b.fill(x, 1, -11, x, 5, -11, works.logs);
            b.fill(x, 7, -11, x, 12, -11, works.logs);
            b.put(x, 11, -10, Buildings.lantern(false, false));
            b.put(x, 10, -10, Blocks.SPRUCE_FENCE);
            b.put(x, 9, -10, Blocks.SPRUCE_FENCE);
            b.put(x, 8, -10, Blocks.SPRUCE_FENCE);
            b.put(x, 7, -10, Blocks.SPRUCE_FENCE);
        }
        b.put(0, 1, -11, Blocks.CAMPFIRE);
        for (int k = 0; k < 6; k++) {
            for (int z = -17; z <= -16; z++) {
                b.put(2 + k, 1 + k, z, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST));
                if (k > 0) b.fill(2 + k, 1, z, 2 + k, k, z, Blueprint.of(Blocks.DARK_OAK_PLANKS));
                for (int h = 2 + k; h <= 7 + k && h <= 10; h++) b.put(2 + k, h, z, Blocks.AIR);
            }
        }
        b.chest(-8, 1, -17, Direction.EAST, "armory");
        b.chest(-8, 1, -15, Direction.EAST, "barracks");
        b.barrel(-8, 1, -5, "pantry");
        b.barrel(-7, 1, -5, "pantry");
        b.fill(-3, 7, -17, 1, 7, -15, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.put(-1, 8, -17, Blueprint.stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH));
        b.put(-1, 9, -17, Blocks.GILDED_BLACKSTONE);
        b.chest(-3, 8, -17, Direction.SOUTH, "orc_treasure");
        b.chest(1, 8, -17, Direction.SOUTH, "orc_treasure");
        b.post(-1, 8, -15, Faction.ORC, Role.CAPTAIN, 14);
        b.post(-5, 7, -8, Faction.ORC, Role.GUARD, 10);
        b.post(5, 7, -8, Faction.ORC, Role.GUARD, 10);
        b.post(-3, 1, -8, Faction.ORC, Role.SOLDIER, 14);
        b.post(3, 1, -8, Faction.ORC, Role.SOLDIER, 14);
        works.lookout(-15, 14, 10, Faction.ORC);
        works.lookout(15, 14, 10, Faction.ORC);
        works.lookout(-15, -15, 10, Faction.ORC);
        works.bonfire(0, 8);
        works.tent(-9, 6, 3, 3, false);
        works.tent(9, 6, 3, 3, false);
        works.tent(-8, 15, 3, 3, true);
        works.forge(14, -9);
        works.cage(15, 0, 2);
        works.pike(-3, 1, 18, 3);
        works.pike(3, 1, 18, 3);
        b.post(-3, 1, 12, Faction.ORC, Role.SOLDIER, 18);
        b.post(3, 1, 12, Faction.ORC, Role.SOLDIER, 18);
        b.post(4, 1, 6, Faction.ORC, Role.SHAMAN, 18);
        b.post(0, 1, 17, Faction.ORC, Role.SOLDIER, 18);
    }

    // ---- goblins: whatever they stole, nailed together

    private static void goblin(Blueprint b, Buildings works) {
        floor(b, Blocks.PACKED_MUD, Blocks.GRAVEL, Blocks.PACKED_MUD, Blocks.SOUL_SOIL);
        approach(b, 2, b.mix(Blocks.PACKED_MUD, Blocks.GRAVEL), Blocks.COARSE_DIRT);
        for (int x = -27; x <= 27; x++) for (int z = -27; z <= 27; z++) {
            double far = Blueprint.octagon(x, z);
            if (far < 24 || far >= 25.4) continue;
            int part = (int) Math.floor(Math.atan2(x, z) * 9);
            int height = 4 + (int) (b.noise(part, 1, 0) * 6);
            double kind = b.noise(part, 2, 0);
            for (int y = 0; y <= height; y++) b.put(x, y, z, kind < 0.12 && y > 2 ? Blocks.IRON_BARS.defaultBlockState() : works.scrap.at(x, y, z));
            if (b.noise(x, 3, z) < 0.3) b.put(x, height + 1, z, b.noise(x, 4, z) < 0.5 ? Blocks.SPRUCE_FENCE : Blocks.POINTED_DRIPSTONE);
        }
        // Props leaning on the wall from outside, or it would fall.
        for (int k = 0; k < 16; k++) {
            double angle = (k + 0.5) * Math.PI / 8, x = Math.sin(angle), z = Math.cos(angle);
            b.beam(x * 30, 1, z * 30, x * 26, 5, z * 26, 0.3, Blueprint.of(Blocks.STRIPPED_SPRUCE_LOG));
        }
        b.fill(-3, 1, 22, 3, 5, 31, Blueprint.AIR);
        for (int side : new int[] {-1, 1}) {
            b.fill(side * 4, 0, 24, side * 4, 11, 24, Blueprint.of(Blocks.SPRUCE_LOG));
            b.fill(side * 4 - 1, 7, 23, side * 4 + 1, 7, 25, Blueprint.of(Blocks.SPRUCE_PLANKS));
            b.flag(side * 4, 5, 25, Direction.SOUTH, Faction.GOBLIN);
            b.put(side * 4, 12, 24, Blocks.CARVED_PUMPKIN);
        }
        b.fill(-4, 9, 24, 4, 10, 24, works.scrap);
        works.skullGate(0, 8, 25, 2.2, -1, 0);
        // A tower that should have fallen long ago; the captain lives as far up as one can.
        works.crooked(0, -7, new int[] {7, 6, 5, 5, 4}, 6, new String[] {"barracks", "pantry", "shaman", "armory", "goblin_treasure"},
                new Role[] {Role.SOLDIER, Role.SOLDIER, Role.SHAMAN, Role.GUARD, Role.CAPTAIN});
        works.door(0, 1, -7, Direction.SOUTH, 7, 3, 1);
        works.shack(-15, 2, 3, 6, Direction.EAST, "pantry");
        works.shack(15, 3, 3, 5, Direction.WEST, "barracks");
        works.shack(-12, 15, 3, 4, Direction.EAST, "barracks");
        works.shack(12, 15, 3, 6, Direction.WEST, "pantry");
        works.shack(-16, -13, 3, 5, Direction.EAST, "shaman");
        works.shack(16, -13, 3, 7, Direction.WEST, "armory");
        works.bridge(-15, 7, -13, 10, 7);
        works.bonfire(0, 9);
        works.junk(-7, 9, 2);
        works.junk(8, 7, 3);
        works.junk(0, -19, 3);
        works.junk(19, -4, 2);
        works.junk(-20, -5, 2);
        for (int k = 0; k < 7; k++) b.post(-6 + k * 2, 1, 15 + k % 3, Faction.GOBLIN, k == 3 ? Role.SHAMAN : k % 3 == 1 ? Role.ARCHER : Role.SOLDIER, 18);
        b.post(-9, 1, -2, Faction.GOBLIN, Role.SOLDIER, 18);
        b.post(10, 1, -3, Faction.GOBLIN, Role.SOLDIER, 18);
    }

    // ---- dark elves: a needle of black stone

    private static void darkElf(Blueprint b, Buildings works) {
        floor(b, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE);
        approach(b, 2, b.mix(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.COBBLED_DEEPSLATE, Blocks.GRAVEL), Blocks.SOUL_SOIL);
        b.band(24, 27, 0, 9, works.elfStone);
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
            double far = Blueprint.octagon(x, z);
            if (far >= 26 && far < 27) b.fill(x, 10, z, x, (x + z & 3) < 2 ? 12 : 10, z, works.elfStone);
            if (far >= 26 && far < 27 && (x + z & 7) == 0) b.fill(x, 4, z, x, 6, z, Blueprint.of(Blocks.PURPLE_STAINED_GLASS));
        }
        for (int k = 0; k < 8; k++) {
            double angle = (k + 0.5) * Math.PI / 4, far = 25.5 / Math.cos(Math.PI / 8);
            int x = (int) Math.round(Math.sin(angle) * far), z = (int) Math.round(Math.cos(angle) * far);
            b.disc(x, z, 3, 0, 16, works.elfStone);
            b.tube(x, z, 4, 1, 14, 15, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
            b.cone(x, z, 3.6, 17, 13, works.needle());
            b.put(x, 31, z, Blocks.END_ROD);
            // Room to walk past it along the wall.
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
                double wall = Blueprint.octagon(x + dx, z + dz);
                if (wall >= 24 && wall < 26) b.fill(x + dx, 10, z + dz, x + dx, 12, z + dz, Blueprint.AIR);
            }
        }
        for (int side : new int[] {-1, 1}) for (int k = 0; k < 9; k++) for (int wide = 0; wide < 2; wide++) {
            int x = side * (23 - wide), z = 4 - k;
            b.put(x, 1 + k, z, Blueprint.stairs(Blocks.DEEPSLATE_TILE_STAIRS, Direction.NORTH));
            if (k > 0) b.fill(x, 1, z, x, k, z, works.elfStone);
        }
        for (int side : new int[] {-1, 1}) for (int wide = 0; wide < 2; wide++) b.fill(side * (23 - wide), 9, -5, side * (23 - wide), 9, -7, works.elfStone);
        // A pointed gate.
        b.fill(-5, 0, 23, 5, 14, 28, works.elfStone);
        for (int k = 0; k <= 5; k++) b.fill(-5 + k, 15 + k, 25, 5 - k, 15 + k, 27, works.elfStone);
        b.fill(-5, 10, 24, 5, 12, 25, Blueprint.AIR);
        for (int x = -3; x <= 3; x++) b.fill(x, 1, 22, x, 8 - Math.abs(x), 29, Blueprint.AIR);
        for (int x : new int[] {-4, 4}) {
            b.flag(x, 6, 29, Direction.SOUTH, Faction.DARK_ELF);
            works.brazier(x + Integer.signum(x), 1, 29, true);
        }
        b.fill(-1, 11, 28, 1, 14, 28, Blueprint.of(Blocks.PURPLE_STAINED_GLASS));
        // The needle, with a room at every floor and the stairs around them.
        int cz = -5, height = 38;
        b.disc(0, cz, 9, 0, 0, Blueprint.of(Blocks.POLISHED_DEEPSLATE));
        b.tube(0, cz, 9, 2, 1, height, works.elfStone);
        b.tube(0, cz, 10, 1, 1, 3, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        for (int y : new int[] {9, 18, 27, 36}) {
            b.disc(0, cz, 7, y, y, Blueprint.of(Blocks.DEEPSLATE_TILES));
            b.tube(0, cz, 10, 1, y, y, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        }
        for (int y = 3; y < 34; y += 9) for (var side : Direction.Plane.HORIZONTAL) for (int k = 0; k < 4; k++) for (int deep = 8; deep <= 9; deep++) {
            b.put(side.getStepX() * deep, y + k, cz + side.getStepZ() * deep, deep == 9 ? Blocks.PURPLE_STAINED_GLASS_PANE : Blocks.AIR);
        }
        for (int k = 0; k < 8; k++) {
            double angle = k * Math.PI / 4 + Math.PI / 8, x = Math.sin(angle), z = Math.cos(angle);
            b.beam(x * 13.5, 1, cz + z * 13.5, x * 9.5, 22, cz + z * 9.5, 0.8, works.elfStone);
        }
        b.tube(0, cz, 11, 2, height - 1, height, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.cone(0, cz, 11, height + 1, 27, works.needle());
        for (int k = 0; k < 4; k++) b.horn(Math.sin(k * Math.PI / 2) * 11, height + 1, cz + Math.cos(k * Math.PI / 2) * 11, Math.sin(k * Math.PI / 2), Math.cos(k * Math.PI / 2), 9, 0.9, Blueprint.of(Blocks.POLISHED_BLACKSTONE));
        b.put(0, height + 29, cz, Blocks.END_ROD);
        b.helix(0, cz, 4, 0, 27, Blocks.DEEPSLATE_TILE_STAIRS, Blueprint.of(Blocks.DEEPSLATE_TILES));
        works.door(0, 1, cz, Direction.SOUTH, 9, 5, 1);
        works.door(0, 1, cz, Direction.SOUTH, 10, 5, 1);
        for (int y : new int[] {8, 17, 26, 35}) b.put(0, y, cz, Buildings.lantern(true, true));
        b.put(0, 1, cz - 2, Blocks.ENCHANTING_TABLE);
        b.chest(-2, 1, cz - 2, Direction.SOUTH, "barracks");
        b.chest(2, 10, cz - 2, Direction.SOUTH, "armory");
        b.fill(-3, 19, cz - 3, -3, 21, cz + 3, Blueprint.of(Blocks.BOOKSHELF));
        b.chest(2, 19, cz - 2, Direction.SOUTH, "shaman");
        b.put(2, 19, cz + 2, Blocks.BREWING_STAND);
        b.chest(-2, 28, cz - 2, Direction.SOUTH, "dark_elf_treasure");
        b.chest(2, 28, cz - 2, Direction.SOUTH, "dark_elf_treasure");
        b.fill(-1, 28, cz - 3, 1, 28, cz - 3, Blueprint.of(Blocks.CRYING_OBSIDIAN));
        b.post(0, 1, cz + 1, Faction.DARK_ELF, Role.GUARD, 12);
        b.post(0, 10, cz, Faction.DARK_ELF, Role.GUARD, 8);
        b.post(0, 19, cz, Faction.DARK_ELF, Role.SHAMAN, 8);
        b.post(1, 28, cz + 1, Faction.DARK_ELF, Role.GUARD, 8);
        b.post(-1, 28, cz, Faction.DARK_ELF, Role.CAPTAIN, 8);
        works.altar(15, 7);
        works.crystalTree(-14, 9, 6);
        works.crystalTree(-17, -10, 7);
        works.crystalTree(16, -12, 7);
        works.crystalTree(-8, 17, 5);
        for (int side : new int[] {-1, 1}) {
            b.post(side * 13, 10, 21, Faction.DARK_ELF, Role.ARCHER, 6);
            b.post(side * 25, 10, 3, Faction.DARK_ELF, Role.ARCHER, 6);
            b.post(side * 3, 1, 18, Faction.DARK_ELF, Role.SOLDIER, 18);
            b.post(side * 7, 1, 11, Faction.DARK_ELF, Role.SOLDIER, 18);
        }
    }

    // ---- trolls: great stones around a cave of their own making

    private static void troll(Blueprint b, Buildings works) {
        floor(b, Blocks.GRAVEL, Blocks.PACKED_MUD, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE);
        approach(b, 3, b.mix(Blocks.GRAVEL, Blocks.COBBLESTONE), Blocks.COARSE_DIRT);
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
            double far = Math.hypot(x, z);
            if (far < 25 || far > 27.5 || z > 0 && Math.abs(x) < 6) continue;
            int height = 2 + (int) (b.noise(Math.floorDiv(x, 3), 1, Math.floorDiv(z, 3)) * 3) - (far > 26.5 ? 1 : 0);
            b.fill(x, 0, z, x, height, z, works.boulder);
        }
        for (int k = 0; k < 12; k++) works.trilithon(k * Math.PI / 6, 26, k == 0 ? 10 : 8 + (int) (b.noise(k, 7, 0) * 5), k % 3 != 1);
        b.fill(-2, 1, 22, 2, 6, 30, Blueprint.AIR);
        for (int side : new int[] {-1, 1}) {
            b.horn(side * 6, 0, 28, side, 0, 12, 1.3, works.bone);
            works.brazier(side * 4, 1, 29, false);
        }
        works.den(0, -7, 14, 18, Direction.SOUTH);
        for (int side : new int[] {-1, 1}) b.flag(side * 5, 5, 8, Direction.SOUTH, Faction.TROLL);
        // A stone behind each banner, and the hoard at the back of the cave.
        for (int side : new int[] {-1, 1}) b.fill(side * 5, 0, 7, side * 5, 7, 7, works.boulder);
        b.fill(-3, 1, -17, 3, 1, -15, works.boulder);
        b.chest(-2, 2, -15, Direction.SOUTH, "troll_treasure");
        b.chest(2, 2, -15, Direction.SOUTH, "troll_treasure");
        b.put(0, 2, -16, Blocks.GOLD_BLOCK);
        b.barrel(-8, 1, -9, "pantry");
        b.barrel(-8, 1, -8, "pantry");
        b.chest(8, 1, -9, Direction.WEST, "barracks");
        works.bones(6, -4, 2);
        works.bones(-6, -3, 2);
        b.post(0, 1, -12, Faction.TROLL, Role.CAPTAIN, 14);
        b.post(-4, 1, -7, Faction.TROLL, Role.SHAMAN, 14);
        b.post(4, 1, -8, Faction.TROLL, Role.GUARD, 14);
        works.den(15, 13, 7, 7, Direction.WEST);
        b.barrel(18, 1, 13, "barracks");
        b.post(14, 1, 11, Faction.TROLL, Role.SOLDIER, 16);
        works.den(-16, 11, 6, 7, Direction.EAST);
        b.barrel(-19, 1, 11, "armory");
        b.post(-14, 1, 11, Faction.TROLL, Role.SOLDIER, 16);
        works.bonfire(0, 14);
        works.boulderPile(18, -8, 2.5);
        works.boulderPile(-19, -6, 2.2);
        works.boulderPile(-8, 19, 1.8);
        works.bones(8, 19, 2);
        works.cage(-17, 0, 1);
        works.cage(18, 0, 0);
        b.post(-4, 1, 18, Faction.TROLL, Role.SOLDIER, 18);
        b.post(0, 1, 20, Faction.TROLL, Role.SOLDIER, 18);
    }
}
