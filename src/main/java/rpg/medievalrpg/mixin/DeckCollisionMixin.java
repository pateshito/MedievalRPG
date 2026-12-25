package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.sea.Ships;

/** The decks and the hulls of the ships are solid, whichever way they head. */
@Mixin(Entity.class)
abstract class DeckCollisionMixin {
    @Inject(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"), cancellable = true)
    private void medievalrpg$stopAtShips(Vec3 way, CallbackInfoReturnable<Vec3> result) {
        var left = result.getReturnValue();
        var stopped = Ships.collide((Entity) (Object) this, left);
        if (stopped != left) result.setReturnValue(stopped);
    }
}
