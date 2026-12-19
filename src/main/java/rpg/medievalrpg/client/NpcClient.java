package rpg.medievalrpg.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.model.RaceModelLayers;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.npc.NpcIdentity;

import java.util.HashMap;
import java.util.Map;

/** The race renderers of villagers and players. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class NpcClient {
    private static final Map<String, NpcRenderer> VILLAGERS = new HashMap<>();
    private static final Map<String, RacePlayerRenderer> PLAYERS = new HashMap<>();

    private NpcClient() {}

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        RaceModels.registerLayers(event);
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        VILLAGERS.clear();
        PLAYERS.clear();
        for (var key : RaceModelLayers.PIVOTS.keySet()) {
            VILLAGERS.put(key, new NpcRenderer(event.getContext(), key));
            PLAYERS.put(key, new RacePlayerRenderer(event.getContext(), key));
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        RaceLooks.clearClient();
    }

    public static NpcRenderer renderer(NpcIdentity identity) {
        return VILLAGERS.get(RaceModels.key(identity.race(), identity.female()));
    }

    private static RacePlayerRenderer playerRenderer(AbstractClientPlayer player) {
        var race = RaceLooks.race(player.getId()).orElse(null);
        if (race == null) {
            return null;
        }
        boolean female = player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
        return PLAYERS.get(RaceModels.key(race, female));
    }

    @SubscribeEvent
    public static void renderArm(RenderArmEvent event) {
        var renderer = playerRenderer(event.getPlayer());
        if (renderer != null) {
            event.setCanceled(true);
            renderer.renderHand(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), event.getPlayer(),
                    event.getArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
        }
    }

    /** Players with a character are drawn with their race's model; a slim skin picks the female body. */
    @SubscribeEvent
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) {
            return;
        }
        var renderer = playerRenderer(player);
        if (renderer == null) {
            return;
        }
        event.setCanceled(true);
        renderer.render(player, player.getViewYRot(event.getPartialTick()), event.getPartialTick(), event.getPoseStack(),
                event.getMultiBufferSource(), event.getPackedLight());
    }
}
