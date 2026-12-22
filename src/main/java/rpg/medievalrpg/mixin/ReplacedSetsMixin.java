package rpg.medievalrpg.mixin;

import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.stronghold.StrongholdStructure;

/** Neither the towers of the pillagers nor the mansions are among the structures of a world: strongholds stand for them. */
@Mixin(ChunkGeneratorStructureState.class)
abstract class ReplacedSetsMixin {
    @Inject(method = "hasBiomesForStructureSet", at = @At("HEAD"), cancellable = true)
    private static void medievalrpg$noReplacedSets(StructureSet set, BiomeSource biomes, CallbackInfoReturnable<Boolean> callback) {
        if (StrongholdStructure.replaced(set)) callback.setReturnValue(false);
    }
}
