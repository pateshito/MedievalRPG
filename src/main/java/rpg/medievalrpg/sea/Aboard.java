package rpg.medievalrpg.sea;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Whoever leaves the game on a deck comes back to it, wherever the ship is by then. */
final class Aboard {
    private static final String KEY = "medievalrpg_deck";
    /** Ticks the ship is waited for: its chunk may come after whoever plays. */
    private static final int WAITS = 100;

    private Aboard() {}

    static void leave(ServerPlayer player) {
        var ship = Ships.under(player);
        if (player.getVehicle() instanceof Ship) player.stopRiding();
        if (ship == null || ship.known == null || ship.pirate()) return;
        var tag = new CompoundTag();
        var at = ship.toLocal(player.position());
        tag.putUUID("ship", ship.known);
        tag.putDouble("x", at.x);
        tag.putDouble("y", at.y);
        tag.putDouble("z", at.z);
        player.getPersistentData().put(KEY, tag);
    }

    static void enter(ServerPlayer player) {
        if (player.getPersistentData().contains(KEY)) back(player);
    }

    static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 5 == 0 && player.getPersistentData().contains(KEY)) back(player);
    }

    private static void back(ServerPlayer player) {
        var tag = player.getPersistentData().getCompound(KEY);
        var hull = Fleet.get(player.server).find(tag.getUUID("ship"));
        var ship = hull == null ? null : Fleet.live(hull);
        if (ship != null && ship.level() == player.level() && ship.solid()) {
            var to = ship.toWorld(new Vec3(tag.getDouble("x"), tag.getDouble("y") + 0.05, tag.getDouble("z")));
            // Somebody may have sailed far away with it meanwhile: then they stay where they were.
            if (to.distanceToSqr(player.position()) < 200 * 200) player.teleportTo(player.serverLevel(), to.x, to.y, to.z, player.getYRot(), player.getXRot());
            player.resetFallDistance();
        } else if (player.tickCount < WAITS && hull != null && hull.out) return;
        player.getPersistentData().remove(KEY);
    }
}
