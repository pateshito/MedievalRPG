package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.networking.PartyPackets;

/** The others of the party at the right of the screen, each with their health and how far they are, and the key of the party. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class PartyClient {
    static final KeyMapping OPEN = new KeyMapping("key.medievalrpg.party", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "key.categories.medievalrpg");
    private static final int WIDTH = 78, ROW = 21;

    private PartyClient() {}

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
    }

    @SubscribeEvent
    public static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "party"), (graphics, delta) -> hud(graphics));
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        while (OPEN.consumeClick()) if (game.player != null && game.screen == null) game.setScreen(new PartyScreen());
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        PartyPackets.show(PartyPackets.State.NONE);
    }

    private static void hud(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.options.hideGui || game.screen != null) return;
        var others = PartyPackets.shown().members().stream().filter(member -> !member.id().equals(game.player.getUUID())).toList();
        float scale = HudSettings.scale();
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(graphics.guiWidth() - WIDTH * scale - 4, graphics.guiHeight() / 2F - others.size() * ROW * scale / 2 + 14, 0);
        pose.scale(scale, scale, 1);
        for (int i = 0; i < others.size(); i++) row(graphics, others.get(i), 0, i * ROW, WIDTH, true);
        pose.popPose();
    }

    /** Name, health and distance; in light letters over the world, or in ink on parchment. */
    static void row(GuiGraphics graphics, PartyPackets.Member member, int x, int y, int width, boolean light) {
        var font = Minecraft.getInstance().font;
        boolean away = member.distance() == PartyPackets.AWAY;
        var where = away ? Component.translatable("party.medievalrpg.away") : member.distance() == PartyPackets.ELSEWHERE ? Component.translatable("party.medievalrpg.elsewhere")
                : member.distance() > 8 ? Component.translatable("party.medievalrpg.metres", member.distance()) : Component.empty();
        int name = light ? away ? 0xFFA0A0A0 : MedievalGui.CREAM : away ? MedievalGui.INK_SOFT : MedievalGui.INK, soft = light ? 0xFFC8B890 : MedievalGui.INK_SOFT;
        int left = font.width(where);
        if (light) graphics.fill(x, y, x + width, y + ROW - 2, 0x70140E08);
        graphics.drawString(font, font.plainSubstrByWidth(member.name(), width - left - 8), x + 3, y + 2, name, light);
        graphics.drawString(font, where, x + width - left - 3, y + 2, soft, light);
        graphics.fill(x + 3, y + 12, x + width - 3, y + 17, 0xFF1E140E);
        if (away || member.most() == 0) return;
        double share = Math.clamp(member.health() / (double) member.most(), 0, 1);
        graphics.fill(x + 4, y + 13, x + 4 + (int) Math.ceil((width - 8) * share), y + 16, share > 0.5 ? 0xFF6BBE4A : share > 0.25 ? 0xFFE0A030 : 0xFFD0362A);
    }
}
