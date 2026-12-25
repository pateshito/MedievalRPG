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
import rpg.medievalrpg.networking.SkillPackets;
import rpg.medievalrpg.player.skill.ClassQuests;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.common.minimap.waypoints.WaypointVisibilityType;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.world.container.MinimapWorldContainer;

/**
 * Marks the place a class quest sends the player to with a Xaero "destination" waypoint of the overworld, shown on the
 * minimap, the world map and in the world while the quest is active and the place not reached yet.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class XaeroQuestMarkers {
    static final ResourceLocation ORIGIN = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "quest");
    private static SkillPackets.Snapshot appliedSnapshot;
    private static MinimapWorldContainer appliedContainer;
    private static java.util.Optional<net.minecraft.core.BlockPos> appliedStory = java.util.Optional.empty();
    private static boolean broken;

    private XaeroQuestMarkers() {}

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
            var snapshot = SkillClient.snapshot();
            if (container == null || snapshot == appliedSnapshot && StoryClient.target.equals(appliedStory) && container == appliedContainer) {
                return;
            }
            var waypoints = container.getThirdPartyWaypointManager().get(ORIGIN);
            waypoints.clear();
            if (snapshot != null) {
                int index = 0;
                for (var quest : snapshot.quests()) {
                    if (quest.destination().isEmpty() || quest.progress() >= 1) continue;
                    var pos = quest.destination().get();
                    var waypoint = new Waypoint(pos.getX(), pos.getY(), pos.getZ(),
                            I18n.get(ClassQuests.questKey(quest.skill(), KingScreen.side())), "!", WaypointColor.GOLD, WaypointPurpose.DESTINATION);
                    waypoint.setVisibility(WaypointVisibilityType.LOCAL);
                    waypoints.add("quest_" + index++, waypoint);
                }
            }
            var story = StoryClient.target;
            story.ifPresent(pos -> {
                var waypoint = new Waypoint(pos.getX(), pos.getY(), pos.getZ(), I18n.get("story.medievalrpg.waypoint"), "H", WaypointColor.AQUA, WaypointPurpose.DESTINATION);
                waypoint.setVisibility(WaypointVisibilityType.LOCAL);
                waypoints.add("story", waypoint);
            });
            appliedStory = story;
            appliedSnapshot = snapshot;
            appliedContainer = container;
        } catch (LinkageError | RuntimeException error) {
            broken = true;
            LogUtils.getLogger().error("Could not add quest destinations to Xaero's map; they are disabled", error);
        }
    }
}
