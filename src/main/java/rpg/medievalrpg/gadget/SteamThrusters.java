package rpg.medievalrpg.gadget;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.RobotArms;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** The two nozzles at the hips: a rush of steam in one direction, that sweeps away and scalds whoever is in the way. */
public final class SteamThrusters {
    /** Rushes with a piece of coal, and ticks between two. */
    public static final int RUSHES = 3, INTERVAL = 60;
    private static final int LASTS = 8;
    private static final double SPEED = 1.35, LIFT = 0.28, DAMAGE = 3;

    /** A rush under way, until {@code until}, and those already swept away. */
    private record Rush(Vec3 way, int until, Set<Integer> hit) {}

    private static final Map<ServerPlayer, Rush> RUSHES_NOW = new WeakHashMap<>();

    private SteamThrusters() {}

    /** Rushes towards {@code yaw}, where the player was walking, also in the air. */
    public static void rush(ServerPlayer player, float yaw) {
        if (!Float.isFinite(yaw) || player.isPassenger() || player.isFallFlying()) return;
        var item = Gadgets.item(Gadget.STEAM_THRUSTERS);
        if (!Gadgets.works(player, Gadget.STEAM_THRUSTERS)) {
            player.displayClientMessage(Component.translatable("gadget.medievalrpg.no_thrusters"), true);
            return;
        }
        if (player.getCooldowns().isOnCooldown(item)) return;
        if (!Gadgets.burn(player, player.getItemBySlot(EquipmentSlot.LEGS), RUSHES)) {
            player.displayClientMessage(Component.translatable("gadget.medievalrpg.no_coal"), true);
            return;
        }
        player.getCooldowns().addCooldown(item, INTERVAL);
        var way = new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
        player.setDeltaMovement(way.x * SPEED, LIFT, way.z * SPEED);
        player.hurtMarked = true;
        player.resetFallDistance();
        RUSHES_NOW.put(player, new Rush(way, player.tickCount + LASTS, new HashSet<>()));
        var level = player.serverLevel();
        level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.5, player.getZ(), 24, 0.25, 0.15, 0.25, 0.06);
        level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.9F, 0.8F);
        level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.7F, 0.7F);
    }

    static void tick(ServerPlayer player) {
        var rush = RUSHES_NOW.get(player);
        if (rush == null) return;
        if (player.tickCount > rush.until() || !player.isAlive()) {
            RUSHES_NOW.remove(player);
            return;
        }
        player.resetFallDistance();
        var level = player.serverLevel();
        for (int side = -1; side <= 1; side += 2) {
            // Out of each nozzle, behind.
            var at = player.position().add(-rush.way().x * 0.3 - rush.way().z * 0.25 * side, 0.5, -rush.way().z * 0.3 + rush.way().x * 0.25 * side);
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 3, 0.05, 0.05, 0.05, 0.02);
        }
        for (var target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(0.7, 0.2, 0.7), target -> RobotArms.isEnemy(player, target))) {
            if (!rush.hit().add(target.getId())) continue;
            RobotArms.strike(player, player, target, Gnomes.craft(player, DAMAGE), 1);
            target.igniteForSeconds(2);
        }
    }
}
