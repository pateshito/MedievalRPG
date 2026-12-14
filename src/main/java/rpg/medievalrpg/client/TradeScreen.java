package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.TradePackets;

import java.util.List;

final class TradeScreen extends Screen {
    private static final String KEY = "trade.medievalrpg.";
    private static final int WIDTH = 264;
    private static final int HEIGHT = 222;
    private static final int ROW = 20;
    private TradePackets.Offer offer;
    private boolean buying = true;
    private int quantity = 1;
    private boolean waiting;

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
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        var buyTab = addRenderableWidget(Button.builder(Component.translatable(KEY + "tab_buy"), button -> switchTab(true))
                .bounds(left + 8, top + 26, 80, 18).build());
        var sellTab = addRenderableWidget(Button.builder(Component.translatable(KEY + "tab_sell"), button -> switchTab(false))
                .bounds(left + 90, top + 26, 80, 18).build());
        buyTab.active = !buying;
        sellTab.active = buying;
        addRenderableWidget(Button.builder(Component.literal("−"), button -> changeQuantity(-step()))
                .bounds(left + 186, top + 26, 18, 18).build());
        addRenderableWidget(Button.builder(Component.literal("+"), button -> changeQuantity(step()))
                .bounds(left + 238, top + 26, 18, 18).build());

        var entries = entries();
        for (int index = 0; index < entries.size(); index++) {
            var entry = entries.get(index);
            int row = index;
            long total = entry.price() * quantity;
            var label = Component.translatable(KEY + (buying ? "buy_button" : "sell_button"), money(total));
            var button = addRenderableWidget(Button.builder(label, pressed -> request(row))
                    .bounds(left + WIDTH - 94, top + 50 + row * ROW, 86, 18).build());
            button.active = !waiting && allowed(entry);
            var reason = reason(entry);
            if (reason != null) button.setTooltip(Tooltip.create(reason));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(left + WIDTH - 88, top + HEIGHT - 26, 80, 18).build());
    }

    private List<TradePackets.Entry> entries() {
        return buying ? offer.sells() : offer.buys();
    }

    private void switchTab(boolean toBuying) {
        buying = toBuying;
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
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        graphics.fill(0, 0, width, height, 0xA81B120C);
        graphics.fill(left - 2, top - 2, left + WIDTH + 2, top + HEIGHT + 2, 0xFFD3A35D);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, 0xFFE9D0A4);
        graphics.fill(left, top, left + WIDTH, top + 22, 0xFF61352A);
        for (int row = 0; row < entries().size(); row++) {
            int y = top + 49 + row * ROW;
            graphics.fill(left + 6, y, left + WIDTH - 6, y + ROW - 1, row % 2 == 0 ? 0x22000000 : 0x11000000);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        var heading = Component.translatable(KEY + "heading", offer.merchant(),
                Component.translatable(KEY + "role." + offer.role()));
        graphics.drawCenteredString(font, heading, left + WIDTH / 2, top + 7, 0xFFF8E6C5);
        graphics.drawCenteredString(font, Component.literal("×" + quantity), left + 221, top + 31, 0xFF37251D);

        var entries = entries();
        if (entries.isEmpty()) {
            graphics.drawString(font, Component.translatable(KEY + (buying ? "nothing_for_sale" : "buys_nothing")),
                    left + 10, top + 56, 0xFF5A4030, false);
        }
        for (int row = 0; row < entries.size(); row++) {
            var entry = entries.get(row);
            int y = top + 50 + row * ROW;
            graphics.renderItem(entry.item(), left + 10, y + 1);
            graphics.drawString(font, entry.item().getHoverName(), left + 30, y + 1, 0xFF37251D, false);
            var detail = Component.translatable(KEY + (buying ? "unit_stock" : "unit_wanted"), money(entry.price()), entry.available());
            graphics.drawString(font, detail, left + 30, y + 10, 0xFF6B5040, false);
            if (mouseX >= left + 10 && mouseX < left + 26 && mouseY >= y + 1 && mouseY < y + 17) {
                graphics.renderTooltip(font, entry.item(), mouseX, mouseY);
            }
        }
        graphics.drawString(font, Component.translatable(KEY + "funds", money(offer.funds())),
                left + 10, top + HEIGHT - 32, 0xFF37251D, false);
        graphics.drawString(font, Component.translatable(KEY + "capital", money(offer.capital())),
                left + 10, top + HEIGHT - 20, 0xFF37251D, false);
    }
}
