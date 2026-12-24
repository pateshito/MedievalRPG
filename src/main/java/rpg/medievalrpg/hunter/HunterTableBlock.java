package rpg.medievalrpg.hunter;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The table where humans improve hunting gear and graft essences in it. */
public final class HunterTableBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<HunterTableBlock> CODEC = simpleCodec(HunterTableBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 11, 0, 16, 14, 16), Block.box(1, 0, 1, 15, 11, 15));

    public HunterTableBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer user) {
            if (Hunter.is(user)) {
                user.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new HunterTableMenu(id, inventory, ContainerLevelAccess.create(level, pos)),
                        Component.translatable("block.medievalrpg.hunter_table")));
            } else {
                user.displayClientMessage(Component.translatable("hunter.medievalrpg.only_humans"), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
