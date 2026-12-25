package rpg.medievalrpg.dragon;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.mount.Mount;

import java.util.UUID;

/** The egg of a dragon. It hatches after a day somewhere its people would lay it, and what comes out is of whoever put it there. */
public final class DragonEggBlock extends BaseEntityBlock {
    /** Seconds it takes. */
    static final int HATCHES = 1_200;
    private static final VoxelShape SHAPE = box(3, 0, 3, 13, 15, 13);
    private final DragonKind kind;

    DragonEggBlock(DragonKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public DragonKind kind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(properties -> new DragonEggBlock(kind, properties));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        if (by instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof Egg egg) {
            egg.owner = player.getUUID();
            egg.setChanged();
            tell(player, egg);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof Egg egg) {
            // One found in a nest is of the first who cares for it.
            if (egg.owner == null) {
                egg.owner = player.getUUID();
                egg.setChanged();
            }
            tell(server, egg);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private void tell(ServerPlayer player, Egg egg) {
        boolean well = cozy(kind, player.serverLevel(), egg.getBlockPos());
        player.displayClientMessage(well ? Component.translatable("dragon.medievalrpg.egg.warm", egg.warmth * 100 / HATCHES) : Component.translatable("dragon.medievalrpg.egg.needs." + kind.getSerializedName()), true);
        player.playNotifySound(well ? SoundEvents.SNIFFER_EGG_CRACK : SoundEvents.SNIFFER_EGG_PLOP, SoundSource.BLOCKS, 1, 0.7F);
    }

    /** Whether an egg of {@code kind} is well at {@code pos}. */
    static boolean cozy(DragonKind kind, ServerLevel level, BlockPos pos) {
        if (kind == DragonKind.STORM && pos.getY() >= level.getSeaLevel() + 60 && level.canSeeSky(pos)) return true;
        int reach = kind == DragonKind.STORM ? 3 : 1;
        for (var near : BlockPos.betweenClosed(pos.offset(-reach, -1, -reach), pos.offset(reach, reach, reach))) {
            var state = level.getBlockState(near);
            boolean good = switch (kind) {
                case FIRE -> state.is(BlockTags.FIRE) || state.is(Blocks.MAGMA_BLOCK) || state.getFluidState().is(FluidTags.LAVA) || state.is(BlockTags.CAMPFIRES) && state.getValue(net.minecraft.world.level.block.CampfireBlock.LIT);
                case ICE -> state.is(BlockTags.ICE) || state.is(BlockTags.SNOW);
                case VENOM -> state.is(Blocks.MUD) || state.is(Blocks.MYCELIUM) || state.is(Blocks.MOSS_BLOCK) || state.getFluidState().is(FluidTags.WATER);
                case STORM -> state.is(Blocks.LIGHTNING_ROD);
            };
            if (good) return true;
        }
        return false;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        level.addParticle(kind.spark(), pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + random.nextDouble(), pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0.01, 0);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Egg(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, Dragons.EGG_ENTITY.get(), (world, pos, now, egg) -> {
            if (world.getGameTime() % 20 == 0) egg.second((ServerLevel) world);
        });
    }

    /** How long an egg has been well, and whose it is. */
    static final class Egg extends BlockEntity {
        @Nullable UUID owner;
        int warmth;

        Egg(BlockPos pos, BlockState state) {
            super(Dragons.EGG_ENTITY.get(), pos, state);
        }

        void second(ServerLevel level) {
            if (owner == null || !(getBlockState().getBlock() instanceof DragonEggBlock block)) return;
            var pos = getBlockPos();
            if (warmth < HATCHES) {
                if (!cozy(block.kind, level, pos)) return;
                warmth++;
                setChanged();
                if (warmth % 60 == 0 || warmth > HATCHES - 30) {
                    level.playSound(null, pos, SoundEvents.SNIFFER_EGG_CRACK, SoundSource.BLOCKS, 0.7F, 0.8F);
                    level.sendParticles(block.kind.spark(), pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.03);
                }
                return;
            }
            // It waits for its owner to be near, and for a free place in their stable.
            var player = level.getPlayerByUUID(owner);
            if (!(player instanceof ServerPlayer server) || server.distanceToSqr(Vec3.atCenterOf(pos)) > 32 * 32) return;
            if (!Mount.hatch(level, server, block.kind.mount(), Vec3.atBottomCenterOf(pos))) {
                if (level.getGameTime() % 200 == 0) server.displayClientMessage(Component.translatable("dragon.medievalrpg.egg.no_room"), true);
                return;
            }
            level.removeBlock(pos, false);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 60, 0.4, 0.4, 0.4, 0.3);
            block.kind.burst(level, Vec3.atBottomCenterOf(pos), 1.5);
            level.playSound(null, pos, SoundEvents.SNIFFER_EGG_HATCH, SoundSource.BLOCKS, 1.5F, 0.8F);
            level.playSound(null, pos, DragonVoice.GROWL.of(block.kind, DragonStage.CUB), SoundSource.NEUTRAL, 1, 1);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            if (owner != null) tag.putUUID("Owner", owner);
            tag.putInt("Warmth", warmth);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
            warmth = tag.getInt("Warmth");
        }
    }
}
