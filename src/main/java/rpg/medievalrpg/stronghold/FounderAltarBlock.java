package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Where the seals of a guild are left to call its founder: {@link GuildHalls#call}. */
final class FounderAltarBlock extends Block {
    static final EnumProperty<GuildHalls.Guild> GUILD = EnumProperty.create("guild", GuildHalls.Guild.class);

    FounderAltarBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(GUILD, GuildHalls.Guild.ADVENTURERS));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GUILD);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server) GuildHalls.call(server, pos, state.getValue(GUILD));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        level.addParticle(ParticleTypes.TRIAL_SPAWNER_DETECTED_PLAYER, pos.getX() + random.nextDouble(), pos.getY() + 1.05, pos.getZ() + random.nextDouble(), 0, 0.02, 0);
    }
}
