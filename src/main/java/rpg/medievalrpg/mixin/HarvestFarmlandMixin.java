package rpg.medievalrpg.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.HarvestFarmland;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.npc.MedievalVillagers;

@Mixin(HarvestFarmland.class)
abstract class HarvestFarmlandMixin {
    @Inject(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/npc/Villager;)Z",
            at = @At("HEAD"), cancellable = true)
    private void medievalrpg$useAssignedFarmland(ServerLevel level, Villager villager, CallbackInfoReturnable<Boolean> callback) {
        if (MedievalVillagers.isSettlementResident(villager) || rpg.medievalrpg.npc.Kinfolk.is(villager)) callback.setReturnValue(false);
    }
}
