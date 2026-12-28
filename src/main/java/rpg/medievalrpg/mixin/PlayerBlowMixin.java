package rpg.medievalrpg.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import rpg.medievalrpg.arsenal.Strikes;

/** The strength of a blow is that of when it began, and that is also when the wait for the next one starts: not as it lands. */
@Mixin(Player.class)
abstract class PlayerBlowMixin {
    @WrapMethod(method = "getAttackStrengthScale")
    private float medievalrpg$whole(float ahead, Operation<Float> original) {
        return Strikes.landing((Player) (Object) this) ? 1 : original.call(ahead);
    }

    @WrapMethod(method = "resetAttackStrengthTicker")
    private void medievalrpg$keepCount(Operation<Void> original) {
        if (!Strikes.landing((Player) (Object) this)) original.call();
    }
}
