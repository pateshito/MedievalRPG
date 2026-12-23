package rpg.medievalrpg.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.npc.VillageLocks;

/** Neither a hopper nor a minecart with one takes anything out of the locked chests of a village. */
@Mixin(HopperBlockEntity.class)
abstract class LockedChestHopperMixin {
    @Inject(method = "suckInItems", at = @At("HEAD"), cancellable = true)
    private static void medievalrpg$leaveLocked(Level level, Hopper hopper, CallbackInfoReturnable<Boolean> callback) {
        var above = BlockPos.containing(hopper.getLevelX(), hopper.getLevelY() + 1, hopper.getLevelZ());
        if (level.getBlockState(above).hasBlockEntity() && VillageLocks.sealed(level, above)) callback.setReturnValue(false);
    }
}
