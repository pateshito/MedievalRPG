package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalEditBox;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.HoldPackets;

import java.util.ArrayList;
import java.util.List;

/** Where a village gets its name and its banner, once its hall is as it should be. */
final class FoundScreen extends MedievalScreen {
    private static final String KEY = "hold.medievalrpg.";
    private static final int NAME = 28;
    private final HoldPackets.Found found;
    private final List<Integer> banners = new ArrayList<>();
    private String typed;
    private int chosen = -1;
    private MedievalButton start;

    FoundScreen(HoldPackets.Found found) {
        super(Component.translatable(KEY + "found.title"));
        this.found = found;
        typed = found.name();
    }

    @Override
    protected void init() {
        layout(300, 176);
        banners.clear();
        var items = minecraft.player.getInventory().items;
        for (int slot = 0; slot < items.size() && banners.size() < 12; slot++) if (items.get(slot).is(ItemTags.BANNERS)) banners.add(slot);
        if (chosen < 0 && !banners.isEmpty()) chosen = banners.getFirst();
        int foot = top + panelHeight - 30;
        button(Component.translatable("gui.cancel"), pressed -> onClose(), left + panelWidth - 88, foot, 74, 20);
        if (!found.why().isEmpty()) return;
        var name = addRenderableWidget((EditBox) new MedievalEditBox(font, left + 16, top + 58, panelWidth - 32, 18, Component.translatable(KEY + "name")));
        name.setMaxLength(NAME);
        name.setValue(typed);
        name.setResponder(text -> {
            typed = text;
            start.active = !text.isBlank();
        });
        start = button(Component.translatable(KEY + "found.do"), pressed -> {
            PacketDistributor.sendToServer(new HoldPackets.Name(found.table(), typed.strip(), chosen));
            onClose();
        }, left + 14, foot, 110, 20);
        start.active = !typed.isBlank();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int middle = left + panelWidth / 2;
        if (!found.why().isEmpty()) {
            int y = top + 22;
            y += MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "why." + found.why()), middle, y, panelWidth - 40, MedievalGui.CRIMSON) + 8;
            MedievalGui.divider(graphics, left + 24, y, panelWidth - 48);
            MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "found.needs"), middle, y + 12, panelWidth - 40, MedievalGui.INK_SOFT);
            return;
        }
        MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "found.about"), middle, top + 18, panelWidth - 36, MedievalGui.INK_SOFT);
        if (banners.isEmpty()) MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "found.no_banner"), middle, top + 88, panelWidth - 36, MedievalGui.INK_SOFT);
        else MedievalGui.ink(graphics, font, Component.translatable(KEY + "found.banner"), left + 16, top + 86, MedievalGui.INK_SOFT);
        for (int k = 0; k < banners.size(); k++) {
            int x = left + 16 + k * 22, y = top + 100;
            MedievalGui.itemFrame(graphics, x, y);
            if (banners.get(k) == chosen) graphics.renderOutline(x - 1, y - 1, 20, 20, MedievalGui.CRIMSON);
            ItemStack stack = minecraft.player.getInventory().items.get(banners.get(k));
            graphics.renderItem(stack, x + 1, y + 1);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int at = (int) Math.floor((mouseX - left - 16) / 22);
        if (found.why().isEmpty() && mouseY >= top + 100 && mouseY < top + 118 && at >= 0 && at < banners.size()) {
            chosen = banners.get(at);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
