package rpg.medievalrpg.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rpg.medievalrpg.item.Unusable;

/** The extra damage of a mace falling, and of the weapons of other mods, does not count once unusable. */
@Mixin(Player.class)
abstract class UnusableWeaponMixin {
    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/Item;getAttackDamageBonus(Lnet/minecraft/world/entity/Entity;FLnet/minecraft/world/damagesource/DamageSource;)F"))
    private float medievalrpg$bonus(Item item, Entity target, float damage, DamageSource source, Operation<Float> original) {
        return Unusable.is(((Player) (Object) this).getWeaponItem()) ? 0 : original.call(item, target, damage, source);
    }
}
