package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.skin.NpcSkinCache;

@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class NpcClient {
    private static NpcSkinCache skins;
    private static NpcRenderer classicRenderer;
    private static NpcRenderer slimRenderer;

    private NpcClient() {}

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        if (skins != null) {
            skins.clear();
        }
        skins = new NpcSkinCache(Minecraft.getInstance());
        classicRenderer = new NpcRenderer(event.getContext(), skins, false);
        slimRenderer = new NpcRenderer(event.getContext(), skins, true);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (skins != null) {
            skins.clear();
        }
    }

    public static NpcRenderer renderer(boolean female) {
        return female ? slimRenderer : classicRenderer;
    }
}
