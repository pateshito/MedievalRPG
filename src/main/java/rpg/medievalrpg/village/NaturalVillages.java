package rpg.medievalrpg.village;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/**
 * The only villages of the world are the mod's own. Those of the game and of other mods (Towns and Towers, needed for its
 * buildings, brings a set of its own) are told by their tag and never generate, whatever set or data pack asks for them.
 */
public final class NaturalVillages {
    public static final TagKey<Structure> TAG = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath("medievalrpg", "natural_village"));

    private NaturalVillages() {
    }

    public static boolean is(Holder<Structure> structure) {
        return structure.is(TAG);
    }

    /** Whether {@code set} holds nothing but villages: it is left out of the world, so nobody searches for them either. */
    public static boolean only(StructureSet set) {
        return !set.structures().isEmpty() && set.structures().stream().allMatch(entry -> is(entry.structure()));
    }
}
