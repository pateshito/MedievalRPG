package rpg.medievalrpg.mixin;

import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.client.NpcClient;
import rpg.medievalrpg.npc.MedievalVillagers;

@Mixin(EntityRenderDispatcher.class)
abstract class NpcRendererMixin {
    @Inject(method = "getRenderer", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$renderOnlyTaggedVillagers(Entity entity, CallbackInfoReturnable<EntityRenderer<?>> callback) {
        if (entity instanceof Villager villager) {
            MedievalVillagers.identity(villager).ifPresent(identity -> {
                var renderer = NpcClient.renderer(identity.female());
                if (renderer != null) {
                    callback.setReturnValue(renderer);
                }
            });
        }
    }
}
