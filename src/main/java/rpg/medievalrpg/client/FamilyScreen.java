package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import rpg.medievalrpg.networking.FamilySnapshot;

final class FamilyScreen extends Screen {
    private final FamilySnapshot snapshot;
    private int page;
    private int rowsPerPage;
    private int panelWidth;
    private int panelHeight;

    FamilyScreen(FamilySnapshot snapshot) {
        super(Component.translatable("family.medievalrpg.title"));
        this.snapshot = snapshot;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(300, width - 12);
        rowsPerPage = Math.clamp((height - 72) / 16, 1, 8);
        panelHeight = rowsPerPage * 16 + 62;
        page = Math.min(page, lastPage());
        int y = (height + panelHeight) / 2 - 25;
        int x = width / 2;
        addRenderableWidget(Button.builder(Component.literal("‹"), button -> turn(-1)).bounds(x - 74, y, 24, 20).build())
                .active = page > 0;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose()).bounds(x - 44, y, 88, 20).build());
        addRenderableWidget(Button.builder(Component.literal("›"), button -> turn(1)).bounds(x + 50, y, 24, 20).build())
                .active = page < lastPage();
    }

    private int lastPage() {
        return Math.max(0, (snapshot.relatives().size() - 1) / rowsPerPage);
    }

    private void turn(int delta) {
        page = Math.clamp(page + delta, 0, lastPage());
        rebuildWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int x = (width - panelWidth) / 2;
        int y = (height - panelHeight) / 2;
        graphics.fill(0, 0, width, height, 0xA81B120C);
        graphics.fill(x, y, x + panelWidth, y + panelHeight, 0xFFD3A35D);
        graphics.fill(x + 2, y + 2, x + panelWidth - 2, y + panelHeight - 2, 0xFFE9D0A4);
        graphics.fill(x + 2, y + 2, x + panelWidth - 2, y + 21, 0xFF61352A);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = (width - panelWidth) / 2;
        int y = (height - panelHeight) / 2;
        graphics.drawCenteredString(font, title, width / 2, y + 7, 0xFFF8E6C5);
        int start = page * rowsPerPage;
        for (int i = start; i < Math.min(start + rowsPerPage, snapshot.relatives().size()); i++) {
            var entry = snapshot.relatives().get(i);
            var relation = Component.translatable("family.medievalrpg." + entry.relation());
            var name = Component.translatable(entry.alive() ? "family.medievalrpg.living" : "family.medievalrpg.deceased",
                    entry.name(), entry.years());
            int row = y + 25 + (i - start) * 16;
            int labelWidth = Math.min(82, panelWidth / 3);
            graphics.drawString(font, font.plainSubstrByWidth(relation.getString(), labelWidth - 4), x + 8, row, 0xFF725039, false);
            graphics.drawString(font, font.plainSubstrByWidth(name.getString(), panelWidth - labelWidth - 17), x + 8 + labelWidth,
                    row, 0xFF37251D, false);
        }
        graphics.drawCenteredString(font, Component.literal((page + 1) + " / " + (lastPage() + 1)),
                width / 2, y + panelHeight - 37, 0xFF725039);
    }
}
