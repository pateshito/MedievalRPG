package rpg.medievalrpg.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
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
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import rpg.medievalrpg.client.model.ArmorLooks;
import rpg.medievalrpg.client.model.MixedModels;
import rpg.medievalrpg.family.Genes;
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
    /** For those with parts of several races: a renderer for every way of putting a body together seen of late. */
    private static final Map<String, NpcRenderer> MIXED = new java.util.LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, NpcRenderer> eldest) {
            return size() > 48;
        }
    };
    /** The renderer of each genes already looked at: asked for several times per frame. */
    private static final Map<Genes, NpcRenderer> BODIES = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static EntityRendererProvider.Context context;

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
        MIXED.clear();
        BODIES.clear();
        context = event.getContext();
        RaceTextures.reload();
        ArmorLooks.reload();
        for (var key : RaceModelLayers.PIVOTS.keySet()) {
            VILLAGERS.put(key, new NpcRenderer(event.getContext(), key));
            PLAYERS.put(key, new RacePlayerRenderer(event.getContext(), key));
        }
        // Who keeps their skin wears the same things over it.
        for (var skin : event.getSkins()) {
            if (!(event.getSkin(skin) instanceof PlayerRenderer renderer)) continue;
            renderer.addLayer(new ArmorDetailLayer<>(renderer, event.getContext().bakeLayer(ArmorDetailLayer.LAYER), RacePlayerRenderer::hides));
            renderer.addLayer(new GadgetLayer<>(renderer, event.getContext().bakeLayer(GadgetLayer.LAYER), RacePlayerRenderer::hides, player -> 0));
            renderer.addLayer(new TrinketLayer<>(renderer, skin == net.minecraft.client.resources.PlayerSkin.Model.SLIM, player -> 0));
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
        ArmorLooks.trimCache();
    }

    @SubscribeEvent
    public static void login(ClientPlayerNetworkEvent.LoggingIn event) {
        HudSettings.tellServer();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        RaceLooks.clearClient();
        RaceTextures.clearCache();
        ArmorLooks.clearCache();
    }

    public static NpcRenderer renderer(NpcIdentity identity) {
        var genes = identity.genes().orElse(null);
        if (genes != null && genes.mixed() && context != null) {
            return BODIES.computeIfAbsent(genes, one -> {
                var mix = MixedModels.of(one, identity.female(), false);
                return MIXED.computeIfAbsent(mix.model(), key -> new NpcRenderer(context, mix));
            });
        }
        return (identity.female() ? WOMEN : MEN).computeIfAbsent(identity.race(),
                race -> VILLAGERS.get(RaceModels.key(race, identity.female())));
    }

    /** The race model of a player, or null for one without a character or who prefers their own skin. */
    public static String modelKey(AbstractClientPlayer player) {
        return RaceLooks.look(player.getId()).filter(look -> !look.ownSkin())
                .map(look -> RaceModels.key(look.race(), look.appearance().female())).orElse(null);
    }

    /** The race whose animations a player has, or null if they move as the game does. */
    public static String motionKey(AbstractClientPlayer player) {
        return RaceLooks.look(player.getId()).filter(rpg.medievalrpg.networking.RaceLooks.PlayerLook::gameMotion).isPresent() ? null : modelKey(player);
    }

    /**
     * A blow of Better Combat, {@code length} ticks long, that lands in {@code ticks}. With bare hands it is given the way of the
     * race, and it answers true for that mod to leave the body alone; with a weapon the body of the race makes its movement.
     */
    public static boolean strike(AbstractClientPlayer player, String name, boolean other, float length, float ticks) {
        if (modelKey(player) == null) return false;
        var hand = other ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
        player.swinging = true;
        player.swingTime = -1;
        player.swingingArm = hand;
        if (motionKey(player) == null) return false;
        boolean bare = player.getItemInHand(hand).isEmpty();
        rpg.medievalrpg.client.model.RaceModel.lands(player, ticks, bare ? null : name, length);
        return bare;
    }

    /** Draws the bare hands of the player before their own eyes. {@code key}: their {@link #motionKey}. */
    public static void renderFists(AbstractClientPlayer player, String key, float partialTick, com.mojang.blaze3d.vertex.PoseStack pose,
                                   net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        rpg.medievalrpg.client.model.FirstPersonFists.see(player, key, partialTick);
        PLAYERS.get(key).renderFists(pose, buffers, light, player);
    }

    /** The arms that hold the weapon while a blow lasts. {@code off}: it is the one of the weaker hand. */
    public static void renderGrip(AbstractClientPlayer player, String key, boolean off, com.mojang.blaze3d.vertex.PoseStack pose,
                                  net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        var arms = rpg.medievalrpg.client.model.FirstPersonCut.arms(off);
        if (arms != null) PLAYERS.get(key).arms(pose, buffers, light, player, arms[0], arms[1], off != (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT));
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
        } else if (net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(event.getPlayer()) instanceof PlayerRenderer own) {
            // The game draws its arm afterwards. What it wears goes where that arm will be.
            var model = own.getModel();
            boolean right = event.getArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
            model.attackTime = model.swimAmount = 0;
            model.crouching = false;
            model.setupAnim(event.getPlayer(), 0, 0, 0, 0, 0);
            (right ? model.rightArm : model.leftArm).xRot = 0;
            TrinketLayer.hand(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), event.getPlayer(), model,
                    event.getPlayer().getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM, right);
        }
    }

    /** Players with a character are drawn with their race's model and the look they chose. */
    @SubscribeEvent
    public static void renderPlayer(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) {
            return;
        }
        var renderer = playerRenderer(player);
        // Who moves as the game does sees the attacks of Better Combat through their own eyes as that mod has them.
        if (renderer == null || rpg.medievalrpg.arsenal.Fighting.betterCombat() && BetterCombatMotion.throughOwnEyes(player)) {
            return;
        }
        event.setCanceled(true);
        var posed = event.getRenderer().getModel();
        renderer.getModel().rightArmPose = posed.rightArmPose;
        renderer.getModel().leftArmPose = posed.leftArmPose;
        renderer.render(player, player.getViewYRot(event.getPartialTick()), event.getPartialTick(), event.getPoseStack(),
                event.getMultiBufferSource(), event.getPackedLight());
    }
}
