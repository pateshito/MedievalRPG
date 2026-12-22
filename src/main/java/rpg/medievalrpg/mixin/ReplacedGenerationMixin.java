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
import rpg.medievalrpg.stronghold.StrongholdStructure;

/** What strongholds stand for gives its place to the other structures of its set, when another mod mixes them. */
@Mixin(ChunkGenerator.class)
abstract class ReplacedGenerationMixin {
    @Inject(method = "tryGenerateStructure", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$noReplaced(StructureSet.StructureSelectionEntry entry, StructureManager structures,
                                        RegistryAccess registries, RandomState random, StructureTemplateManager templates,
                                        long seed, ChunkAccess chunk, ChunkPos pos, SectionPos section,
                                        CallbackInfoReturnable<Boolean> callback) {
        if (StrongholdStructure.replaced(entry.structure())) callback.setReturnValue(false);
    }
}
