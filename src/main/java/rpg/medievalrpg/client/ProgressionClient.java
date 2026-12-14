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
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import rpg.medievalrpg.networking.CharacterOnboarding;
import rpg.medievalrpg.networking.RebirthPackets;
import rpg.medievalrpg.networking.FamilySnapshot;
import rpg.medievalrpg.networking.PouchPackets;
import rpg.medievalrpg.networking.TradePackets;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.ProgressionPackets;
import rpg.medievalrpg.registry.ModAttachments;

@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class ProgressionClient {
    private static final String CATEGORY = "key.categories.medievalrpg";
    private static final KeyMapping OPEN = new KeyMapping("key.medievalrpg.progression",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, CATEGORY);
    private static final KeyMapping TOGGLE_HUD = new KeyMapping("key.medievalrpg.hud",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, CATEGORY);
    private static final KeyMapping OPEN_POUCH = new KeyMapping("key.medievalrpg.pouch",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);
    private static boolean hudVisible = true;

    private ProgressionClient() {}

    @SubscribeEvent
    public static void configureCharacterScreen(FMLClientSetupEvent event) {
        PouchPackets.setScreenHandler(snapshot -> {
            var game = Minecraft.getInstance();
            if (game.screen instanceof PouchScreen pouch) {
                pouch.update(snapshot);
            } else if (game.player != null && game.screen == null && snapshot.available()) {
                game.setScreen(new PouchScreen(snapshot));
            }
        });
        TradePackets.setScreenHandler(offer -> {
            var game = Minecraft.getInstance();
            if (game.screen instanceof TradeScreen trade) {
                trade.update(offer);
            } else if (game.player != null && game.screen == null && offer.open()) {
                game.setScreen(new TradeScreen(offer));
            }
        });
        FamilySnapshot.setScreenHandler(snapshot -> Minecraft.getInstance().setScreen(new FamilyScreen(snapshot)));
        RebirthPackets.setPromptHandler(prompt -> Minecraft.getInstance().setScreen(new RebirthScreen(prompt)));
        CharacterOnboarding.setScreenHandler(context -> {
            var game = Minecraft.getInstance();
            if (game.screen instanceof CharacterCreationScreen screen) {
                screen.allowResubmit();
            } else {
                game.setScreen(new CharacterCreationScreen(context));
            }
        });
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
        event.register(TOGGLE_HUD);
        event.register(OPEN_POUCH);
    }

    @SubscribeEvent
    public static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "progression"),
                (graphics, delta) -> renderHud(graphics));
    }

    static ProgressionPackets.Snapshot snapshot(Minecraft game) {
        if (game.player == null) {
            return null;
        }
        return game.player.getData(ModAttachments.CLIENT_PROGRESSION).orElse(null);
    }

    static Component progressText(ProgressionPackets.Snapshot snapshot) {
        var state = snapshot.state();
        if (snapshot.nextLevelXp() == 0) {
            return Component.translatable("progression.medievalrpg.cap", state.level());
        }
        return Component.translatable("progression.medievalrpg.progress", state.level(), state.xp(), snapshot.nextLevelXp());
    }

    private static void renderHud(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        if (!hudVisible || game.screen != null || game.options.hideGui || game.player == null || game.player.isSpectator()) {
            return;
        }
        var snapshot = snapshot(game);
        if (snapshot == null) {
            return;
        }
        var text = progressText(snapshot);
        int width = game.font.width(text) + 16;
        graphics.blitSprite(rpg.medievalrpg.client.gui.MedievalGui.HUD, 4, 4, width, 26);
        graphics.drawString(game.font, text, 12, 9, rpg.medievalrpg.client.gui.MedievalGui.CREAM, true);
        double progress = snapshot.nextLevelXp() == 0 ? 1.0 : (double) snapshot.state().xp() / snapshot.nextLevelXp();
        rpg.medievalrpg.client.gui.MedievalGui.bar(graphics, 10, 20, width - 12, 5, progress);
    }

    @SubscribeEvent
    public static void sharpenedTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        Long until = event.getItemStack().get(rpg.medievalrpg.registry.ModComponents.SHARPENED_UNTIL.get());
        var level = Minecraft.getInstance().level;
        if (until != null && level != null && until > level.getGameTime()) {
            long minutes = (until - level.getGameTime() + 1_199) / 1_200;
            event.getToolTip().add(Component.translatable("item.medievalrpg.sharpened", minutes)
                    .withStyle(net.minecraft.ChatFormatting.AQUA));
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        while (OPEN_POUCH.consumeClick()) {
            if (game.player != null && game.screen == null && game.getConnection() != null) {
                PacketDistributor.sendToServer(PouchPackets.Open.INSTANCE);
            }
        }
        while (TOGGLE_HUD.consumeClick()) {
            hudVisible = !hudVisible;
        }
        while (OPEN.consumeClick()) {
            if (game.player != null && game.screen == null) {
                game.setScreen(new ProgressionScreen());
            }
        }
    }
}
