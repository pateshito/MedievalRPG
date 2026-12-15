package rpg.medievalrpg.npc;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.npc.Villager;

/**
 * Marks the brain being built for a settlement resident, so the vanilla job behaviours (taking a free job site,
 * becoming its profession and losing the profession without one) are left out of it. Roles are assigned by the mod.
 */
public final class ManagedBrains {
    private static final ThreadLocal<Boolean> BUILDING = ThreadLocal.withInitial(() -> false);

    private ManagedBrains() {}

    public static void begin(Villager villager) {
        BUILDING.set(MedievalVillagers.isSettlementResident(villager));
    }

    public static void end() {
        BUILDING.set(false);
    }

    /** True while the brain of a settlement resident is being assembled. */
    public static boolean building() {
        return BUILDING.get();
    }

    /** A behaviour that never starts, in place of a vanilla job behaviour. */
    public static <E extends LivingEntity> BehaviorControl<E> never() {
        return BehaviorBuilder.triggerIf((E entity) -> false);
    }
}
