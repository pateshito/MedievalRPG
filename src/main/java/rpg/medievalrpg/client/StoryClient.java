package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.networking.StoryPackets;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.story.FigureKind;
import rpg.medievalrpg.story.StoryState;
import rpg.medievalrpg.story.StoryStep;

import java.util.ArrayDeque;
import java.util.Optional;
import java.util.Queue;

/** The main story as its player sees it: what to do now and where, the cards of each chapter, and those who have something to say. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class StoryClient {
    static final KeyMapping OPEN = new KeyMapping("key.medievalrpg.story", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, "key.categories.medievalrpg");
    static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/gui/story.png");
    private static final int WIDTH = 150, GOLD = 0xFFF2C14E;
    private static final long CARD = 4_600;
    /** Where the story goes on, if it is somewhere; also for the map. */
    static volatile Optional<BlockPos> target = Optional.empty();

    /** A sign that appears for a moment: a chapter that begins, or a new line of the book. */
    private record Card(Component above, Component title) {}

    private static final Queue<Card> CARDS = new ArrayDeque<>();
    private static long cardAt = -1;

    private StoryClient() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        StoryPackets.setHandlers(talk -> Minecraft.getInstance().setScreen(new StoryTalkScreen(talk)), StoryClient::turn, packet -> target = packet.pos());
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
    }

    @SubscribeEvent
    public static void registerHud(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.TITLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "story"), (graphics, delta) -> {
            tracker(graphics);
            card(graphics);
        });
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        while (OPEN.consumeClick()) if (game.player != null && game.screen == null) game.setScreen(new StoryScreen());
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        target = Optional.empty();
        CARDS.clear();
        cardAt = -1;
    }

    static StoryState state() {
        var player = Minecraft.getInstance().player;
        return player == null ? StoryState.EMPTY : player.getData(ModAttachments.STORY);
    }

    /** What {@code kind} is called, by whoever knows it. */
    static Component name(FigureKind kind) {
        return StoryTexts.get("figure." + kind.id() + (kind == FigureKind.CHRONICLER && state().named() ? ".named" : ""));
    }

    /** Whether {@code kind} has something new to say. */
    static boolean speaks(FigureKind kind) {
        var state = state();
        if (!state.active()) return false;
        var step = state.step();
        if (kind.echo()) return !state.heard().contains(kind.guild);
        if (step == StoryStep.EPILOGUE) return true;
        if (kind == FigureKind.CHRONICLER && step == StoryStep.MARGIN) return target.isPresent();
        return step.figure == kind;
    }

    // ---- what has just happened

    private static void turn(StoryPackets.Turn turn) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var to = StoryStep.values()[Math.floorMod(turn.to(), StoryStep.values().length)];
        if (turn.from() < 0) {
            CARDS.add(new Card(StoryTexts.get("begins"), StoryTexts.get("title")));
            player.displayClientMessage(StoryTexts.get("told").copy().withStyle(ChatFormatting.GRAY), false);
            return;
        }
        var from = StoryStep.values()[Math.floorMod(turn.from(), StoryStep.values().length)];
        if (!from.before(to)) return;
        var last = StoryStep.values()[to.ordinal() - 1];
        player.displayClientMessage(Component.literal("✔ ").append(StoryTexts.get("step." + last.getSerializedName() + ".title")).withStyle(ChatFormatting.GOLD), false);
        String note = "step." + last.getSerializedName() + ".note";
        if (StoryTexts.has(note)) player.displayClientMessage(StoryTexts.get("writes").copy().withStyle(ChatFormatting.AQUA).append(" ").append(StoryTexts.get(note).copy().withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC)), false);
        CARDS.clear();
        if (to == StoryStep.DONE) CARDS.add(new Card(StoryTexts.get("ends"), StoryTexts.get("title")));
        else if (to.chapter != from.chapter) CARDS.add(new Card(Component.translatable("story.medievalrpg.chapter", to.chapter), StoryTexts.get("chapter." + to.chapter)));
        else CARDS.add(new Card(StoryTexts.get("new_line"), StoryTexts.get("step." + to.getSerializedName() + ".title")));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.9F));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), to.chapter != from.chapter ? 0.8F : 1.2F));
    }

    private static void card(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        var card = CARDS.peek();
        if (card == null || game.player == null || game.options.hideGui) return;
        long now = Util.getMillis();
        if (cardAt < 0) {
            if (game.screen != null) return;
            cardAt = now;
        }
        long age = now - cardAt;
        if (age > CARD) {
            CARDS.poll();
            cardAt = -1;
            return;
        }
        float alpha = Math.min(1, Math.min(age / 400F, (CARD - age) / 700F));
        if (alpha < 0.06F) return;
        var font = game.font;
        float scale = Math.max(1, Math.min(1.5F, (graphics.guiWidth() - 60F) / Math.max(1, font.width(card.title()))));
        int width = Math.max(font.width(card.above()) + 24, Math.round(font.width(card.title()) * scale)) + 40, height = 48;
        int x = (graphics.guiWidth() - width) / 2, y = graphics.guiHeight() / 5 - Math.round((1 - alpha) * 6);
        RenderSystem.enableBlend();
        graphics.setColor(1, 1, 1, alpha);
        MedievalGui.panel(graphics, x, y, width, height);
        graphics.blit(ICON, x + (width - font.width(card.above())) / 2 - 20, y + 7, 0, 0, 16, 16, 16, 16);
        graphics.setColor(1, 1, 1, 1);
        int fade = Math.round(alpha * 255) << 24;
        graphics.drawString(font, card.above(), x + (width - font.width(card.above())) / 2, y + 11, MedievalGui.INK_SOFT & 0xFFFFFF | fade, false);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(graphics.guiWidth() / 2F, y + 25, 0);
        pose.scale(scale, scale, 1);
        graphics.drawString(font, card.title(), -font.width(card.title()) / 2, 0, MedievalGui.CRIMSON & 0xFFFFFF | fade, false);
        pose.popPose();
        RenderSystem.disableBlend();
    }

    // ---- what to do now

    /** What the present step asks for, with how much of it is done. */
    static Component goal(StoryState state) {
        var goal = StoryTexts.get("step." + state.step().getSerializedName() + ".goal");
        int count = state.step().count();
        var told = count > 1 ? goal.copy().append(" (" + Math.min(state.count(), count) + "/" + count + ")") : goal.copy();
        return peaceful(state.step()) ? told.append(" ").append(StoryTexts.get("peaceful").copy().withStyle(ChatFormatting.GRAY)) : told;
    }

    /** Whether {@code step} needs enemies and there are none. */
    private static boolean peaceful(StoryStep step) {
        var level = Minecraft.getInstance().level;
        return level != null && level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL && switch (step.goal) {
            case CAPTAIN, FOUNDER, ECHOES, CORRECTOR -> true;
            default -> false;
        };
    }

    private static void tracker(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        var state = state();
        if (game.player == null || game.screen != null || game.options.hideGui || game.player.isSpectator() || !state.active() || !state.told() || !HudSettings.storyTracker()
                || game.getDebugOverlay().showDebugScreen()) return;
        var font = game.font;
        float scale = HudSettings.scale();
        var corner = HudSettings.corner();
        boolean right = corner == HudSettings.Corner.TOP_RIGHT || corner == HudSettings.Corner.BOTTOM_RIGHT, bottom = corner == HudSettings.Corner.BOTTOM_LEFT || corner == HudSettings.Corner.BOTTOM_RIGHT;
        var lines = font.split(goal(state), WIDTH - 12);
        boolean way = target.isPresent() && game.level.dimension() == Level.OVERWORLD;
        int height = 17 + lines.size() * 10 + (way ? 11 : 0) + 3, plate = Math.round(ProgressionClient.HUD_HEIGHT * scale) + 8;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(right ? graphics.guiWidth() - WIDTH * scale - 4 : 4, bottom ? graphics.guiHeight() - plate - height * scale : plate + ProgressionClient.effects(game), 0);
        pose.scale(scale, scale, 1);
        graphics.fill(0, 0, WIDTH, height, 0x80140E08);
        graphics.fill(0, 0, 2, height, GOLD);
        graphics.blit(ICON, 5, 1, 0, 0, 16, 16, 16, 16);
        graphics.drawString(font, font.plainSubstrByWidth(StoryTexts.get("step." + state.step().getSerializedName() + ".title").getString(), WIDTH - 28), 24, 5, GOLD, true);
        int y = 18;
        for (var line : lines) {
            graphics.drawString(font, line, 7, y, MedievalGui.CREAM, true);
            y += 10;
        }
        if (way) arrow(graphics, target.get(), y);
        pose.popPose();
    }

    private static void arrow(GuiGraphics graphics, BlockPos to, int y) {
        var game = Minecraft.getInstance();
        double x = to.getX() + 0.5 - game.player.getX(), z = to.getZ() + 0.5 - game.player.getZ();
        int far = (int) Math.sqrt(x * x + z * z);
        float turn = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-x, z)) - game.player.getYRot());
        var pose = graphics.pose();
        if (far > 4) {
            pose.pushPose();
            pose.translate(12, y + 4.5F, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(turn));
            for (int row = 0; row < 5; row++) graphics.fill(-row, row - 4, row + 1, row - 3, GOLD);
            graphics.fill(-1, 1, 2, 5, GOLD);
            pose.popPose();
        }
        graphics.drawString(game.font, Component.translatable(far > 4 ? "story.medievalrpg.metres" : "story.medievalrpg.here", far), 22, y + 1, 0xFFC8B890, true);
    }

    /** The one who guides, for the buttons of the journal. */
    static FigureKind guide(StoryState state) {
        return state.step().figure == FigureKind.CORRECTOR || state.ending().filter(rpg.medievalrpg.story.Ending.CHAIR::equals).isPresent() ? FigureKind.CORRECTOR : FigureKind.CHRONICLER;
    }
}
