package rpg.medievalrpg.sea;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Where there is water enough for a ship. */
public final class Berths {
    public record Berth(Vec3 at, float yaw) {}

    private Berths() {}

    /** The nearest place to {@code from} where a ship like {@code hull} floats free, from {@code least} to {@code far} blocks away. It only looks where the world is loaded. */
    @Nullable
    public static Berth find(ServerLevel level, Hull hull, Vec3 from, double least, double far, float yaw) {
        var ship = SeaThings.SHIP.get().create(level);
        if (ship == null) return null;
        ship.become(hull);
        for (double away = least; away <= far; away += 4) {
            int turns = Math.max(1, (int) (away * Mth.TWO_PI / 5));
            for (int k = 0; k < turns; k++) {
                double angle = Mth.TWO_PI * k / turns;
                int x = Mth.floor(from.x + Math.cos(angle) * away), z = Mth.floor(from.z + Math.sin(angle) * away);
                if (!level.isLoaded(new BlockPos(x, 0, z))) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                if (Math.abs(top - from.y) > 24 || !level.getFluidState(new BlockPos(x, top, z)).is(FluidTags.WATER)) continue;
                for (int turn = 0; turn < 4; turn++) if (ship.fits(new Vec3(x + 0.5, top + 1, z + 0.5), yaw + turn * 45)) return new Berth(new Vec3(x + 0.5, top + 1, z + 0.5), yaw + turn * 45);
            }
        }
        return null;
    }
}
