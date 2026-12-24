package rpg.medievalrpg.stronghold;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import rpg.medievalrpg.stronghold.Faction.Role;

/** The forts of the undead, the ratmen, the lizardmen and the demons, drawn like the others of {@link FortPlans}. */
final class UnholyForts {
    private UnholyForts() {}

    // ---- the undead: a churchyard whose dead have got up

    static void undead(Blueprint b, Buildings works) {
        var own = new Dwellings(b, works);
        FortPlans.floor(b, Blocks.PODZOL, Blocks.COARSE_DIRT, Blocks.SOUL_SOIL, Blocks.MOSSY_COBBLESTONE);
        var road = b.mix(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.GRAVEL);
        FortPlans.approach(b, 2, road, Blocks.SOUL_SOIL);
        // A low wall with a railing, and a pillar with a light every so often.
        b.band(26, 27.5, 0, 2, own.crypt);
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
            double far = Blueprint.octagon(x, z);
            if (far < 26 || far >= 27.5) continue;
            boolean pillar = Math.floorMod(Math.abs(x) > Math.abs(z) ? z : x, 6) == 0;
            if (pillar) {
                b.fill(x, 3, z, x, 6, z, own.crypt);
                b.put(x, 7, z, (x + z) % 4 == 0 ? Buildings.lantern(true, false) : Blocks.STONE_BRICK_SLAB.defaultBlockState());
            } else b.fill(x, 3, z, x, 5, z, Blueprint.of(Blocks.IRON_BARS));
        }
        for (int side : new int[] {-1, 1}) own.watchtower(side * 7, 26, 3, 13, own.crypt, Blueprint.of(Blocks.POLISHED_DEEPSLATE), Direction.NORTH, own.copper, Faction.UNDEAD);
        b.fill(-4, 0, 25, 4, 9, 27, own.crypt);
        for (int k = 0; k < 4; k++) b.fill(-4 + k, 10 + k, 26, 4 - k, 10 + k, 26, own.crypt);
        for (int x = -2; x <= 2; x++) b.fill(x, 1, 24, x, 7 - Math.abs(x), 28, Blueprint.AIR);
        b.put(0, 11, 27, Blocks.SKELETON_SKULL.defaultBlockState());
        b.fill(0, 10, 27, 0, 10, 27, Blueprint.of(Blocks.POLISHED_DEEPSLATE));
        for (int side : new int[] {-1, 1}) b.flag(side * 4, 6, 28, Direction.SOUTH, Faction.UNDEAD);
        for (int z = 0; z <= 25; z++) for (int x = -2; x <= 2; x++) if (b.noise(x, 9, z) < 0.85) b.put(x, 0, z, road);
        // The church, with its captain before the altar.
        own.chapel(-7, -21, 7, 0, 11);
        for (int side : new int[] {-1, 1}) own.belfry(side * 10, 0, 2, 19);
        b.fill(-4, 1, -20, 4, 1, -17, Blueprint.of(Blocks.POLISHED_DEEPSLATE));
        for (int x = -4; x <= 4; x++) b.put(x, 1, -16, Blueprint.stairs(Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.NORTH));
        b.fill(-1, 2, -20, 1, 2, -20, Blueprint.of(Blocks.CHISELED_DEEPSLATE));
        b.put(0, 3, -20, Blocks.SOUL_CAMPFIRE);
        b.chest(-3, 2, -20, Direction.SOUTH, "undead_treasure");
        b.chest(3, 2, -20, Direction.SOUTH, "undead_treasure");
        for (int z = -12; z <= -4; z += 4) for (int side : new int[] {-1, 1}) for (int x = 3; x <= 5; x++) b.put(side * x, 1, z, Blueprint.stairs(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        b.post(0, 2, -18, Faction.UNDEAD, Role.CAPTAIN, 14);
        b.post(-1, 1, -8, Faction.UNDEAD, Role.GUARD, 14);
        b.post(1, 1, -5, Faction.UNDEAD, Role.GUARD, 14);
        own.tomb(-17, 6, Direction.EAST, "barracks", Role.SOLDIER);
        own.tomb(17, 6, Direction.WEST, "armory", Role.SOLDIER);
        own.tomb(-17, -8, Direction.EAST, "shaman", Role.SHAMAN);
        own.tomb(17, -8, Direction.WEST, "pantry", Role.SOLDIER);
        own.graves(-12, 9, -5, 20);
        own.graves(5, 9, 12, 20);
        own.graves(-20, 13, -16, 16);
        own.graves(16, 13, 20, 16);
        own.deadTree(-14, 18, 6);
        own.deadTree(15, 18, 7);
        own.deadTree(-15, -16, 7);
        for (int k = 0; k < 6; k++) b.post(-5 + k * 2, 1, k % 2 == 0 ? 7 : 22, Faction.UNDEAD, k == 2 ? Role.SHAMAN : Role.SOLDIER, 18);
    }

    // ---- the ratmen: a hill they have eaten from inside

    static void ratman(Blueprint b, Buildings works) {
        var own = new Dwellings(b, works);
        FortPlans.floor(b, Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.MUD_BRICKS, Blocks.GRAVEL);
        FortPlans.approach(b, 2, b.mix(Blocks.PACKED_MUD, Blocks.GRAVEL), Blocks.COARSE_DIRT);
        // A bank of mud with stakes and rubbish in it.
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
            double far = Blueprint.octagon(x, z);
            if (far < 23.5 || far >= 27.5) continue;
            int height = (int) (4 + b.noise(Math.floorDiv(x, 4), 1, Math.floorDiv(z, 4)) * 3 - Math.abs(far - 25.5) * 1.6);
            b.fill(x, 0, z, x, height, z, own.mud);
            if (Math.abs(far - 25.5) < 0.6) {
                if (b.noise(x, 2, z) < 0.35) b.fill(x, height + 1, z, x, height + 3, z, works.scrap);
                else if (b.noise(x, 2, z) < 0.55) b.put(x, height + 1, z, Blocks.POINTED_DRIPSTONE);
            }
        }
        b.fill(-3, 1, 21, 3, 6, 30, Blueprint.AIR);
        for (int side : new int[] {-1, 1}) {
            b.fill(side * 4, 0, 24, side * 4, 9, 26, works.scrap);
            b.flag(side * 4, 6, 27, Direction.SOUTH, Faction.RATMAN);
            b.beam(side * 4, 9, 25, side * 9, 1, 29, 0.3, Blueprint.of(Blocks.STRIPPED_SPRUCE_LOG));
        }
        own.pipe(-6, 9, 25, 6, 9, 25);
        b.put(0, 8, 25, Buildings.lantern(false, true));
        b.put(0, 10, 25, Blocks.VERDANT_FROGLIGHT);
        own.mound(0, -8, 14, 15, Direction.SOUTH);
        for (int x : new int[] {-6, 6}) for (int z : new int[] {-12, -4}) {
            b.fill(x, 1, z, x, 11, z, Blueprint.of(Blocks.STRIPPED_SPRUCE_LOG));
            b.put(x, 5, z + 1, Blocks.VERDANT_FROGLIGHT);
        }
        b.fill(-3, 1, -17, 3, 1, -14, works.scrap);
        b.chest(-3, 2, -16, Direction.SOUTH, "ratman_treasure");
        b.chest(3, 2, -16, Direction.SOUTH, "ratman_treasure");
        b.put(0, 2, -17, Blocks.GOLD_BLOCK);
        b.put(1, 2, -17, Blocks.VERDANT_FROGLIGHT);
        b.barrel(-9, 1, -8, "pantry");
        b.barrel(-9, 1, -7, "pantry");
        b.chest(9, 1, -8, Direction.WEST, "armory");
        b.post(0, 2, -15, Faction.RATMAN, Role.CAPTAIN, 14);
        b.post(-4, 1, -8, Faction.RATMAN, Role.SHAMAN, 14);
        for (int side : new int[] {-1, 1}) {
            b.post(side * 4, 1, -11, Faction.RATMAN, Role.GUARD, 12);
            b.post(side * 3, 1, -3, Faction.RATMAN, Role.SOLDIER, 12);
        }
        own.mound(-16, 10, 6, 7, Direction.EAST);
        b.barrel(-19, 1, 10, "barracks");
        b.post(-14, 1, 12, Faction.RATMAN, Role.SOLDIER, 14);
        own.mound(17, 9, 6, 8, Direction.WEST);
        b.barrel(20, 1, 9, "shaman");
        b.post(15, 1, 11, Faction.RATMAN, Role.SHAMAN, 14);
        own.leaningBell(-15, -17, 17, 3);
        own.vat(9, 16, 3);
        own.pipe(9, 7, 16, 9, 9, 12);
        own.pipe(9, 9, 12, 16, 9, 9);
        own.vat(18, -10, 2);
        works.junk(-8, 17, 2);
        works.junk(-19, -6, 2);
        works.junk(15, 19, 1);
        works.shack(-9, 9, 2, 5, Direction.SOUTH, "pantry", Faction.RATMAN);
        for (int k = 0; k < 8; k++) b.post(-5 + k, 1, k % 2 == 0 ? 13 : 19, Faction.RATMAN, k % 4 == 1 ? Role.ARCHER : Role.SOLDIER, 18);
    }

    // ---- the lizardmen: a temple in a marsh of their own

    static void lizardman(Blueprint b, Buildings works) {
        var own = new Dwellings(b, works);
        FortPlans.floor(b, Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.GRASS_BLOCK, Blocks.MOSSY_COBBLESTONE);
        var road = b.mix(Blocks.MUD_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.PACKED_MUD);
        FortPlans.approach(b, 2, road, Blocks.MUD);
        // Reeds of wood, tall and sharp, and a wall of stone between them.
        b.band(25, 27, 0, 3, own.temple);
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
            double far = Blueprint.octagon(x, z);
            if (far < 26 || far >= 27) continue;
            int along = Math.floorMod(Math.abs(x) > Math.abs(z) ? z : x, 8);
            if (along == 0) {
                b.fill(x, 4, z, x, 7, z, Blueprint.of(Blocks.PRISMARINE_BRICKS));
                b.put(x, 8, z, Blocks.OCHRE_FROGLIGHT);
            } else b.fill(x, 4, z, x, 4 + (along * 3 + (x + z & 1)) % 4, z, Blueprint.of(Blocks.STRIPPED_BAMBOO_BLOCK));
        }
        b.fill(-3, 1, 23, 3, 9, 29, Blueprint.AIR);
        for (int side : new int[] {-1, 1}) {
            own.serpent(side * 6, 27, 9);
            b.fill(side * 4, 0, 25, side * 4, 7, 26, own.temple);
            b.flag(side * 4, 5, 27, Direction.SOUTH, Faction.LIZARDMAN);
        }
        own.pyramid(0, -10, new int[] {12, 9, 6}, 4, 2);
        for (int side : new int[] {-1, 1}) {
            b.chest(side * 3, 13, -14, Direction.SOUTH, "lizardman_treasure");
            b.put(side * 4, 13, -14, Blocks.GOLD_BLOCK);
            b.post(side * 3, 13, -8, Faction.LIZARDMAN, Role.GUARD, 6);
            own.pool(side * 14, 11, 4);
            own.palm(side * 20, 13, 9);
            own.palm(side * 9, 17, 7);
            own.palm(side * 20, -7, 10);
            own.palm(side * 17, -18, 8);
            b.post(side * 5, 1, 11, Faction.LIZARDMAN, Role.SOLDIER, 18);
            b.post(side * 4, 1, 19, Faction.LIZARDMAN, Role.SOLDIER, 18);
        }
        b.post(0, 13, -11, Faction.LIZARDMAN, Role.CAPTAIN, 6);
        b.fill(-1, 13, -14, 1, 13, -14, Blueprint.of(Blocks.CHISELED_SANDSTONE));
        b.put(0, 14, -14, Blocks.OCHRE_FROGLIGHT);
        // A room inside, with its door under the stairs' side.
        b.fill(-9, 1, -14, -4, 4, -8, Blueprint.AIR);
        b.fill(-13, 1, -11, -9, 3, -10, Blueprint.AIR);
        b.chest(-5, 1, -13, Direction.WEST, "shaman");
        b.chest(-5, 1, -9, Direction.WEST, "armory");
        b.put(-9, 4, -14, Buildings.lantern(false, true));
        b.post(-7, 1, -11, Faction.LIZARDMAN, Role.SHAMAN, 8);
        var bamboo = b.mix(Blocks.BAMBOO_PLANKS, Blocks.BAMBOO_MOSAIC);
        own.hut(-17, 1, 2, 4, Direction.EAST, bamboo, Blocks.STRIPPED_JUNGLE_LOG, Blocks.BAMBOO_STAIRS, bamboo, Faction.LIZARDMAN, "barracks");
        own.hut(18, 2, 2, 5, Direction.WEST, bamboo, Blocks.STRIPPED_JUNGLE_LOG, Blocks.BAMBOO_STAIRS, bamboo, Faction.LIZARDMAN, "pantry");
        own.hut(-9, 23 - 2, 2, 5, Direction.EAST, bamboo, Blocks.STRIPPED_JUNGLE_LOG, Blocks.BAMBOO_STAIRS, bamboo, Faction.LIZARDMAN, "pantry");
        b.post(2, 1, 15, Faction.LIZARDMAN, Role.SHAMAN, 18);
        for (int z = 13; z <= 25; z++) for (int x = -2; x <= 2; x++) if (b.noise(x, 9, z) < 0.85) b.put(x, 0, z, road);
    }

    // ---- the demons: a piece of their world stuck in this one

    static void demon(Blueprint b, Buildings works) {
        var own = new Dwellings(b, works);
        FortPlans.floor(b, Blocks.NETHERRACK, Blocks.BLACKSTONE, Blocks.CRIMSON_NYLIUM, Blocks.SOUL_SOIL);
        var road = b.mix(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.NETHER_BRICKS, Blocks.BLACKSTONE);
        FortPlans.approach(b, 2, road, Blocks.NETHERRACK);
        b.band(25, 27, 0, 7, own.hell);
        b.band(24.5, 27.8, 7, 7, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
            double far = Blueprint.octagon(x, z);
            int along = Math.floorMod(Math.abs(x) > Math.abs(z) ? z : x, 6);
            if (far >= 26 && far < 27) b.fill(x, 8, z, x, along < 3 ? 9 : 7, z, own.hell);
            if (far >= 26 && far < 27 && along == 1) b.fill(x, 3, z, x, 5, z, Blueprint.of(Blocks.SHROOMLIGHT));
        }
        for (int k = 0; k < 8; k++) {
            double angle = (k + 0.5) * Math.PI / 4, far = 27.5 / Math.cos(Math.PI / 8), x = Math.sin(angle), z = Math.cos(angle);
            own.spike(x * far, z * far, 3.4, 15 + (int) (b.noise(k, 5, 0) * 9), -x * 3, -z * 3);
        }
        b.fill(-5, 0, 24, 5, 11, 28, own.hell);
        b.fill(-3, 1, 22, 3, 6, 30, Blueprint.AIR);
        works.skullGate(0, 6, 29, 4, -1, 0);
        for (int side : new int[] {-1, 1}) {
            b.flag(side * 5, 5, 29, Direction.SOUTH, Faction.DEMON);
            own.watchtower(side * 14, 17, 3, 12, own.hell, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS), Direction.NORTH, null, Faction.DEMON);
            for (int k = 0; k < 4; k++) b.horn(side * 14 + (k % 2 == 0 ? 3 : -3), 12, 17 + (k < 2 ? 3 : -3), k % 2 == 0 ? 1 : -1, k < 2 ? 0.6 : -0.6, 7, 0.9, Blueprint.of(Blocks.BLACKSTONE));
        }
        // The hall, open to the north for the fire, with the captain before the door to their world.
        b.fill(-10, 0, -21, 10, 0, -3, b.mix(Blocks.POLISHED_BLACKSTONE, Blocks.RED_NETHER_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS));
        b.walls(-10, 1, -21, 10, 13, -3, own.hell);
        b.fill(-9, 1, -20, 9, 12, -4, Blueprint.AIR);
        b.fill(-10, 13, -21, 10, 13, -3, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        for (int k = 1; k <= 6; k++) b.walls(-10 + k, 13 + k, -21 + k, 10 - k, 13 + k, -3 - k, own.hell);
        b.fill(-4, 20, -15, 4, 20, -9, Blueprint.of(Blocks.POLISHED_BLACKSTONE_BRICKS));
        for (int x : new int[] {-10, 10}) for (int z : new int[] {-21, -3}) {
            b.disc(x, z, 2, 0, 16, own.hell);
            b.horn(x, 16, z, Integer.signum(x) * 0.8, z < -10 ? -0.8 : 0.8, 12, 1.6, Blueprint.of(Blocks.BLACKSTONE));
        }
        for (int x = -6; x <= 6; x += 4) if (Math.abs(x) > 2) for (int z : new int[] {-21, -3}) b.fill(x, 4, z, x, 9, z, Blueprint.of(Blocks.RED_STAINED_GLASS));
        for (int z = -17; z <= -7; z += 5) for (int x : new int[] {-10, 10}) b.fill(x, 4, z, x, 9, z, Blueprint.of(Blocks.RED_STAINED_GLASS));
        works.door(0, 1, -12, Direction.SOUTH, 9, 6, 2);
        own.portal(0, -19, 3, 8);
        for (int side : new int[] {-1, 1}) {
            for (int z = -16; z <= -6; z++) {
                b.put(side * 6, -1, z, Blocks.LAVA);
                b.put(side * 6, -2, z, Blocks.BLACKSTONE);
                b.put(side * 5, -1, z, Blocks.BLACKSTONE);
                b.put(side * 7, -1, z, Blocks.BLACKSTONE);
                b.put(side * 6, 0, z, Blocks.IRON_BARS);
            }
            b.put(side * 6, -1, -17, Blocks.BLACKSTONE);
            b.put(side * 6, -1, -5, Blocks.BLACKSTONE);
            b.chest(side * 8, 1, -19, Direction.SOUTH, "demon_treasure");
            b.post(side * 3, 1, -8, Faction.DEMON, Role.GUARD, 14);
            works.brazier(side * 8, 1, -5, false);
            own.lavaPit(side * 15, 5, 3);
            own.crimsonTree(side * 18, -6, 7);
            own.crimsonTree(side * 8, 12, 6);
            b.post(side * 4, 1, 6, Faction.DEMON, Role.SOLDIER, 18);
            b.post(side * 3, 1, 19, Faction.DEMON, Role.SOLDIER, 18);
        }
        b.post(0, 1, -14, Faction.DEMON, Role.CAPTAIN, 14);
        b.chest(-9, 1, -12, Direction.EAST, "armory");
        b.chest(9, 1, -12, Direction.WEST, "barracks");
        b.post(3, 1, 10, Faction.DEMON, Role.SHAMAN, 18);
        b.post(-14, 1, -14, Faction.DEMON, Role.SOLDIER, 14);
        b.post(14, 1, -14, Faction.DEMON, Role.SOLDIER, 14);
        works.cage(-17, 1, -17);
        works.cage(17, 1, -17);
    }
}
