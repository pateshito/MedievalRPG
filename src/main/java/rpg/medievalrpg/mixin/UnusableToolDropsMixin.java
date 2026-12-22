package rpg.medievalrpg.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import rpg.medievalrpg.item.Unusable;

/** Blocks broken with an unusable tool drop what they would to a bare hand. */
@Mixin(Block.class)
abstract class UnusableToolDropsMixin {
    @ModifyVariable(method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
            at = @At("HEAD"), argsOnly = true)
    private static ItemStack medievalrpg$bareHand(ItemStack tool) {
        return Unusable.is(tool) ? ItemStack.EMPTY : tool;
    }
}
