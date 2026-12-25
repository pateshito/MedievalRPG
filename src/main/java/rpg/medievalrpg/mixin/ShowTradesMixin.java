package rpg.medievalrpg.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.ShowTradesToPlayer;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nobody sells for emeralds, so nobody holds up what they sell: doing so empties their hand of the weapon or tool in it. */
@Mixin(ShowTradesToPlayer.class)
abstract class ShowTradesMixin {
    @Inject(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/npc/Villager;)Z", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$keepWhatTheyHold(ServerLevel level, Villager villager, CallbackInfoReturnable<Boolean> callback) {
        callback.setReturnValue(false);
    }
}
