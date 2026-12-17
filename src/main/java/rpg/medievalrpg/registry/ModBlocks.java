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
    public static final DeferredBlock<rpg.medievalrpg.block.GuildBoardBlock> GUILD_BOARD = BLOCKS.registerBlock("guild_board",
            rpg.medievalrpg.block.GuildBoardBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));

    private ModBlocks() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
    }
}
