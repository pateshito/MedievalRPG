package rpg.medievalrpg.mixin;

import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.behavior.AssignProfessionFromJobSite;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.ResetProfession;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import rpg.medievalrpg.npc.ManagedBrains;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * Leaves the job-site behaviours out of a settlement resident's core package: it never claims a job block, never
 * takes the profession of one and never loses its profession for lacking one. The five-argument {@code AcquirePoi}
 * overload is only used there for job sites; home and meeting point use the four-argument one, whose searches are spaced out
 * when they find nothing.
 */
@Mixin(VillagerGoalPackages.class)
abstract class VillagerGoalPackagesMixin {
    @Redirect(method = "getCorePackage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/behavior/AcquirePoi;create(Ljava/util/function/Predicate;Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;ZLjava/util/Optional;)Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;"))
    private static BehaviorControl<PathfinderMob> medievalrpg$noJobSite(Predicate<Holder<PoiType>> poi,
                                                                       MemoryModuleType<GlobalPos> memory,
                                                                       MemoryModuleType<GlobalPos> claimed,
                                                                       boolean adultOnly, Optional<Byte> event) {
        return ManagedBrains.building() ? ManagedBrains.never() : AcquirePoi.create(poi, memory, claimed, adultOnly, event);
    }

    @Redirect(method = "getCorePackage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/behavior/AcquirePoi;create(Ljava/util/function/Predicate;Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;ZLjava/util/Optional;)Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;"))
    private static BehaviorControl<PathfinderMob> medievalrpg$pacedSearch(Predicate<Holder<PoiType>> poi,
                                                                          MemoryModuleType<GlobalPos> memory,
                                                                          boolean adultOnly, Optional<Byte> event) {
        var search = AcquirePoi.create(poi, memory, adultOnly, event);
        return ManagedBrains.building() ? ManagedBrains.paced(search, memory) : search;
    }

    @Redirect(method = "getCorePackage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/behavior/AssignProfessionFromJobSite;create()Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;"))
    private static BehaviorControl<Villager> medievalrpg$noProfessionFromJobSite() {
        return ManagedBrains.building() ? ManagedBrains.never() : AssignProfessionFromJobSite.create();
    }

    @Redirect(method = "getCorePackage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/behavior/ResetProfession;create()Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;"))
    private static BehaviorControl<Villager> medievalrpg$keepProfession() {
        return ManagedBrains.building() ? ManagedBrains.never() : ResetProfession.create();
    }
}
