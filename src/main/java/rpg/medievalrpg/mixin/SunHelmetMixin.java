package rpg.medievalrpg.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rpg.medievalrpg.item.Unusable;

/** The sun does not destroy the helmet of the undead either, but once unusable it no longer shades them. */
@Mixin({Zombie.class, AbstractSkeleton.class})
abstract class SunHelmetMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack medievalrpg$shade(@org.spongepowered.asm.mixin.injection.Coerce net.minecraft.world.entity.LivingEntity self, EquipmentSlot slot, Operation<ItemStack> original) {
        var helmet = original.call(self, slot);
        return Unusable.is(helmet) ? ItemStack.EMPTY : helmet;
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "setItemSlot(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;)V"))
    private void medievalrpg$keep(@org.spongepowered.asm.mixin.injection.Coerce net.minecraft.world.entity.LivingEntity self, EquipmentSlot slot, ItemStack none, Operation<Void> original) {
        Unusable.mark(self.getItemBySlot(slot), self);
    }
}
