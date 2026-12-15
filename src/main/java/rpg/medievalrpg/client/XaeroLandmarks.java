package rpg.medievalrpg.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.MapPackets;
import rpg.medievalrpg.registry.ModAttachments;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.common.minimap.waypoints.WaypointVisibilityType;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.world.container.MinimapWorldContainer;

import java.util.Map;

/**
 * Puts the starter village's buildings on Xaero's World Map as third-party waypoints of the overworld.
 * They use the "world map only" visibility, so Xaero never draws them on screen or on the minimap.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class XaeroLandmarks {
    static final ResourceLocation ORIGIN = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "village");
    // Xaero colour indices follow the chat colours: 4 dark red, 6 gold, 7 grey, 9 blue, 10 green, 14 yellow, 15 white.
    private static final Map<String, Integer> COLORS = Map.of("plaza", 15, "town_hall", 14, "market", 10, "smithy", 6,
            "inn", 6, "barracks", 4, "farm", 10, "guild", 9, "storehouse", 6, "home", 7);
    private static MapPackets.Landmarks appliedPacket;
    private static MinimapWorldContainer appliedContainer;
    private static boolean broken;

    private XaeroLandmarks() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (broken || game.player == null || game.level == null || game.level.dimension() != Level.OVERWORLD) {
            return;
        }
        try {
            var session = BuiltInHudModules.MINIMAP.getCurrentSession();
            var world = session == null ? null : session.getWorldManager().getCurrentWorld();
            var container = world == null ? null : world.getContainer();
            var packet = game.player.getData(ModAttachments.CLIENT_LANDMARKS).orElse(null);
            if (container == null || packet == appliedPacket && container == appliedContainer) {
                return;
            }
            var waypoints = container.getThirdPartyWaypointManager().get(ORIGIN);
            waypoints.clear();
            if (packet != null) {
                int index = 0;
                for (var landmark : packet.landmarks()) {
                    var pos = landmark.pos();
                    var waypoint = new Waypoint(pos.getX(), pos.getY(), pos.getZ(),
                            I18n.get("map.medievalrpg.landmark." + landmark.role()),
                            I18n.get("map.medievalrpg.symbol." + landmark.role()),
                            COLORS.getOrDefault(landmark.role(), 6));
                    waypoint.setVisibility(WaypointVisibilityType.WORLD_MAP_LOCAL);
                    waypoints.add("landmark_" + index++, waypoint);
                }
            }
            appliedPacket = packet;
            appliedContainer = container;
        } catch (LinkageError | RuntimeException error) {
            // An incompatible Xaero version must not crash the game: the map markers are simply turned off.
            broken = true;
            LogUtils.getLogger().error("Could not add village markers to Xaero's map; markers are disabled", error);
        }
    }
}
