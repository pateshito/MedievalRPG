package rpg.medievalrpg.mixin;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import rpg.medievalrpg.Medievalrpg;

/**
 * The game takes for experimental any world with structures, biomes or dimensions of a mod, and warns whoever opens it as if
 * it could break. Those of this mod are as steady as the rest of it; what others add still counts as it did.
 */
@Mixin(MappedRegistry.class)
public class SteadyRegistryMixin {
    @ModifyVariable(method = "register(ILnet/minecraft/resources/ResourceKey;Ljava/lang/Object;Lnet/minecraft/core/RegistrationInfo;)Lnet/minecraft/core/Holder$Reference;", at = @At("HEAD"), argsOnly = true)
    private RegistrationInfo medievalrpg$steady(RegistrationInfo info, int id, ResourceKey<?> key) {
        // The villages of the game are also written by this mod, which puts its own in their place.
        boolean ours = key.location().getNamespace().equals(Medievalrpg.MODID) || key == BuiltinStructureSets.VILLAGES;
        return ours && info.lifecycle() != Lifecycle.stable() ? new RegistrationInfo(info.knownPackInfo(), Lifecycle.stable()) : info;
    }
}
