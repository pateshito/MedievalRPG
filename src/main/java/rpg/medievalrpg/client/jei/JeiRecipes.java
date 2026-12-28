package rpg.medievalrpg.client.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.arsenal.Arsenal;
import rpg.medievalrpg.arsenal.Forging;
import rpg.medievalrpg.client.WeaponTableScreen;

import java.util.Optional;

/** Tells Just Enough Items what the table of the weapons makes. Only that mod looks for this class: without it, nobody loads it. */
@JeiPlugin
public final class JeiRecipes implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "recipes");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new WeaponTableCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(WeaponTableCategory.TYPE, Forging.all());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(WeaponTableCategory.TYPE, Arsenal.TABLE.get());
    }

    /** What the table shows can be looked up with the mouse over it, as what is in a slot. */
    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(WeaponTableScreen.class, new IGuiContainerHandler<>() {
            @Override
            public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(IClickableIngredientFactory factory, WeaponTableScreen screen, double mouseX, double mouseY) {
                var seen = screen.seen(mouseX, mouseY);
                return seen == null || seen.stack().isEmpty() ? Optional.empty() : factory.createBuilder(seen.stack()).buildWithArea(seen.area());
            }
        });
    }
}
