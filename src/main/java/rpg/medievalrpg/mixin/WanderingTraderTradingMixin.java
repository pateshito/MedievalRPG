package rpg.medievalrpg.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The wandering trader never opens the vanilla emerald screen either; the mod's coin shop handles it. */
@Mixin(WanderingTrader.class)
abstract class WanderingTraderTradingMixin {
    @Inject(method = "mobInteract", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$noEmeraldTrading(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        var trader = (WanderingTrader) (Object) this;
        if (!player.getItemInHand(hand).is(Items.VILLAGER_SPAWN_EGG) && trader.isAlive() && !trader.isBaby()) {
            callback.setReturnValue(InteractionResult.sidedSuccess(trader.level().isClientSide));
        }
    }
}
