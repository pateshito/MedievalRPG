package rpg.medievalrpg.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.client.GadgetClient;

/** With a diving helmet, the eyes are used to the water from the first moment. */
@Mixin(LocalPlayer.class)
abstract class DivingVisionMixin {
    @Inject(method = "getWaterVision", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$seeUnderWater(CallbackInfoReturnable<Float> callback) {
        var self = (LocalPlayer) (Object) this;
        if (self.isUnderWater() && GadgetClient.dives(self)) callback.setReturnValue(1F);
    }
}
