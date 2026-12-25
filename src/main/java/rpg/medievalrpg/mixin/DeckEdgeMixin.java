package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.sea.Ships;

/** Whoever sneaks on a deck has ground under their feet, though the world sees only air there. */
@Mixin(Player.class)
abstract class DeckEdgeMixin {
    @Inject(method = "canFallAtLeast(DDF)Z", at = @At("RETURN"), cancellable = true)
    private void medievalrpg$standOnDeck(double x, double z, float far, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValue() && Ships.holds((Entity) (Object) this, x, z, far)) result.setReturnValue(false);
    }
}
