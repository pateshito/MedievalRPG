package rpg.medievalrpg.mount;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.Medievalrpg;

/** What a dragon eats, and how much each thing makes it grow. */
public final class DragonFood {
    /** What is a feast for any of them: data packs may add more. */
    static final TagKey<Item> FEAST = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dragon_feast"));
    /** How long each meal lasts it, and how much it may have in its belly, in ticks. */
    static final int MEAL = 12_000, FULL = 3 * MEAL;
    /** What it has to have grown to be in each stage, in ticks of the best food: five hours to the last one. */
    static final int[] GROWTH = {0, 54_000, 126_000, 228_000, 360_000};

    private DragonFood() {}

    /** From a half, for raw meat, to one: with the first it takes twice as long to grow. What its kind likes and cooked meat are between the two. */
    public static double quality(ItemStack stack) {
        if (stack.is(FEAST)) return 1;
        var food = stack.getFoodProperties(null);
        // What is no food is what only its kind likes.
        return food == null || food.nutrition() >= 5 ? 0.75 : 0.5;
    }
}
