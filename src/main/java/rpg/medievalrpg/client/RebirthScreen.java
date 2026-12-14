package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.networking.RebirthPackets;

final class RebirthScreen extends Screen {
    private final RebirthPackets.Prompt prompt;

    RebirthScreen(RebirthPackets.Prompt prompt) {
        super(Component.translatable("rebirth.medievalrpg.title"));
        this.prompt = prompt;
    }

    @Override
    protected void init() {
        int y = height / 2 + 33;
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds(width / 2 - 112, y, 106, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("rebirth.medievalrpg.confirm"), button -> respond(true))
                .bounds(width / 2 + 6, y, 106, 20).build());
    }

    private void respond(boolean confirmed) {
        if (minecraft.getConnection() != null) {
            PacketDistributor.sendToServer(new RebirthPackets.Decision(prompt.token(), confirmed));
        }
        minecraft.setScreen(null);
    }

    @Override
    public void onClose() {
        respond(false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int x = width / 2;
        int y = height / 2;
        graphics.fill(0, 0, width, height, 0xA81B120C);
        graphics.fill(x - 140, y - 62, x + 140, y + 62, 0xFFD3A35D);
        graphics.fill(x - 137, y - 59, x + 137, y + 59, 0xFFE9D0A4);
        graphics.fill(x - 137, y - 59, x + 137, y - 33, 0xFF61352A);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = width / 2;
        int y = height / 2;
        graphics.drawCenteredString(font, title, x, y - 51, 0xFFF8E6C5);
        var detail = Component.translatable("rebirth.medievalrpg.details", prompt.points());
        int lineY = y - 19;
        for (var line : font.split(detail, 245)) {
            graphics.drawString(font, line, x - font.width(line) / 2, lineY, 0xFF37251D, false);
            lineY += 12;
        }
    }
}
