package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;

import java.util.stream.Stream;

/** Plain villagers for tests. New ones are turned away, so these come in as those saved in a world do. */
public final class TestVillagers {
    private TestVillagers() {}

    public static Villager spawn(ServerLevel level, BlockPos pos) {
        var villager = EntityType.VILLAGER.create(level, null, pos, MobSpawnType.COMMAND, false, false);
        if (villager == null) return null;
        villager.setPersistenceRequired();
        add(level, villager);
        return villager;
    }

    static void add(ServerLevel level, Villager villager) {
        level.addLegacyChunkEntities(Stream.of(villager));
    }
}
