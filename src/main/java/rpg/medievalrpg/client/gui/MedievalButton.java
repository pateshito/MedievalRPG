package rpg.medievalrpg.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Botón de madera tallada. Una pestaña seleccionada conserva el ribete dorado aunque esté inactiva. */
public class MedievalButton extends Button {
    private boolean selected;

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

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        var sprite = selected || active && isHoveredOrFocused() ? MedievalGui.BUTTON_HIGHLIGHTED
                : active ? MedievalGui.BUTTON : MedievalGui.BUTTON_DISABLED;
        graphics.blitSprite(sprite, getX(), getY(), getWidth(), getHeight());
        var font = Minecraft.getInstance().font;
        int color = active || selected ? MedievalGui.CREAM : MedievalGui.MUTED;
        renderScrollingString(graphics, font, 4, color | 0xFF000000);
    }
}
