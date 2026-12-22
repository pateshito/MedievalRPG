package rpg.medievalrpg.mixin;

import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.village.NaturalVillages;

/** A world does not count sets of villages among its structures. */
@Mixin(ChunkGeneratorStructureState.class)
abstract class VillageSetsMixin {
    @Inject(method = "hasBiomesForStructureSet", at = @At("HEAD"), cancellable = true)
    private static void medievalrpg$noVillageSets(StructureSet set, BiomeSource biomes, CallbackInfoReturnable<Boolean> callback) {
        if (NaturalVillages.only(set)) callback.setReturnValue(false);
    }
}
