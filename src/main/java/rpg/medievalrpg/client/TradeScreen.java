package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.TradePackets;

import java.util.List;

final class TradeScreen extends MedievalScreen {
    private static final String KEY = "trade.medievalrpg.";
    private static final int WIDTH = 272;
    private static final int ROW = 20;
    private static final int MAX_ROWS = 8;
    private static final int LIST = 47;
    private TradePackets.Offer offer;
    private boolean buying = true;
    private int quantity = 1;
    private boolean waiting;
    private int scroll;

    TradeScreen(TradePackets.Offer offer) {
        super(Component.translatable(KEY + "title"));
        this.offer = offer;
    }

    void update(TradePackets.Offer updated) {
        if (!updated.open()) {
            onClose();
            return;
        }
        offer = updated;
        waiting = false;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        layout(WIDTH, LIST + 52 + MAX_ROWS * ROW);
        scroll = Math.clamp(scroll, 0, maxScroll());
        button(Component.translatable(KEY + "tab_buy"), button -> switchTab(true), left + 12, top + 17, 72, 18)
                .selected(buying).active = !buying;
        button(Component.translatable(KEY + "tab_sell"), button -> switchTab(false), left + 88, top + 17, 72, 18)
                .selected(!buying).active = buying;
        button(Component.literal("−"), button -> changeQuantity(-step()), left + panelWidth - 82, top + 17, 18, 18);
        button(Component.literal("+"), button -> changeQuantity(step()), left + panelWidth - 30, top + 17, 18, 18);

        var entries = entries();
        for (int row = 0; row < shownRows(); row++) {
            int index = scroll + row;
            var entry = entries.get(index);
            long total = entry.price() * quantity;
            var label = Component.translatable(KEY + (buying ? "buy_button" : "sell_button"), money(total));
            var button = button(label, pressed -> request(index), left + panelWidth - 98, rowY(row) + 1, 84, 18);
            button.active = !waiting && allowed(entry);
            var reason = reason(entry);
            if (reason != null) button.setTooltip(Tooltip.create(reason));
        }
        button(Component.translatable("gui.done"), button -> onClose(), left + panelWidth - 86, top + panelHeight - 30, 74, 18);
    }

    private int rowY(int row) {
        return top + LIST + 4 + row * ROW;
    }

    private int visibleRows() {
        return Math.max(1, (panelHeight - LIST - 52) / ROW);
    }

    private int shownRows() {
        return Math.min(entries().size() - scroll, visibleRows());
    }

    private int maxScroll() {
        return Math.max(0, entries().size() - visibleRows());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int next = Math.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected Component heading() {
        return Component.translatable(KEY + "heading", offer.merchant(), Component.translatable(KEY + "role." + offer.role()));
    }

    private List<TradePackets.Entry> entries() {
        return buying ? offer.sells() : offer.buys();
    }

    private void switchTab(boolean toBuying) {
        buying = toBuying;
        scroll = 0;
        rebuildWidgets();
    }

    private int step() {
        return hasShiftDown() ? 10 : 1;
    }

    private void changeQuantity(int delta) {
        quantity = Math.clamp(quantity + delta, 1, 64);
        rebuildWidgets();
    }

    private boolean allowed(TradePackets.Entry entry) {
        return reason(entry) == null;
    }

    private Component reason(TradePackets.Entry entry) {
        if (entry.available() < quantity) {
            return Component.translatable(KEY + (buying ? "out_of_stock" : "not_needed"));
        }
        if (buying && offer.funds() < entry.price() * quantity) {
            return Component.translatable(KEY + "cannot_afford");
        }
        var player = Minecraft.getInstance().player;
        if (!buying && (player == null || Wallet.plainCount(player.getInventory().items, entry.item().getItem()) < quantity)) {
            return Component.translatable(KEY + "missing_items");
        }
        return null;
    }

    private void request(int index) {
        if (waiting) return;
        waiting = true;
        PacketDistributor.sendToServer(new TradePackets.Request(offer.token(), buying, index, quantity));
        rebuildWidgets();
    }

    static Component money(long copper) {
        MutableComponent text = Component.empty();
        long gold = Currency.GOLD.units(copper);
        long silver = Currency.SILVER.units(copper % Currency.GOLD.copperValue());
        long rest = copper % Currency.SILVER.copperValue();
        boolean any = false;
        if (gold > 0) {
            text.append(Component.translatable(KEY + "gold_short", gold));
            any = true;
        }
        if (silver > 0) {
            if (any) text.append(" ");
            text.append(Component.translatable(KEY + "silver_short", silver));
            any = true;
        }
        if (rest > 0 || !any) {
            if (any) text.append(" ");
            text.append(Component.translatable(KEY + "copper_short", rest));
        }
        return text;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.inset(graphics, left + panelWidth - 62, top + 17, 30, 18);
        MedievalGui.divider(graphics, left + 12, top + 39, panelWidth - 24);
        for (int row = 0; row < shownRows(); row++) {
            int y = rowY(row);
            MedievalGui.stripe(graphics, left + 10, y, panelWidth - 20, ROW, row);
            MedievalGui.inset(graphics, left + 12, y + 1, 18, 18);
        }
        MedievalGui.divider(graphics, left + 12, top + panelHeight - 45, panelWidth - 24);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        MedievalGui.centered(graphics, font, Component.literal("×" + quantity), left + panelWidth - 47, top + 22,
                MedievalGui.INK);

        var entries = entries();
        if (entries.isEmpty()) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + (buying ? "nothing_for_sale" : "buys_nothing")),
                    left + 14, top + LIST + 10, MedievalGui.INK_SOFT);
        }
        int textWidth = panelWidth - 98 - 38;
        for (int row = 0; row < shownRows(); row++) {
            var entry = entries.get(scroll + row);
            int y = rowY(row);
            graphics.renderItem(entry.item(), left + 13, y + 2);
            graphics.renderItemDecorations(font, entry.item(), left + 13, y + 2);
            String name = font.plainSubstrByWidth(entry.item().getHoverName().getString(), textWidth);
            graphics.drawString(font, name, left + 34, y + 2, MedievalGui.INK, false);
            var detail = Component.translatable(KEY + (buying ? "unit_stock" : "unit_wanted"), money(entry.price()), entry.available());
            graphics.drawString(font, font.plainSubstrByWidth(detail.getString(), textWidth), left + 34, y + 11,
                    MedievalGui.INK_SOFT, false);
            if (mouseX >= left + 13 && mouseX < left + 29 && mouseY >= y + 2 && mouseY < y + 18) {
                graphics.renderTooltip(font, entry.item(), mouseX, mouseY);
            }
        }
        if (maxScroll() > 0) {
            String arrows = (scroll > 0 ? "▲" : " ") + (scroll < maxScroll() ? "▼" : " ");
            graphics.drawString(font, arrows, left + panelWidth - 14 - font.width(arrows), top + panelHeight - 54,
                    MedievalGui.INK_SOFT, false);
        }
        int fundsY = top + panelHeight - 36;
        var funds = Component.translatable(KEY + "funds", "");
        MedievalGui.ink(graphics, font, funds, left + 14, fundsY + 1);
        MedievalGui.coins(graphics, font, offer.funds(), left + 14 + font.width(funds), fundsY, MedievalGui.INK);
        var capital = Component.translatable(KEY + "capital", "");
        MedievalGui.ink(graphics, font, capital, left + 14, fundsY + 14, MedievalGui.INK_SOFT);
        MedievalGui.coins(graphics, font, offer.capital(), left + 14 + font.width(capital), fundsY + 13, MedievalGui.INK_SOFT);
    }
}
