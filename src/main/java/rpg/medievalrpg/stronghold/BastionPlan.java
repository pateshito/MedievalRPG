package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import rpg.medievalrpg.stronghold.Blueprint.Brush;
import rpg.medievalrpg.stronghold.Faction.Role;

/**
 * The seat of a {@link LordKind}: greater than a fort and smaller than the dark capital. All have a wall with towers, a
 * court, a round arena where the lord waits and a hall behind the throne with what they have robbed; what each people
 * makes of that is its own.
 */
final class BastionPlan {
    static final int PAD = 49, SLOPE = 24;
    static final String SUFFIX = "_bastion";
    /** The arena's floor, its rim and the middle of the hall behind it. */
    private static final int ARENA = 20, RIM = 22, HALL = -33;
    private static final int WALL = 42, WALL_END = 45;

    private final Blueprint b;
    private final Buildings works;
    private final Dwellings own;
    private final Faction who;
    private final Brush wall, trim, floor, inlay;
    private final Block lamp;
    private final boolean soul;

    private BastionPlan(Faction who, long seed) {
        b = new Blueprint(PAD, SLOPE, seed);
        works = new Buildings(b);
        own = new Dwellings(b, works);
        this.who = who;
        soul = who == Faction.UNDEAD || who == Faction.DARK_ELF;
        wall = switch (who) {
            case ORC -> works.darkStone;
            case GOBLIN -> works.scrap;
            case DARK_ELF -> works.elfStone;
            case TROLL -> works.boulder;
            case UNDEAD -> own.crypt;
            case RATMAN -> own.mud;
            case LIZARDMAN -> own.temple;
            case DEMON -> own.hell;
        };
        trim = Blueprint.of(switch (who) {
            case ORC -> Blocks.POLISHED_BLACKSTONE_BRICKS;
            case GOBLIN -> Blocks.STRIPPED_SPRUCE_LOG;
            case DARK_ELF -> Blocks.POLISHED_BLACKSTONE;
            case TROLL -> Blocks.BONE_BLOCK;
            case UNDEAD -> Blocks.POLISHED_DEEPSLATE;
            case RATMAN -> Blocks.WAXED_WEATHERED_COPPER;
            case LIZARDMAN -> Blocks.DARK_PRISMARINE;
            case DEMON -> Blocks.POLISHED_BLACKSTONE_BRICKS;
        });
        floor = switch (who) {
            case ORC -> b.mix(Blocks.PACKED_MUD, Blocks.RED_SANDSTONE, Blocks.TERRACOTTA);
            case GOBLIN -> b.mix(Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.PACKED_MUD);
            case DARK_ELF -> b.mix(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES);
            case TROLL -> b.mix(Blocks.COBBLESTONE, Blocks.GRAVEL, Blocks.MOSSY_COBBLESTONE);
            case UNDEAD -> b.mix(Blocks.POLISHED_TUFF, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS);
            case RATMAN -> b.mix(Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.GREEN_TERRACOTTA);
            case LIZARDMAN -> b.mix(Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.MOSSY_COBBLESTONE);
            case DEMON -> b.mix(Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);
        };
        inlay = Blueprint.of(switch (who) {
            case ORC -> Blocks.RED_NETHER_BRICKS;
            case GOBLIN -> Blocks.WAXED_CUT_COPPER;
            case DARK_ELF -> Blocks.AMETHYST_BLOCK;
            case TROLL -> Blocks.BONE_BLOCK;
            case UNDEAD -> Blocks.WAXED_OXIDIZED_CUT_COPPER;
            case RATMAN -> Blocks.WAXED_WEATHERED_CUT_COPPER;
            case LIZARDMAN -> Blocks.GOLD_BLOCK;
            case DEMON -> Blocks.RED_NETHER_BRICKS;
        });
        lamp = switch (who) {
            case ORC, TROLL, DEMON -> Blocks.SHROOMLIGHT;
            case GOBLIN, LIZARDMAN -> Blocks.OCHRE_FROGLIGHT;
            case DARK_ELF -> Blocks.PEARLESCENT_FROGLIGHT;
            case UNDEAD -> Blocks.SEA_LANTERN;
            case RATMAN -> Blocks.VERDANT_FROGLIGHT;
        };
    }

    static Blueprint draw(Faction who, long seed) {
        var plan = new BastionPlan(who, seed);
        plan.ground();
        plan.walls();
        plan.gate();
        plan.court();
        plan.hall();
        plan.arena();
        return plan.b;
    }

    private void ground() {
        var soil = switch (who) {
            case ORC -> b.mix(Blocks.PACKED_MUD, Blocks.GRAVEL, Blocks.COBBLED_DEEPSLATE);
            case GOBLIN -> b.mix(Blocks.PACKED_MUD, Blocks.GRAVEL, Blocks.COARSE_DIRT);
            case DARK_ELF -> b.mix(Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.SOUL_SOIL);
            case TROLL -> b.mix(Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE);
            case UNDEAD -> b.mix(Blocks.PODZOL, Blocks.SOUL_SOIL, Blocks.COARSE_DIRT);
            case RATMAN -> b.mix(Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.MUD_BRICKS);
            case LIZARDMAN -> b.mix(Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.GRASS_BLOCK);
            case DEMON -> b.mix(Blocks.NETHERRACK, Blocks.BLACKSTONE, Blocks.CRIMSON_NYLIUM);
        };
        b.band(0, PAD + 0.01, 0, 0, soil);
        FortPlans.approach(b, 3, 8, floor, switch (who) {
            case UNDEAD, DARK_ELF -> Blocks.SOUL_SOIL;
            case LIZARDMAN -> Blocks.MUD;
            case DEMON -> Blocks.NETHERRACK;
            default -> Blocks.COARSE_DIRT;
        });
        for (int z = RIM - 1; z <= PAD; z++) for (int x = -3; x <= 3; x++) b.put(x, 0, z, Math.abs(x) == 3 ? inlay : floor);
    }

    // ---- the wall

    private void walls() {
        int high = who == Faction.TROLL ? 5 : 11;
        b.band(WALL, WALL_END, 0, high, who == Faction.ORC ? works.logs : wall);
        if (who != Faction.TROLL) b.band(WALL - 0.4, WALL_END + 0.8, high, high, trim);
        b.band(WALL_END - 1, WALL_END + 1, 0, 2, wall);
        for (int x = -WALL_END - 1; x <= WALL_END + 1; x++) for (int z = -WALL_END - 1; z <= WALL_END + 1; z++) {
            double far = Blueprint.octagon(x, z);
            if (far < WALL_END - 1 || far >= WALL_END) continue;
            int along = Math.floorMod(Math.abs(x) > Math.abs(z) ? z : x, 6);
            switch (who) {
                case ORC -> {
                    b.fill(x, high + 1, z, x, high + 1 + (int) (b.noise(x, 1, z) * 3), z, works.logs);
                    if (along == 0) b.beam(x, 6, z, x * 1.1, 8, z * 1.1, 0.2, works.bone);
                }
                case GOBLIN, RATMAN -> b.fill(x, high + 1, z, x, high + 1 + (int) (b.noise(Math.floorDiv(x, 3), 1, Math.floorDiv(z, 3)) * 4), z, works.scrap);
                case TROLL -> {
                    if (b.noise(x, 1, z) < 0.5) b.put(x, high + 1, z, wall);
                }
                default -> {
                    if (along < 3) b.fill(x, high + 1, z, x, high + (along == 1 ? 3 : 2), z, wall);
                    if (along == 1) b.fill(x, 5, z, x, 7, z, Blueprint.of(lamp));
                }
            }
        }
        for (int k = 0; k < 8; k++) {
            double angle = (k + 0.5) * Math.PI / 4, far = 43.5 / Math.cos(Math.PI / 8), out = Math.sin(angle), up = Math.cos(angle);
            int x = (int) Math.round(out * far), z = (int) Math.round(up * far), tall = 17 + (int) (b.noise(k, 3, 0) * 5);
            var door = Math.abs(out) > Math.abs(up) ? out > 0 ? Direction.WEST : Direction.EAST : up > 0 ? Direction.NORTH : Direction.SOUTH;
            switch (who) {
                case TROLL -> {
                    works.trilithon(angle, far, 11 + k % 3, true);
                    works.trilithon(k * Math.PI / 4 + 0.001, 44, k == 0 ? 11 : 9, k != 4);
                }
                case GOBLIN, RATMAN -> own.watchtower(x, z, 4, tall, works.scrap, trim, door, b.mix(Blocks.MANGROVE_PLANKS, Blocks.WAXED_WEATHERED_COPPER, Blocks.SPRUCE_PLANKS), who);
                case DARK_ELF -> own.watchtower(x, z, 4, tall + 4, wall, trim, door, works.needle(), who);
                case UNDEAD -> own.watchtower(x, z, 4, tall, wall, trim, door, own.copper, who);
                case ORC, DEMON, LIZARDMAN -> {
                    own.watchtower(x, z, 4, tall, wall, trim, door, null, who);
                    for (int side : new int[] {-1, 1}) {
                        double hx = x + out * 4 + up * side * 4, hz = z + up * 4 - out * side * 4;
                        b.horn(hx, tall, hz, out, up, who == Faction.LIZARDMAN ? 6 : 10, 1.3, who == Faction.ORC ? works.bone : who == Faction.DEMON ? Blueprint.of(Blocks.BLACKSTONE) : Blueprint.of(Blocks.GOLD_BLOCK));
                    }
                }
            }
        }
    }

    private void gate() {
        if (who != Faction.TROLL) {
            b.fill(-9, 0, 40, 9, 15, 47, wall);
            b.fill(-10, 15, 39, 10, 15, 48, trim);
            for (int x = -10; x <= 10; x += 4) b.fill(x, 16, 48, x + 1, 17, 48, wall);
        }
        for (int side : new int[] {-1, 1}) {
            switch (who) {
                case LIZARDMAN -> own.serpent(side * 10, 48, 13);
                case DEMON -> own.spike(side * 11, 47, 3.5, 24, -side * 4, 0);
                case UNDEAD -> own.belfry(side * 11, 44, 2, 20);
                case DARK_ELF -> b.cone(side * 7, 44, 3.4, 16, 14, works.needle());
                case GOBLIN, RATMAN -> b.fill(side * 8, 15, 44, side * 8, 21, 44, trim);
                default -> b.horn(side * 9, who == Faction.TROLL ? 0 : 13, 47, side, 0, 14, 1.8, works.bone);
            }
            if (who != Faction.TROLL) b.flag(side * 6, 8, 48, Direction.SOUTH, who);
            works.brazier(side * 6, 1, who == Faction.TROLL ? 47 : 49, soul);
            b.post(side * 2, 1, 38, who, Role.GUARD, 12);
        }
        if (who == Faction.GOBLIN || who == Faction.RATMAN) {
            b.fill(-8, 20, 44, 8, 21, 44, works.scrap);
            b.put(0, 19, 44, lamp);
        }
        // What one walks under.
        if (who == Faction.ORC || who == Faction.UNDEAD || who == Faction.DEMON) works.skullGate(0, 7, 48, 5, -1, 0);
        for (int x = -3; x <= 3; x++) b.fill(x, 1, 36, x, 8 - Math.abs(x) / 2, 49, Blueprint.AIR);
        if (who == Faction.DARK_ELF) for (int x = -3; x <= 3; x++) for (int y = 10; y <= 14 - Math.abs(x); y++) b.put(x, y, 47, Blocks.PURPLE_STAINED_GLASS);
        if (who != Faction.TROLL) for (int z = 41; z <= 46; z += 5) b.put(0, 8, z, Buildings.lantern(soul, true));
    }

    // ---- the arena

    private void arena() {
        // First its air, so that nothing of the court reaches in.
        b.disc(0, 0, ARENA, 1, 14, Blueprint.AIR);
        b.disc(0, 0, ARENA, 0, 0, floor);
        for (double r : new double[] {ARENA, 13, 6}) b.tube(0, 0, r, 1, 0, 0, inlay);
        for (int k = 0; k < 8; k++) {
            double angle = k * Math.PI / 4 + Math.PI / 8;
            b.beam(Math.sin(angle) * 6, 0, Math.cos(angle) * 6, Math.sin(angle) * ARENA, 0, Math.cos(angle) * ARENA, 0.2, inlay);
        }
        int high = who == Faction.TROLL ? 3 : 4;
        for (int x = -RIM - 1; x <= RIM + 1; x++) for (int z = -RIM - 1; z <= RIM + 1; z++) {
            double far = Math.hypot(x, z);
            if (far <= ARENA + 0.4 || far > RIM + 0.4) continue;
            boolean way = z > 0 && Math.abs(x) <= 4 || Math.abs(z) <= 2 || z < 0 && Math.abs(x) <= 10;
            if (way) {
                b.put(x, 0, z, floor);
                b.fill(x, 1, z, x, 12, z, Blueprint.AIR);
                continue;
            }
            b.fill(x, 0, z, x, high, z, wall);
            b.put(x, high + 1, z, far > RIM - 0.6 ? wall : Blueprint.AIR);
        }
        for (int k = 0; k < 16; k++) {
            double angle = (k + 0.5) * Math.PI / 8;
            int x = (int) Math.round(Math.sin(angle) * RIM), z = (int) Math.round(Math.cos(angle) * RIM);
            if (z < 0 && Math.abs(x) <= 11 || z > 0 && Math.abs(x) <= 4) continue;
            column(x, z, Math.sin(angle), Math.cos(angle), k);
        }
        throne();
    }

    /** What stands around the arena: each people puts up its own. */
    private void column(int x, int z, double outX, double outZ, int k) {
        switch (who) {
            case ORC -> {
                b.horn(x, 3, z, outX, outZ, 9, 1.3, works.bone);
                if (k % 2 == 0) works.pike((int) (x + outX * 3), 1, (int) (z + outZ * 3), 4);
            }
            case GOBLIN -> {
                b.fill(x, 1, z, x, 9 + k % 3, z, trim);
                b.put(x, 10 + k % 3, z, k % 2 == 0 ? Blocks.CARVED_PUMPKIN : lamp);
            }
            case DARK_ELF -> {
                b.fill(x, 1, z, x, 9, z, wall);
                b.ball(x, 11, z, 1.2, b.mix(Blocks.AMETHYST_BLOCK, Blocks.PEARLESCENT_FROGLIGHT, Blocks.CRYING_OBSIDIAN));
            }
            case TROLL -> {
                for (int y = 0; y <= 7 + k % 4; y++) b.ball(x, y, z, 1.1, wall);
                if (k % 2 == 0) b.put(x, 9 + k % 4, z, lamp);
            }
            case UNDEAD -> {
                b.fill(x, 1, z, x, 8, z, trim);
                b.fill(x, 9, z, x, 9, z, own.copper);
                b.put(x, 10, z, Blocks.SOUL_CAMPFIRE);
                b.put((int) Math.round(x - outX), 6, (int) Math.round(z - outZ), Blocks.CHAIN);
            }
            case RATMAN -> {
                own.pipe(x, 1, z, x, 8, z);
                b.put(x, 9, z, lamp);
            }
            case LIZARDMAN -> {
                b.fill(x, 1, z, x, 8, z, k % 2 == 0 ? Blueprint.of(Blocks.PRISMARINE_BRICKS) : trim);
                b.put(x, 5, z, Blocks.GOLD_BLOCK);
                b.put(x, 9, z, lamp);
            }
            case DEMON -> own.spike(x, z, 1.8, 11 + k % 4, -outX * 3, -outZ * 3);
        }
    }

    /** The seat of the lord, over three steps at the north of the arena. */
    private void throne() {
        for (int s = 0; s < 2; s++) {
            b.fill(-6 + s, 1 + s, -21, 6 - s, 1 + s, -16 - s, trim);
            for (int x = -6 + s; x <= 6 - s; x++) b.put(x, 1 + s, -15 - s, Blueprint.stairs(who == Faction.UNDEAD ? Blocks.POLISHED_DEEPSLATE_STAIRS : who == Faction.LIZARDMAN ? Blocks.DARK_PRISMARINE_STAIRS
                    : who == Faction.GOBLIN || who == Faction.RATMAN ? Blocks.SPRUCE_STAIRS : Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Direction.NORTH));
        }
        b.fill(-1, 3, -21, 1, 3, -20, inlay);
        b.fill(-2, 3, -21, 2, 7, -21, wall);
        b.fill(-1, 4, -21, 1, 8, -21, inlay);
        for (int side : new int[] {-1, 1}) {
            b.put(side * 2, 3, -20, wall);
            b.put(side * 2, 8, -21, lamp);
            works.brazier(side * 5, 3, -20, soul);
            b.horn(side * 3, 6, -21, side, 0, 6, 0.8, who == Faction.DEMON || who == Faction.DARK_ELF ? Blueprint.of(Blocks.BLACKSTONE) : works.bone);
        }
        b.put(0, 9, -21, Blocks.GOLD_BLOCK);
        b.post(0, 3, -18, who, Role.WARLORD, 20);
    }

    // ---- the hall behind the throne

    private void hall() {
        String treasure = who.getSerializedName() + "_treasure";
        switch (who) {
            case ORC -> {
                box(12, 8, 11, works.darkStone);
                b.gable(-12, HALL - 8, 12, HALL + 8, 12, true, Blocks.DEEPSLATE_TILE_STAIRS, Blueprint.of(Blocks.DEEPSLATE_TILES), works.logs);
                for (int side : new int[] {-1, 1}) for (int end : new int[] {-8, 8}) b.horn(side * 13, 10, HALL + end, side, 0, 15, 1.9, works.bone);
                works.skullGate(0, 11, HALL + 9, 6, -1, 0);
            }
            case GOBLIN -> {
                works.crooked(0, HALL, new int[] {8, 7, 6, 6, 5, 4}, 6, new String[] {null, "armory", "pantry", "shaman", "barracks", "smithy"},
                        new Role[] {Role.GUARD, Role.SOLDIER, Role.SOLDIER, Role.SHAMAN, Role.ARCHER, Role.ARCHER});
                works.door(0, 1, HALL, Direction.SOUTH, 8, 4, 2);
            }
            case DARK_ELF -> {
                b.disc(0, HALL, 9, 0, 40, wall);
                for (int y : new int[] {12, 24, 40}) b.tube(0, HALL, 10, 1, y, y, trim);
                b.disc(0, HALL, 7, 1, 11, Blueprint.AIR);
                for (int k = 0; k < 8; k++) {
                    double angle = k * Math.PI / 4;
                    for (int y = 15; y <= 36; y++) if (y % 12 < 9) b.put((int) Math.round(Math.sin(angle) * 9), y, HALL + (int) Math.round(Math.cos(angle) * 9), y % 3 == 0 ? Blocks.CRYING_OBSIDIAN : Blocks.PURPLE_STAINED_GLASS);
                }
                b.cone(0, HALL, 10, 41, 28, works.needle());
                for (int side : new int[] {-1, 1}) {
                    b.disc(side * 12, HALL, 3, 0, 26, wall);
                    b.cone(side * 12, HALL, 4, 27, 16, works.needle());
                    b.beam(side * 12, 22, HALL, 0, 30, HALL, 0.8, wall);
                }
            }
            case TROLL -> {
                works.den(0, HALL, 11, 16, Direction.SOUTH);
                for (int side : new int[] {-1, 1}) b.horn(side * 7, 9, HALL + 7, side, 0.5, 15, 2, works.bone);
            }
            case UNDEAD -> {
                own.chapel(-9, HALL - 8, 9, HALL + 8, 13);
                for (int side : new int[] {-1, 1}) own.belfry(side * 13, HALL + 5, 2, 27);
            }
            case RATMAN -> {
                own.mound(0, HALL, 11, 15, Direction.SOUTH);
                own.leaningBell(17, HALL + 1, 26, -4);
                for (int side : new int[] {-1, 1}) own.pipe(side * 8, 9, HALL + 6, side * 14, 12, HALL + 14);
            }
            case LIZARDMAN -> {
                own.pyramid(0, HALL - 1, new int[] {11, 8, 6}, 3, 2);
                b.fill(-9, 1, HALL - 7, 9, 4, HALL + 5, Blueprint.AIR);
                for (int x = -6; x <= 6; x += 6) for (int z : new int[] {HALL - 5, HALL + 2}) b.fill(x, 1, z, x, 4, z, trim);
            }
            case DEMON -> {
                box(11, 8, 13, own.hell);
                own.portal(0, HALL + 9, 4, 14);
                for (int side : new int[] {-1, 1}) for (int end : new int[] {-8, 8}) own.spike(side * 12, HALL + end, 3.4, 27, -side * 4, 0);
            }
        }
        // The ways in are at both sides of the throne.
        int door = switch (who) {
            case ORC, UNDEAD, DEMON -> 8;
            case LIZARDMAN -> 7;
            default -> 0;
        };
        if (door > 0) for (int side : new int[] {-1, 1}) b.fill(side * door - 1, 1, HALL + (who == Faction.LIZARDMAN ? 5 : 7), side * door + 1, 4, HALL + 11, Blueprint.AIR);
        if (who == Faction.DARK_ELF) b.fill(-2, 1, HALL + 6, 2, 5, HALL + 10, Blueprint.AIR);
        int half = who == Faction.GOBLIN || who == Faction.DARK_ELF ? 5 : 7, back = HALL - (who == Faction.DARK_ELF || who == Faction.GOBLIN ? 4 : 6);
        for (int x = -half; x <= half; x++) if (x != 0) b.put(x, 0, back, inlay);
        b.chest(0, 1, back, Direction.SOUTH, "vault");
        for (int side : new int[] {-1, 1}) {
            b.chest(side * 2, 1, back, Direction.SOUTH, treasure);
            b.put(side, 1, back, Blocks.GOLD_BLOCK);
            b.chest(side * 4, 1, back + 1, Direction.SOUTH, side > 0 ? "armory" : "smithy");
            b.put(side * 3, 1, back, lamp);
            b.post(side * 3, 1, back + 5, who, Role.GUARD, 8);
        }
    }

    /** A hall with a ceiling: walls {@code half} blocks to the sides of its middle and {@code deep} to the front and the back. */
    private void box(int half, int deep, int height, Brush brush) {
        b.fill(-half, 0, HALL - deep, half, 0, HALL + deep, floor);
        b.walls(-half, 1, HALL - deep, half, height, HALL + deep, brush);
        b.fill(-half + 1, 1, HALL - deep + 1, half - 1, height - 1, HALL + deep - 1, Blueprint.AIR);
        b.fill(-half, height, HALL - deep, half, height, HALL + deep, trim);
        for (int x = -half; x <= half; x += half) for (int z = HALL - deep; z <= HALL + deep; z += deep) if (x != 0) b.fill(x, 1, z, x, height, z, trim);
        for (int x : new int[] {-half + 4, half - 4}) for (int z : new int[] {HALL - 3, HALL + 3}) {
            b.fill(x, height - 3, z, x, height - 1, z, Blueprint.of(Buildings.chain(Direction.Axis.Y)));
            b.put(x, height - 4, z, lamp);
        }
    }

    // ---- the court

    private void court() {
        for (int side : new int[] {-1, 1}) {
            b.post(side * 6, 1, 27, who, Role.SOLDIER, 16);
            b.post(side * 9, 1, 34, who, Role.SOLDIER, 16);
            b.post(side * 26, 1, 1, who, Role.GUARD, 14);
            b.post(side * 5, 1, 31, who, side > 0 ? Role.SHAMAN : Role.SOLDIER, 16);
        }
        switch (who) {
            case ORC -> {
                for (int side : new int[] {-1, 1}) {
                    works.tent(side * 32, 9, 3, 4, false);
                    works.tent(side * 32, -9, 3, 4, false);
                    works.bonfire(side * 15, 31);
                    works.cage(side * 30, 1, -20);
                    b.post(side * 28, 1, 14, who, Role.SOLDIER, 14);
                }
                works.forge(26, 25);
                works.tent(-26, 25, 3, 4, true);
            }
            case GOBLIN -> {
                for (int side : new int[] {-1, 1}) {
                    works.shack(side * 32, 10, 3, 5, side > 0 ? Direction.WEST : Direction.EAST, "pantry");
                    works.shack(side * 32, -9, 3, 7, side > 0 ? Direction.WEST : Direction.EAST, side > 0 ? "armory" : "barracks");
                    works.shack(side * 18, 30, 3, 4, Direction.NORTH, "barracks");
                    works.junk(side * 29, 22, 3);
                    works.junk(side * 27, -19, 3);
                }
                works.bridge(-32, 5, -32, 5, 5);
            }
            case DARK_ELF -> {
                for (int side : new int[] {-1, 1}) {
                    works.crystalTree(side * 31, 14, 7);
                    works.crystalTree(side * 33, -2, 8);
                    works.crystalTree(side * 13, 32, 6);
                    works.crystalTree(side * 26, -22, 8);
                }
                works.altar(24, 24);
                works.altar(-24, 24);
                b.chest(33, 1, 8, Direction.WEST, "shaman");
                b.chest(-33, 1, 8, Direction.EAST, "barracks");
            }
            case TROLL -> {
                for (int side : new int[] {-1, 1}) {
                    works.den(side * 32, 9, 6, 7, side > 0 ? Direction.WEST : Direction.EAST);
                    b.barrel(side * 35, 1, 9, side > 0 ? "barracks" : "pantry");
                    b.post(side * 25, 1, 15, who, Role.SOLDIER, 14);
                    works.boulderPile(side * 31, -12, 3);
                    works.boulderPile(side * 14, 35, 2.4);
                    works.bones(side * 22, 27, 3);
                    works.cage(side * 28, 1, -20);
                }
                works.bonfire(-12, 28);
            }
            case UNDEAD -> {
                for (int side : new int[] {-1, 1}) {
                    own.tomb(side * 33, 9, side > 0 ? Direction.WEST : Direction.EAST, side > 0 ? "barracks" : "pantry", Role.SOLDIER);
                    own.tomb(side * 33, -9, side > 0 ? Direction.WEST : Direction.EAST, side > 0 ? "armory" : "shaman", side > 0 ? Role.SOLDIER : Role.SHAMAN);
                    own.graves(side > 0 ? 12 : -24, 27, side > 0 ? 24 : -12, 33);
                    own.deadTree(side * 28, 20, 8);
                    own.deadTree(side * 27, -20, 9);
                    own.graves(side > 0 ? 27 : -33, 18, side > 0 ? 33 : -27, 19);
                }
            }
            case RATMAN -> {
                for (int side : new int[] {-1, 1}) {
                    own.mound(side * 32, 10, 6, 8, side > 0 ? Direction.WEST : Direction.EAST);
                    b.barrel(side * 35, 1, 10, side > 0 ? "barracks" : "pantry");
                    b.post(side * 30, 1, 12, who, Role.SOLDIER, 14);
                    own.vat(side * 31, -10, 4);
                    own.pipe(side * 31, 8, -10, side * 20, 10, -24);
                    works.junk(side * 15, 32, 3);
                    works.shack(side * 24, 25, 2, 6, Direction.NORTH, side > 0 ? "armory" : "shaman", who);
                }
            }
            case LIZARDMAN -> {
                var bamboo = b.mix(Blocks.BAMBOO_PLANKS, Blocks.BAMBOO_MOSAIC);
                for (int side : new int[] {-1, 1}) {
                    own.pool(side * 31, 5, 5);
                    own.pool(side * 17, 31, 4);
                    own.hut(side * 32, -8, 3, 5, side > 0 ? Direction.WEST : Direction.EAST, bamboo, Blocks.STRIPPED_JUNGLE_LOG, Blocks.BAMBOO_STAIRS, bamboo, who, side > 0 ? "barracks" : "shaman");
                    own.hut(side * 28, 19, 3, 4, side > 0 ? Direction.WEST : Direction.EAST, bamboo, Blocks.STRIPPED_JUNGLE_LOG, Blocks.BAMBOO_STAIRS, bamboo, who, side > 0 ? "armory" : "pantry");
                    own.palm(side * 36, 13, 9);
                    own.palm(side * 26, -19, 11);
                    own.palm(side * 11, 36, 8);
                    own.palm(side * 24, 31, 10);
                }
            }
            case DEMON -> {
                for (int side : new int[] {-1, 1}) {
                    own.lavaPit(side * 32, 9, 5);
                    own.lavaPit(side * 15, 32, 4);
                    own.crimsonTree(side * 30, -6, 8);
                    own.crimsonTree(side * 26, 24, 7);
                    works.cage(side * 31, 1, -16);
                    works.cage(side * 26, 1, -21);
                    b.chest(side * 36, 1, 0, side > 0 ? Direction.WEST : Direction.EAST, side > 0 ? "barracks" : "shaman");
                    b.post(side * 33, 1, -1, who, Role.SOLDIER, 14);
                }
            }
        }
    }
}
