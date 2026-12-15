package rpg.medievalrpg.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * Tablón de roble con flejes de hierro. Como pestaña ({@link #tab(boolean)}) es un marcapáginas: cinta roja, o de
 * pergamino si está elegida.
 */
public class MedievalButton extends Button {
    private boolean selected;
    private boolean tab;

    public MedievalButton(Builder builder) {
        super(builder);
    }

    public static Builder builder(Component message, OnPress onPress) {
        return Button.builder(message, onPress);
    }

    /** Atajo: {@code MedievalButton.create(texto, acción, x, y, ancho, alto)}. */
    public static MedievalButton create(Component message, OnPress onPress, int x, int y, int width, int height) {
        return (MedievalButton) builder(message, onPress).bounds(x, y, width, height).build(MedievalButton::new);
    }

    public MedievalButton selected(boolean value) {
        selected = value;
        return this;
    }

    /** Dibuja el botón como pestaña de marcapáginas; {@code chosen} es la pestaña abierta. */
    public MedievalButton tab(boolean chosen) {
        tab = true;
        selected = chosen;
        active = !chosen;
        return this;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (tab) {
            graphics.blitSprite(selected ? MedievalGui.TAB_SELECTED : MedievalGui.TAB, getX(), getY(), getWidth(), getHeight());
            var font = Minecraft.getInstance().font;
            var text = getMessage();
            int x = getX() + (getWidth() - font.width(text)) / 2;
            int y = getY() + (getHeight() - 8) / 2 + 1;
            if (selected) {
                graphics.drawString(font, text, x, y, MedievalGui.INK, false);
            } else {
                graphics.drawString(font, text, x, y, isHoveredOrFocused() ? 0xFFFFE9A8 : MedievalGui.CREAM, true);
            }
            return;
        }
        var sprite = selected || active && isHoveredOrFocused() ? MedievalGui.BUTTON_HIGHLIGHTED
                : active ? MedievalGui.BUTTON : MedievalGui.BUTTON_DISABLED;
        graphics.blitSprite(sprite, getX(), getY(), getWidth(), getHeight());
        var font = Minecraft.getInstance().font;
        int color = active || selected ? MedievalGui.CREAM : MedievalGui.MUTED;
        renderScrollingString(graphics, font, 4, color | 0xFF000000);
    }
}
