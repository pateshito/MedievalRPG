package rpg.medievalrpg.mixin;

import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import rpg.medievalrpg.client.model.ArmorLooks;

/** The weapon in the hands of a player, in both views, with the look chosen in the wardrobe. */
@Mixin(ItemInHandRenderer.class)
abstract class WeaponLookMixin {
    @ModifyVariable(method = "renderItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack medievalrpg$look(ItemStack stack, LivingEntity holder) {
        return ArmorLooks.held(holder, stack);
    }
}
