package rpg.medievalrpg.client.jei;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.arsenal.Arsenal;
import rpg.medievalrpg.arsenal.Forging;

import java.util.Arrays;

/** One of the works of the table of the weapons: what it takes, in a row, and what comes out. */
final class WeaponTableCategory extends AbstractRecipeCategory<Forging.Work> {
    static final RecipeType<Forging.Work> TYPE = RecipeType.create(Medievalrpg.MODID, "weapon_table", Forging.Work.class);
    /** The most things one takes. */
    private static final int NEEDS = 6, SLOT = 18, ARROW = NEEDS * SLOT + 4, RESULT = ARROW + 34;

    WeaponTableCategory(IGuiHelper gui) {
        super(TYPE, Arsenal.TABLE.get().getName(), gui.createDrawableItemLike(Arsenal.TABLE.get()), RESULT + 21, 26);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Forging.Work work, IFocusGroup focuses) {
        int first = (NEEDS - work.needs().size()) * SLOT;
        for (int i = 0; i < work.needs().size(); i++) {
            var need = work.needs().get(i);
            builder.addInputSlot(first + i * SLOT + 1, 5).setStandardSlotBackground().addItemStacks(Arrays.stream(need.what().getItems()).map(stack -> stack.copyWithCount(need.count())).toList());
        }
        builder.addOutputSlot(RESULT, 5).setOutputSlotBackground().addItemStack(work.result());
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, Forging.Work work, IFocusGroup focuses) {
        builder.addRecipeArrow(ARROW, 5);
    }

    @Override
    public ResourceLocation getRegistryName(Forging.Work work) {
        return BuiltInRegistries.ITEM.getKey(work.result().getItem()).withPrefix("weapon_table/");
    }
}
