package rpg.medievalrpg.registry;

import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;

/**
 * The block and the item of the mod template. They are no part of the game and no creative tab shows them, but their ids
 * stay registered, with a model, so a world where someone placed or kept one still opens without losing it.
 */
public final class ExampleContent {
    private ExampleContent() {}

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);

    static {
        DeferredBlock<Block> block = BLOCKS.registerSimpleBlock("example_block", BlockBehaviour.Properties.of().mapColor(MapColor.STONE));
        ITEMS.registerSimpleBlockItem("example_block", block);
        ITEMS.registerSimpleItem("example_item", new Item.Properties()
                .food(new FoodProperties.Builder().alwaysEdible().nutrition(1).saturationModifier(2f).build()));
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
    }
}
