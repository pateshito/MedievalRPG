package rpg.medievalrpg.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Light without a body that a robot with a headlamp ({@link SteamRobot#lights}) or a gnome with a lamp in the helmet
 * ({@link HelmetLamps}) carries along. It looks for its bearer every second and goes out by itself, so none is left
 * behind if the bearer vanishes or the game closes badly.
 */
public final class HeadlampLightBlock extends Block {
    private static final int CHECK = 20;
    /** Seen by the clients, but without waking the blocks around: observers must not notice a passing lamp. */
    private static final int FLAGS = UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE;

    public HeadlampLightBlock(Properties properties) {
        super(properties);
    }

    /**
     * Moves the light at {@code before} (null if there is none) to the first free place from {@code wanted} up, or puts it
     * out if {@code wanted} is null. Returns where it is now.
     */
    @Nullable
    public static BlockPos carry(ServerLevel level, @Nullable BlockPos before, @Nullable BlockPos wanted) {
        var light = Robots.LIGHT.get();
        BlockPos at = null;
        for (int up = 0; wanted != null && up < 3 && at == null; up++) {
            var state = level.getBlockState(wanted.above(up));
            if (state.isAir() || state.is(light)) at = wanted.above(up);
        }
        if (at != null && !level.getBlockState(at).is(light)) level.setBlock(at, light.defaultBlockState(), FLAGS);
        // One in a place no longer loaded goes out by itself when somebody comes back.
        if (before != null && !before.equals(at) && level.isLoaded(before) && level.getBlockState(before).is(light)) {
            level.setBlock(before, Blocks.AIR.defaultBlockState(), FLAGS);
        }
        return at;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved) {
        level.scheduleTick(pos, this, CHECK);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getEntitiesOfClass(SteamRobot.class, new AABB(pos).inflate(4), robot -> robot.lights(pos)).isEmpty() && !HelmetLamps.lights(level, pos)) level.removeBlock(pos, false);
        else level.scheduleTick(pos, this, CHECK);
    }
}
