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
    /** Third tab: professions the resident teaches and the ones the player knows. */
    private boolean learning;
    private int quantity = 1;
    private boolean waiting;
    private int scroll;

    TradeScreen(TradePackets.Offer offer) {
        super(Component.translatable(KEY + "title"));
        this.offer = offer;
        learning = !hasShop() && !offer.lessons().isEmpty();
    }

    private boolean hasShop() {
        return !offer.sells().isEmpty() || !offer.buys().isEmpty();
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
        int tabX = left + 12;
        if (hasShop()) {
            button(Component.translatable(KEY + "tab_buy"), button -> switchTab(true, false), tabX, top + 17, 64, 18)
                    .selected(buying && !learning).active = !buying || learning;
            button(Component.translatable(KEY + "tab_sell"), button -> switchTab(false, false), tabX + 68, top + 17, 64, 18)
                    .selected(!buying && !learning).active = buying || learning;
            tabX += 136;
        }
        if (!offer.lessons().isEmpty()) {
            button(Component.translatable(KEY + "tab_learn"), button -> switchTab(buying, true), tabX, top + 17, 64, 18)
                    .selected(learning).active = !learning;
        }
        if (learning) {
            initLessons();
        } else {
            scroll = Math.clamp(scroll, 0, maxScroll());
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
        }
        button(Component.translatable("gui.done"), button -> onClose(), left + panelWidth - 86, top + panelHeight - 30, 74, 18);
    }

    // ---- Professions tab ----

    private static final String PROFESSION = "profession.medievalrpg.";

    private static Component professionName(String id) {
        return Component.translatable("training.medievalrpg." + id);
    }

    private boolean knows(String profession) {
        return offer.known().stream().anyMatch(known -> known.profession().equals(profession));
    }

    /** Row of the first known profession: lessons first, then a heading row, then the known professions. */
    private int knownStart() {
        return offer.lessons().size() + 1;
    }

    private void initLessons() {
        for (int index = 0; index < offer.lessons().size(); index++) {
            var lesson = offer.lessons().get(index);
            boolean known = knows(lesson.profession());
            Component reason = known ? Component.translatable(PROFESSION + "already_known", professionName(lesson.profession()))
                    : offer.known().size() >= offer.maxProfessions() ? Component.translatable(PROFESSION + "no_slot_hint", offer.maxProfessions())
                    : !lesson.affordable() ? Component.translatable(PROFESSION + "missing_items_hint") : null;
            var button = button(Component.translatable(PROFESSION + (known ? "known_button" : "learn_button")),
                    pressed -> sendLearn(lesson.profession(), true), left + panelWidth - 98, rowY(index) + 1, 84, 18);
            button.active = !waiting && reason == null;
            if (reason != null) button.setTooltip(Tooltip.create(reason));
        }
        for (int index = 0; index < offer.known().size() && knownStart() + index < MAX_ROWS; index++) {
            var known = offer.known().get(index);
            var button = button(Component.translatable(PROFESSION + "forget_button"),
                    pressed -> sendLearn(known.profession(), false), left + panelWidth - 98, rowY(knownStart() + index) + 1, 84, 18);
            button.active = !waiting;
            button.setTooltip(Tooltip.create(Component.translatable(PROFESSION + "forget_hint")));
        }
    }

    private void sendLearn(String profession, boolean learn) {
        if (waiting) return;
        waiting = true;
        PacketDistributor.sendToServer(new TradePackets.Learn(offer.token(), profession, learn));
        rebuildWidgets();
    }

    private void renderLessons(GuiGraphics graphics, int mouseX, int mouseY) {
        int textWidth = panelWidth - 98 - 54;
        for (int index = 0; index < offer.lessons().size(); index++) {
            var lesson = offer.lessons().get(index);
            int y = rowY(index);
            var costs = lesson.costs();
            for (int icon = 0; icon < Math.min(2, costs.size()); icon++) {
                int x = left + 13 + icon * 18;
                graphics.renderItem(costs.get(icon), x, y + 2);
                graphics.renderItemDecorations(font, costs.get(icon), x, y + 2);
                if (mouseX >= x && mouseX < x + 16 && mouseY >= y + 2 && mouseY < y + 18) {
                    graphics.renderTooltip(font, costs.get(icon), mouseX, mouseY);
                }
            }
            graphics.drawString(font, font.plainSubstrByWidth(professionName(lesson.profession()).getString(), textWidth),
                    left + 52, y + 2, MedievalGui.INK, false);
            MutableComponent cost = Component.empty();
            for (int option = 0; option < costs.size(); option++) {
                if (option > 0) cost.append(Component.translatable(PROFESSION + "or"));
                cost.append(costs.get(option).getCount() + " × ").append(costs.get(option).getHoverName());
            }
            graphics.drawString(font, font.plainSubstrByWidth(cost.getString(), textWidth), left + 52, y + 11,
                    lesson.affordable() ? MedievalGui.INK_SOFT : MedievalGui.CRIMSON, false);
        }
        int headingY = rowY(offer.lessons().size());
        MedievalGui.ink(graphics, font, Component.translatable(PROFESSION + "known_heading", offer.known().size(),
                offer.maxProfessions()), left + 14, headingY + 6, MedievalGui.CRIMSON);
        if (offer.known().isEmpty()) {
            MedievalGui.ink(graphics, font, Component.translatable(PROFESSION + "none_known"), left + 14,
                    rowY(knownStart()) + 6, MedievalGui.INK_SOFT);
        }
        for (int index = 0; index < offer.known().size() && knownStart() + index < MAX_ROWS; index++) {
            var known = offer.known().get(index);
            int y = rowY(knownStart() + index);
            graphics.drawString(font, professionName(known.profession()), left + 14, y + 2, MedievalGui.INK, false);
            graphics.drawString(font, Component.translatable(PROFESSION + "rank", known.xp() / 100, known.xp()),
                    left + 14, y + 11, MedievalGui.INK_SOFT, false);
        }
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

    private void switchTab(boolean toBuying, boolean toLearning) {
        buying = toBuying;
        learning = toLearning;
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
        MedievalGui.divider(graphics, left + 12, top + 39, panelWidth - 24);
        if (learning) {
            for (int row = 0; row < offer.lessons().size(); row++) {
                int y = rowY(row);
                MedievalGui.stripe(graphics, left + 10, y, panelWidth - 20, ROW, row);
                MedievalGui.inset(graphics, left + 12, y + 1, 18, 18);
                MedievalGui.inset(graphics, left + 30, y + 1, 18, 18);
            }
            for (int row = 0; row < offer.known().size() && knownStart() + row < MAX_ROWS; row++) {
                MedievalGui.stripe(graphics, left + 10, rowY(knownStart() + row), panelWidth - 20, ROW, row);
            }
        } else {
            MedievalGui.inset(graphics, left + panelWidth - 62, top + 17, 30, 18);
            for (int row = 0; row < shownRows(); row++) {
                int y = rowY(row);
                MedievalGui.stripe(graphics, left + 10, y, panelWidth - 20, ROW, row);
                MedievalGui.inset(graphics, left + 12, y + 1, 18, 18);
            }
        }
        MedievalGui.divider(graphics, left + 12, top + panelHeight - 45, panelWidth - 24);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        if (learning) {
            renderLessons(graphics, mouseX, mouseY);
            renderFunds(graphics);
            return;
        }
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
        renderFunds(graphics);
    }

    private void renderFunds(GuiGraphics graphics) {
        int fundsY = top + panelHeight - 36;
        var funds = Component.translatable(KEY + "funds", "");
        MedievalGui.ink(graphics, font, funds, left + 14, fundsY + 1);
        MedievalGui.coins(graphics, font, offer.funds(), left + 14 + font.width(funds), fundsY, MedievalGui.INK);
        if (!hasShop()) return;
        var capital = Component.translatable(KEY + "capital", "");
        MedievalGui.ink(graphics, font, capital, left + 14, fundsY + 14, MedievalGui.INK_SOFT);
        MedievalGui.coins(graphics, font, offer.capital(), left + 14 + font.width(capital), fundsY + 13, MedievalGui.INK_SOFT);
    }
}
