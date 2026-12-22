package rpg.medievalrpg.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The lights of the gnomes with a lamp in the helmet, which move with them. */
public final class HelmetLamps {
    private static final Map<UUID, GlobalPos> LIGHTS = new HashMap<>();

    private HelmetLamps() {}

    static boolean lights(ServerLevel level, BlockPos pos) {
        return !LIGHTS.isEmpty() && LIGHTS.containsValue(GlobalPos.of(level.dimension(), pos));
    }

    public static void carry(ServerPlayer player, boolean on) {
        var before = LIGHTS.get(player.getUUID());
        if (!on && before == null) return;
        var level = player.serverLevel();
        // The one left in another dimension goes out by itself.
        var old = before != null && before.dimension() == level.dimension() ? before.pos() : null;
        var now = HeadlampLightBlock.carry(level, old, on ? BlockPos.containing(player.getEyePosition()) : null);
        if (now == null) LIGHTS.remove(player.getUUID());
        else if (!now.equals(old)) LIGHTS.put(player.getUUID(), GlobalPos.of(level.dimension(), now));
    }

    public static void clear() {
        LIGHTS.clear();
    }
}
