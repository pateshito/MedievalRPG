package rpg.medievalrpg.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import rpg.medievalrpg.Medievalrpg;

@Mixin(ServerPlayerGameMode.class)
abstract class HarvestTrainingMixin {
    @Redirect(method = "destroyBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"))
    private void medievalrpg$trainOnHarvest(net.minecraft.world.level.block.Block block,
                                           net.minecraft.world.level.Level level,
                                           net.minecraft.world.entity.player.Player player,
                                           BlockPos position, BlockState state,
                                           net.minecraft.world.level.block.entity.BlockEntity blockEntity, ItemStack tool) {
        block.playerDestroy(level, player, position, state, blockEntity, tool);
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            if (Medievalrpg.training().onHarvest(serverPlayer, serverLevel, position, state, tool)
                    && Medievalrpg.xpRewards() != null) {
                Medievalrpg.xpRewards().onHarvest(serverPlayer, state, tool);
            }
        }
    }
}
