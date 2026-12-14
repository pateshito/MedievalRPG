package rpg.medievalrpg.registry;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.block.ImprovedWheatBlock;

public final class ModBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    public static final DeferredBlock<ImprovedWheatBlock> IMPROVED_WHEAT = BLOCKS.registerBlock("improved_wheat",
            ImprovedWheatBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.WHEAT));

    private ModBlocks() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
    }
}
