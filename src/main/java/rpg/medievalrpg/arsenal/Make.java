package rpg.medievalrpg.arsenal;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.SimpleTier;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * What a weapon is made of. Silver hurts the undead more and mithril is lighter in the hand ({@link Fighting}); the rest differ in how hard
 * they hit and how long they last. The recipes are written by tools/arsenal_data.py, which reads the names from here.
 */
public enum Make {
    WOOD(Tiers.WOOD),
    STONE(Tiers.STONE),
    COPPER(BlockTags.INCORRECT_FOR_STONE_TOOL, 190, 5, 1, 13, () -> tag("ingots/copper")),
    BRONZE(BlockTags.INCORRECT_FOR_STONE_TOOL, 420, 6, 1.5F, 12, () -> tag("ingots/bronze")),
    IRON(Tiers.IRON),
    SILVER(BlockTags.INCORRECT_FOR_IRON_TOOL, 320, 7, 2, 24, () -> tag("ingots/silver")),
    STEEL(BlockTags.INCORRECT_FOR_IRON_TOOL, 900, 7, 2.5F, 10, () -> tag("ingots/steel")),
    GOLDEN(Tiers.GOLD),
    DIAMOND(Tiers.DIAMOND),
    MITHRIL(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1_350, 10, 3, 20, () -> tag("ingots/mithril")),
    NETHERITE(Tiers.NETHERITE),
    /** Of the weapons with a name ({@link Relic}), which nobody knows how to make any more. A smith mends them with steel. */
    RELIC(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1_800, 9, 3.5F, 18, () -> tag("ingots/steel"));

    /** What mithril adds to the speed of a weapon. */
    static final double LIGHT = 0.2;

    public final Tier tier;

    Make(Tier tier) {
        this.tier = tier;
    }

    Make(TagKey<Block> beyond, int uses, float speed, float damage, int enchanting, Supplier<Ingredient> mending) {
        this(new SimpleTier(beyond, uses, speed, damage, enchanting, mending));
    }

    private static Ingredient tag(String path) {
        return Ingredient.of(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path)));
    }

    public String id() {
        return this == WOOD ? "wooden" : name().toLowerCase(Locale.ROOT);
    }

    /** What {@code stack} is made of, or null if it is no weapon of the mod. */
    @Nullable
    static Make of(ItemStack stack) {
        return stack.getItem() instanceof Made made ? made.make() : null;
    }

    double speed() {
        return this == MITHRIL ? LIGHT : 0;
    }

    /** A thing made of one of these. */
    interface Made {
        Make make();
    }

    /** Whether it is the first to come out of the ground with a name of its own: those that also need a plain sword and axe. */
    public boolean ours() {
        return switch (this) {
            case COPPER, BRONZE, SILVER, STEEL, MITHRIL -> true;
            default -> false;
        };
    }
}
