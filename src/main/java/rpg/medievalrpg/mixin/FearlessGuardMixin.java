package rpg.medievalrpg.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.VillagerPanicTrigger;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.npc.NpcLaw;

/** A guard who is hurt or sees a monster stands and fights instead of running home like any other villager. */
@Mixin(VillagerPanicTrigger.class)
abstract class FearlessGuardMixin {
    @Inject(method = "start(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/npc/Villager;J)V", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$standFast(ServerLevel level, Villager villager, long time, CallbackInfo callback) {
        if (NpcLaw.guard(villager) || rpg.medievalrpg.npc.Kinfolk.is(villager) && !villager.isBaby()) callback.cancel();
    }
}
