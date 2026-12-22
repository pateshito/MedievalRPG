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

    private static final int SEARCH_REST = 200;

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

    /**
     * {@code search}, a vanilla search for a free bed or bell, for a settlement resident: after one that found nothing it
     * rests {@value #SEARCH_REST} ticks. Vanilla tries again every second or two, and in a town where every bed has an
     * owner each try works out paths to several of them. The first search is as prompt as ever.
     */
    public static <E extends LivingEntity> BehaviorControl<E> paced(BehaviorControl<E> search,
                                                                    net.minecraft.world.entity.ai.memory.MemoryModuleType<?> found) {
        return new BehaviorControl<>() {
            private long next;

            @Override
            public net.minecraft.world.entity.ai.behavior.Behavior.Status getStatus() {
                return search.getStatus();
            }

            @Override
            public boolean tryStart(net.minecraft.server.level.ServerLevel level, E entity, long time) {
                if (time < next || !search.tryStart(level, entity, time)) return false;
                if (!entity.getBrain().hasMemoryValue(found)) next = time + SEARCH_REST + level.random.nextInt(40);
                return true;
            }

            @Override
            public void tickOrStop(net.minecraft.server.level.ServerLevel level, E entity, long time) {
                search.tickOrStop(level, entity, time);
            }

            @Override
            public void doStop(net.minecraft.server.level.ServerLevel level, E entity, long time) {
                search.doStop(level, entity, time);
            }

            @Override
            public String debugString() {
                return search.debugString();
            }
        };
    }

    /** A behaviour that never starts, in place of a vanilla job behaviour. */
    public static <E extends LivingEntity> BehaviorControl<E> never() {
        return BehaviorBuilder.triggerIf((E entity) -> false);
    }
}
