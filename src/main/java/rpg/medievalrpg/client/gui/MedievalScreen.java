package rpg.medievalrpg.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Base de las pantallas del mod: fondo oscurecido, ventana de madera y pergamino y cinta con el título.
 * Las subclases fijan el tamaño con {@link #layout(int, int)} en {@code init()}.
 */
public abstract class MedievalScreen extends Screen {
    protected int left;
    protected int top;
    protected int panelWidth;
    protected int panelHeight;

    protected MedievalScreen(Component title) {
        super(title);
    }

    /** Centra una ventana del tamaño pedido, dejando sitio arriba para la cinta del título. */
    protected void layout(int preferredWidth, int preferredHeight) {
        panelWidth = Math.min(width - 8, preferredWidth);
        panelHeight = Math.min(height - 12, preferredHeight);
        left = (width - panelWidth) / 2;
        top = Math.max(8, (height - panelHeight) / 2 + 3);
    }

    /** Título que muestra la cinta; por defecto el de la pantalla. */
    protected Component heading() {
        return title;
    }

    protected MedievalButton button(Component message, net.minecraft.client.gui.components.Button.OnPress onPress,
                                    int x, int y, int width, int height) {
        return addRenderableWidget(MedievalButton.create(message, onPress, x, y, width, height));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        MedievalGui.backdrop(graphics, width, height);
        MedievalGui.window(graphics, font, heading(), left, top, panelWidth, panelHeight);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
