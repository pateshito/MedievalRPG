package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.networking.RebirthPackets;

final class RebirthScreen extends MedievalScreen {
    private final RebirthPackets.Prompt prompt;

    RebirthScreen(RebirthPackets.Prompt prompt) {
        super(Component.translatable("rebirth.medievalrpg.title"));
        this.prompt = prompt;
    }

    @Override
    protected void init() {
        layout(280, 132);
        int y = top + panelHeight - 32;
        button(Component.translatable("gui.cancel"), button -> onClose(), left + 14, y, 110, 20);
        button(Component.translatable("rebirth.medievalrpg.confirm"), button -> respond(true),
                left + panelWidth - 124, y, 110, 20);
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
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int center = left + panelWidth / 2;
        var scroll = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("medievalrpg", "scroll_of_rebirth"));
        graphics.renderItem(new net.minecraft.world.item.ItemStack(scroll), center - 8, top + 16);
        MedievalGui.divider(graphics, left + 14, top + 35, panelWidth - 28);
        var detail = Component.translatable("rebirth.medievalrpg.details", prompt.points());
        MedievalGui.paragraph(graphics, font, detail, center, top + 46, panelWidth - 36, MedievalGui.INK);
    }
}
