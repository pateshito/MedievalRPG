package rpg.medievalrpg.gadget;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.mixin.FlyingTicksAccess;
import rpg.medievalrpg.registry.ModAttachments;

/**
 * The jetpack in the chestplate of a gnome. The player's client moves the player ({@code JetpackClient}) while it is
 * told that there is something to fly with; fuel and heat are kept here. Too much heat and it stops until it is cold.
 */
public final class Jetpack {
    /** Heat at which it stops: four seconds of flight, at two for each tick. It loses one each tick: eight seconds. */
    public static final int MAX_HEAT = 160;
    private static final int HEATS = 2;
    /** Ticks of flight in a piece of coal. */
    public static final int COAL = 100;

    /** Not saved: whoever comes back finds it cold and with its boiler empty. */
    public static final class State {
        boolean held;
        boolean hot;
        int heat;
        int burning;
        JetpackPackets.State told = JetpackPackets.State.NONE;

        public int heat() {
            return heat;
        }

        public boolean hot() {
            return hot;
        }
    }

    private Jetpack() {}

    /** Whether {@code player} is somewhere a jetpack can push. Known on both sides. */
    public static boolean airborne(Player player) {
        return !player.onGround() && !player.isPassenger() && !player.isInWater() && !player.isInLava() && !player.getAbilities().flying
                && !player.isFallFlying() && !player.onClimbable() && !player.isSpectator() && player.isAlive();
    }

    public static void hold(ServerPlayer player, boolean held) {
        player.getData(ModAttachments.JETPACK).held = held;
    }

    static void tick(ServerPlayer player) {
        var state = player.getData(ModAttachments.JETPACK);
        boolean works = Gadgets.works(player, Gadget.JETPACK);
        boolean flies = works && state.held && !state.hot && airborne(player);
        if (flies && state.burning <= 0) {
            flies = Gadgets.takeCoal(player);
            if (flies) state.burning = COAL;
        }
        if (flies) fly(player, state);
        else if (state.heat > 0 && --state.heat == 0) state.hot = false;
        if (!works && state.heat == 0 && state.told == JetpackPackets.State.NONE) return;
        var now = new JetpackPackets.State(state.heat, state.hot,
                works && !state.hot && (state.burning > 0 || Gadgets.hasCoal(player)));
        if (now.equals(state.told) || now.ready() == state.told.ready() && now.hot() == state.told.hot() && now.heat() != 0 && player.tickCount % 4 != 0) return;
        state.told = now;
        PacketDistributor.sendToPlayer(player, now);
    }

    /** That of an experienced inventor heats up a quarter more slowly. */
    private static boolean cool(ServerPlayer player) {
        return rpg.medievalrpg.robot.Specialty.INVENTION.rank(player) >= 3;
    }

    private static void fly(ServerPlayer player, State state) {
        state.burning--;
        state.heat = Math.min(MAX_HEAT, state.heat + (cool(player) && player.tickCount % 2 == 0 ? HEATS - 1 : HEATS));
        // A fall is only forgotten once it has been stopped.
        if (player.getKnownMovement().y > -0.4) player.resetFallDistance();
        ((FlyingTicksAccess) player.connection).medievalrpg$setAboveGroundTicks(0);
        var level = player.serverLevel();
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        double x = player.getX() + Mth.sin(yaw) * 0.22, y = player.getY() + player.getBbHeight() * 0.35, z = player.getZ() - Mth.cos(yaw) * 0.22;
        level.sendParticles(ParticleTypes.CLOUD, x, y, z, 1, 0.04, 0, 0.04, 0.01);
        level.sendParticles(ParticleTypes.SMALL_FLAME, x, y, z, 1, 0.05, 0, 0.05, 0.01);
        if (player.tickCount % 4 == 0) {
            level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.18F, 0.7F + state.heat / (float) MAX_HEAT);
        }
        if (state.heat < MAX_HEAT) return;
        state.hot = true;
        level.playSound(null, player.blockPosition(), SoundEvents.LAVA_EXTINGUISH, SoundSource.PLAYERS, 0.8F, 1.2F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 0.2, z, 14, 0.12, 0.1, 0.12, 0.02);
        player.displayClientMessage(Component.translatable("gadget.medievalrpg.overheated"), true);
    }
}
