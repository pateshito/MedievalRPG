package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.sea.Ships;

/** The ladders of the masts can be climbed. */
@Mixin(LivingEntity.class)
abstract class RiggingMixin {
    @Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
    private void medievalrpg$climbMast(CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValue() && Ships.climbs((LivingEntity) (Object) this)) result.setReturnValue(true);
    }
}
