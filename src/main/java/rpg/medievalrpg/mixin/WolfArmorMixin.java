package rpg.medievalrpg.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.animal.Wolf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.item.Unusable;

/** Wolf armour takes the whole blow while it has uses left; an unusable one takes none. */
@Mixin(Wolf.class)
abstract class WolfArmorMixin {
    @Inject(method = "canArmorAbsorb", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$worn(DamageSource source, CallbackInfoReturnable<Boolean> callback) {
        if (Unusable.is(((Wolf) (Object) this).getBodyArmorItem())) callback.setReturnValue(false);
    }
}
