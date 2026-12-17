package rpg.medievalrpg.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.player.training.ProfessionPerks;

/**
 * A smith's or tailor's crafting result gets its extra durability as soon as it is assembled, in the crafting table
 * and in the inventory grid alike. The slot is changed in place; the menu sends the new stack on its next broadcast.
 */
@Mixin(CraftingMenu.class)
abstract class CraftingPerkMixin {
    @Inject(method = "slotChangedCraftingGrid", at = @At("TAIL"))
    private static void medievalrpg$improveResult(AbstractContainerMenu menu, Level level, Player player,
                                                  CraftingContainer grid, ResultContainer result,
                                                  RecipeHolder<CraftingRecipe> recipe, CallbackInfo info) {
        if (!level.isClientSide) {
            ProfessionPerks.improveCraftResult(player, result.getItem(0));
        }
    }
}
