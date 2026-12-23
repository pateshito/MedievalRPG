package rpg.medievalrpg.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.npc.MedievalVillagers;

/** The mod's people call no iron golem: their own guards look after them. */
@Mixin(Villager.class)
abstract class VillageGolemMixin {
    @Inject(method = "spawnGolemIfNeeded", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$noGolems(ServerLevel level, long time, int needed, CallbackInfo callback) {
        if (MedievalVillagers.identity((Villager) (Object) this).isPresent()) callback.cancel();
    }
}
