package rpg.medievalrpg.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.client.GadgetClient;

/** The goggles of a gnome outline the enemies nearby, only for whoever wears them. */
@Mixin(Minecraft.class)
abstract class GogglesMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"), cancellable = true)
    private void medievalrpg$outlineEnemies(Entity entity, CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValueZ() && GadgetClient.spots(entity)) callback.setReturnValue(true);
    }
}
