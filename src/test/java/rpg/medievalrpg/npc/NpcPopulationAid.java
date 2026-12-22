package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Finds residents for the development aids. */
public final class NpcPopulationAid {
    private NpcPopulationAid() {}

    /** The guild master of {@code village}; null without one. */
    public static java.util.UUID guildMasterId(ServerLevel level, BlockPos village) {
        for (var resident : NpcPopulation.get(level).residents.values()) {
            if (resident.alive && NpcGuilds.MASTER_ROLE.equals(resident.role) && village.equals(resident.village)) return resident.id;
        }
        return null;
    }

    /** Where it is, or works if not loaded; null without one. */
    public static BlockPos guildMaster(ServerLevel level, BlockPos village) {
        var id = guildMasterId(level, village);
        if (id == null) return null;
        var entity = level.getEntity(id);
        return entity != null ? entity.blockPosition() : NpcPopulation.get(level).residents.get(id).work;
    }
}
