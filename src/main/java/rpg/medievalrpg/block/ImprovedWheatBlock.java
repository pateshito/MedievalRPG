package rpg.medievalrpg.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import rpg.medievalrpg.registry.ModItems;

/** Wheat bred by the village farmer: it gets two growth chances per random tick. Its harvest gives plain seeds. */
public final class ImprovedWheatBlock extends CropBlock {
    public ImprovedWheatBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected ItemLike getBaseSeedId() {
        return ModItems.improvedWheatSeeds();
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.randomTick(state, level, pos, random);
        var current = level.getBlockState(pos);
        if (current.is(this)) {
            super.randomTick(current, level, pos, random);
        }
    }
}
