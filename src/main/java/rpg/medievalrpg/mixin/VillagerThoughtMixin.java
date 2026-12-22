package rpg.medievalrpg.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import rpg.medievalrpg.npc.NpcLife;

/**
 * A settlement resident with no player near thinks every other tick. It still moves on every one, so from afar it walks
 * as smoothly as ever; it only takes a twentieth of a second longer to choose what to do.
 */
@Mixin(Villager.class)
abstract class VillagerThoughtMixin {
    @Unique
    private boolean medievalrpg$drowsy;

    @WrapWithCondition(method = "customServerAiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/Brain;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"))
    private boolean medievalrpg$everyOtherTick(Brain<?> brain, ServerLevel level, LivingEntity entity) {
        var villager = (Villager) (Object) this;
        int beat = villager.tickCount + villager.getId();
        if (beat % 20 == 0) medievalrpg$drowsy = NpcLife.drowsy(level, villager);
        return !medievalrpg$drowsy || (beat & 1) == 0 || villager.hurtTime > 0;
    }
}
