package rpg.medievalrpg.village;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * What a village the mod builds is made of outside its houses, in a cavern or in the open. {@code rock}, {@code soil} and {@code road} go from one block to
 * the next by patches; {@code speck} shows up here and there in the walls and the ceiling.
 */
record CavernLook(Block[] rock, Block[] speck, Block[] soil, Block[] road, Block plaza, Block plazaRing, Block plazaMark,
                  Block post, Block rail, Block deck, Block glow, Block lantern, boolean chains) {

    /** Every village draws one of a few looks of its culture, so two of the same race differ at first sight. */
    static CavernLook of(Culture.Habitat habitat, RandomSource random) {
        int kind = random.nextInt(3);
        return switch (habitat) {
            case HOLD -> switch (kind) {
                case 0 -> new CavernLook(a(Blocks.STONE, Blocks.TUFF, Blocks.ANDESITE, Blocks.COBBLED_DEEPSLATE),
                        a(Blocks.GOLD_ORE, Blocks.IRON_ORE, Blocks.COAL_ORE, Blocks.COPPER_ORE),
                        a(Blocks.TUFF, Blocks.GRAVEL, Blocks.STONE, Blocks.COBBLESTONE), a(Blocks.POLISHED_TUFF, Blocks.TUFF_BRICKS, Blocks.STONE_BRICKS),
                        Blocks.POLISHED_ANDESITE, Blocks.CHISELED_TUFF_BRICKS, Blocks.WAXED_CUT_COPPER,
                        Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICK_WALL, Blocks.POLISHED_DEEPSLATE, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
                case 1 -> new CavernLook(a(Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.TUFF, Blocks.SMOOTH_BASALT),
                        a(Blocks.DEEPSLATE_GOLD_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.MAGMA_BLOCK),
                        a(Blocks.COBBLED_DEEPSLATE, Blocks.GRAVEL, Blocks.DEEPSLATE, Blocks.TUFF), a(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE),
                        Blocks.POLISHED_DEEPSLATE, Blocks.CHISELED_DEEPSLATE, Blocks.GILDED_BLACKSTONE,
                        Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_WALL, Blocks.DEEPSLATE_BRICKS, Blocks.OCHRE_FROGLIGHT, Blocks.LANTERN, true);
                default -> new CavernLook(a(Blocks.STONE, Blocks.GRANITE, Blocks.STONE, Blocks.DRIPSTONE_BLOCK),
                        a(Blocks.COPPER_ORE, Blocks.IRON_ORE, Blocks.EMERALD_ORE, Blocks.RAW_COPPER_BLOCK),
                        a(Blocks.STONE, Blocks.GRAVEL, Blocks.GRANITE, Blocks.MOSS_BLOCK), a(Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.CRACKED_STONE_BRICKS),
                        Blocks.STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.POLISHED_GRANITE,
                        Blocks.STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.STONE_BRICKS, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
            };
            case WARREN -> switch (kind) {
                case 0 -> new CavernLook(a(Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.PACKED_MUD),
                        a(Blocks.MOSS_BLOCK, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.SHROOMLIGHT),
                        a(Blocks.MOSS_BLOCK, Blocks.PODZOL, Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT), a(Blocks.DIRT_PATH, Blocks.PACKED_MUD, Blocks.DIRT_PATH),
                        Blocks.PACKED_MUD, Blocks.MOSSY_COBBLESTONE, Blocks.MUD_BRICKS,
                        Blocks.STRIPPED_OAK_LOG, Blocks.OAK_FENCE, Blocks.OAK_PLANKS, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
                case 1 -> new CavernLook(a(Blocks.STONE, Blocks.MOSSY_COBBLESTONE, Blocks.DIRT, Blocks.TUFF),
                        a(Blocks.MOSS_BLOCK, Blocks.VERDANT_FROGLIGHT, Blocks.CLAY, Blocks.COAL_ORE),
                        a(Blocks.MYCELIUM, Blocks.PODZOL, Blocks.MYCELIUM, Blocks.MUD), a(Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.MOSSY_COBBLESTONE),
                        Blocks.MUD_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.PACKED_MUD,
                        Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_PLANKS, Blocks.VERDANT_FROGLIGHT, Blocks.LANTERN, true);
                default -> new CavernLook(a(Blocks.PACKED_MUD, Blocks.TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.DIRT),
                        a(Blocks.OCHRE_FROGLIGHT, Blocks.ROOTED_DIRT, Blocks.HONEYCOMB_BLOCK, Blocks.COARSE_DIRT),
                        a(Blocks.MUD, Blocks.MOSS_BLOCK, Blocks.PACKED_MUD, Blocks.PODZOL), a(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.PACKED_MUD),
                        Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_OAK_WOOD, Blocks.OAK_PLANKS,
                        Blocks.OAK_LOG, Blocks.OAK_FENCE, Blocks.SPRUCE_PLANKS, Blocks.OCHRE_FROGLIGHT, Blocks.LANTERN, true);
            };
            case CAVERN -> switch (kind) {
                case 0 -> new CavernLook(a(Blocks.DEEPSLATE, Blocks.TUFF, Blocks.SMOOTH_BASALT, Blocks.DEEPSLATE),
                        a(Blocks.AMETHYST_BLOCK, Blocks.AMETHYST_BLOCK, Blocks.CRYING_OBSIDIAN, Blocks.PEARLESCENT_FROGLIGHT),
                        a(Blocks.WARPED_NYLIUM, Blocks.DEEPSLATE, Blocks.WARPED_NYLIUM, Blocks.SCULK), a(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.DEEPSLATE_TILES),
                        Blocks.POLISHED_BLACKSTONE, Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.PURPUR_BLOCK,
                        Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_WALL, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.PEARLESCENT_FROGLIGHT, Blocks.SOUL_LANTERN, true);
                case 1 -> new CavernLook(a(Blocks.TUFF, Blocks.DEEPSLATE, Blocks.SMOOTH_BASALT, Blocks.TUFF),
                        a(Blocks.AMETHYST_BLOCK, Blocks.SEA_LANTERN, Blocks.AMETHYST_BLOCK, Blocks.DIAMOND_ORE),
                        a(Blocks.SCULK, Blocks.DEEPSLATE, Blocks.WARPED_NYLIUM, Blocks.WARPED_NYLIUM), a(Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS),
                        Blocks.DEEPSLATE_TILES, Blocks.PURPUR_PILLAR, Blocks.AMETHYST_BLOCK,
                        Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICK_WALL, Blocks.PURPUR_BLOCK, Blocks.SEA_LANTERN, Blocks.SOUL_LANTERN, true);
                default -> new CavernLook(a(Blocks.BASALT, Blocks.BLACKSTONE, Blocks.DEEPSLATE, Blocks.BASALT),
                        a(Blocks.CRYING_OBSIDIAN, Blocks.PEARLESCENT_FROGLIGHT, Blocks.AMETHYST_BLOCK, Blocks.GILDED_BLACKSTONE),
                        a(Blocks.CRIMSON_NYLIUM, Blocks.BLACKSTONE, Blocks.CRIMSON_NYLIUM, Blocks.SOUL_SOIL), a(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_DEEPSLATE, Blocks.POLISHED_BLACKSTONE),
                        Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.CRIMSON_PLANKS,
                        Blocks.POLISHED_BASALT, Blocks.NETHER_BRICK_WALL, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.PEARLESCENT_FROGLIGHT, Blocks.SOUL_LANTERN, true);
            };
            case GROVE -> switch (kind) {
                case 0 -> new CavernLook(a(Blocks.MOSSY_COBBLESTONE, Blocks.STONE),
                        a(Blocks.MOSS_BLOCK, Blocks.CALCITE), a(Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK),
                        a(Blocks.POLISHED_DIORITE, Blocks.CALCITE, Blocks.POLISHED_DIORITE, Blocks.DIORITE), Blocks.POLISHED_DIORITE, Blocks.MOSSY_STONE_BRICKS, Blocks.DARK_PRISMARINE,
                        Blocks.STRIPPED_BIRCH_LOG, Blocks.BIRCH_FENCE, Blocks.BIRCH_PLANKS, Blocks.SEA_LANTERN, Blocks.LANTERN, true);
                case 1 -> new CavernLook(a(Blocks.STONE, Blocks.MOSSY_COBBLESTONE),
                        a(Blocks.MOSS_BLOCK, Blocks.AZALEA_LEAVES), a(Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK),
                        a(Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK), Blocks.MOSSY_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.MOSS_BLOCK,
                        Blocks.QUARTZ_PILLAR, Blocks.BIRCH_FENCE, Blocks.SMOOTH_QUARTZ, Blocks.VERDANT_FROGLIGHT, Blocks.LANTERN, true);
                default -> new CavernLook(a(Blocks.CALCITE, Blocks.STONE),
                        a(Blocks.AMETHYST_BLOCK, Blocks.MOSS_BLOCK), a(Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK),
                        a(Blocks.DIORITE, Blocks.CALCITE, Blocks.BIRCH_PLANKS, Blocks.POLISHED_DIORITE), Blocks.BIRCH_PLANKS, Blocks.POLISHED_DIORITE, Blocks.CHERRY_PLANKS,
                        Blocks.STRIPPED_CHERRY_LOG, Blocks.CHERRY_FENCE, Blocks.CHERRY_PLANKS, Blocks.PEARLESCENT_FROGLIGHT, Blocks.LANTERN, true);
            };
            case CAMP -> switch (kind) {
                case 0 -> new CavernLook(a(Blocks.COBBLESTONE, Blocks.STONE),
                        a(Blocks.COAL_ORE, Blocks.IRON_ORE), a(Blocks.COARSE_DIRT, Blocks.DIRT),
                        a(Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.DIRT_PATH, Blocks.COARSE_DIRT), Blocks.PACKED_MUD, Blocks.COBBLESTONE, Blocks.RED_TERRACOTTA,
                        Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_PLANKS, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
                case 1 -> new CavernLook(a(Blocks.COBBLESTONE, Blocks.TUFF),
                        a(Blocks.COAL_ORE, Blocks.BONE_BLOCK), a(Blocks.COARSE_DIRT, Blocks.GRAVEL),
                        a(Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.COBBLESTONE, Blocks.GRAVEL), Blocks.COARSE_DIRT, Blocks.MUD_BRICKS, Blocks.GRAVEL,
                        Blocks.SPRUCE_LOG, Blocks.COBBLESTONE_WALL, Blocks.MUD_BRICKS, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
                default -> new CavernLook(a(Blocks.STONE, Blocks.COBBLESTONE),
                        a(Blocks.IRON_ORE, Blocks.COPPER_ORE), a(Blocks.COARSE_DIRT, Blocks.PODZOL),
                        a(Blocks.SPRUCE_PLANKS, Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.SPRUCE_PLANKS), Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_WOOD, Blocks.PACKED_MUD,
                        Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_PLANKS, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
            };
            case LODGE -> switch (kind) {
                case 0 -> new CavernLook(a(Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE),
                        a(Blocks.MOSS_BLOCK, Blocks.CLAY), a(Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK),
                        a(Blocks.PACKED_MUD, Blocks.DIRT_PATH, Blocks.PACKED_MUD, Blocks.DIRT_PATH), Blocks.MUD_BRICKS, Blocks.JUNGLE_PLANKS, Blocks.PACKED_MUD,
                        Blocks.STRIPPED_JUNGLE_LOG, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_PLANKS, Blocks.OCHRE_FROGLIGHT, Blocks.LANTERN, true);
                case 1 -> new CavernLook(a(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE),
                        a(Blocks.MOSS_BLOCK, Blocks.COPPER_ORE), a(Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK),
                        a(Blocks.BAMBOO_MOSAIC, Blocks.PACKED_MUD, Blocks.BAMBOO_PLANKS, Blocks.BAMBOO_MOSAIC), Blocks.BAMBOO_MOSAIC, Blocks.STRIPPED_BAMBOO_BLOCK, Blocks.ORANGE_TERRACOTTA,
                        Blocks.STRIPPED_BAMBOO_BLOCK, Blocks.BAMBOO_FENCE, Blocks.BAMBOO_PLANKS, Blocks.OCHRE_FROGLIGHT, Blocks.LANTERN, true);
                default -> new CavernLook(a(Blocks.MOSSY_COBBLESTONE, Blocks.STONE),
                        a(Blocks.MOSS_BLOCK, Blocks.GOLD_ORE), a(Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK),
                        a(Blocks.MOSSY_COBBLESTONE, Blocks.PACKED_MUD, Blocks.MOSSY_STONE_BRICKS, Blocks.COBBLESTONE), Blocks.MOSSY_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.CYAN_TERRACOTTA,
                        Blocks.STRIPPED_ACACIA_LOG, Blocks.ACACIA_FENCE, Blocks.ACACIA_PLANKS, Blocks.OCHRE_FROGLIGHT, Blocks.LANTERN, true);
            };
            case WORKSHOP -> switch (kind) {
                case 0 -> new CavernLook(a(Blocks.GRANITE, Blocks.TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.STONE),
                        a(Blocks.COAL_ORE, Blocks.COPPER_ORE, Blocks.COAL_ORE, Blocks.MAGMA_BLOCK),
                        a(Blocks.GRANITE, Blocks.COARSE_DIRT, Blocks.PACKED_MUD, Blocks.GRAVEL), a(Blocks.BRICKS, Blocks.POLISHED_GRANITE, Blocks.MUD_BRICKS),
                        Blocks.BRICKS, Blocks.POLISHED_GRANITE, Blocks.CUT_RED_SANDSTONE,
                        Blocks.POLISHED_GRANITE, Blocks.BRICK_WALL, Blocks.BRICKS, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
                case 1 -> new CavernLook(a(Blocks.TUFF, Blocks.SMOOTH_BASALT, Blocks.DEEPSLATE, Blocks.TUFF),
                        a(Blocks.COAL_ORE, Blocks.COPPER_ORE, Blocks.COAL_ORE, Blocks.MAGMA_BLOCK),
                        a(Blocks.TUFF, Blocks.GRAVEL, Blocks.SMOOTH_BASALT, Blocks.TUFF), a(Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF, Blocks.DEEPSLATE_TILES),
                        Blocks.TUFF_BRICKS, Blocks.CHISELED_TUFF_BRICKS, Blocks.BRICKS,
                        Blocks.POLISHED_BASALT, Blocks.TUFF_BRICK_WALL, Blocks.TUFF_BRICKS, Blocks.OCHRE_FROGLIGHT, Blocks.LANTERN, true);
                default -> new CavernLook(a(Blocks.STONE, Blocks.DRIPSTONE_BLOCK, Blocks.GRANITE, Blocks.ANDESITE),
                        a(Blocks.COAL_ORE, Blocks.COPPER_ORE, Blocks.COPPER_ORE, Blocks.IRON_ORE),
                        a(Blocks.DRIPSTONE_BLOCK, Blocks.GRAVEL, Blocks.STONE, Blocks.COARSE_DIRT), a(Blocks.STONE_BRICKS, Blocks.BRICKS, Blocks.CRACKED_STONE_BRICKS),
                        Blocks.STONE_BRICKS, Blocks.BRICKS, Blocks.POLISHED_ANDESITE,
                        Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICK_WALL, Blocks.STONE_BRICKS, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
            };
            default -> switch (kind) {
                case 0 -> new CavernLook(a(Blocks.STONE, Blocks.ANDESITE),
                        a(Blocks.IRON_ORE, Blocks.EMERALD_ORE), a(Blocks.STONE, Blocks.GRAVEL),
                        a(Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.ANDESITE, Blocks.COBBLESTONE), Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS,
                        Blocks.STONE_BRICKS, Blocks.STONE_BRICK_WALL, Blocks.STONE_BRICKS, Blocks.SEA_LANTERN, Blocks.LANTERN, true);
                case 1 -> new CavernLook(a(Blocks.STONE, Blocks.COBBLESTONE),
                        a(Blocks.PACKED_ICE, Blocks.EMERALD_ORE), a(Blocks.STONE, Blocks.SNOW_BLOCK),
                        a(Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.STONE, Blocks.GRAVEL), Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.SPRUCE_PLANKS,
                        Blocks.SPRUCE_LOG, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_PLANKS, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
                default -> new CavernLook(a(Blocks.ANDESITE, Blocks.TUFF),
                        a(Blocks.COAL_ORE, Blocks.IRON_ORE), a(Blocks.STONE, Blocks.TUFF),
                        a(Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF, Blocks.COBBLESTONE, Blocks.TUFF_BRICKS), Blocks.POLISHED_TUFF, Blocks.CHISELED_TUFF_BRICKS, Blocks.WAXED_CUT_COPPER,
                        Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICK_WALL, Blocks.TUFF_BRICKS, Blocks.SHROOMLIGHT, Blocks.LANTERN, true);
            };
        };
    }

    private static Block[] a(Block... blocks) {
        return blocks;
    }
}
