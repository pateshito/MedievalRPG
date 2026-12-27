package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.accessory.Trinket;
import rpg.medievalrpg.accessory.TrinketPackets;
import rpg.medievalrpg.accessory.Trinkets;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.Gadgets;

import java.util.Set;

/** The accessories that move their wearer or show them something: the second jump, the glide and what is heard through the walls. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class TrinketClient {
    private static final double HEARING = 24, FALL = -0.12, GLIDE = 0.035, FASTEST = 0.6;
    private static Set<Trinket> worn = Set.of();
    private static boolean jumped, airborne, leapt;

    private TrinketClient() {}

    /**
     * Curios opens its slots with the key of the power of each people, and one press would do both. Its own gives way, unless the player already chose another.
     */
    @SubscribeEvent
    static void keys(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn event) {
        var options = Minecraft.getInstance().options;
        for (var key : options.keyMappings) {
            if (!key.getName().equals("key.curios.open.desc") || !key.isDefault() || !key.same(TongueClient.KEY)) continue;
            key.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(org.lwjgl.glfw.GLFW.GLFW_KEY_I));
            net.minecraft.client.KeyMapping.resetMapping();
            options.save();
        }
    }

    /** Whether the local player, crouching with the charm on, makes out {@code entity}. */
    static boolean hears(Entity entity) {
        var player = Minecraft.getInstance().player;
        return player != null && player.isShiftKeyDown() && worn.contains(Trinket.ECHO_CHARM) && entity instanceof LivingEntity && entity != player
                && entity.isAlive() && entity.distanceToSqr(player) < HEARING * HEARING;
    }

    /** Whether {@code player} hangs from the cape right now, whoever it is. */
    static boolean glides(Player player, Set<Trinket> worn) {
        return worn.contains(Trinket.GLIDING_CAPE) && free(player) && player.getY() - player.yo < -0.02 && player.getY() - player.yo > -0.3;
    }

    private static boolean free(Player player) {
        return !player.onGround() && !player.isInWater() && !player.isInLava() && !player.isPassenger() && !player.getAbilities().flying && !player.isFallFlying()
                && !player.onClimbable() && !player.isSpectator();
    }

    @SubscribeEvent
    static void move(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || player != Minecraft.getInstance().player) return;
        worn = Trinkets.worn(player);
        boolean jump = player.input.jumping, air = free(player), pressed = jump && !jumped && airborne;
        jumped = jump;
        airborne = air;
        if (!air) {
            leapt = false;
            return;
        }
        // Whoever has a jetpack uses it with the same key.
        if (worn.isEmpty() || Gadgets.wears(player, Gadget.JETPACK)) return;
        var motion = player.getDeltaMovement();
        if (pressed && !leapt && worn.contains(Trinket.CLOUD_FEATHER)) {
            leapt = true;
            player.setDeltaMovement(motion.x * 1.1, 0.5 + player.getJumpBoostPower(), motion.z * 1.1);
            PacketDistributor.sendToServer(new TrinketPackets.Leap());
            return;
        }
        if (!jump || motion.y > FALL || !worn.contains(Trinket.GLIDING_CAPE)) return;
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double x = motion.x - Mth.sin(yaw) * GLIDE, z = motion.z + Mth.cos(yaw) * GLIDE, fast = Math.sqrt(x * x + z * z);
        double held = fast > FASTEST ? FASTEST / fast : 1;
        // Not all at once: a long fall takes a while to stop.
        player.setDeltaMovement(x * held, Math.min(FALL, motion.y + 0.2), z * held);
    }
}
