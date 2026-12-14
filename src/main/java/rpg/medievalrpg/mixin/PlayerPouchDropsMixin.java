package rpg.medievalrpg.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.registry.ModAttachments;

@Mixin(Player.class)
abstract class PlayerPouchDropsMixin {
    @Inject(method = "dropEquipment", at = @At("TAIL"))
    private void medievalrpg$dropEquippedPouch(CallbackInfo callback) {
        if ((Object) this instanceof ServerPlayer player
                && !player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            var pouch = player.getData(ModAttachments.EQUIPPED_POUCH);
            if (!pouch.isEmpty()) {
                player.setData(ModAttachments.EQUIPPED_POUCH, ItemStack.EMPTY);
                player.drop(pouch, true, false);
            }
            var back = player.getData(ModAttachments.EQUIPPED_BACK);
            if (!back.isEmpty()) {
                player.setData(ModAttachments.EQUIPPED_BACK, ItemStack.EMPTY);
                player.drop(back, true, false);
            }
        }
    }
}
