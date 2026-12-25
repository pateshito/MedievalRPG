package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.dragon.DragonKind;
import rpg.medievalrpg.networking.DragonPackets;
import rpg.medievalrpg.npc.NpcVoice;

/** A dragon speaks and waits for an answer. The dragon is behind, in sight: only the lower part of the screen is taken. */
final class DragonTalkScreen extends MedievalScreen {
    private static final int LINES = 4, WIDTH = 380;
    private DragonPackets.Line line;
    private Speech speech;
    /** The server has already been told what the player answered. */
    private boolean answered;

    DragonTalkScreen(DragonPackets.Line line) {
        super(line.name());
        hear(line);
    }

    /** It goes on speaking. */
    void hear(DragonPackets.Line line) {
        this.line = line;
        answered = false;
        speech = switch (DragonKind.values()[Math.floorMod(line.kind(), DragonKind.values().length)]) {
            case FIRE -> new Speech(NpcVoice.DEEP, "demon", 0.95F, 1);
            case ICE -> new Speech(NpcVoice.DEEP, "undead", 1.1F, 0.85F);
            case VENOM -> new Speech(NpcVoice.GRUFF, "lizardman", 1, 1.05F);
            case STORM -> new Speech(NpcVoice.GRUFF, "giant", 1.2F, 1.25F);
        };
        speech.say(line.text().getString());
        if (font != null) rebuildWidgets();
    }

    private int columns() {
        return line.answers().size() > 4 ? 2 : 1;
    }

    @Override
    protected void init() {
        int columns = columns(), rows = (line.answers().size() + columns - 1) / columns;
        panelWidth = Math.min(width - 8, WIDTH);
        speech.wrap(font, panelWidth - 32);
        panelHeight = 12 + LINES * Speech.LINE + 10 + rows * 21 + 8;
        left = (width - panelWidth) / 2;
        top = height - panelHeight - 6;
        int y = top + 12 + LINES * Speech.LINE + 10, wide = (panelWidth - 28 - (columns - 1) * 4) / columns;
        for (int i = 0; i < line.answers().size(); i++) {
            int option = i;
            button(line.answers().get(i), pressed -> pick(option), left + 14 + i % columns * (wide + 4), y + i / columns * 21, wide, 18);
        }
    }

    private void pick(int option) {
        if (!speech.finished()) {
            speech.skip();
            return;
        }
        if (answered) return;
        answered = true;
        PacketDistributor.sendToServer(new DragonPackets.Pick(option));
    }

    @Override
    public void onClose() {
        if (!answered) PacketDistributor.sendToServer(new DragonPackets.Pick(-1));
        super.onClose();
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft == null || minecraft.level == null || minecraft.player == null || minecraft.level.getEntity(line.entity()) == null) super.onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        speech.skip();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            speech.skip();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, top - 40, width, height, 0x00140D08, 0xB0120B07);
        MedievalGui.panel(graphics, left, top, panelWidth, panelHeight);
        int banner = Math.min(230, panelWidth / 2 + 30);
        MedievalGui.banner(graphics, font, line.name(), left + 16 + banner / 2, top - 8, banner);
        MedievalGui.inset(graphics, left + 10, top + 12, panelWidth - 20, LINES * Speech.LINE + 4);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        speech.render(graphics, font, left + 16, top + 17, LINES, MedievalGui.INK, 1);
    }
}
