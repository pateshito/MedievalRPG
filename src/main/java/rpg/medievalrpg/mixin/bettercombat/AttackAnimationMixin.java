package rpg.medievalrpg.mixin.bettercombat;

import net.bettercombat.logic.AnimatedHand;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.client.NpcClient;

/**
 * Better Combat animates the game's own figure. With a weapon, a character with the body of a race gives the same blow (see
 * {@link rpg.medievalrpg.client.model.Borrowed}); with bare hands, those of the race, at the same time.
 */
@Mixin(value = AbstractClientPlayer.class, priority = 1500)
abstract class AttackAnimationMixin {
    @Dynamic("Added by Better Combat")
    @Inject(method = "playAttackAnimation(Ljava/lang/String;Lnet/bettercombat/logic/AnimatedHand;FF)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void medievalrpg$raceBlows(String name, AnimatedHand hand, float length, float upswing, CallbackInfo info) {
        if (NpcClient.strike((AbstractClientPlayer) (Object) this, name, hand.isOffHand(), length, length * upswing)) info.cancel();
    }
}
