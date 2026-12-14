package rpg.medievalrpg.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Casilla de texto escrita a tinta sobre un hueco de pergamino. */
public class MedievalEditBox extends EditBox {
    private static final int PAD_X = 5;
    private static final int PAD_Y = 5;

    /** Las coordenadas son las de la casilla completa; el texto queda dentro con margen. */
    public MedievalEditBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x + PAD_X, y + PAD_Y, width - PAD_X * 2, height - PAD_Y * 2, message);
        setBordered(false);
        setTextColor(MedievalGui.INK);
        setTextColorUneditable(MedievalGui.INK_SOFT);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int x = getX() - PAD_X;
        int y = getY() - PAD_Y;
        MedievalGui.inset(graphics, x, y, getWidth() + PAD_X * 2, getHeight() + PAD_Y * 2);
        if (isFocused()) {
            graphics.renderOutline(x, y, getWidth() + PAD_X * 2, getHeight() + PAD_Y * 2, MedievalGui.GOLD);
        }
        super.renderWidget(graphics, mouseX, mouseY, delta);
    }
}
