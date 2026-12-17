package rpg.medievalrpg.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.ErrandPackets;

/**
 * Map provider for Xaero's Minimap (master spec, section 23.2): the points of the player's own errands become
 * temporary third-party waypoints of the overworld, on the minimap, the world map and in the world. They are rebuilt
 * whenever the server sends a new list (accepted, moved, ready, finished, expired) and cleared at logout. Without the
 * mod, or with an incompatible version, nothing happens: the marks over villagers and the journal keep working.
 * Only this class touches Xaero's classes, and only once the mod is known to be loaded.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class XaeroErrandTargets {
    static final ResourceLocation ORIGIN = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "errands");
    private static ErrandPackets.Targets applied;
    private static Object appliedContainer;
    private static boolean broken;

    private XaeroErrandTargets() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (broken || game.player == null || game.level == null || game.level.dimension() != Level.OVERWORLD
                || !ModList.get().isLoaded("xaerominimap")) {
            return;
        }
        try {
            Xaero.apply(ErrandClient.targets);
        } catch (LinkageError | RuntimeException error) {
            broken = true;
            LogUtils.getLogger().error("Could not add errand markers to Xaero's Minimap; they are disabled", error);
        }
    }

    /** Kept apart so that Xaero's classes load only when this runs. */
    private static final class Xaero {
        static void apply(ErrandPackets.Targets targets) {
            var session = xaero.hud.minimap.BuiltInHudModules.MINIMAP.getCurrentSession();
            var world = session == null ? null : session.getWorldManager().getCurrentWorld();
            var container = world == null ? null : world.getContainer();
            if (container == null || targets == applied && container == appliedContainer) return;
            var waypoints = container.getThirdPartyWaypointManager().get(ORIGIN);
            waypoints.clear();
            int index = 0;
            for (var target : targets.targets()) {
                var pos = target.pos();
                String symbol = target.kind() == ErrandPackets.TARGET_GIVER ? "?" : "!";
                // Chat colour indices: 14 yellow for the hand-in, 9 blue for places and people.
                int colour = target.kind() == ErrandPackets.TARGET_GIVER ? 14 : 9;
                var waypoint = new xaero.common.minimap.waypoints.Waypoint(pos.getX(), pos.getY(), pos.getZ(),
                        target.label(), symbol, colour);
                waypoint.setVisibility(xaero.common.minimap.waypoints.WaypointVisibilityType.LOCAL);
                waypoints.add("errand_" + index++, waypoint);
            }
            applied = targets;
            appliedContainer = container;
        }
    }
}
