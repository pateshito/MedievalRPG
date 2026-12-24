package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;

/** The key and the button of the inventory that open {@link AppearanceScreen}. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class AppearanceClient {
    static final KeyMapping OPEN = new KeyMapping("key.medievalrpg.appearance", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.medievalrpg");

    private AppearanceClient() {}

    @SubscribeEvent
    static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        while (OPEN.consumeClick()) {
            if (game.player != null && game.screen == null) game.setScreen(new AppearanceScreen(null));
        }
    }

    @SubscribeEvent
    static void addButton(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof InventoryScreen screen) event.addListener(new Hanger(screen));
    }

    /** A hanger at the top right corner of the box with the character. */
    private static final class Hanger extends AbstractButton {
        private static final String[] DRAWN = {"....##...", "...#..#..", "......#..", ".....#...", "....#....", "..##.##..", "##.....##", "#########"};
        private final InventoryScreen screen;

        Hanger(InventoryScreen screen) {
            super(0, 0, 11, 11, Component.translatable("wardrobe.medievalrpg.title"));
            this.screen = screen;
            setTooltip(Tooltip.create(Component.translatable("wardrobe.medievalrpg.open", Component.keybind("key.medievalrpg.appearance"))));
            place();
        }

        /** Follows the window when the recipe book opens. */
        private void place() {
            setX(screen.getGuiLeft() + 64);
            setY(screen.getGuiTop() + 8);
        }

        @Override
        public void onPress() {
            Minecraft.getInstance().setScreen(new AppearanceScreen(screen));
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            place();
            graphics.fill(getX(), getY(), getX() + 11, getY() + 11, isHoveredOrFocused() ? 0xFFF6E4BE : 0xFF37251B);
            graphics.fill(getX() + 1, getY() + 1, getX() + 10, getY() + 10, 0xFFD2B994);
            for (int y = 0; y < DRAWN.length; y++) {
                for (int x = 0; x < 9; x++) {
                    if (DRAWN[y].charAt(x) == '#') graphics.fill(getX() + 1 + x, getY() + 1 + y, getX() + 2 + x, getY() + 2 + y, 0xFF37251B);
                }
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
