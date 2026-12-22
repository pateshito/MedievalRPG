package rpg.medievalrpg.village;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The look and size of the buildings of a culture built by the mod: its blocks, its scale and the stature of the people
 * who live there, which sets how high the rooms and doorways are. Giants build at twice the size.
 */
record VillageStyle(Culture.Habitat habitat, int scale, Stature stature, BlockState floor, BlockState wall, BlockState pillar, BlockState roof, BlockState trim,
                    BlockState window, BlockState light, BlockState hangingLight, BlockState path, BlockState foundation,
                    Block door, Block bed, BlockState lining) {

    /**
     * How tall the people are, and so their rooms: dwarves (a block and a half at most), gnomes and goblins (under a block) live in low rooms with ordinary
     * doors a visitor still fits through; orcs and beastfolk (over two blocks) need doorways three high; giants (almost
     * three) doorways four high and five wide... {@code room} widens rooms by that many blocks.
     */
    enum Stature {
        SMALL(3, 2, 1, -1), NORMAL(4, 2, 1, 0), TALL(5, 3, 1, 1), GIANT(8, 4, 3, 0);

        final int ceiling, door, doorWidth, room;

        Stature(int ceiling, int door, int doorWidth, int room) {
            this.ceiling = ceiling;
            this.door = door;
            this.doorWidth = doorWidth;
            this.room = room;
        }

        static Stature of(Culture.Habitat habitat) {
            return switch (habitat) {
                case HOLD, WARREN, WORKSHOP -> SMALL;
                case CAMP, LODGE -> TALL;
                case PEAK -> GIANT;
                default -> NORMAL;
            };
        }
    }

    /** Inner height of a room, floor to ceiling. */
    int height() {
        return stature.ceiling;
    }

    int doorHeight() {
        return stature.door;
    }

    int doorWidth() {
        return stature.doorWidth;
    }

    /** The planks or slabs over the rooms. */
    BlockState ceiling() {
        return (switch (habitat) {
            case GROVE -> Blocks.BIRCH_PLANKS;
            case CAMP, HOLD, PEAK, TOWNS, WORKSHOP -> Blocks.SPRUCE_PLANKS;
            case LODGE -> Blocks.JUNGLE_PLANKS;
            case WARREN -> Blocks.OAK_PLANKS;
            case CAVERN -> Blocks.CRIMSON_PLANKS;
        }).defaultBlockState();
    }

    /** Whether a door block fits the doorway (vanilla doors are two high and one wide). */
    boolean hasDoor() {
        return stature.door == 2 && stature.doorWidth == 1;
    }

    /** The capital builds in a style of its own for everybody; only the size follows the people who live there. */
    static VillageStyle capital(Stature stature) {
        return new VillageStyle(Culture.Habitat.TOWNS, stature == Stature.GIANT ? 2 : 1, stature, Blocks.DARK_OAK_PLANKS.defaultBlockState(),
                Blocks.STONE_BRICKS.defaultBlockState(), Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                Blocks.WAXED_OXIDIZED_CUT_COPPER.defaultBlockState(), Blocks.DEEPSLATE_TILES.defaultBlockState(),
                Blocks.GLASS_PANE.defaultBlockState(), Blocks.LANTERN.defaultBlockState(),
                Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                Blocks.STONE_BRICKS.defaultBlockState(), Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
                Blocks.DARK_OAK_DOOR, Blocks.CYAN_BED, Blocks.STONE_BRICKS.defaultBlockState());
    }

    static VillageStyle of(Culture.Habitat habitat) {
        return switch (habitat) {
            case GROVE -> new VillageStyle(habitat, 1, Stature.of(habitat), Blocks.BIRCH_PLANKS.defaultBlockState(),
                    Blocks.BIRCH_PLANKS.defaultBlockState(), Blocks.STRIPPED_BIRCH_LOG.defaultBlockState(),
                    Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
                    Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true),
                    Blocks.GLASS_PANE.defaultBlockState(), Blocks.LANTERN.defaultBlockState(),
                    Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                    Blocks.MOSS_BLOCK.defaultBlockState(), Blocks.STRIPPED_BIRCH_WOOD.defaultBlockState(),
                    Blocks.BIRCH_DOOR, Blocks.LIME_BED, Blocks.BIRCH_PLANKS.defaultBlockState());
            case CAMP -> new VillageStyle(habitat, 1, Stature.of(habitat), Blocks.COARSE_DIRT.defaultBlockState(),
                    Blocks.MUD_BRICKS.defaultBlockState(), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(),
                    Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.BROWN_WOOL.defaultBlockState(),
                    Blocks.SPRUCE_FENCE.defaultBlockState(), Blocks.TORCH.defaultBlockState(),
                    Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                    Blocks.COARSE_DIRT.defaultBlockState(), Blocks.PACKED_MUD.defaultBlockState(),
                    Blocks.SPRUCE_DOOR, Blocks.RED_BED, Blocks.PACKED_MUD.defaultBlockState());
            case LODGE -> new VillageStyle(habitat, 1, Stature.of(habitat), Blocks.JUNGLE_PLANKS.defaultBlockState(),
                    Blocks.BAMBOO_PLANKS.defaultBlockState(), Blocks.JUNGLE_LOG.defaultBlockState(),
                    Blocks.HAY_BLOCK.defaultBlockState(), Blocks.STRIPPED_JUNGLE_LOG.defaultBlockState(),
                    Blocks.BAMBOO_FENCE.defaultBlockState(), Blocks.LANTERN.defaultBlockState(),
                    Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                    Blocks.DIRT_PATH.defaultBlockState(), Blocks.JUNGLE_WOOD.defaultBlockState(),
                    Blocks.JUNGLE_DOOR, Blocks.ORANGE_BED, Blocks.JUNGLE_PLANKS.defaultBlockState());
            case PEAK -> new VillageStyle(habitat, 2, Stature.of(habitat), Blocks.POLISHED_ANDESITE.defaultBlockState(),
                    Blocks.STONE_BRICKS.defaultBlockState(), Blocks.SPRUCE_LOG.defaultBlockState(),
                    Blocks.DARK_OAK_PLANKS.defaultBlockState(), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(),
                    Blocks.GLASS_PANE.defaultBlockState(), Blocks.LANTERN.defaultBlockState(),
                    Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                    Blocks.GRAVEL.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
                    Blocks.SPRUCE_DOOR, Blocks.WHITE_BED, Blocks.STONE.defaultBlockState());
            case HOLD -> new VillageStyle(habitat, 1, Stature.of(habitat), Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                    Blocks.DEEPSLATE_BRICKS.defaultBlockState(), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
                    Blocks.DEEPSLATE_TILES.defaultBlockState(), Blocks.GILDED_BLACKSTONE.defaultBlockState(),
                    Blocks.IRON_BARS.defaultBlockState(), Blocks.LANTERN.defaultBlockState(),
                    Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                    Blocks.STONE_BRICKS.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
                    Blocks.SPRUCE_DOOR, Blocks.RED_BED, Blocks.STONE_BRICKS.defaultBlockState());
            case WARREN -> new VillageStyle(habitat, 1, Stature.of(habitat), Blocks.PACKED_MUD.defaultBlockState(),
                    Blocks.ROOTED_DIRT.defaultBlockState(), Blocks.OAK_LOG.defaultBlockState(),
                    Blocks.COARSE_DIRT.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState(),
                    Blocks.OAK_FENCE.defaultBlockState(), Blocks.TORCH.defaultBlockState(),
                    Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                    Blocks.COARSE_DIRT.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
                    Blocks.OAK_DOOR, Blocks.GREEN_BED, Blocks.PACKED_MUD.defaultBlockState());
            case CAVERN -> new VillageStyle(habitat, 1, Stature.of(habitat), Blocks.POLISHED_BLACKSTONE.defaultBlockState(),
                    Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), Blocks.CRYING_OBSIDIAN.defaultBlockState(),
                    Blocks.BLACKSTONE.defaultBlockState(), Blocks.AMETHYST_BLOCK.defaultBlockState(),
                    Blocks.IRON_BARS.defaultBlockState(), Blocks.SOUL_LANTERN.defaultBlockState(),
                    Blocks.SOUL_LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                    Blocks.POLISHED_BLACKSTONE.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(),
                    Blocks.DARK_OAK_DOOR, Blocks.PURPLE_BED, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
            case WORKSHOP -> new VillageStyle(habitat, 1, Stature.of(habitat), Blocks.SPRUCE_PLANKS.defaultBlockState(),
                    Blocks.BRICKS.defaultBlockState(), Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(),
                    Blocks.WAXED_EXPOSED_CUT_COPPER.defaultBlockState(), Blocks.WAXED_CUT_COPPER.defaultBlockState(),
                    Blocks.ORANGE_STAINED_GLASS_PANE.defaultBlockState(), Blocks.LANTERN.defaultBlockState(),
                    Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                    Blocks.GRAVEL.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
                    Blocks.SPRUCE_DOOR, Blocks.ORANGE_BED, Blocks.BRICKS.defaultBlockState());
            case TOWNS -> new VillageStyle(habitat, 1, Stature.of(habitat), Blocks.SPRUCE_PLANKS.defaultBlockState(),
                    Blocks.STONE_BRICKS.defaultBlockState(), Blocks.SPRUCE_LOG.defaultBlockState(),
                    Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(),
                    Blocks.GLASS_PANE.defaultBlockState(), Blocks.LANTERN.defaultBlockState(),
                    Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true),
                    Blocks.DIRT_PATH.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
                    Blocks.SPRUCE_DOOR, Blocks.BROWN_BED, Blocks.STONE_BRICKS.defaultBlockState());
        };
    }
}
