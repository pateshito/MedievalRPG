package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import net.minecraft.network.chat.Component;
import rpg.medievalrpg.networking.FamilySnapshot;

final class FamilyScreen extends MedievalScreen {
    private final FamilySnapshot snapshot;
    private int page;
    private int rowsPerPage;

    FamilyScreen(FamilySnapshot snapshot) {
        super(Component.translatable("family.medievalrpg.title"));
        this.snapshot = snapshot;
    }

    @Override
    protected void init() {
        rowsPerPage = Math.clamp((height - 84) / 16, 1, 8);
        layout(300, rowsPerPage * 16 + 66);
        page = Math.min(page, lastPage());
        int y = top + panelHeight - 30;
        int x = left + panelWidth / 2;
        button(Component.literal("‹"), button -> turn(-1), x - 74, y, 24, 20).active = page > 0;
        button(Component.translatable("gui.done"), button -> onClose(), x - 44, y, 88, 20);
        button(Component.literal("›"), button -> turn(1), x + 50, y, 24, 20).active = page < lastPage();
    }

    private int lastPage() {
        return Math.max(0, (snapshot.relatives().size() - 1) / rowsPerPage);
    }

    private void turn(int delta) {
        page = Math.clamp(page + delta, 0, lastPage());
        rebuildWidgets();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.inset(graphics, left + 12, top + 16, panelWidth - 24, rowsPerPage * 16 + 6);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = left;
        int start = page * rowsPerPage;
        int labelWidth = Math.min(82, panelWidth / 3);
        for (int i = start; i < Math.min(start + rowsPerPage, snapshot.relatives().size()); i++) {
            var entry = snapshot.relatives().get(i);
            var relation = Component.translatable("family.medievalrpg." + entry.relation());
            var name = Component.translatable(entry.alive() ? "family.medievalrpg.living" : "family.medievalrpg.deceased",
                    entry.name(), entry.years());
            int row = top + 19 + (i - start) * 16;
            MedievalGui.stripe(graphics, x + 12, row, panelWidth - 24, 16, i - start);
            graphics.drawString(font, font.plainSubstrByWidth(relation.getString(), labelWidth - 4), x + 16, row + 4,
                    MedievalGui.CRIMSON, false);
            graphics.drawString(font, font.plainSubstrByWidth(name.getString(), panelWidth - labelWidth - 30),
                    x + 16 + labelWidth, row + 4, entry.alive() ? MedievalGui.INK : MedievalGui.INK_SOFT, false);
        }
        MedievalGui.centered(graphics, font, Component.literal((page + 1) + " / " + (lastPage() + 1)),
                left + panelWidth / 2, top + panelHeight - 41, MedievalGui.INK_SOFT);
    }
}
