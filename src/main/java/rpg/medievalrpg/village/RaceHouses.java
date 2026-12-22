package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.List;

import static rpg.medievalrpg.village.ProceduralRooms.Room;
import static rpg.medievalrpg.village.ProceduralRooms.set;

/**
 * The houses of the cultures the mod builds. Every house is put together from a {@link Design} (walls of mixed blocks
 * between posts, a stone skirt, framed windows with shutters, eaves and a roof with a trim of another colour), so two
 * houses of the same design still differ in size, windows, chimney and details. The same houses stand on the surface
 * and on the floor of the caverns; {@link #facade} is the front of one dug into the rock.
 */
final class RaceHouses {
    private RaceHouses() {}

    /** GABLE: two slopes and a ridge. HIP: four slopes. PAGODA: two hips, one over the other. VAULT: a barrel vault.
     * CONE: a pointed round roof. MUSHROOM: a domed cap wider than the walls. KEEP: battlements. SPIRE: a tower with a
     * loft and a needle on top. */
    enum Roof { GABLE, HIP, PAGODA, VAULT, CONE, MUSHROOM, KEEP, SPIRE }

    enum Feature { CHIMNEY, SKULLS, VINES, FLOWERS, BANNERS, TUSKS, CRYSTALS, HORNS, TREE, STACKS, PIPES }

    /**
     * Blocks of a house. {@code walls} are mixed at random (repeat one to have more of it); {@code post} stands in the
     * corners and {@code beam} runs along the top; {@code roof} and {@code trim} are {full block, stairs}, or a single
     * block when there are no stairs of it.
     */
    record Design(Roof shape, Block[] walls, Block base, Block baseStairs, Block post, Block beam, Block[] roof, Block[] trim,
                  Block window, Block shutter, Feature... features) {
        boolean has(Feature feature) {
            for (var f : features) if (f == feature) return true;
            return false;
        }

        boolean round() {
            return shape == Roof.CONE || shape == Roof.MUSHROOM;
        }
    }

    private static Block[] of(Block... blocks) {
        return blocks;
    }

    /** The houses of the capital, like its walls: pale stone and dark slate under green copper roofs. */
    static List<Design> capital() {
        Block[] copper = of(Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS);
        Block[] slate = of(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_STAIRS);
        Block[] stone = of(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.CRACKED_STONE_BRICKS);
        return List.of(
                new Design(Roof.GABLE, stone, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DARK_OAK_LOG,
                        Blocks.STRIPPED_DARK_OAK_LOG, copper, slate, Blocks.GLASS_PANE, Blocks.WARPED_TRAPDOOR, Feature.CHIMNEY, Feature.FLOWERS),
                new Design(Roof.HIP, stone, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.POLISHED_DEEPSLATE,
                        Blocks.POLISHED_DEEPSLATE, copper, slate, Blocks.GLASS_PANE, Blocks.WARPED_TRAPDOOR, Feature.CHIMNEY, Feature.VINES),
                new Design(Roof.GABLE, stone, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DARK_OAK_LOG,
                        Blocks.STRIPPED_DARK_OAK_LOG, slate, copper, Blocks.GLASS_PANE, Blocks.DARK_OAK_TRAPDOOR, Feature.CHIMNEY, Feature.FLOWERS),
                new Design(Roof.SPIRE, stone, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.POLISHED_DEEPSLATE,
                        Blocks.POLISHED_DEEPSLATE, copper, slate, Blocks.GLASS_PANE, Blocks.WARPED_TRAPDOOR, Feature.FLOWERS));
    }

    static List<Design> designs(Culture.Habitat habitat) {
        return switch (habitat) {
            case GROVE -> List.of(
                    // White houses with sweeping sea-green roofs.
                    new Design(Roof.GABLE, of(Blocks.CALCITE, Blocks.CALCITE, Blocks.WHITE_TERRACOTTA), Blocks.MOSSY_STONE_BRICKS,
                            Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.STRIPPED_BIRCH_LOG, Blocks.STRIPPED_BIRCH_LOG,
                            of(Blocks.DARK_PRISMARINE, Blocks.DARK_PRISMARINE_STAIRS), of(Blocks.BIRCH_PLANKS, Blocks.BIRCH_STAIRS),
                            Blocks.GLASS_PANE, Blocks.BIRCH_TRAPDOOR, Feature.HORNS, Feature.FLOWERS, Feature.VINES),
                    new Design(Roof.PAGODA, of(Blocks.BIRCH_PLANKS, Blocks.STRIPPED_BIRCH_WOOD), Blocks.STONE_BRICKS,
                            Blocks.STONE_BRICK_STAIRS, Blocks.BIRCH_LOG, Blocks.STRIPPED_BIRCH_LOG,
                            of(Blocks.WARPED_PLANKS, Blocks.WARPED_STAIRS), of(Blocks.STRIPPED_BIRCH_WOOD, Blocks.BIRCH_STAIRS),
                            Blocks.GLASS_PANE, Blocks.WARPED_TRAPDOOR, Feature.FLOWERS, Feature.HORNS),
                    new Design(Roof.GABLE, of(Blocks.CHERRY_PLANKS, Blocks.WHITE_TERRACOTTA), Blocks.MOSSY_COBBLESTONE,
                            Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.STRIPPED_OAK_LOG, Blocks.STRIPPED_OAK_LOG,
                            of(Blocks.MOSS_BLOCK), of(Blocks.OAK_PLANKS, Blocks.OAK_STAIRS),
                            Blocks.GLASS_PANE, Blocks.OAK_TRAPDOOR, Feature.VINES, Feature.FLOWERS, Feature.CHIMNEY),
                    new Design(Roof.CONE, of(Blocks.BIRCH_PLANKS, Blocks.BIRCH_PLANKS, Blocks.STRIPPED_BIRCH_WOOD), Blocks.MOSSY_STONE_BRICKS,
                            Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.BIRCH_LOG, Blocks.STRIPPED_BIRCH_LOG,
                            of(Blocks.AZALEA_LEAVES), of(Blocks.FLOWERING_AZALEA_LEAVES),
                            Blocks.GLASS_PANE, Blocks.BIRCH_TRAPDOOR, Feature.TREE, Feature.FLOWERS));
            case CAMP -> List.of(
                    // Hide tents over a ring of poles.
                    new Design(Roof.CONE, of(Blocks.BROWN_WOOL, Blocks.BROWN_WOOL, Blocks.BROWN_TERRACOTTA), Blocks.PACKED_MUD,
                            Blocks.MUD_BRICK_STAIRS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG,
                            of(Blocks.BROWN_WOOL), of(Blocks.RED_WOOL),
                            Blocks.SPRUCE_FENCE, Blocks.SPRUCE_TRAPDOOR, Feature.SKULLS, Feature.BANNERS),
                    // A longhouse with tusks over its door.
                    new Design(Roof.GABLE, of(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_WOOD), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_DARK_OAK_LOG,
                            of(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS), of(Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_STAIRS),
                            Blocks.SPRUCE_FENCE, Blocks.SPRUCE_TRAPDOOR, Feature.TUSKS, Feature.HORNS, Feature.BANNERS, Feature.CHIMNEY),
                    new Design(Roof.KEEP, of(Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.MUD_BRICKS), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_LOG,
                            of(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS), of(Blocks.STRIPPED_SPRUCE_LOG),
                            Blocks.SPRUCE_FENCE, Blocks.SPRUCE_TRAPDOOR, Feature.SKULLS, Feature.BANNERS),
                    new Design(Roof.HIP, of(Blocks.PACKED_MUD, Blocks.PACKED_MUD, Blocks.BROWN_TERRACOTTA), Blocks.MUD_BRICKS,
                            Blocks.MUD_BRICK_STAIRS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG,
                            of(Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_STAIRS), of(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS),
                            Blocks.SPRUCE_FENCE, Blocks.DARK_OAK_TRAPDOOR, Feature.TUSKS, Feature.CHIMNEY));
            case LODGE -> List.of(
                    new Design(Roof.CONE, of(Blocks.BAMBOO_MOSAIC, Blocks.BAMBOO_PLANKS), Blocks.MOSSY_COBBLESTONE,
                            Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG,
                            of(Blocks.HAY_BLOCK), of(Blocks.STRIPPED_JUNGLE_WOOD),
                            Blocks.BAMBOO_FENCE, Blocks.JUNGLE_TRAPDOOR, Feature.VINES, Feature.FLOWERS),
                    new Design(Roof.GABLE, of(Blocks.BAMBOO_PLANKS, Blocks.BAMBOO_PLANKS, Blocks.BAMBOO_MOSAIC), Blocks.MUD_BRICKS,
                            Blocks.MUD_BRICK_STAIRS, Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG,
                            of(Blocks.HAY_BLOCK), of(Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_STAIRS),
                            Blocks.BAMBOO_FENCE, Blocks.JUNGLE_TRAPDOOR, Feature.HORNS, Feature.SKULLS),
                    new Design(Roof.PAGODA, of(Blocks.JUNGLE_PLANKS, Blocks.STRIPPED_JUNGLE_WOOD), Blocks.MOSSY_COBBLESTONE,
                            Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.STRIPPED_JUNGLE_LOG, Blocks.JUNGLE_LOG,
                            of(Blocks.ACACIA_PLANKS, Blocks.ACACIA_STAIRS), of(Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_STAIRS),
                            Blocks.BAMBOO_FENCE, Blocks.ACACIA_TRAPDOOR, Feature.BANNERS, Feature.FLOWERS, Feature.VINES),
                    new Design(Roof.HIP, of(Blocks.MUD_BRICKS, Blocks.PACKED_MUD), Blocks.MOSSY_COBBLESTONE,
                            Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG,
                            of(Blocks.BAMBOO_PLANKS, Blocks.BAMBOO_STAIRS), of(Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_STAIRS),
                            Blocks.BAMBOO_FENCE, Blocks.BAMBOO_TRAPDOOR, Feature.VINES, Feature.CHIMNEY));
            case PEAK -> List.of(
                    new Design(Roof.GABLE, of(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.STONE), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG,
                            of(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS), of(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS),
                            Blocks.GLASS_PANE, Blocks.SPRUCE_TRAPDOOR, Feature.CHIMNEY, Feature.HORNS, Feature.BANNERS),
                    new Design(Roof.HIP, of(Blocks.POLISHED_ANDESITE, Blocks.ANDESITE, Blocks.STONE_BRICKS), Blocks.STONE_BRICKS,
                            Blocks.STONE_BRICK_STAIRS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_LOG,
                            of(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_STAIRS), of(Blocks.POLISHED_DEEPSLATE, Blocks.POLISHED_DEEPSLATE_STAIRS),
                            Blocks.GLASS_PANE, Blocks.SPRUCE_TRAPDOOR, Feature.CHIMNEY, Feature.BANNERS),
                    new Design(Roof.GABLE, of(Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_WOOD), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG,
                            of(Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE_STAIRS), of(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS),
                            Blocks.GLASS_PANE, Blocks.DARK_OAK_TRAPDOOR, Feature.TUSKS, Feature.HORNS, Feature.CHIMNEY),
                    new Design(Roof.KEEP, of(Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICKS,
                            of(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS), of(Blocks.STONE_BRICKS),
                            Blocks.IRON_BARS, Blocks.SPRUCE_TRAPDOOR, Feature.BANNERS));
            case HOLD -> List.of(
                    // Dwarves: thick stone, vaults and steep slate, with copper and gold where it shows.
                    new Design(Roof.VAULT, of(Blocks.TUFF_BRICKS, Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF), Blocks.DEEPSLATE_BRICKS,
                            Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.CHISELED_TUFF_BRICKS, Blocks.POLISHED_DEEPSLATE,
                            of(Blocks.WAXED_CUT_COPPER, Blocks.WAXED_CUT_COPPER_STAIRS), of(Blocks.POLISHED_DEEPSLATE, Blocks.POLISHED_DEEPSLATE_STAIRS),
                            Blocks.ORANGE_STAINED_GLASS_PANE, Blocks.SPRUCE_TRAPDOOR, Feature.CHIMNEY, Feature.BANNERS),
                    new Design(Roof.GABLE, of(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.ANDESITE), Blocks.DEEPSLATE_BRICKS,
                            Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.POLISHED_DEEPSLATE, Blocks.STRIPPED_SPRUCE_LOG,
                            of(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_STAIRS), of(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS),
                            Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.SPRUCE_TRAPDOOR, Feature.CHIMNEY, Feature.HORNS),
                    new Design(Roof.KEEP, of(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS), Blocks.POLISHED_DEEPSLATE,
                            Blocks.POLISHED_DEEPSLATE_STAIRS, Blocks.CHISELED_DEEPSLATE, Blocks.POLISHED_TUFF,
                            of(Blocks.POLISHED_DEEPSLATE, Blocks.POLISHED_DEEPSLATE_STAIRS), of(Blocks.TUFF_BRICKS),
                            Blocks.ORANGE_STAINED_GLASS_PANE, Blocks.IRON_TRAPDOOR, Feature.BANNERS),
                    new Design(Roof.HIP, of(Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_SPRUCE_WOOD), Blocks.STONE_BRICKS,
                            Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICKS, Blocks.STRIPPED_DARK_OAK_LOG,
                            of(Blocks.WAXED_WEATHERED_CUT_COPPER, Blocks.WAXED_WEATHERED_CUT_COPPER_STAIRS), of(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_STAIRS),
                            Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.DARK_OAK_TRAPDOOR, Feature.CHIMNEY, Feature.BANNERS));
            case WARREN -> List.of(
                    // Goblins: mushroom houses and crooked huts of whatever was at hand.
                    new Design(Roof.MUSHROOM, of(Blocks.MUSHROOM_STEM, Blocks.MUSHROOM_STEM, Blocks.WHITE_TERRACOTTA), Blocks.MOSSY_COBBLESTONE,
                            Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.STRIPPED_OAK_LOG, Blocks.STRIPPED_OAK_LOG,
                            of(Blocks.RED_MUSHROOM_BLOCK), of(Blocks.WHITE_WOOL),
                            Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.OAK_TRAPDOOR, Feature.VINES, Feature.FLOWERS),
                    new Design(Roof.MUSHROOM, of(Blocks.MUSHROOM_STEM, Blocks.PACKED_MUD), Blocks.MUD_BRICKS,
                            Blocks.MUD_BRICK_STAIRS, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG,
                            of(Blocks.BROWN_MUSHROOM_BLOCK), of(Blocks.OCHRE_FROGLIGHT),
                            Blocks.OAK_FENCE, Blocks.OAK_TRAPDOOR, Feature.VINES, Feature.CHIMNEY),
                    new Design(Roof.GABLE, of(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.MUD_BRICKS, Blocks.OAK_PLANKS), Blocks.MOSSY_COBBLESTONE,
                            Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.OAK_LOG, Blocks.STRIPPED_SPRUCE_LOG,
                            of(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS), of(Blocks.OAK_PLANKS, Blocks.OAK_STAIRS),
                            Blocks.OAK_FENCE, Blocks.SPRUCE_TRAPDOOR, Feature.HORNS, Feature.SKULLS, Feature.CHIMNEY),
                    new Design(Roof.CONE, of(Blocks.MUD_BRICKS, Blocks.PACKED_MUD, Blocks.PACKED_MUD), Blocks.MOSSY_COBBLESTONE,
                            Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_LOG,
                            of(Blocks.HAY_BLOCK), of(Blocks.MOSS_BLOCK),
                            Blocks.OAK_FENCE, Blocks.OAK_TRAPDOOR, Feature.VINES, Feature.SKULLS));
            case CAVERN -> List.of(
                    // Dark elves: slender towers and pagodas of black stone with violet light behind the glass.
                    new Design(Roof.SPIRE, of(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS),
                            Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_STAIRS, Blocks.POLISHED_BASALT, Blocks.CHISELED_POLISHED_BLACKSTONE,
                            of(Blocks.PURPUR_BLOCK, Blocks.PURPUR_STAIRS), of(Blocks.AMETHYST_BLOCK),
                            Blocks.MAGENTA_STAINED_GLASS_PANE, Blocks.DARK_OAK_TRAPDOOR, Feature.CRYSTALS, Feature.BANNERS),
                    new Design(Roof.PAGODA, of(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICKS), Blocks.POLISHED_BLACKSTONE,
                            Blocks.POLISHED_BLACKSTONE_STAIRS, Blocks.POLISHED_BASALT, Blocks.STRIPPED_CRIMSON_STEM,
                            of(Blocks.CRIMSON_PLANKS, Blocks.CRIMSON_STAIRS), of(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS),
                            Blocks.PURPLE_STAINED_GLASS_PANE, Blocks.CRIMSON_TRAPDOOR, Feature.HORNS, Feature.BANNERS),
                    new Design(Roof.GABLE, of(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS), Blocks.POLISHED_BLACKSTONE_BRICKS,
                            Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.STRIPPED_WARPED_STEM, Blocks.STRIPPED_WARPED_STEM,
                            of(Blocks.WARPED_PLANKS, Blocks.WARPED_STAIRS), of(Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_STAIRS),
                            Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, Blocks.WARPED_TRAPDOOR, Feature.HORNS, Feature.CRYSTALS),
                    new Design(Roof.HIP, of(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE), Blocks.DEEPSLATE_BRICKS,
                            Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.POLISHED_BASALT, Blocks.CHISELED_POLISHED_BLACKSTONE,
                            of(Blocks.PURPUR_BLOCK, Blocks.PURPUR_STAIRS), of(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_STAIRS),
                            Blocks.MAGENTA_STAINED_GLASS_PANE, Blocks.CRIMSON_TRAPDOOR, Feature.CRYSTALS));
            case WORKSHOP -> List.of(
                    // Gnomes: low houses of brick and patched copper, each with its steam stacks and pipes.
                    new Design(Roof.VAULT, of(Blocks.BRICKS, Blocks.BRICKS, Blocks.GRANITE), Blocks.POLISHED_TUFF,
                            Blocks.POLISHED_TUFF_STAIRS, Blocks.WAXED_EXPOSED_CHISELED_COPPER, Blocks.STRIPPED_DARK_OAK_LOG,
                            of(Blocks.WAXED_CUT_COPPER, Blocks.WAXED_CUT_COPPER_STAIRS), of(Blocks.WAXED_EXPOSED_CUT_COPPER, Blocks.WAXED_EXPOSED_CUT_COPPER_STAIRS),
                            Blocks.ORANGE_STAINED_GLASS_PANE, Blocks.WAXED_COPPER_TRAPDOOR, Feature.STACKS, Feature.PIPES),
                    new Design(Roof.GABLE, of(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.WAXED_EXPOSED_CUT_COPPER, Blocks.OAK_PLANKS), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_LOG,
                            of(Blocks.WAXED_WEATHERED_CUT_COPPER, Blocks.WAXED_WEATHERED_CUT_COPPER_STAIRS), of(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS),
                            Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.WAXED_WEATHERED_COPPER_TRAPDOOR, Feature.STACKS, Feature.FLOWERS),
                    new Design(Roof.CONE, of(Blocks.TUFF_BRICKS, Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF), Blocks.BRICKS,
                            Blocks.BRICK_STAIRS, Blocks.WAXED_CHISELED_COPPER, Blocks.WAXED_CUT_COPPER,
                            of(Blocks.WAXED_EXPOSED_CUT_COPPER), of(Blocks.WAXED_CUT_COPPER),
                            Blocks.ORANGE_STAINED_GLASS_PANE, Blocks.SPRUCE_TRAPDOOR, Feature.STACKS, Feature.PIPES, Feature.FLOWERS),
                    new Design(Roof.HIP, of(Blocks.BRICKS, Blocks.BRICKS, Blocks.WAXED_WEATHERED_CUT_COPPER), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.STRIPPED_DARK_OAK_LOG,
                            of(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_STAIRS), of(Blocks.WAXED_CUT_COPPER, Blocks.WAXED_CUT_COPPER_STAIRS),
                            Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.WAXED_EXPOSED_COPPER_TRAPDOOR, Feature.STACKS, Feature.PIPES, Feature.BANNERS));
            case TOWNS -> List.of(
                    // Humans: timber frames with plaster, brick and stone, under tiled roofs.
                    new Design(Roof.GABLE, of(Blocks.WHITE_TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.CALCITE), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG,
                            of(Blocks.BRICKS, Blocks.BRICK_STAIRS), of(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS),
                            Blocks.GLASS_PANE, Blocks.SPRUCE_TRAPDOOR, Feature.CHIMNEY, Feature.FLOWERS),
                    new Design(Roof.GABLE, of(Blocks.WHITE_TERRACOTTA), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG,
                            of(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS), of(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS),
                            Blocks.GLASS_PANE, Blocks.SPRUCE_TRAPDOOR, Feature.CHIMNEY),
                    new Design(Roof.HIP, of(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS), Blocks.COBBLESTONE,
                            Blocks.COBBLESTONE_STAIRS, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG,
                            of(Blocks.BRICKS, Blocks.BRICK_STAIRS), of(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS),
                            Blocks.GLASS_PANE, Blocks.OAK_TRAPDOOR, Feature.CHIMNEY, Feature.VINES, Feature.FLOWERS),
                    new Design(Roof.GABLE, of(Blocks.BRICKS, Blocks.BRICKS, Blocks.GRANITE), Blocks.STONE_BRICKS,
                            Blocks.STONE_BRICK_STAIRS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_LOG,
                            of(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS), of(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS),
                            Blocks.GLASS_PANE, Blocks.DARK_OAK_TRAPDOOR, Feature.CHIMNEY, Feature.BANNERS));
        };
    }

    static Design pick(Culture.Habitat habitat, RandomSource random) {
        var options = designs(habitat);
        return options.get(random.nextInt(options.size()));
    }

    /** How far above the floor the house reaches, roof and all: what a cavern must leave free over it. */
    static int tall(VillageStyle style, Design design, int width, int depth) {
        int small = Math.min(width, depth), top = style.height();
        return top + switch (design.shape()) {
            case GABLE -> (small + 2) / 2 + 2;
            case HIP -> (small + 2) / 2 + 2;
            case PAGODA -> (small + 2) / 2 + 3;
            case VAULT -> small / 2 + 1;
            case CONE -> (int) (Math.max(width, depth) * 0.75) + 3;
            case MUSHROOM -> Math.max(width, depth) / 2 + 2;
            case KEEP -> 3;
            case SPIRE -> 6 + small + 1;
        };
    }

    private static BlockState b(Block block) {
        var state = block.defaultBlockState();
        return block instanceof LeavesBlock ? state.setValue(LeavesBlock.PERSISTENT, true) : state;
    }

    private static BlockState stairs(Block block, Direction up, Half half) {
        return block.defaultBlockState().setValue(StairBlock.FACING, up).setValue(StairBlock.HALF, half);
    }

    /** A roof block rising towards {@code up}: a stair if the material has one. */
    private static BlockState slope(Block[] material, Direction up) {
        return material.length > 1 ? stairs(material[1], up, Half.BOTTOM) : b(material[0]);
    }

    private static boolean cutCorner(Design design, Room room, int x, int z) {
        return design.round() && (x == room.x0() || x == room.x1()) && (z == room.z0() || z == room.z1());
    }

    /** One house on {@code room}: foundation down to {@code lowestGround}, walls, roof and everything on its outside. */
    static void house(ServerLevel level, VillageStyle style, Design design, Room room, int lowestGround, boolean trees,
                      RandomSource random) {
        house(level, style, design, room, lowestGround, trees, null, random);
    }

    /** Height of the walls of an upper storey, over the ceiling of the room below. */
    static final int UPPER = 4;

    /** {@code upper} are the walls of a second storey, or null for a house without one. */
    static void house(ServerLevel level, VillageStyle style, Design design, Room room, int lowestGround, boolean trees,
                      Block[] upper, RandomSource random) {
        int ceiling = room.y() + style.height(), top = upper == null ? ceiling : ceiling + UPPER + 1;
        if (trees) clearAbove(level, room, room.y());
        int windowStep = 3 + random.nextInt(2), windowShift = random.nextInt(2);
        var beamX = beam(design.beam(), Direction.Axis.X);
        var beamZ = beam(design.beam(), Direction.Axis.Z);
        for (int x = room.x0(); x <= room.x1(); x++) {
            for (int z = room.z0(); z <= room.z1(); z++) {
                if (cutCorner(design, room, x, z)) continue;
                for (int y = Math.min(lowestGround, room.y() - 1) - 1; y < room.y(); y++) {
                    set(level, x, y, z, y == room.y() - 1 && room.inside(x, z) ? style.floor() : b(design.base()));
                }
                boolean onX = z == room.z0() || z == room.z1(), onZ = x == room.x0() || x == room.x1();
                boolean corner = onX && onZ || design.round() && nextToCut(room, x, z);
                int along = onX ? x - room.x0() : z - room.z0(), length = onX ? room.x1() - room.x0() : room.z1() - room.z0();
                for (int y = room.y(); y < ceiling; y++) {
                    BlockState state;
                    if (!room.wall(x, z)) state = Blocks.AIR.defaultBlockState();
                    else if (corner) state = b(design.post());
                    else if (y == room.y()) state = b(design.base());
                    else if (window(style, room.y(), y) && windowAt(along, length, windowStep, windowShift)) state = b(design.window());
                    else state = b(design.walls()[random.nextInt(design.walls().length)]);
                    set(level, x, y, z, state);
                }
                // The ceiling: a frame of beams over the walls and planks between them.
                set(level, x, ceiling, z, room.wall(x, z) ? (onX ? beamX : beamZ) : style.ceiling());
                if (upper == null) continue;
                for (int y = ceiling + 1; y < top; y++) {
                    set(level, x, y, z, !room.wall(x, z) ? Blocks.AIR.defaultBlockState() : corner ? b(design.post())
                            : (y == ceiling + 2 || y == ceiling + 3) && windowAt(along, length, windowStep, windowShift) ? b(design.window())
                            : b(upper[random.nextInt(upper.length)]));
                }
                set(level, x, top, z, room.wall(x, z) ? (onX ? beamX : beamZ) : style.ceiling());
            }
        }
        int peak = switch (design.shape()) {
            case GABLE -> gable(level, design, room, top);
            case HIP -> hip(level, design, room, top, 99);
            case PAGODA -> pagoda(level, design, room, top);
            case VAULT -> vault(level, design, room, top);
            case CONE -> cone(level, design, room, top);
            case MUSHROOM -> mushroom(level, design, room, top, random);
            case KEEP -> keep(level, design, room, top);
            case SPIRE -> spire(level, style, design, room, top, random);
        };
        skirt(level, style, design, room, windowStep, windowShift, random);
        porch(level, style, design, room, random);
        features(level, style, design, room, top, peak, random);
    }

    private static BlockState beam(Block block, Direction.Axis axis) {
        var state = b(block);
        return state.hasProperty(RotatedPillarBlock.AXIS) ? state.setValue(RotatedPillarBlock.AXIS, axis) : state;
    }

    private static boolean nextToCut(Room room, int x, int z) {
        boolean onX = z == room.z0() || z == room.z1(), onZ = x == room.x0() || x == room.x1();
        return onX && (x == room.x0() + 1 || x == room.x1() - 1) || onZ && (z == room.z0() + 1 || z == room.z1() - 1);
    }

    /** Windows start a block above the floor; tall rooms have them two high, giants' ones a second row. */
    private static boolean window(VillageStyle style, int floor, int y) {
        int up = y - floor;
        if (style.height() >= 7) return up == 2 || up == 3 || up == style.height() - 2;
        return up == 1 || up == 2 && style.height() >= 4;
    }

    private static boolean windowAt(int along, int length, int step, int shift) {
        // Mirrored about the middle of the wall, so façades are symmetrical.
        int side = Math.min(along, length - along);
        return side >= 2 && (side + shift) % step == 0;
    }

    /** A roof of two slopes along the longer side; its open ends have a trim, a filled gable and a round window. */
    private static int gable(ServerLevel level, Design design, Room room, int top) {
        boolean alongX = room.x1() - room.x0() >= room.z1() - room.z0();
        int lo = (alongX ? room.z0() : room.x0()) - 1, hi = (alongX ? room.z1() : room.x1()) + 1;
        int from = (alongX ? room.x0() : room.z0()) - 1, to = (alongX ? room.x1() : room.z1()) + 1;
        var upLow = alongX ? Direction.SOUTH : Direction.EAST;
        int k = 0;
        for (; lo + k <= hi - k; k++) {
            int y = top + k;
            boolean ridge = lo + k == hi - k, twin = lo + k + 1 == hi - k;
            for (int along = from; along <= to; along++) {
                boolean edge = along == from || along == to;
                var material = edge ? design.trim() : design.roof();
                if (ridge) {
                    put(level, alongX, along, y, lo + k, b(design.trim()[0]));
                } else {
                    put(level, alongX, along, y, lo + k, slope(material, upLow));
                    put(level, alongX, along, y, hi - k, slope(material, upLow.getOpposite()));
                    // A second course under the open edge makes the roof look thick.
                    if (edge && k > 0 && design.trim().length > 1) {
                        put(level, alongX, along, y - 1, lo + k, stairs(design.trim()[1], upLow.getOpposite(), Half.TOP));
                        put(level, alongX, along, y - 1, hi - k, stairs(design.trim()[1], upLow, Half.TOP));
                    }
                }
                if ((along == from + 1 || along == to - 1) && k > 0) {
                    for (int across = lo + k + 1; across <= hi - k - 1; across++) {
                        boolean middle = Math.abs(across * 2 - (lo + hi)) <= 1;
                        put(level, alongX, along, y, across, middle && k == 2 ? b(design.window()) : b(design.walls()[0]));
                    }
                }
            }
            if (twin) {
                k++;
                break;
            }
        }
        int peak = top + k - 1;
        if (design.has(Feature.HORNS)) {
            // The ridge sweeps up at both ends.
            int mid = (lo + hi) / 2, mid2 = (lo + hi + 1) / 2;
            for (int end : new int[]{from, to}) {
                var out = alongX ? (end == from ? Direction.WEST : Direction.EAST) : (end == from ? Direction.NORTH : Direction.SOUTH);
                for (int across : new int[]{mid, mid2}) {
                    put(level, alongX, end, peak + 1, across, slope(design.trim(), out));
                }
            }
            return peak + 1;
        }
        return peak;
    }

    private static void put(ServerLevel level, boolean alongX, int along, int y, int across, BlockState state) {
        set(level, alongX ? along : across, y, alongX ? across : along, state);
    }

    /** Rings of stairs stepping in from the eaves to a ridge, at most {@code layers} of them. */
    private static int hip(ServerLevel level, Design design, Room room, int top, int layers) {
        return rings(level, design, room.x0() - 1, room.z0() - 1, room.x1() + 1, room.z1() + 1, top, layers);
    }

    private static int rings(ServerLevel level, Design design, int ax, int az, int bx, int bz, int y, int layers) {
        int k = 0;
        for (; k < layers && ax <= bx && az <= bz; k++, ax++, az++, bx--, bz--) {
            boolean last = bx - ax < 2 || bz - az < 2;
            for (int x = ax; x <= bx; x++) {
                for (int z = az; z <= bz; z++) {
                    boolean edge = x == ax || x == bx || z == az || z == bz;
                    if (!edge) continue;
                    boolean corner = (x == ax || x == bx) && (z == az || z == bz);
                    var material = k == 0 || corner ? design.trim() : design.roof();
                    if (last && (bx == ax || bz == az)) {
                        set(level, x, y + k, z, b(design.trim()[0]));
                        continue;
                    }
                    var up = z == az && x != bx ? Direction.SOUTH : x == bx && z != bz ? Direction.WEST
                            : z == bz && x != ax ? Direction.NORTH : Direction.EAST;
                    set(level, x, y + k, z, slope(material, up));
                }
            }
        }
        return y + k - 1;
    }

    /** Two hips: a wide low skirt of roof, a short lantern storey with windows and a smaller roof over it. */
    private static int pagoda(ServerLevel level, Design design, Room room, int top) {
        hip(level, design, room, top, 2);
        int ax = room.x0() + 1, az = room.z0() + 1, bx = room.x1() - 1, bz = room.z1() - 1;
        for (int x = ax; x <= bx; x++) {
            for (int z = az; z <= bz; z++) {
                boolean onX = z == az || z == bz, onZ = x == ax || x == bx;
                if (!onX && !onZ) continue;
                int along = onX ? x - ax : z - az;
                set(level, x, top + 1, z, b(design.walls()[0]));
                set(level, x, top + 2, z, onX && onZ ? b(design.post()) : along % 2 == 0 ? b(design.window()) : b(design.walls()[0]));
            }
        }
        // Light behind the upper windows.
        set(level, (ax + bx) / 2, top + 1, (az + bz) / 2, b(Blocks.LANTERN));
        int peak = rings(level, design, ax - 1, az - 1, bx + 1, bz + 1, top + 3, 99);
        if (design.has(Feature.HORNS)) {
            for (int[] c : new int[][]{{room.x0() - 1, room.z0() - 1}, {room.x1() + 1, room.z0() - 1}, {room.x0() - 1, room.z1() + 1},
                    {room.x1() + 1, room.z1() + 1}}) {
                set(level, c[0], top + 1, c[1], slope(design.trim(), c[0] < room.x0() ? Direction.WEST : Direction.EAST));
            }
        }
        return peak;
    }

    /** Half a barrel laid along the longer side, its ends closed with a wall set in. */
    private static int vault(ServerLevel level, Design design, Room room, int top) {
        boolean alongX = room.x1() - room.x0() >= room.z1() - room.z0();
        int lo = (alongX ? room.z0() : room.x0()) - 1, hi = (alongX ? room.z1() : room.x1()) + 1;
        int from = (alongX ? room.x0() : room.z0()) - 1, to = (alongX ? room.x1() : room.z1()) + 1;
        double mid = (lo + hi) / 2.0, radius = (hi - lo) / 2.0 + 0.4;
        int peak = top;
        int before = 0;
        for (int across = lo; across <= hi; across++) {
            int up = height(across, mid, radius);
            int next = Math.max(height(across - 1, mid, radius), height(across + 1, mid, radius));
            peak = Math.max(peak, top + up);
            for (int along = from; along <= to; along++) {
                boolean edge = along == from || along == to;
                boolean rib = edge || (along - from) % 4 == 0;
                var material = rib ? design.trim() : design.roof();
                // Fill every step of the curve, so it has no holes where it is steep.
                int below = across == lo || across == hi ? 0 : Math.min(up, Math.min(height(across - 1, mid, radius), height(across + 1, mid, radius)) + 1);
                for (int dy = below; dy <= up; dy++) {
                    boolean crest = dy == up && next > up;
                    var rise = across < mid ? (alongX ? Direction.SOUTH : Direction.EAST) : (alongX ? Direction.NORTH : Direction.WEST);
                    put(level, alongX, along, top + dy, across, crest ? slope(material, rise) : b(material[0]));
                }
                if (along == from + 1 || along == to - 1) {
                    for (int dy = 1; dy < below; dy++) {
                        boolean eye = Math.abs(across - mid) <= 1 && dy == 2;
                        put(level, alongX, along, top + dy, across, eye ? b(design.window()) : b(design.walls()[0]));
                    }
                }
            }
        }
        return peak;
    }

    private static int height(int across, double mid, double radius) {
        double d = across - mid;
        return d * d >= radius * radius ? 0 : (int) Math.round(Math.sqrt(radius * radius - d * d) * 0.95);
    }

    /** A pointed round roof with bands of the trim and a pole through its tip. */
    private static int cone(ServerLevel level, Design design, Room room, int top) {
        double cx = (room.x0() + room.x1()) / 2.0, cz = (room.z0() + room.z1()) / 2.0;
        double radius = Math.max(room.x1() - room.x0(), room.z1() - room.z0()) / 2.0 + 1.6;
        int layers = (int) Math.ceil(radius * 1.15);
        for (int k = 0; k < layers; k++) {
            // Slightly hollow slopes: steeper towards the tip.
            double t = k / (double) layers, tn = (k + 1) / (double) layers;
            double outer = radius * Math.pow(1 - t, 1.15) + 0.3, inner = radius * Math.pow(1 - tn, 1.15) + 0.3;
            for (int x = (int) Math.floor(cx - outer); x <= Math.ceil(cx + outer); x++) {
                for (int z = (int) Math.floor(cz - outer); z <= Math.ceil(cz + outer); z++) {
                    double d = Math.hypot(x - cx, z - cz);
                    if (d > outer || d <= inner - 1 && k < layers - 1) continue;
                    if (k == 0 && room.inside(x, z)) continue;
                    set(level, x, top + k, z, b(k == 0 || k % 3 == 2 ? design.trim()[0] : design.roof()[0]));
                }
            }
        }
        int tip = top + layers;
        for (int up = 0; up < 2; up++) set(level, (int) Math.round(cx), tip + up, (int) Math.round(cz), b(design.post()));
        return tip + 1;
    }

    /** A domed cap hanging over the walls, with spots of the trim and lights under its brim. */
    private static int mushroom(ServerLevel level, Design design, Room room, int top, RandomSource random) {
        double cx = (room.x0() + room.x1()) / 2.0, cz = (room.z0() + room.z1()) / 2.0;
        double radius = Math.max(room.x1() - room.x0(), room.z1() - room.z0()) / 2.0 + 2.4, rise = radius * 0.8;
        int layers = (int) Math.ceil(rise);
        for (int k = -1; k < layers; k++) {
            double outer = k < 0 ? radius : radius * Math.sqrt(Math.max(0, 1 - Math.pow(k / rise, 2)));
            double above = radius * Math.sqrt(Math.max(0, 1 - Math.pow((k + 1) / rise, 2)));
            for (int x = (int) Math.floor(cx - outer); x <= Math.ceil(cx + outer); x++) {
                for (int z = (int) Math.floor(cz - outer); z <= Math.ceil(cz + outer); z++) {
                    double d = Math.hypot(x - cx, z - cz);
                    // The brim is one ring hanging a block below the ceiling.
                    if (d > outer || (k < 0 ? d <= outer - 1 : d <= above - 1 && k < layers - 1)) continue;
                    if (k <= 0 && (room.inside(x, z) || k < 0 && room.wall(x, z) && !cutCorner(design, room, x, z))) continue;
                    set(level, x, top + k, z, b(random.nextInt(9) == 0 ? design.trim()[0] : design.roof()[0]));
                }
            }
        }
        for (int[] c : new int[][]{{room.x0(), room.z0()}, {room.x1(), room.z1()}, {room.x0(), room.z1()}, {room.x1(), room.z0()}}) {
            set(level, c[0], top, c[1], b(Blocks.SHROOMLIGHT));
        }
        return top + layers - 1;
    }

    /** A flat roof behind battlements that jut out over the walls. */
    private static int keep(ServerLevel level, Design design, Room room, int top) {
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
            for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                boolean w = x == room.x0() - 1, e = x == room.x1() + 1, n = z == room.z0() - 1, s = z == room.z1() + 1;
                if (!w && !e && !n && !s) {
                    set(level, x, top, z, b(design.roof()[0]));
                    continue;
                }
                boolean corner = (w || e) && (n || s);
                if (corner) {
                    set(level, x, top, z, b(design.post()));
                    set(level, x, top + 1, z, b(design.post()));
                    set(level, x, top + 2, z, b(design.trim()[0]));
                    continue;
                }
                var in = w ? Direction.EAST : e ? Direction.WEST : n ? Direction.SOUTH : Direction.NORTH;
                set(level, x, top, z, design.roof().length > 1 ? stairs(design.roof()[1], in, Half.TOP) : b(design.trim()[0]));
                set(level, x, top + 1, z, b(design.trim()[0]));
                if ((w || e ? z - room.z0() : x - room.x0()) % 2 == 0) set(level, x, top + 2, z, b(design.trim()[0]));
            }
        }
        return top + 2;
    }

    /** A second storey over the first, reached by a ladder, with something worth the climb, under a tall needle. */
    private static int spire(ServerLevel level, VillageStyle style, Design design, Room room, int top, RandomSource random) {
        int rise = 5, loft = top + 1, roof = top + rise;
        for (int x = room.x0(); x <= room.x1(); x++) {
            for (int z = room.z0(); z <= room.z1(); z++) {
                boolean onX = z == room.z0() || z == room.z1(), onZ = x == room.x0() || x == room.x1();
                int along = onX ? x - room.x0() : z - room.z0(), length = onX ? room.x1() - room.x0() : room.z1() - room.z0();
                for (int y = loft; y < roof; y++) {
                    BlockState state = Blocks.AIR.defaultBlockState();
                    if (onX && onZ) state = b(design.post());
                    else if (onX || onZ) state = y < roof - 1 && y > loft && Math.abs(along * 2 - length) <= 1 ? b(design.window())
                            : b(design.walls()[random.nextInt(design.walls().length)]);
                    set(level, x, y, z, state);
                }
                set(level, x, roof, z, onX || onZ ? b(design.beam()) : style.ceiling());
            }
        }
        // A string course between the storeys.
        for (int x = room.x0() - 1; x <= room.x1() + 1; x++) {
            for (int z = room.z0() - 1; z <= room.z1() + 1; z++) {
                if (room.inside(x, z) || room.wall(x, z)) continue;
                if ((x < room.x0() || x > room.x1()) && (z < room.z0() || z > room.z1())) continue;
                var in = x < room.x0() ? Direction.EAST : x > room.x1() ? Direction.WEST : z < room.z0() ? Direction.SOUTH : Direction.NORTH;
                set(level, x, top, z, stairs(design.baseStairs(), in, Half.TOP));
            }
        }
        // The ladder, in the front corner to the right of the door.
        var side = room.front().getClockWise();
        var back = room.front().getOpposite();
        var foot = room.door().relative(back).relative(side, width(room) / 2 - 1);
        if (room.inside(foot.getX(), foot.getZ())) {
            for (int y = room.y(); y <= loft; y++) {
                set(level, foot.atY(y), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, back));
            }
        }
        var chest = room.door().relative(back, depth(room) - 1).atY(loft);
        set(level, chest, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, room.front()));
        ProceduralRooms.loot(level, chest, style.habitat(), "treasure", random);
        set(level, chest.relative(side), b(Blocks.BOOKSHELF));
        set(level, chest.relative(side.getOpposite()), b(Blocks.ENCHANTING_TABLE));
        set(level, new BlockPos((room.x0() + room.x1()) / 2, roof - 1, (room.z0() + room.z1()) / 2), style.hangingLight());
        // The needle: every ring is two blocks high.
        int ax = room.x0() - 1, az = room.z0() - 1, bx = room.x1() + 1, bz = room.z1() + 1, y = roof;
        for (int k = 0; ax <= bx && az <= bz; k++, ax++, az++, bx--, bz--) {
            for (int x = ax; x <= bx; x++) {
                for (int z = az; z <= bz; z++) {
                    if (x != ax && x != bx && z != az && z != bz) continue;
                    var up = z == az && x != bx ? Direction.SOUTH : x == bx && z != bz ? Direction.WEST
                            : z == bz && x != ax ? Direction.NORTH : Direction.EAST;
                    if (k > 0) set(level, x, y, z, b(design.roof()[0]));
                    set(level, x, k > 0 ? y + 1 : y, z, slope(design.roof(), up));
                }
            }
            y += k > 0 ? 2 : 1;
        }
        set(level, (room.x0() + room.x1()) / 2, y, (room.z0() + room.z1()) / 2, b(design.trim()[0]));
        return y;
    }

    /** What stands one block out from the walls: a stone skirt, window sills with flowers and shutters. */
    private static void skirt(ServerLevel level, VillageStyle style, Design design, Room room, int step, int shift, RandomSource random) {
        for (var side : Direction.Plane.HORIZONTAL) {
            boolean alongX = side.getAxis() == Direction.Axis.Z;
            int length = alongX ? room.x1() - room.x0() : room.z1() - room.z0();
            for (int along = design.round() ? 1 : 0; along <= length - (design.round() ? 1 : 0); along++) {
                int x = alongX ? room.x0() + along : side == Direction.WEST ? room.x0() : room.x1();
                int z = alongX ? side == Direction.NORTH ? room.z0() : room.z1() : room.z0() + along;
                var out = new BlockPos(x, room.y(), z).relative(side);
                int fromDoor = side == room.front() ? Math.abs((alongX ? x - room.door().getX() : z - room.door().getZ())) : 99;
                if (fromDoor <= style.doorWidth() / 2 + 1) continue;
                boolean window = windowAt(along, length, step, shift);
                if (window && design.has(Feature.FLOWERS) && random.nextInt(3) > 0) {
                    // A flower box under the window.
                    free(level, out, b(Blocks.MOSS_BLOCK));
                    Block[] flowers = {Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.FERN, Blocks.ALLIUM, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER};
                    if (style.habitat() == Culture.Habitat.WARREN) flowers = new Block[]{Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM, Blocks.FERN};
                    free(level, out.above(), b(flowers[random.nextInt(flowers.length)]));
                } else {
                    free(level, out, stairs(design.baseStairs(), side.getOpposite(), Half.BOTTOM));
                }
                // Shutters, open against the wall on both sides of a window.
                boolean beside = !window && (along > 0 && windowAt(along - 1, length, step, shift)
                        || along < length && windowAt(along + 1, length, step, shift));
                if (!beside || step < 3) continue;
                for (int up = 1; up < style.height(); up++) {
                    if (window(style, room.y(), room.y() + up)) {
                        free(level, out.above(up), design.shutter().defaultBlockState().setValue(TrapDoorBlock.FACING, side)
                                .setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.HALF, Half.BOTTOM));
                    }
                }
            }
        }
    }

    private static void free(ServerLevel level, BlockPos pos, BlockState state) {
        var there = level.getBlockState(pos);
        if (there.isAir() || there.canBeReplaced() && there.getFluidState().isEmpty()) set(level, pos, state);
    }

    /** The way in: a doorstep, a canopy on brackets over the door and a lamp on each side. */
    private static void porch(ServerLevel level, VillageStyle style, Design design, Room room, RandomSource random) {
        var front = room.front();
        var side = front.getClockWise();
        int half = style.doorWidth() / 2;
        int lintel = style.doorHeight();
        for (int s = -half - 1; s <= half + 1; s++) {
            var at = room.door().relative(side, s);
            boolean jamb = Math.abs(s) == half + 1;
            // The frame, in the wall itself.
            for (int up = 0; jamb && up <= lintel; up++) if (room.y() + up < room.y() + style.height()) set(level, at.above(up), b(design.post()));
            if (!jamb && lintel < style.height()) set(level, at.above(lintel), beam(design.beam(), side.getAxis()));
            // The canopy.
            if (lintel < style.height() + 1) {
                var roof = design.trim().length > 1 ? stairs(design.trim()[1], front.getOpposite(), Half.BOTTOM) : b(design.trim()[0]);
                free(level, at.relative(front).above(lintel), roof);
            }
            if (!jamb) set(level, at.relative(front).below(), b(design.base()));
        }
        for (int sign : new int[]{-1, 1}) {
            var lamp = room.door().relative(side, sign * (half + 1)).relative(front).above(lintel - 1);
            if (level.getBlockState(lamp).isAir() && !level.getBlockState(lamp.above()).isAir()) set(level, lamp, style.hangingLight());
        }
    }

    /**
     * The front of a house dug into the rock: a dressed wall with pillars and a cornice over the door, higher than the
     * room behind it. The room itself is walled and floored like any other.
     */
    static void facade(ServerLevel level, VillageStyle style, Design design, Room room, int rise, RandomSource random) {
        var front = room.front();
        var side = front.getClockWise();
        int half = width(room) / 2, top = room.y() + style.height();
        for (int x = room.x0(); x <= room.x1(); x++) {
            for (int z = room.z0(); z <= room.z1(); z++) {
                set(level, x, room.y() - 1, z, style.floor());
                set(level, x, top, z, room.wall(x, z) ? b(design.base()) : style.ceiling());
                for (int y = room.y(); y < top; y++) {
                    set(level, x, y, z, room.wall(x, z) ? b(y == room.y() ? design.base() : design.walls()[random.nextInt(design.walls().length)])
                            : Blocks.AIR.defaultBlockState());
                }
            }
        }
        int edge = width(room) - half;
        for (int s = -edge; s <= half; s++) {
            var at = room.door().relative(side, s);
            if (!room.wall(at.getX(), at.getZ())) continue;
            int off = Math.abs(s);
            boolean pillar = off % 3 == 2 || s == -edge || s == half;
            for (int up = 0; up < style.height() + rise; up++) {
                BlockState state = b(up == 0 ? design.base() : design.walls()[random.nextInt(design.walls().length)]);
                if (up == style.height()) state = beam(design.beam(), side.getAxis());
                else if (!pillar && off >= 3 && window(style, 0, up)) state = b(design.window());
                else if (off <= 1 && up > style.height() && up < style.height() + rise - 1) state = b(design.window());
                set(level, at.above(up), state);
            }
            var out = at.relative(front);
            if (pillar) {
                // Pillars stand out a block, with a foot and a capital.
                for (int up = 0; up < style.height() + rise - 1; up++) free(level, out.above(up), b(design.post()));
                if (off > style.doorWidth() / 2 + 1) free(level, out.relative(front), stairs(design.baseStairs(), front.getOpposite(), Half.BOTTOM));
            }
            free(level, out.above(style.height() + rise - 1), design.trim().length > 1
                    ? stairs(design.trim()[1], front.getOpposite(), Half.TOP) : b(design.trim()[0]));
        }
        // Light behind the upper window.
        if (rise > 2) {
            var lamp = room.door().relative(front.getOpposite()).above(style.height() + 1);
            set(level, lamp, b(Blocks.SHROOMLIGHT));
        }
        if (design.has(Feature.BANNERS)) {
            var pos = room.door().relative(front).above(style.height() + rise - 2);
            free(level, pos, banner(style.habitat(), random).setValue(HorizontalDirectionalBlock.FACING, front));
        }
        porch(level, style, design, room, random);
    }

    static BlockState banner(Culture.Habitat habitat, RandomSource random) {
        Block[] banners = switch (habitat) {
            case HOLD -> of(Blocks.RED_WALL_BANNER, Blocks.BLUE_WALL_BANNER, Blocks.YELLOW_WALL_BANNER);
            case WARREN -> of(Blocks.GREEN_WALL_BANNER, Blocks.BROWN_WALL_BANNER, Blocks.LIME_WALL_BANNER);
            case CAVERN -> of(Blocks.PURPLE_WALL_BANNER, Blocks.MAGENTA_WALL_BANNER, Blocks.BLACK_WALL_BANNER);
            case GROVE -> of(Blocks.GREEN_WALL_BANNER, Blocks.WHITE_WALL_BANNER, Blocks.CYAN_WALL_BANNER);
            case LODGE -> of(Blocks.ORANGE_WALL_BANNER, Blocks.YELLOW_WALL_BANNER);
            case WORKSHOP -> of(Blocks.ORANGE_WALL_BANNER, Blocks.BROWN_WALL_BANNER, Blocks.CYAN_WALL_BANNER);
            case PEAK -> of(Blocks.LIGHT_BLUE_WALL_BANNER, Blocks.WHITE_WALL_BANNER);
            default -> of(Blocks.RED_WALL_BANNER, Blocks.BLACK_WALL_BANNER);
        };
        return banners[random.nextInt(banners.length)].defaultBlockState();
    }

    private static void features(ServerLevel level, VillageStyle style, Design design, Room room, int top, int peak,
                                 RandomSource random) {
        var front = room.front();
        var side = front.getClockWise();
        var back = front.getOpposite();
        int half = style.doorWidth() / 2;
        if (design.has(Feature.CHIMNEY) && random.nextInt(4) > 0) {
            // Up the back wall, outside, from the ground to over the ridge.
            var foot = room.door().relative(back, depth(room) + 1).relative(side, random.nextBoolean() ? 2 : -2);
            for (int y = room.y() - 1; y <= peak; y++) set(level, foot.atY(y), b(design.base()));
            for (int s : new int[]{-1, 1}) for (int y = room.y() - 1; y < room.y() + 2; y++) free(level, foot.relative(side, s).atY(y), b(design.base()));
            set(level, foot.atY(peak + 1), Blocks.CAMPFIRE.defaultBlockState());
            for (var d : Direction.Plane.HORIZONTAL) {
                free(level, foot.atY(peak + 1).relative(d), Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, d)
                        .setValue(TrapDoorBlock.OPEN, true));
            }
        }
        if (design.has(Feature.STACKS)) {
            // Copper stacks up the back wall, of different heights, all smoking.
            for (int sign : new int[]{-1, 1}) {
                if (sign > 0 && (width(room) < 8 || random.nextBoolean())) continue;
                int up = peak + 1 + random.nextInt(3);
                stack(level, room.door().relative(back, depth(room) + 1).relative(side, sign * 2), room.y() - 1, up);
            }
        }
        if (design.has(Feature.PIPES)) {
            // A pipe under the eaves of a side wall, with a lamp halfway, that comes down at the front corner.
            var out = random.nextBoolean() ? side : side.getOpposite();
            int across = out == side ? width(room) / 2 : width(room) - width(room) / 2;
            int y = room.y() + style.height() - 1, length = depth(room) - 1;
            for (int d = 1; d <= length; d++) {
                var pos = room.door().relative(back, d).relative(out, across + 1).atY(y);
                if (!level.getBlockState(pos.relative(out.getOpposite())).isSolid()) continue;
                free(level, pos, d == length / 2 ? Blocks.WAXED_COPPER_BULB.defaultBlockState().setValue(BlockStateProperties.LIT, true)
                        : Blocks.LIGHTNING_ROD.defaultBlockState().setValue(BlockStateProperties.FACING, back));
            }
            for (int down = room.y() + 1; down < y; down++) {
                free(level, room.door().relative(back).relative(out, across + 1).atY(down), b(Blocks.LIGHTNING_ROD));
            }
        }
        if (design.has(Feature.BANNERS)) {
            for (int sign : new int[]{-1, 1}) {
                var pos = room.door().relative(side, sign * (half + 2)).relative(front).above(style.height() - 1);
                var behind = pos.relative(back);
                if (level.getBlockState(behind).isSolid()) {
                    free(level, pos, banner(style.habitat(), random).setValue(HorizontalDirectionalBlock.FACING, front));
                }
            }
        }
        if (design.has(Feature.TUSKS)) {
            // Two tusks curving in over the door.
            for (int sign : new int[]{-1, 1}) {
                var root = room.door().relative(front, 2).relative(side, sign * (half + 2));
                int h = style.doorHeight() + 1;
                for (int up = 0; up < h; up++) free(level, root.above(up), b(Blocks.BONE_BLOCK));
                free(level, root.above(h).relative(side, -sign), beam(Blocks.BONE_BLOCK, side.getAxis()));
                free(level, root.above(h), b(Blocks.BONE_BLOCK));
            }
        }
        if (design.has(Feature.SKULLS)) {
            for (int[] corner : new int[][]{{room.x0() - 2, room.z0() - 2}, {room.x1() + 2, room.z1() + 2}}) {
                if (random.nextInt(3) == 0) continue;
                var pos = new BlockPos(corner[0], room.y(), corner[1]);
                if (!level.getBlockState(pos).canBeReplaced() || !level.getBlockState(pos.below()).isSolid()) continue;
                set(level, pos, b(Blocks.SPRUCE_FENCE));
                set(level, pos.above(), b(Blocks.SPRUCE_FENCE));
                set(level, pos.above(2), b(Blocks.SKELETON_SKULL));
            }
        }
        if (design.has(Feature.CRYSTALS)) {
            for (int[] corner : new int[][]{{room.x0() - 1, room.z0() - 1}, {room.x1() + 1, room.z1() + 1}, {room.x0() - 1, room.z1() + 1},
                    {room.x1() + 1, room.z0() - 1}}) {
                var pos = new BlockPos(corner[0], room.y(), corner[1]);
                free(level, pos, b(Blocks.AMETHYST_BLOCK));
                if (level.getBlockState(pos).is(Blocks.AMETHYST_BLOCK)) free(level, pos.above(), b(Blocks.AMETHYST_CLUSTER));
            }
        }
        if (design.has(Feature.VINES)) {
            for (var d : Direction.Plane.HORIZONTAL) {
                if (d == front) continue;
                boolean alongX = d.getAxis() == Direction.Axis.Z;
                int length = alongX ? room.x1() - room.x0() : room.z1() - room.z0();
                for (int along = 1; along < length; along++) {
                    if (random.nextInt(4) != 0) continue;
                    int x = alongX ? room.x0() + along : d == Direction.WEST ? room.x0() : room.x1();
                    int z = alongX ? d == Direction.NORTH ? room.z0() : room.z1() : room.z0() + along;
                    var out = new BlockPos(x, top - 1, z).relative(d);
                    for (int dy = 0; dy < 1 + random.nextInt(style.height()); dy++) {
                        var pos = out.below(dy);
                        if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.relative(d.getOpposite())).isSolid()) break;
                        set(level, pos, Blocks.VINE.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.VineBlock.getPropertyForFace(d.getOpposite()), true));
                    }
                }
            }
        }
        if (design.has(Feature.TREE)) {
            // An old birch grows against the back of the house, its crown over the roof.
            var root = room.door().relative(back, depth(room) + 1);
            for (int y = room.y() - 1; y <= peak + 1; y++) set(level, root.atY(y), b(Blocks.BIRCH_LOG));
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    for (int dy = -1; dy <= 2; dy++) {
                        if (dx * dx + dz * dz + dy * dy * 3 > 10 + random.nextInt(3)) continue;
                        free(level, root.atY(peak + 1 + dy).offset(dx, 0, dz), b(random.nextInt(4) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
                    }
                }
            }
        }
    }

    /** A copper stack with a fire in its mouth, from {@code from} to {@code top}. */
    static void stack(ServerLevel level, BlockPos foot, int from, int top) {
        for (int y = from; y <= top; y++) {
            set(level, foot.atY(y), b(y <= from + 1 ? Blocks.BRICKS : (y - from) % 4 == 0 ? Blocks.WAXED_CHISELED_COPPER : Blocks.WAXED_EXPOSED_CUT_COPPER));
        }
        set(level, foot.atY(top + 1), Blocks.CAMPFIRE.defaultBlockState());
        for (var d : Direction.Plane.HORIZONTAL) {
            free(level, foot.atY(top + 1).relative(d), Blocks.WAXED_COPPER_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, d)
                    .setValue(TrapDoorBlock.OPEN, true));
        }
    }

    /** Clears trees and snow standing where the house goes and a little around it. */
    static void clearAbove(ServerLevel level, Room room, int from) {
        for (int x = room.x0() - 3; x <= room.x1() + 3; x++) {
            for (int z = room.z0() - 3; z <= room.z1() + 3; z++) clearColumn(level, x, z, from);
        }
    }

    static void clearColumn(ServerLevel level, int x, int z, int from) {
        for (int y = from; y < from + 36; y++) {
            var pos = new BlockPos(x, y, z);
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            // Leaves set by hand (a neighbour's roof) are persistent; a tree's are not.
            boolean planted = state.getBlock() instanceof LeavesBlock && state.getValue(LeavesBlock.PERSISTENT);
            boolean plant = state.is(BlockTags.LEAVES) || state.canBeReplaced() || state.is(Blocks.BEE_NEST) || state.is(Blocks.COCOA)
                    || state.is(Blocks.MUSHROOM_STEM) && y > from + 1 || state.is(BlockTags.LOGS) && !state.is(Blocks.STRIPPED_BIRCH_LOG);
            if (!planted && plant && state.getFluidState().isEmpty()) set(level, pos, Blocks.AIR.defaultBlockState());
        }
    }

    static int depth(Room room) {
        return Math.abs(room.front().getStepX()) == 1 ? room.x1() - room.x0() : room.z1() - room.z0();
    }

    static int width(Room room) {
        return Math.abs(room.front().getStepX()) == 1 ? room.z1() - room.z0() : room.x1() - room.x0();
    }

    /** Colours of the rugs of a culture: the field and the border. */
    private static Block[] rug(Culture.Habitat habitat, RandomSource random) {
        Block[][] options = switch (habitat) {
            case GROVE -> new Block[][]{{Blocks.LIME_CARPET, Blocks.WHITE_CARPET}, {Blocks.CYAN_CARPET, Blocks.WHITE_CARPET}, {Blocks.PINK_CARPET, Blocks.MAGENTA_CARPET}};
            case CAMP -> new Block[][]{{Blocks.RED_CARPET, Blocks.BLACK_CARPET}, {Blocks.BROWN_CARPET, Blocks.RED_CARPET}, {Blocks.GRAY_CARPET, Blocks.BROWN_CARPET}};
            case LODGE -> new Block[][]{{Blocks.ORANGE_CARPET, Blocks.BROWN_CARPET}, {Blocks.YELLOW_CARPET, Blocks.ORANGE_CARPET}, {Blocks.GREEN_CARPET, Blocks.YELLOW_CARPET}};
            case HOLD -> new Block[][]{{Blocks.RED_CARPET, Blocks.YELLOW_CARPET}, {Blocks.BLUE_CARPET, Blocks.GRAY_CARPET}, {Blocks.GRAY_CARPET, Blocks.ORANGE_CARPET}};
            case WARREN -> new Block[][]{{Blocks.GREEN_CARPET, Blocks.BROWN_CARPET}, {Blocks.BROWN_CARPET, Blocks.LIME_CARPET}, {Blocks.MOSS_CARPET, Blocks.GREEN_CARPET}};
            case CAVERN -> new Block[][]{{Blocks.PURPLE_CARPET, Blocks.BLACK_CARPET}, {Blocks.MAGENTA_CARPET, Blocks.PURPLE_CARPET}, {Blocks.CYAN_CARPET, Blocks.BLACK_CARPET}};
            case WORKSHOP -> new Block[][]{{Blocks.ORANGE_CARPET, Blocks.GRAY_CARPET}, {Blocks.BROWN_CARPET, Blocks.ORANGE_CARPET}, {Blocks.CYAN_CARPET, Blocks.BROWN_CARPET}};
            default -> new Block[][]{{Blocks.LIGHT_BLUE_CARPET, Blocks.WHITE_CARPET}, {Blocks.WHITE_CARPET, Blocks.GRAY_CARPET}};
        };
        return options[random.nextInt(options.length)];
    }

    /**
     * Dresses a furnished room: a bordered rug, the things of the trade along the side walls and in the front corners
     * (with shelves over the low ones), a table with seats where there is room, and loot in every chest and barrel. The
     * way from the door to the station and the beds stays clear.
     */
    static void decorate(ServerLevel level, Culture.Habitat habitat, StarterVillagePlan.Role role, Room room, RandomSource random) {
        decorate(level, VillageStyle.of(habitat), rug(habitat, random), banner(habitat, random), role, room, random);
    }

    static void decorate(ServerLevel level, VillageStyle style, Block[] rug, BlockState hanging, StarterVillagePlan.Role role, Room room,
                         RandomSource random) {
        var back = room.front().getOpposite();
        var right = room.front().getClockWise();
        int depth = depth(room), width = width(room);
        // Inner cells to each side of the door's column.
        int plus = width / 2 - 1 + 0, minus = width - width / 2 - 1;
        if (depth >= 6 && role != StarterVillagePlan.Role.SMITHY && role != StarterVillagePlan.Role.FARM) {
            int span = Math.min(plus, minus) - 1;
            for (int d = 2; d <= depth - 2; d++) {
                for (int s = -span; s <= span; s++) {
                    boolean border = d == 2 || d == depth - 2 || Math.abs(s) == span;
                    var pos = room.door().relative(back, d).relative(right, s);
                    if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isSolid()) set(level, pos, b(rug[border ? 1 : 0]));
                }
            }
        }
        List<Block> props = switch (role) {
            case SMITHY -> List.of(Blocks.BLAST_FURNACE, Blocks.ANVIL, Blocks.GRINDSTONE, Blocks.FURNACE, Blocks.LAVA_CAULDRON, Blocks.CHEST, Blocks.STONECUTTER);
            case MARKET -> List.of(Blocks.BARREL, Blocks.CHEST, Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.DECORATED_POT, Blocks.LOOM, Blocks.MELON, Blocks.PUMPKIN);
            case GUILD -> List.of(Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.CHISELED_BOOKSHELF, Blocks.CARTOGRAPHY_TABLE, Blocks.CHEST, Blocks.BREWING_STAND);
            case INN -> List.of(Blocks.BARREL, Blocks.BARREL, Blocks.SMOKER, Blocks.CHEST, Blocks.WATER_CAULDRON, Blocks.DECORATED_POT, Blocks.CAKE);
            case BARRACKS -> List.of(Blocks.TARGET, Blocks.FLETCHING_TABLE, Blocks.CHEST, Blocks.ANVIL, Blocks.HAY_BLOCK, Blocks.BARREL);
            case TOWN_HALL -> List.of(Blocks.BOOKSHELF, Blocks.CHISELED_BOOKSHELF, Blocks.CHEST, Blocks.BELL, Blocks.DECORATED_POT);
            case STOREHOUSE -> List.of(Blocks.BARREL, Blocks.BARREL, Blocks.CHEST, Blocks.HAY_BLOCK, Blocks.DECORATED_POT);
            case FARM -> List.of(Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.DECORATED_POT, Blocks.PUMPKIN);
            default -> List.of(Blocks.CRAFTING_TABLE, Blocks.BOOKSHELF, Blocks.LOOM, Blocks.BARREL, Blocks.FURNACE, Blocks.DECORATED_POT,
                    Blocks.WATER_CAULDRON, Blocks.JUKEBOX, Blocks.CARTOGRAPHY_TABLE);
        };
        int sparse = role == StarterVillagePlan.Role.HOME ? 3 : 4;
        for (int s : new int[]{plus, -minus}) {
            for (int d = 1; d <= depth - 3; d++) {
                if (random.nextInt(sparse + 1) == 0) continue;
                var pos = room.door().relative(back, d).relative(right, s);
                var there = level.getBlockState(pos);
                if (!room.inside(pos.getX(), pos.getZ()) || !there.isAir() && !there.is(BlockTags.WOOL_CARPETS)) continue;
                // Beds are reached from their side and foot: nothing there.
                if (nextToBed(level, pos)) continue;
                var block = props.get(random.nextInt(props.size()));
                prop(level, pos, block, s > 0 ? right.getOpposite() : right, random);
                var over = pos.above();
                if (!level.getBlockState(pos).isSolid() || !level.getBlockState(over).isAir()) continue;
                if (block == Blocks.BOOKSHELF || block == Blocks.CHISELED_BOOKSHELF) set(level, over, b(Blocks.BOOKSHELF));
                else if (block != Blocks.CHEST && random.nextInt(3) == 0) {
                    Block[] small = {Blocks.POTTED_FERN, Blocks.CANDLE, Blocks.POTTED_RED_MUSHROOM, Blocks.LANTERN, Blocks.POTTED_AZALEA};
                    set(level, over, b(small[random.nextInt(small.length)]));
                }
            }
        }
        // Wall lights and a hanging of the culture on the side walls, where nothing tall stands.
        for (int s : new int[]{plus, -minus}) {
            var in = s > 0 ? right.getOpposite() : right;
            var pos = room.door().relative(back, depth / 2).relative(right, s).above(style.height() - 1);
            if (level.getBlockState(pos).isAir() && level.getBlockState(pos.relative(in.getOpposite())).isSolid()
                    && level.getBlockState(pos.below()).isAir()) {
                set(level, pos, hanging.setValue(HorizontalDirectionalBlock.FACING, in));
            }
        }
        if (width >= 8 && depth >= 8 && role != StarterVillagePlan.Role.SMITHY && role != StarterVillagePlan.Role.FARM) {
            // A table to one side of the way, a seat at each end.
            var table = room.door().relative(back, 3).relative(right, random.nextBoolean() ? 2 : -2);
            for (int i = 0; i < 2; i++) {
                var pos = table.relative(back, i);
                if (!level.getBlockState(pos).isAir() && !level.getBlockState(pos).is(BlockTags.WOOL_CARPETS)) continue;
                set(level, pos, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                set(level, pos.above(), i == 0 ? Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.LIT, true) : b(Blocks.POTTED_FERN));
            }
            for (int[] seat : new int[][]{{-1, 0}, {2, 1}}) {
                var pos = table.relative(back, seat[0]);
                if (level.getBlockState(pos).isAir() || level.getBlockState(pos).is(BlockTags.WOOL_CARPETS)) {
                    set(level, pos, stairs(Blocks.SPRUCE_STAIRS, seat[1] == 0 ? room.front() : back, Half.BOTTOM));
                }
            }
        }
        for (var pos : BlockPos.betweenClosed(room.x0() + 1, room.y(), room.z0() + 1, room.x1() - 1, room.y() + 1, room.z1() - 1)) {
            var state = level.getBlockState(pos);
            // The market's barrel is its keeper's stall; everything else that opens has something in it.
            if (state.is(Blocks.CHEST) || state.is(Blocks.BARREL)) {
                ProceduralRooms.loot(level, pos, style.habitat(), ProceduralRooms.lootKind(role), random);
            }
        }
    }

    /** A ladder up to the second storey, where there is a free stretch of wall for one, and what is kept up there. */
    static void upstairs(ServerLevel level, VillageStyle style, Room room, Block[] rug, RandomSource random) {
        int ceiling = room.y() + style.height();
        BlockPos hatch = null;
        for (int x = room.x0() + 1; x < room.x1() && hatch == null; x++) for (int z = room.z0() + 1; z < room.z1() && hatch == null; z++) {
            var foot = new BlockPos(x, room.y(), z);
            if (foot.distManhattan(room.door()) < 3 || nextToBed(level, foot)) continue;
            for (var wall : Direction.Plane.HORIZONTAL) {
                boolean clear = true;
                for (int y = room.y(); y <= ceiling && clear; y++) {
                    var at = foot.atY(y);
                    var there = level.getBlockState(at);
                    clear = (y == ceiling || there.isAir() || y == room.y() && there.is(BlockTags.WOOL_CARPETS))
                            && !room.inside(at.relative(wall).getX(), at.relative(wall).getZ())
                            && level.getBlockState(at.relative(wall)).isFaceSturdy(level, at.relative(wall), wall.getOpposite());
                }
                if (!clear) continue;
                hatch = foot.atY(ceiling);
                for (int y = room.y(); y <= ceiling; y++) {
                    set(level, foot.atY(y), Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, wall.getOpposite()));
                }
                break;
            }
        }
        Block[] things = {Blocks.CHEST, Blocks.BOOKSHELF, Blocks.BARREL, Blocks.LOOM, Blocks.BOOKSHELF, Blocks.DECORATED_POT, Blocks.CARTOGRAPHY_TABLE};
        for (int x = room.x0() + 1; x < room.x1(); x++) for (int z = room.z0() + 1; z < room.z1(); z++) {
            var pos = new BlockPos(x, ceiling + 1, z);
            boolean edge = x == room.x0() + 1 || x == room.x1() - 1 || z == room.z0() + 1 || z == room.z1() - 1;
            if (hatch != null && pos.distManhattan(hatch.above()) < 2) continue;
            if (!edge) set(level, pos, b(rug[0]));
            else if (random.nextInt(3) == 0) {
                var block = things[random.nextInt(things.length)];
                var in = CavernPlan.towards((room.x0() + room.x1()) / 2.0 - x, (room.z0() + room.z1()) / 2.0 - z);
                prop(level, pos, block, in, random);
                if (block == Blocks.CHEST || block == Blocks.BARREL) ProceduralRooms.loot(level, pos, style.habitat(), "home", random);
            }
        }
        set(level, new BlockPos((room.x0() + room.x1()) / 2, ceiling + UPPER, (room.z0() + room.z1()) / 2), style.hangingLight());
    }

    private static boolean nextToBed(ServerLevel level, BlockPos pos) {
        for (var d : Direction.Plane.HORIZONTAL) if (level.getBlockState(pos.relative(d)).is(BlockTags.BEDS)) return true;
        return false;
    }

    /** One thing of a trade, turned to {@code facing}. */
    private static void prop(ServerLevel level, BlockPos pos, Block block, Direction facing, RandomSource random) {
        var state = block.defaultBlockState();
        if (state.hasProperty(HorizontalDirectionalBlock.FACING)) state = state.setValue(HorizontalDirectionalBlock.FACING, facing);
        else if (state.hasProperty(BlockStateProperties.FACING)) state = state.setValue(BlockStateProperties.FACING, random.nextBoolean() ? Direction.UP : facing);
        if (state.hasProperty(BlockStateProperties.ATTACH_FACE)) {
            state = state.setValue(BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR);
        }
        if (block == Blocks.WATER_CAULDRON) state = state.setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3);
        if (state.hasProperty(CampfireBlock.LIT) && block != Blocks.CANDLE) state = state.setValue(CampfireBlock.LIT, block != Blocks.FURNACE);
        set(level, pos, state);
    }

    static BlockState hangingLantern(Block lantern) {
        return lantern.defaultBlockState().setValue(LanternBlock.HANGING, true);
    }
}
