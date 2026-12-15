package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No villager opens the vanilla emerald trading screen: every shop goes through the mod's coin shop. */
@Mixin(Villager.class)
abstract class VanillaTradingMixin {
    @Inject(method = "startTrading", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$noEmeraldTrading(net.minecraft.world.entity.player.Player player, CallbackInfo callback) {
        callback.cancel();
    }
}
