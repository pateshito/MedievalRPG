package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.ErrandPackets;

import java.util.HashMap;
import java.util.Map;

/**
 * The errand journal (key J) and the marks over villagers' heads: a gold «!» for an offer, a grey «?» for an errand
 * of the player in progress, a gold «?» when it is ready to hand in and a blue «!» over a guild master with contracts.
 * The shapes differ, not only the colour.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class ErrandClient {
    private static final KeyMapping JOURNAL = new KeyMapping("key.medievalrpg.errands",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.medievalrpg");
    private static final int GOLD = 0xFFFFC23A;
    private static final int GREY = 0xFFB8B8B8;
    private static final int BLUE = 0xFF5AA9FF;
    /** Where the player's own errands lead, for the journal and for {@link XaeroErrandTargets}. */
    static volatile ErrandPackets.Targets targets = new ErrandPackets.Targets(java.util.List.of());
    /** Entity id → mark kind, as last sent by the server. */
    private static Map<Integer, Integer> marks = Map.of();

    private ErrandClient() {}

    /** How far and which way an errand of the player leads, or null when it leads nowhere known; no map is needed for it. */
    static net.minecraft.network.chat.Component way(java.util.UUID errand) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.level().dimension() != net.minecraft.world.level.Level.OVERWORLD) return null;
        for (var target : targets.targets()) {
            if (!target.errand().equals(errand)) continue;
            double dx = target.pos().getX() + 0.5 - player.getX(), dz = target.pos().getZ() + 0.5 - player.getZ();
            return net.minecraft.network.chat.Component.translatable("quest.medievalrpg.visit_short", (int) Math.round(Math.sqrt(dx * dx + dz * dz)), SkillText.bearing(dx, dz));
        }
        return null;
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        ErrandPackets.setJournalHandler(journal -> {
            var game = Minecraft.getInstance();
            if (game.screen instanceof ErrandScreen screen) {
                screen.update(journal);
            } else if (game.player != null && game.screen == null) {
                game.setScreen(new ErrandScreen(journal));
            }
        });
        ErrandPackets.setMarksHandler(packet -> {
            var next = new HashMap<Integer, Integer>();
            for (var mark : packet.marks()) next.put(mark.entityId(), mark.kind());
            marks = next;
        });
        ErrandPackets.setTargetsHandler(packet -> targets = packet);
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(JOURNAL);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        while (JOURNAL.consumeClick()) {
            if (game.player != null && game.screen == null) {
                PacketDistributor.sendToServer(ErrandPackets.OpenJournal.INSTANCE);
            }
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        marks = Map.of();
        targets = new ErrandPackets.Targets(java.util.List.of());
    }

    @SubscribeEvent
    public static void renderMark(RenderLivingEvent.Post<?, ?> event) {
        var entity = event.getEntity();
        if (!(entity instanceof AbstractVillager)) return;
        Integer kind = marks.get(entity.getId());
        if (kind == null) return;
        var game = Minecraft.getInstance();
        int distance = HudSettings.markDistance();
        if (game.gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.position()) > (double) distance * distance) return;
        String text = kind == ErrandPackets.MARK_OFFER || kind == ErrandPackets.MARK_GUILD ? "!" : "?";
        int colour = kind == ErrandPackets.MARK_PROGRESS ? GREY : kind == ErrandPackets.MARK_GUILD ? BLUE : GOLD;
        var pose = event.getPoseStack();
        float bob = (float) Math.sin((entity.tickCount + event.getPartialTick()) / 10.0) * 0.05F;
        pose.pushPose();
        pose.translate(0, entity.getBbHeight() + 0.85 + bob, 0);
        pose.mulPose(game.getEntityRenderDispatcher().cameraOrientation());
        float scale = 0.05F * HudSettings.markScale();
        pose.scale(scale, -scale, scale);
        var font = game.font;
        float x = -font.width(text) / 2.0F;
        font.drawInBatch(text, x, 0, colour, true, pose.last().pose(), event.getMultiBufferSource(),
                Font.DisplayMode.NORMAL, 0x40000000, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
