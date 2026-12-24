package rpg.medievalrpg.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.skill.ClassQuests;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * The guild's notice board, a wall of blocks three wide and two high so it can be seen from the street. Each block is one part, named by
 * its column (0 on the left of someone reading the board) and row (0 at the bottom). Placing the item builds the
 * whole board, breaking any part removes it all, and using any part opens the guild's contracts (with the class quests a
 * button away), like talking to the class
 * instructor. A lone part, like the one-block boards of earlier versions, grows into a full board when there is room.
 */
public final class GuildBoardBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<GuildBoardBlock> CODEC = simpleCodec(GuildBoardBlock::new);
    public static final int WIDTH = 3;
    public static final int HEIGHT = 2;
    public static final IntegerProperty COLUMN = IntegerProperty.create("column", 0, WIDTH - 1);
    public static final IntegerProperty ROW = IntegerProperty.create("row", 0, HEIGHT - 1);
    private static final VoxelShape PANEL_NS = Block.box(0, 0, 6, 16, 16, 10);
    private static final VoxelShape PANEL_EW = Block.box(6, 0, 0, 10, 16, 16);
    private static final VoxelShape TOP_NS = Shapes.or(PANEL_NS, Block.box(0, 14, 3, 16, 16, 13));
    private static final VoxelShape TOP_EW = Shapes.or(PANEL_EW, Block.box(3, 14, 0, 13, 16, 16));
    /** Columns tried, in order, for the block the player clicks: the board grows mostly to the reader's right. */
    private static final int[] CLICKED_COLUMN = {1, 0, 2};

    public GuildBoardBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(COLUMN, 0).setValue(ROW, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COLUMN, ROW);
    }

    /** Direction in which the columns grow, as seen by someone reading the board. */
    public static Direction right(Direction facing) {
        return facing.getCounterClockWise();
    }

    /** Where part (column, row) of the board whose bottom-left part is at {@code origin} goes. */
    public static BlockPos part(BlockPos origin, Direction facing, int column, int row) {
        return origin.relative(right(facing), column).above(row);
    }

    /** The bottom-left part of the board this part belongs to. */
    public static BlockPos origin(BlockState state, BlockPos pos) {
        return pos.relative(right(state.getValue(FACING)), -state.getValue(COLUMN)).below(state.getValue(ROW));
    }

    /** Whether all WIDTH × HEIGHT cells of a board at {@code origin} can take a part. */
    public static boolean fits(Level level, BlockPos origin, Direction facing, Predicate<BlockPos> free) {
        for (int column = 0; column < WIDTH; column++) {
            for (int row = 0; row < HEIGHT; row++) {
                var pos = part(origin, facing, column, row);
                if (level.isOutsideBuildHeight(pos) || !free.test(pos)) return false;
            }
        }
        return true;
    }

    /** Places the whole board, skipping the cell already holding {@code except} (the part the player placed). */
    public void build(Level level, BlockPos origin, Direction facing, BlockPos except) {
        for (int column = 0; column < WIDTH; column++) {
            for (int row = 0; row < HEIGHT; row++) {
                var pos = part(origin, facing, column, row);
                if (pos.equals(except)) continue;
                level.setBlock(pos, defaultBlockState().setValue(FACING, facing).setValue(COLUMN, column).setValue(ROW, row),
                        Block.UPDATE_ALL);
            }
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var facing = context.getHorizontalDirection().getOpposite();
        var clicked = context.getClickedPos();
        var level = context.getLevel();
        for (int column : CLICKED_COLUMN) {
            var origin = clicked.relative(right(facing), -column);
            if (fits(level, origin, facing, pos -> level.getBlockState(pos).canBeReplaced(context))) {
                return defaultBlockState().setValue(FACING, facing).setValue(COLUMN, column).setValue(ROW, 0);
            }
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide()) build(level, origin(state, pos), state.getValue(FACING), pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!newState.is(this) && !level.isClientSide()) {
            // The other parts go without dropping anything: the part that was broken drops the one board.
            var origin = origin(state, pos);
            var facing = state.getValue(FACING);
            for (int column = 0; column < WIDTH; column++) {
                for (int row = 0; row < HEIGHT; row++) {
                    var other = part(origin, facing, column, row);
                    var found = level.getBlockState(other);
                    if (!other.equals(pos) && found.is(this) && found.getValue(FACING) == facing
                            && found.getValue(COLUMN) == column && found.getValue(ROW) == row) {
                        level.destroyBlock(other, false);
                    }
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** Only the bottom-left part ticks, to check whether it is a lone part that should grow into a whole board. */
    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(COLUMN) == 0 && state.getValue(ROW) == 0;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        grow(level, pos, state);
    }

    /** Turns a lone part into a whole board standing on the same ground, if there is room. Returns whether it did. */
    public boolean grow(Level level, BlockPos pos, BlockState state) {
        var facing = state.getValue(FACING);
        if (level.getBlockState(part(pos, facing, 1, 0)).is(this) || level.getBlockState(pos.above()).is(this)) return false;
        for (int column : CLICKED_COLUMN) {
            var origin = pos.relative(right(facing), -column);
            if (fits(level, origin, facing, cell -> cell.equals(pos) || level.getBlockState(cell).canBeReplaced())) {
                level.setBlock(pos, state.setValue(COLUMN, column).setValue(ROW, 0), Block.UPDATE_ALL);
                build(level, origin, facing, pos);
                return true;
            }
        }
        return false;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean top = state.getValue(ROW) == HEIGHT - 1;
        if (state.getValue(FACING).getAxis() == Direction.Axis.Z) return top ? TOP_NS : PANEL_NS;
        return top ? TOP_EW : PANEL_EW;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // The board shows the contracts of the nearest village's guild, with a button for the class quests. A board far
        // from every settlement only offers the class quests, as before; that of a guild hall tells what is under it.
        if (player instanceof ServerPlayer server && !rpg.medievalrpg.stronghold.GuildHalls.explain(server, pos) && !rpg.medievalrpg.npc.NpcErrands.openBoard(server, pos.immutable())
                && Medievalrpg.quests() != null) {
            Medievalrpg.quests().open(server, new ClassQuests.Giver(Optional.empty(), Optional.of(pos.immutable())), "");
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
