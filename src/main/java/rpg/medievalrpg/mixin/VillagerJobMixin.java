package rpg.medievalrpg.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.npc.ManagedBrains;
import rpg.medievalrpg.npc.NpcLife;

/** Settlement residents get a brain without vanilla job seeking, and gossip mostly within their family. */
@Mixin(Villager.class)
abstract class VillagerJobMixin {
    @Inject(method = "registerBrainGoals", at = @At("HEAD"))
    private void medievalrpg$beginManagedBrain(Brain<Villager> brain, CallbackInfo callback) {
        ManagedBrains.begin((Villager) (Object) this);
    }

    @Inject(method = "registerBrainGoals", at = @At("RETURN"))
    private void medievalrpg$endManagedBrain(Brain<Villager> brain, CallbackInfo callback) {
        ManagedBrains.end();
    }

    @Inject(method = "gossip", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$gossipWithFamily(ServerLevel level, Villager other, long gameTime, CallbackInfo callback) {
        if (!NpcLife.mayGossip(level, (Villager) (Object) this, other)) {
            callback.cancel();
        }
    }
}
