package rpg.medievalrpg.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.npc.NpcLife;

/** A settlement resident does not work out the path of a walk it is not allowed to take. */
@Mixin(MoveToTargetSink.class)
abstract class MoveToTargetSinkMixin {
    @Inject(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;)Z", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$staysInside(ServerLevel level, Mob mob, CallbackInfoReturnable<Boolean> callback) {
        if (mob instanceof Villager villager && NpcLife.strays(level, villager)) {
            villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            callback.setReturnValue(false);
        }
    }
}
