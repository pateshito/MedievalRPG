package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.npc.MedievalVillagers;

@Mixin(Villager.class)
abstract class VillagerBreedingMixin {
    @Inject(method = "canBreed", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$useManagedBirths(CallbackInfoReturnable<Boolean> callback) {
        if (MedievalVillagers.isSettlementResident((Villager) (Object) this) || rpg.medievalrpg.npc.Kinfolk.is((Villager) (Object) this)) {
            callback.setReturnValue(false);
        }
    }
}
