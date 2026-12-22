package rpg.medievalrpg.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModelLayers;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.npc.NpcIdentity;

import java.util.HashMap;
import java.util.Map;

/** The race renderers of villagers and players. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class NpcClient {
    private static final Map<String, NpcRenderer> VILLAGERS = new HashMap<>();
    /** The same renderers by the race of an identity: the game asks for them several times per villager and frame. */
    private static final Map<ResourceLocation, NpcRenderer> WOMEN = new HashMap<>(), MEN = new HashMap<>();
    private static final Map<String, RacePlayerRenderer> PLAYERS = new HashMap<>();

    private static final boolean SHADERS = ModList.get().isLoaded("iris") || ModList.get().isLoaded("oculus");

    private NpcClient() {}

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        RaceModels.registerLayers(event);
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        VILLAGERS.clear();
        WOMEN.clear();
        MEN.clear();
        PLAYERS.clear();
        RaceTextures.reload();
        for (var key : RaceModelLayers.PIVOTS.keySet()) {
            VILLAGERS.put(key, new NpcRenderer(event.getContext(), key));
            PLAYERS.put(key, new RacePlayerRenderer(event.getContext(), key));
        }
    }

    /**
     * Between these two stages the game draws the world's entities, seen from the origin. Shader mods draw them once more
     * from the sun for the shadows, so with one of them nothing is left out.
     */
    @SubscribeEvent
    public static void stage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) RaceModel.fromCamera(!SHADERS);
        else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) RaceModel.fromCamera(false);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        RaceTextures.trimCache();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        RaceLooks.clearClient();
        RaceTextures.clearCache();
    }

    public static NpcRenderer renderer(NpcIdentity identity) {
        return (identity.female() ? WOMEN : MEN).computeIfAbsent(identity.race(),
                race -> VILLAGERS.get(RaceModels.key(race, identity.female())));
    }

    /** The race model of a player, or null for one without a character. */
    public static String modelKey(AbstractClientPlayer player) {
        return RaceLooks.look(player.getId()).map(look -> RaceModels.key(look.race(), look.appearance().female())).orElse(null);
    }

    private static RacePlayerRenderer playerRenderer(AbstractClientPlayer player) {
        String key = modelKey(player);
        return key == null ? null : PLAYERS.get(key);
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

    /** Players with a character are drawn with their race's model and the look they chose. */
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
