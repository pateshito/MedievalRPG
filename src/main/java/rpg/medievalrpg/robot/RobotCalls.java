package rpg.medievalrpg.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Brings a robot to whoever whistles for it, wherever it is: its place is loaded for a moment, and it arrives in a cloud
 * of steam as soon as it is found there. A wreck cannot come: somebody has to go and mend it.
 */
public final class RobotCalls {
    private static final TicketType<Unit> TICKET = TicketType.create("medievalrpg_robot", (a, b) -> 0, 200);
    private static final int PATIENCE = 160;
    private static final Map<UUID, Integer> WAITING = new HashMap<>();

    private RobotCalls() {}

    /** Whether the robot of {@code player} is on its way; if not, it tells why. */
    public static boolean call(ServerPlayer player) {
        var ledger = RobotLedger.get(player.server);
        var entry = ledger.of(player.getUUID()).orElse(null);
        if (entry == null || entry.wreck()) {
            player.displayClientMessage(ledger.whereabouts(player), true);
            return false;
        }
        if (player.getVehicle() instanceof SteamRobot || spot(player) == null) return false;
        var level = player.server.getLevel(entry.dimension());
        if (level == null) return false;
        if (level.getEntity(entry.robot()) instanceof SteamRobot robot) return bring(robot, player);
        level.getChunkSource().addRegionTicket(TICKET, new ChunkPos(entry.pos()), 2, Unit.INSTANCE);
        WAITING.put(player.getUUID(), PATIENCE);
        return true;
    }

    static void onServerTick(ServerTickEvent.Post event) {
        if (WAITING.isEmpty()) return;
        var server = event.getServer();
        WAITING.entrySet().removeIf(waiting -> {
            var player = server.getPlayerList().getPlayer(waiting.getKey());
            var entry = RobotLedger.get(server).of(waiting.getKey()).orElse(null);
            var level = entry == null ? null : server.getLevel(entry.dimension());
            if (player == null || level == null) return true;
            if (level.getEntity(entry.robot()) instanceof SteamRobot robot) {
                bring(robot, player);
                return true;
            }
            waiting.setValue(waiting.getValue() - 1);
            if (waiting.getValue() > 0) return false;
            player.displayClientMessage(Component.translatable("robot.medievalrpg.does_not_come"), true);
            return true;
        });
    }

    static void onStopped(ServerStoppedEvent event) {
        WAITING.clear();
    }

    private static boolean bring(SteamRobot robot, ServerPlayer player) {
        var spot = spot(player);
        if (spot == null || robot.wrecked() || robot.isVehicle()) return false;
        var level = player.serverLevel();
        robot.resetFallDistance();
        robot.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), player.getYRot(), 0);
        level.sendParticles(ParticleTypes.CLOUD, spot.getX() + 0.5, spot.getY() + 1, spot.getZ() + 0.5, 40, 0.7, 0.8, 0.7, 0.05);
        level.playSound(null, spot, SoundEvents.IRON_GOLEM_STEP, SoundSource.PLAYERS, 1.2F, 0.7F);
        return true;
    }

    /** The nearest ground beside the player where the machine fits, or null. */
    private static BlockPos spot(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var size = Robots.ROBOT.get().getDimensions();
        return BlockPos.betweenClosedStream(player.blockPosition().offset(-4, -2, -4), player.blockPosition().offset(4, 2, 4))
                .filter(pos -> pos.distSqr(player.blockPosition()) >= 4)
                .filter(pos -> level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                        && level.getFluidState(pos).isEmpty()
                        && level.noCollision(size.makeBoundingBox(pos.getBottomCenter()).deflate(1.0E-6)))
                .map(BlockPos::immutable).min(Comparator.comparingDouble(pos -> pos.distSqr(player.blockPosition()))).orElse(null);
    }
}
