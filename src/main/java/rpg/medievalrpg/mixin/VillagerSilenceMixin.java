package rpg.medievalrpg.mixin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Los aldeanos y el comerciante ambulante no emiten sus voces vanilla (murmullos, sí/no, comercio, trabajo,
 * celebración, daño y muerte): solo hablan con su propia voz cuando el jugador conversa con ellos. Los pasos y
 * demás sonidos que no son de voz se siguen oyendo.
 */
@Mixin(Entity.class)
abstract class VillagerSilenceMixin {
    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$silenceVillagers(SoundEvent sound, float volume, float pitch, CallbackInfo callback) {
        if ((Object) this instanceof AbstractVillager) {
            String path = sound.getLocation().getPath();
            if (path.startsWith("entity.villager.") || path.startsWith("entity.wandering_trader.")) {
                callback.cancel();
            }
        }
    }
}
