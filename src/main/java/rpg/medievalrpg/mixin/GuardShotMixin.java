package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.npc.NpcGuards;

/** What a guard or one of the family shoots goes past whoever they are defending. */
@Mixin(Projectile.class)
abstract class GuardShotMixin {
    @Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$pastFriends(Entity target, CallbackInfoReturnable<Boolean> callback) {
        if (NpcGuards.spares((Projectile) (Object) this, target)) callback.setReturnValue(false);
    }
}
