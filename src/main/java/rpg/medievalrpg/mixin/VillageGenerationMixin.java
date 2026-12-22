package rpg.medievalrpg.mixin;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.village.NaturalVillages;

/** A village that shares its set with other structures gives its place to them. */
@Mixin(ChunkGenerator.class)
abstract class VillageGenerationMixin {
    @Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$noVillages(StructureSet.StructureSelectionEntry entry, StructureManager structures,
                                        RegistryAccess registries, RandomState random, StructureTemplateManager templates,
                                        long seed, ChunkAccess chunk, ChunkPos pos, SectionPos section,
                                        CallbackInfoReturnable<Boolean> callback) {
        if (NaturalVillages.is(entry.structure())) callback.setReturnValue(false);
    }
}
