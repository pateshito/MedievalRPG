package rpg.medievalrpg.family;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.Families;

import java.util.List;

/** The ring to propose with and the hearth that makes any house the home of a family ({@link Families}). */
public final class FamilyItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredBlock<Hearth> HEARTH = BLOCKS.registerBlock("family_hearth", Hearth::new, BlockBehaviour.Properties.ofFullCopy(Blocks.BRICKS).strength(2, 6).lightLevel(state -> 13));
    private static final DeferredItem<BlockItem> HEARTH_ITEM = ITEMS.registerItem("family_hearth", properties -> new BlockItem(HEARTH.get(), properties) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("block.medievalrpg.family_hearth.tooltip").withStyle(ChatFormatting.GRAY));
        }
    });
    private static final DeferredItem<Ring> RING = ITEMS.registerItem("wedding_ring", Ring::new, new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    private FamilyItems() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
    }

    public static List<Item> items() {
        return List.of(HEARTH_ITEM.get(), RING.get());
    }

    public static Block hearth() {
        return HEARTH.get();
    }

    public static Item ring() {
        return RING.get();
    }

    /** Takes a ring from {@code player}; false if they have none. */
    public static boolean takeRing(ServerPlayer player) {
        return player.isCreative() || player.getInventory().clearOrCountMatchingItems(stack -> stack.is(ring()), 1, player.inventoryMenu.getCraftSlots()) > 0;
    }

    /** Offering it to a villager is seen to when they are spoken to; this is for another player. */
    static final class Ring extends Item {
        Ring(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
            if (!(target instanceof Player)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer one && target instanceof ServerPlayer other) Families.answer(one, Families.propose(one, other));
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.medievalrpg.wedding_ring.tooltip").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("item.medievalrpg.wedding_ring.tooltip2").withStyle(ChatFormatting.GRAY));
        }
    }

    static final class Hearth extends HorizontalDirectionalBlock {
        private static final com.mojang.serialization.MapCodec<Hearth> CODEC = simpleCodec(Hearth::new);

        Hearth(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected com.mojang.serialization.MapCodec<Hearth> codec() {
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
        public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
            if (placer instanceof ServerPlayer player) Families.settle(player, pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!state.is(next.getBlock()) && level instanceof ServerLevel server) Families.unsettle(server, pos);
            super.onRemove(state, level, pos, next, moved);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer server) {
                if (Families.opens(server, pos)) Families.open(server, true);
                else server.displayClientMessage(Component.translatable("kin.medievalrpg.not_yours").withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            var front = state.getValue(FACING);
            double x = pos.getX() + 0.5 + front.getStepX() * 0.54, z = pos.getZ() + 0.5 + front.getStepZ() * 0.54, side = random.nextDouble() * 0.5 - 0.25;
            if (front.getAxis() == Direction.Axis.X) z += side;
            else x += side;
            level.addParticle(random.nextInt(4) == 0 ? ParticleTypes.FLAME : ParticleTypes.SMOKE, x, pos.getY() + 0.25 + random.nextDouble() * 0.25, z, 0, 0.005, 0);
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 0, random.nextInt(5) == 0 ? 0.05 : 0.02, 0);
            if (random.nextInt(16) == 0) level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.7F, 0.8F + random.nextFloat() * 0.4F, false);
        }
    }
}
