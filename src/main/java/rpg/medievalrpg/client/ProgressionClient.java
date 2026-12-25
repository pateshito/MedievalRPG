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
import rpg.medievalrpg.client.gui.MedievalGui;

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
        rpg.medievalrpg.networking.KinPackets.setScreenHandler(KinScreen::receive);
        FamilySnapshot.setScreenHandler(snapshot -> Minecraft.getInstance().setScreen(new FamilyScreen(snapshot)));
        rpg.medievalrpg.networking.DialoguePackets.setReplyHandler(reply -> {
            if (Minecraft.getInstance().screen instanceof DialogueScreen dialogue) dialogue.reply(reply);
        });
        rpg.medievalrpg.networking.DialoguePackets.setScreenHandler(open -> {
            var game = Minecraft.getInstance();
            if (game.player != null && (game.screen == null || game.screen instanceof DialogueScreen)) {
                game.setScreen(new DialogueScreen(open));
            }
        });
        rpg.medievalrpg.item.ManualItem.setScreenHandler(() -> Minecraft.getInstance().setScreen(new ManualScreen()));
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
        StatusBars.register(event);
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

    /** Size of the HUD plate at 100 %. */
    static final int HUD_WIDTH = 96;
    static final int HUD_HEIGHT = 44;

    private static void renderHud(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        if (!hudVisible || game.screen != null || game.options.hideGui || game.player == null || game.player.isSpectator()) {
            return;
        }
        var snapshot = snapshot(game);
        if (snapshot == null) {
            return;
        }
        float scale = HudSettings.scale();
        int width = Math.round(HUD_WIDTH * scale);
        int height = Math.round(HUD_HEIGHT * scale);
        var corner = HudSettings.corner();
        boolean right = corner == HudSettings.Corner.TOP_RIGHT || corner == HudSettings.Corner.BOTTOM_RIGHT;
        boolean bottom = corner == HudSettings.Corner.BOTTOM_LEFT || corner == HudSettings.Corner.BOTTOM_RIGHT;
        int x = right ? graphics.guiWidth() - width - 4 : 4;
        int y = bottom ? graphics.guiHeight() - height - 4 : 4;
        if (corner == HudSettings.Corner.TOP_RIGHT) {
            y += effects(game);
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);
        drawPlate(graphics, game, snapshot, game.player.getData(ModAttachments.CLIENT_VITALS).orElse(null));
        pose.popPose();
    }

    /** How far the icons of the effects reach down where the plate is: vanilla draws them in the top right corner, 26 pixels per row. */
    static int effects(Minecraft game) {
        return HudSettings.corner() == HudSettings.Corner.TOP_RIGHT ? effectRows(game) * 26 : 0;
    }

    /** Rows of status effect icons vanilla shows at the top right: one for beneficial effects, one for the rest. */
    private static int effectRows(Minecraft game) {
        boolean beneficial = false;
        boolean other = false;
        for (var effect : game.player.getActiveEffects()) {
            if (!effect.showIcon()) continue;
            if (effect.getEffect().value().isBeneficial()) beneficial = true;
            else other = true;
        }
        return other ? 2 : beneficial ? 1 : 0;
    }

    /** The plate at full size, from (0, 0): level shield, XP percentage, then the XP, mana and stamina bars. */
    private static void drawPlate(GuiGraphics graphics, Minecraft game, ProgressionPackets.Snapshot snapshot,
                                  rpg.medievalrpg.networking.VitalsPackets.Snapshot vitals) {
        var font = game.font;
        graphics.blitSprite(MedievalGui.HUD, 0, 0, HUD_WIDTH, HUD_HEIGHT);
        MedievalGui.icon(graphics, MedievalGui.ICON_LEVEL, 4, 4);
        var level = Component.translatable("hud.medievalrpg.level", snapshot.state().level());
        graphics.drawString(font, level, 15, 5, MedievalGui.CREAM, true);
        boolean capped = snapshot.nextLevelXp() == 0;
        double progress = capped ? 1.0 : (double) snapshot.state().xp() / snapshot.nextLevelXp();
        String percent = capped ? Component.translatable("hud.medievalrpg.max").getString()
                : (int) Math.floor(progress * 100) + "%";
        graphics.drawString(font, percent, HUD_WIDTH - 5 - font.width(percent), 5, 0xFFD6BE8C, true);
        int barWidth = HUD_WIDTH - 20;
        hudBar(graphics, MedievalGui.ICON_XP, MedievalGui.BAR_PROGRESS, 17, barWidth, progress);
        double mana = vitals == null || vitals.maxMana() <= 0 ? 0 : vitals.mana() / vitals.maxMana();
        double stamina = vitals == null || vitals.maxStamina() <= 0 ? 0 : vitals.stamina() / vitals.maxStamina();
        hudBar(graphics, MedievalGui.ICON_MANA, MedievalGui.BAR_MANA, 25, barWidth, mana);
        hudBar(graphics, MedievalGui.ICON_STAMINA, MedievalGui.BAR_STAMINA, 33, barWidth, stamina);
    }

    private static void hudBar(GuiGraphics graphics, ResourceLocation icon, ResourceLocation fill, int y, int width,
                               double progress) {
        MedievalGui.icon(graphics, icon, 4, y - 2);
        MedievalGui.meter(graphics, fill, 15, y, width, 5, progress);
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
