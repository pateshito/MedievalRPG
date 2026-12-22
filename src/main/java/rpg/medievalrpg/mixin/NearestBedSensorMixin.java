package rpg.medievalrpg.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.sensing.NearestBedSensor;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.npc.MedievalVillagers;

/**
 * Children look for the nearest bed, working out paths to several, only to jump on it while they play. Vanilla does it
 * every second all day long; a settlement's children do it during playtime, every five seconds.
 */
@Mixin(NearestBedSensor.class)
abstract class NearestBedSensorMixin {
    @Unique
    private long medievalrpg$next;

    @Inject(method = "doTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;)V", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$onlyAtPlay(ServerLevel level, Mob mob, CallbackInfo callback) {
        if (!(mob instanceof Villager villager) || !villager.isBaby() || !MedievalVillagers.isSettlementResident(villager)) return;
        if (!villager.getBrain().isActive(Activity.PLAY) || level.getGameTime() < medievalrpg$next) {
            callback.cancel();
        } else {
            medievalrpg$next = level.getGameTime() + 100;
        }
    }
}
