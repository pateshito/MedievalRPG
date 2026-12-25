package rpg.medievalrpg.mixin;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.sea.Ships;

/** Whoever stands still on a deck does not move their legs because the ship sails. */
@Mixin(LivingEntity.class)
abstract class DeckLegsMixin {
    @Shadow
    protected abstract void updateWalkAnimation(float moved);

    @Inject(method = "calculateEntityAnimation", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$standStill(boolean flies, CallbackInfo info) {
        var self = (LivingEntity) (Object) this;
        var carried = Ships.carried(self);
        if (carried == null) return;
        updateWalkAnimation((float) Mth.length(self.getX() - self.xo - carried.x, flies ? self.getY() - self.yo - carried.y : 0, self.getZ() - self.zo - carried.z));
        info.cancel();
    }
}
