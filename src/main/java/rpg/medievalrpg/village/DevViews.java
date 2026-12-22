package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Development aid: places worth a screenshot in the last village built, as arguments for {@code /tp @s}. Only filled
 * with the environment variable MEDIEVALRPG_DEVVILLAGE set; see {@code DevShots}.
 */
public final class DevViews {
    static final boolean ENABLED = System.getenv("MEDIEVALRPG_DEVVILLAGE") != null;
    public static final List<String> VIEWS = new CopyOnWriteArrayList<>();
    public static volatile boolean ready;
    /** Set once the capital is up: villages of the world may be built, and add their views, before it is. */
    public static volatile boolean capital;
    public static volatile BlockPos capitalAt;

    private DevViews() {}

    public static void reset() {
        ready = false;
        VIEWS.clear();
    }

    /** A camera with its eyes at {@code from} looking at {@code to}. */
    static void look(BlockPos from, BlockPos to) {
        if (!ENABLED) return;
        double dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        double yaw = Mth.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx)) - 90);
        double pitch = -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        VIEWS.add(String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f %.1f %.1f", from.getX() + 0.5, from.getY() - 1.6,
                from.getZ() + 0.5, yaw, pitch));
    }

    /** The one of {@code options} with the longest clear view towards {@code to}. */
    static void best(net.minecraft.server.level.ServerLevel level, List<BlockPos> options, BlockPos to) {
        BlockPos best = null;
        double most = -1;
        for (var from : options) {
            double length = Math.sqrt(from.distSqr(to)), blocked = 0;
            for (double t = 0; t < length; t += 1) {
                double k = t / length;
                var at = BlockPos.containing(from.getX() + 0.5 + (to.getX() - from.getX()) * k, from.getY() + 0.5 + (to.getY() - from.getY()) * k,
                        from.getZ() + 0.5 + (to.getZ() - from.getZ()) * k);
                if (!level.getBlockState(at).isAir()) blocked += t < 4 ? 40 : t < length * 0.75 ? 6 : 0;
            }
            for (var near : BlockPos.betweenClosed(from.offset(-1, -1, -1), from.offset(1, 1, 1))) {
                if (!level.getBlockState(near).isAir()) blocked += 5;
            }
            double score = 1000 + Math.min(length, 45) - blocked;
            if (score > most) {
                most = score;
                best = from;
            }
        }
        if (best != null) look(best, to);
    }

    static void around(net.minecraft.server.level.ServerLevel level, BlockPos to, int distance, int up) {
        var options = new java.util.ArrayList<BlockPos>();
        for (int k = 0; k < 16; k++) {
            for (int far = 0; far < 3; far++) options.add(to.offset((int) (Math.cos(k * Math.PI / 8) * (distance - far)), up - far, (int) (Math.sin(k * Math.PI / 8) * (distance - far))));
        }
        best(level, options, to);
    }

    /** The front of a house, a little from the side. */
    static void front(net.minecraft.server.level.ServerLevel level, ProceduralRooms.Room room) {
        var options = new java.util.ArrayList<BlockPos>();
        for (int side = -8; side <= 8; side += 2) {
            for (int far = 8; far <= 13; far++) {
                for (int up = 3; up <= 8; up += 2) options.add(room.door().relative(room.front(), far).relative(room.front().getClockWise(), side).above(up));
            }
        }
        best(level, options, room.door().above(3));
    }

    /** Views of a village on the surface: from the air on two sides, from the plaza and of a few houses. */
    static void surface(net.minecraft.server.level.ServerLevel level, ProceduralSettlement.Layout layout) {
        if (!ENABLED) return;
        var c = layout.center();
        look(c.offset(-45, 38, -45), c);
        look(c.offset(30, 14, 26), c);
        look(c.offset(0, 3, 0), c.offset(20, 3, 6));
        layout.buildings().stream().limit(12).filter(b -> layout.buildings().indexOf(b) % 3 == 0).forEach(b -> {
            front(level, b.room());
        });
        inside(layout);
    }

    static void inside(ProceduralSettlement.Layout layout) {
        layout.buildings().stream().limit(2).forEach(b -> {
            var back = b.room().front().getOpposite();
            look(b.room().door().relative(back).above(2), b.room().door().relative(back, 5).above(1));
        });
    }
}
