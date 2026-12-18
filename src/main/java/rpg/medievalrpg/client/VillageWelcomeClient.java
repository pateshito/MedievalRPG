package rpg.medievalrpg.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.networking.MapPackets;

/**
 * Cartel de pergamino en el tercio superior de la pantalla: «Bienvenido a» y debajo, en grande, el nombre del pueblo.
 * Aparece con un fundido, se queda unos segundos y se desvanece. No empieza a contar mientras haya una pantalla abierta
 * (la de creación de personaje, por ejemplo), para que no se pierda al aparecer.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class VillageWelcomeClient {
    static final long FADE_IN = 700;
    static final long HOLD = 3800;
    static final long FADE_OUT = 1200;
    private static final int PADDING = 14;

    private static String village;
    private static long shownAt = -1;

    private VillageWelcomeClient() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        MapPackets.setWelcomeHandler(VillageWelcomeClient::show);
    }

    @SubscribeEvent
    public static void registerHud(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.TITLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "village_welcome"),
                (graphics, delta) -> render(graphics));
    }

    static void show(String name) {
        if (!HudSettings.villageWelcome()) return;
        village = name;
        shownAt = -1;
    }

    /** Opacidad entre 0 y 1 a los {@code elapsed} milisegundos de empezar; negativa cuando ya terminó. */
    static float opacity(long elapsed) {
        if (elapsed < FADE_IN) return elapsed / (float) FADE_IN;
        if (elapsed < FADE_IN + HOLD) return 1f;
        long fading = elapsed - FADE_IN - HOLD;
        return fading < FADE_OUT ? 1f - fading / (float) FADE_OUT : -1f;
    }

    private static void render(GuiGraphics graphics) {
        if (village == null) return;
        var game = Minecraft.getInstance();
        long now = Util.getMillis();
        if (shownAt < 0) {
            if (game.screen != null || game.player == null) return;
            shownAt = now;
        }
        float alpha = opacity(now - shownAt);
        if (alpha < 0) {
            village = null;
            return;
        }
        if (alpha < 0.05f) return;

        var font = game.font;
        var greeting = Component.translatable("medievalrpg.village.welcome");
        int screen = graphics.guiWidth();
        int nameWidth = font.width(village);
        float scale = Math.min(2f, Math.max(1f, (screen - 2f * PADDING - 40) / Math.max(1, nameWidth)));
        int width = Math.max(font.width(greeting), Math.round(nameWidth * scale)) + 2 * PADDING;
        int height = PADDING + 9 + 5 + Math.round(9 * scale) + PADDING - 2;
        int x = screen / 2 - width / 2;
        int y = graphics.guiHeight() / 5;

        RenderSystem.enableBlend();
        graphics.setColor(1f, 1f, 1f, alpha);
        MedievalGui.panel(graphics, x, y, width, height);
        graphics.setColor(1f, 1f, 1f, 1f);
        int fade = Math.round(alpha * 255) << 24;
        int greetingY = y + PADDING - 2;
        graphics.drawString(font, greeting, screen / 2 - font.width(greeting) / 2, greetingY,
                (MedievalGui.INK_SOFT & 0xFFFFFF) | fade, false);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(screen / 2f, greetingY + 9 + 5, 0);
        pose.scale(scale, scale, 1f);
        graphics.drawString(font, village, -nameWidth / 2, 0, (MedievalGui.CRIMSON & 0xFFFFFF) | fade, false);
        pose.popPose();
        RenderSystem.disableBlend();
    }
}
