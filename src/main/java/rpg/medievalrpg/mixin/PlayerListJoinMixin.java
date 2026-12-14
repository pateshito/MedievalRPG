package rpg.medievalrpg.mixin;

import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.networking.CharacterOnboarding;

@Mixin(PlayerList.class)
abstract class PlayerListJoinMixin {
    @Inject(method = "placeNewPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;loadGameTypes(Lnet/minecraft/nbt/CompoundTag;)V"))
    private void medievalrpg$applyCharacterBeforeJoin(Connection connection, ServerPlayer player,
                                                      CommonListenerCookie cookie, CallbackInfo callback) {
        CharacterOnboarding.applyBeforeSpawn(connection, player);
    }
}
