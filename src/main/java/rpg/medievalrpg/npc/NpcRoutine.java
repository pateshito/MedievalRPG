package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;
import net.minecraft.world.entity.schedule.ScheduleBuilder;

import java.util.List;
import java.util.UUID;

/**
 * The day of an adult resident: neighbours stay in and around their house, and a few of them are out on an errand
 * to a shop at any moment. There is no vanilla work or meeting time, so nobody gathers at the bell.
 */
final class NpcRoutine {
    /** Idle by day, asleep at night: no vanilla WORK or MEET activity. */
    static final Schedule ADULT_SCHEDULE = new ScheduleBuilder(new Schedule())
            .changeActivityAt(10, Activity.IDLE)
            .changeActivityAt(12_000, Activity.REST)
            .build();
    static final List<String> ERRAND_SHOPS = List.of("market", "smithy", "inn");
    static final int ERRAND_LENGTH = 1_500;
    static final int ERRAND_FIRST = 2_000;
    static final int ERRAND_LAST = 11_000;
    /** How far from their house neighbours wander by day. */
    static final int HOME_RADIUS = 12;
    /** Within this distance of home a neighbour is left to potter about; farther away it heads back. */
    static final int HOME_NEAR = 6;
    private static final long DAY = 24_000;

    private NpcRoutine() {}

    /**
     * The shop a neighbour is visiting at this time of day, or null while it is at home. Each day a resident runs at
     * most one errand, at a time and to a shop drawn from its id and the day: three in four curious residents, one in
     * two patient ones and one in four reserved ones.
     */
    static String errand(UUID id, String trait, long day, long dayTime) {
        long seed = mix(id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 17)
                ^ day * 0x9E3779B97F4A7C15L);
        int chance = switch (trait) {
            case "curious" -> 3;
            case "reserved" -> 1;
            default -> 2;
        };
        if (Math.floorMod(seed, 4) >= chance) return null;
        long start = ERRAND_FIRST + Math.floorMod(seed >>> 8, ERRAND_LAST - ERRAND_LENGTH - ERRAND_FIRST);
        if (dayTime < start || dayTime >= start + ERRAND_LENGTH) return null;
        return ERRAND_SHOPS.get((int) Math.floorMod(seed >>> 40, ERRAND_SHOPS.size()));
    }

    static String errand(NpcPopulation.Resident resident, long dayClock) {
        if (!resident.adult() || !resident.role.equals(NpcRoles.NEIGHBOR)) return null;
        return errand(resident.id, resident.identity.trait(), Math.floorDiv(dayClock, DAY), Math.floorMod(dayClock, DAY));
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    /** Swaps the vanilla adult schedule, which sets a work and a meeting time, for the resident one. */
    static void applySchedule(ServerLevel level, NpcPopulation.Resident resident, Villager villager) {
        var brain = villager.getBrain();
        if (resident.adult() && brain.getSchedule() == Schedule.VILLAGER_DEFAULT) {
            brain.setSchedule(ADULT_SCHEDULE);
            brain.updateActivityFromSchedule(level.getDayTime(), level.getGameTime());
        }
    }

    static boolean nearHome(NpcPopulation.Resident resident, BlockPos pos, int radius) {
        return Math.abs(pos.getX() - resident.home.getX()) <= radius && Math.abs(pos.getZ() - resident.home.getZ()) <= radius;
    }

    /**
     * Keeps a neighbour within {@link #HOME_RADIUS} of its house while it has no errand: walks that lead farther are
     * cancelled and a neighbour found outside walks home.
     */
    static boolean keepNearHome(NpcPopulation.Resident resident, Villager villager, long dayClock) {
        if (!homebound(resident, villager, dayClock)) return false;
        var brain = villager.getBrain();
        boolean changed = false;
        if (strays(resident, villager)) {
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            brain.eraseMemory(MemoryModuleType.PATH);
            changed = true;
        }
        if (!nearHome(resident, villager.blockPosition(), HOME_RADIUS) && brain.getMemory(MemoryModuleType.WALK_TARGET).isEmpty()) {
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(resident.home, 0.5F, 2));
            changed = true;
        }
        return changed;
    }

    /** Whether a neighbour that has to keep near its home means to walk away from it. */
    static boolean strays(NpcPopulation.Resident resident, Villager villager, long dayClock) {
        return homebound(resident, villager, dayClock) && strays(resident, villager);
    }

    private static boolean strays(NpcPopulation.Resident resident, Villager villager) {
        var walk = villager.getBrain().getMemory(MemoryModuleType.WALK_TARGET);
        return walk.isPresent() && !nearHome(resident, walk.get().getTarget().currentBlockPosition(), HOME_RADIUS);
    }

    private static boolean homebound(NpcPopulation.Resident resident, Villager villager, long dayClock) {
        if (!resident.adult() || !resident.role.equals(NpcRoles.NEIGHBOR) || resident.home == null
                || villager.isPassenger() || villager.isLeashed() || villager.isSleeping()
                || errand(resident, dayClock) != null || NpcDaily.feast(dayClock)
                || villager.level() instanceof ServerLevel level && Festival.on(level, resident.village)) {
            return false;
        }
        var brain = villager.getBrain();
        return !brain.isActive(Activity.PANIC) && !brain.isActive(Activity.HIDE) && !brain.isActive(Activity.RAID)
                && !brain.isActive(Activity.PRE_RAID);
    }
}
