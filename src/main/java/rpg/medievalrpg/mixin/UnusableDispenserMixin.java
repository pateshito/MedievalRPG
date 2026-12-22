package rpg.medievalrpg.mixin;

import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.item.Unusable;

/** A dispenser keeps its shears or its flint and steel once unusable, but cannot use them. */
@Mixin(DispenserBlock.class)
abstract class UnusableDispenserMixin {
    @Inject(method = "getDispenseMethod", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$hold(Level level, ItemStack stack, CallbackInfoReturnable<DispenseItemBehavior> callback) {
        if (Unusable.is(stack)) callback.setReturnValue(DispenseItemBehavior.NOOP);
    }
}
