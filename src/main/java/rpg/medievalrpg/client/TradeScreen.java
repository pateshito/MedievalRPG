package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.TradePackets;
import rpg.medievalrpg.player.training.ProfessionPerks;
import rpg.medievalrpg.player.training.TrainingTrack;

import java.util.List;

/**
 * A merchant's counter: buy and sell tabs with coin prices, plus a profession tab for settlement masters.
 * Layout, from the top: title cloth, bookmark tabs, a line that says what the tab is for, the quantity selector,
 * the list of goods, then the player's and the merchant's money and a hint.
 */
final class TradeScreen extends MedievalScreen {
    private static final String KEY = "trade.medievalrpg.";
    private static final String PROFESSION = "profession.medievalrpg.";
    private static final int WIDTH = 240;
    private static final int HEIGHT = 218;
    private static final int ROW = 24;
    private static final int KNOWN_ROW = 20;
    private static final int ROW_BUTTON = 58;
    /** Height of the money and hint area at the bottom, frame included. */
    private static final int FOOTER = 56;
    private TradePackets.Offer offer;
    private boolean buying = true;
    /** Third tab: professions the resident teaches and the ones the player knows. */
    private boolean learning;
    /** Fourth tab: services such as repairs, healing or a room. */
    private boolean hiring;
    private int quantity = 1;
    private boolean waiting;
    private int scroll;

    TradeScreen(TradePackets.Offer offer) {
        super(Component.translatable(KEY + "title"));
        this.offer = offer;
        learning = !hasShop() && !offer.lessons().isEmpty();
        hiring = !hasShop() && offer.lessons().isEmpty() && !offer.services().isEmpty();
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

    // ---- layout

    private int innerLeft() {
        return left + 12;
    }

    private int innerWidth() {
        return panelWidth - 24;
    }

    private int tabsY() {
        return top + 14;
    }

    private int quantityY() {
        return top + 46;
    }

    private int listY() {
        return learning || hiring ? top + 46 : top + 62;
    }

    private int listHeight() {
        return top + panelHeight - FOOTER - listY();
    }

    private int footerY() {
        return top + panelHeight - FOOTER + 4;
    }

    private int rowY(int row) {
        return listY() + 2 + row * ROW;
    }

    private int visibleRows() {
        return Math.max(1, (listHeight() - 4) / ROW);
    }

    private int shownRows() {
        return Math.max(0, Math.min(entries().size() - scroll, visibleRows()));
    }

    private int maxScroll() {
        return Math.max(0, entries().size() - visibleRows());
    }

    private List<TradePackets.Entry> entries() {
        return buying ? offer.sells() : offer.buys();
    }

    @Override
    protected void init() {
        layout(WIDTH, HEIGHT);
        int tabX = innerLeft();
        if (hasShop()) {
            tabX = tab(Component.translatable(KEY + "tab_buy"), tabX, buying && !learning && !hiring, () -> switchTab(true, false, false));
            tabX = tab(Component.translatable(KEY + "tab_sell"), tabX, !buying && !learning && !hiring, () -> switchTab(false, false, false));
        }
        if (!offer.services().isEmpty()) {
            tabX = tab(Component.translatable(KEY + "tab_services"), tabX, hiring, () -> switchTab(buying, false, true));
        }
        if (!offer.lessons().isEmpty()) {
            tab(Component.translatable(KEY + "tab_learn"), tabX, learning, () -> switchTab(buying, true, false));
        }
        if (learning) {
            initLessons();
        } else if (hiring) {
            initServices();
        } else {
            scroll = Math.clamp(scroll, 0, maxScroll());
            int qx = innerLeft() + font.width(Component.translatable(KEY + "quantity")) + 6;
            button(Component.literal("−"), button -> changeQuantity(-step()), qx, quantityY(), 12, 12)
                    .active = quantity > 1;
            button(Component.literal("+"), button -> changeQuantity(step()), qx + 38, quantityY(), 12, 12)
                    .active = quantity < 64;
            var entries = entries();
            for (int row = 0; row < shownRows(); row++) {
                int index = scroll + row;
                var entry = entries.get(index);
                var verb = Component.translatable(KEY + (buying ? "tab_buy" : "tab_sell"));
                Component label = quantity == 1 ? verb : Component.empty().append(verb).append(" ×" + quantity);
                var button = button(label, pressed -> request(index), innerLeft() + innerWidth() - ROW_BUTTON - 8,
                        rowY(row) + 4, ROW_BUTTON, 16);
                button.active = !waiting && reason(entry) == null;
                var reason = reason(entry);
                var total = Component.translatable(KEY + (buying ? "total_cost" : "total_gain"), money(entry.price() * quantity));
                button.setTooltip(Tooltip.create(reason == null ? total
                        : Component.empty().append(reason).append("\n").append(total)));
            }
        }
        button(Component.translatable(KEY + "close"), button -> onClose(), innerLeft() + innerWidth() - 46,
                footerY() + 8, 46, 16);
    }

    /** Adds a bookmark tab and returns where the next one starts. */
    private int tab(Component label, int x, boolean chosen, Runnable action) {
        int width = font.width(label) + 16;
        button(label, button -> action.run(), x, tabsY(), width, 15).tab(chosen);
        return x + width + 3;
    }

    // ---- services tab

    private int serviceRows() {
        return Math.min(offer.services().size(), visibleRows());
    }

    private void initServices() {
        for (int index = 0; index < serviceRows(); index++) {
            var service = offer.services().get(index);
            int chosen = index;
            var button = button(Component.translatable(KEY + "hire"), pressed -> sendHire(chosen),
                    innerLeft() + innerWidth() - ROW_BUTTON - 4, rowY(index) + 4, ROW_BUTTON, 16);
            button.active = !waiting && service.problem().isEmpty();
            button.setTooltip(Tooltip.create(service.problem().isEmpty()
                    ? Component.translatable("service.medievalrpg." + service.id() + ".hint")
                    : Component.translatable("service.medievalrpg.problem." + service.problem())));
        }
    }

    private void sendHire(int index) {
        if (waiting) return;
        waiting = true;
        PacketDistributor.sendToServer(new TradePackets.Hire(offer.token(), index));
        rebuildWidgets();
    }

    private void renderServices(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = innerLeft();
        int textWidth = innerWidth() - ROW_BUTTON - 4 - 25 - 4;
        for (int index = 0; index < serviceRows(); index++) {
            var service = offer.services().get(index);
            int y = rowY(index);
            graphics.renderItem(service.icon(), x + 4, y + 4);
            var name = Component.translatable("service.medievalrpg." + service.id());
            graphics.drawString(font, font.plainSubstrByWidth(name.getString(), textWidth), x + 25, y + 4,
                    MedievalGui.INK, false);
            if (service.problem().startsWith("nothing_")) {
                var reason = Component.translatable("service.medievalrpg.problem." + service.problem());
                graphics.drawString(font, font.plainSubstrByWidth(reason.getString(), textWidth), x + 25, y + 14,
                        MedievalGui.INK_SOFT, false);
            } else {
                MedievalGui.coins(graphics, font, service.price(), x + 25, y + 14,
                        service.problem().isEmpty() ? MedievalGui.INK_SOFT : MedievalGui.CRIMSON);
            }
            if (mouseX >= x + 3 && mouseX < x + 21 && mouseY >= y + 3 && mouseY < y + 21 && !service.icon().isEmpty()) {
                graphics.renderTooltip(font, service.icon(), mouseX, mouseY);
            }
        }
    }

    // ---- professions tab

    private static Component professionName(String id) {
        return Component.translatable("training.medievalrpg." + id);
    }

    private boolean knows(String profession) {
        return offer.known().stream().anyMatch(known -> known.profession().equals(profession));
    }

    private int lessonRows() {
        return Math.min(offer.lessons().size(), Math.max(1, (listHeight() - 18 - KNOWN_ROW) / ROW));
    }

    private int knownHeadingY() {
        return rowY(lessonRows()) + 4;
    }

    private int knownY(int index) {
        return knownHeadingY() + 13 + index * KNOWN_ROW;
    }

    private int knownRows() {
        int room = (listY() + listHeight() - knownHeadingY() - 13) / KNOWN_ROW;
        return Math.max(0, Math.min(offer.known().size(), room));
    }

    private void initLessons() {
        for (int index = 0; index < lessonRows(); index++) {
            var lesson = offer.lessons().get(index);
            boolean known = knows(lesson.profession());
            Component reason = known ? Component.translatable(PROFESSION + "already_known", professionName(lesson.profession()))
                    : offer.known().size() >= offer.maxProfessions() ? Component.translatable(PROFESSION + "no_slot_hint", offer.maxProfessions())
                    : !lesson.affordable() ? Component.translatable(PROFESSION + "missing_items_hint") : null;
            var button = button(Component.translatable(PROFESSION + (known ? "known_button" : "learn_button")),
                    pressed -> sendLearn(lesson.profession(), true), innerLeft() + innerWidth() - ROW_BUTTON - 4,
                    rowY(index) + 4, ROW_BUTTON, 16);
            button.active = !waiting && reason == null;
            button.setTooltip(Tooltip.create(reason != null ? reason : Component.translatable(PROFESSION + "learn_hint")));
        }
        for (int index = 0; index < knownRows(); index++) {
            var known = offer.known().get(index);
            var button = button(Component.translatable(PROFESSION + "forget_button"),
                    pressed -> sendLearn(known.profession(), false), innerLeft() + innerWidth() - ROW_BUTTON - 4,
                    knownY(index) + 2, ROW_BUTTON, 16);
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
        int x = innerLeft();
        int textWidth = innerWidth() - ROW_BUTTON - 4 - 44 - 4;
        if (offer.lessons().isEmpty()) {
            MedievalGui.ink(graphics, font, Component.translatable(PROFESSION + "teaches_nothing"), x + 4, rowY(0) + 8,
                    MedievalGui.INK_SOFT);
        }
        for (int index = 0; index < lessonRows(); index++) {
            var lesson = offer.lessons().get(index);
            int y = rowY(index);
            var costs = lesson.costs();
            for (int icon = 0; icon < Math.min(2, costs.size()); icon++) {
                int ix = x + 3 + icon * 19;
                graphics.renderItem(costs.get(icon), ix + 1, y + 4);
                graphics.renderItemDecorations(font, costs.get(icon), ix + 1, y + 4);
                if (mouseX >= ix && mouseX < ix + 18 && mouseY >= y + 3 && mouseY < y + 21) {
                    graphics.renderTooltip(font, costs.get(icon), mouseX, mouseY);
                }
            }
            graphics.drawString(font, font.plainSubstrByWidth(professionName(lesson.profession()).getString(), textWidth),
                    x + 44, y + 4, MedievalGui.INK, false);
            MutableComponent cost = Component.translatable(PROFESSION + "offering");
            for (int option = 0; option < costs.size(); option++) {
                if (option > 0) cost.append(Component.translatable(PROFESSION + "or"));
                cost.append(costs.get(option).getCount() + " ").append(costs.get(option).getHoverName());
            }
            graphics.drawString(font, font.plainSubstrByWidth(cost.getString(), textWidth), x + 44, y + 14,
                    lesson.affordable() ? MedievalGui.INK_SOFT : MedievalGui.CRIMSON, false);
        }
        int headingY = knownHeadingY();
        MedievalGui.rule(graphics, x, headingY - 3, innerWidth());
        MedievalGui.ink(graphics, font, Component.translatable(PROFESSION + "known_heading", offer.known().size(),
                offer.maxProfessions()), x + 2, headingY + 1, MedievalGui.CRIMSON);
        if (offer.known().isEmpty()) {
            MedievalGui.ink(graphics, font, Component.translatable(PROFESSION + "none_known"), x + 4, knownY(0) + 5,
                    MedievalGui.INK_SOFT);
        }
        for (int index = 0; index < knownRows(); index++) {
            var known = offer.known().get(index);
            int y = knownY(index);
            graphics.drawString(font, professionName(known.profession()), x + 4, y + 1, MedievalGui.INK, false);
            var line = Component.translatable(PROFESSION + "rank", known.xp() / 100, known.xp());
            TrainingTrack.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(known.profession()))
                    .ifSuccess(track -> line.append(" · ").append(ProfessionPerks.describe(track, known.xp())));
            graphics.drawString(font, font.plainSubstrByWidth(line.getString(), innerWidth() - ROW_BUTTON - 12),
                    x + 4, y + 11, MedievalGui.INK_SOFT, false);
        }
    }

    // ---- shop tabs

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int next = Math.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        if (!learning && !hiring && next != scroll) {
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

    private void switchTab(boolean toBuying, boolean toLearning, boolean toHiring) {
        buying = toBuying;
        learning = toLearning;
        hiring = toHiring;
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

    private Component reason(TradePackets.Entry entry) {
        if (entry.available() == TradePackets.Entry.REFUSED) {
            return Component.translatable(KEY + "refused");
        }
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

    /** Short text amount such as «1o 2p 3c», for tooltips and messages. */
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

    // ---- drawing

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        int x = innerLeft();
        int width = innerWidth();
        MedievalGui.rule(graphics, x, tabsY() + 15, width);
        if (!learning && !hiring) {
            int boxX = x + font.width(Component.translatable(KEY + "quantity")) + 6 + 14;
            MedievalGui.inset(graphics, boxX, quantityY(), 22, 12);
        }
        MedievalGui.inset(graphics, x, listY(), width, listHeight());
        if (hiring) {
            for (int row = 0; row < serviceRows(); row++) {
                int y = rowY(row);
                MedievalGui.stripe(graphics, x + 2, y, width - 4, ROW, row);
                MedievalGui.itemFrame(graphics, x + 3, y + 3);
            }
        } else if (learning) {
            for (int row = 0; row < lessonRows(); row++) {
                int y = rowY(row);
                MedievalGui.stripe(graphics, x + 2, y, width - 4, ROW, row);
                MedievalGui.itemFrame(graphics, x + 3, y + 3);
                MedievalGui.itemFrame(graphics, x + 22, y + 3);
            }
        } else {
            for (int row = 0; row < shownRows(); row++) {
                int y = rowY(row);
                MedievalGui.stripe(graphics, x + 2, y, width - 4, ROW, row);
                MedievalGui.itemFrame(graphics, x + 3, y + 3);
            }
            if (maxScroll() > 0) {
                int trackX = x + width - 6;
                int trackTop = listY() + 3;
                int trackHeight = listHeight() - 6;
                graphics.fill(trackX, trackTop, trackX + 3, trackTop + trackHeight, 0x40372519);
                int thumb = Math.max(10, trackHeight * visibleRows() / entries().size());
                int thumbTop = trackTop + (trackHeight - thumb) * scroll / maxScroll();
                graphics.fill(trackX, thumbTop, trackX + 3, thumbTop + thumb, MedievalGui.INK_SOFT);
            }
        }
        MedievalGui.rule(graphics, x, footerY(), width);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = innerLeft();
        String purpose = hiring ? "purpose_services" : learning ? "purpose_learn" : buying ? "purpose_buy" : "purpose_sell";
        var purposeText = Component.translatable(KEY + purpose, offer.maxProfessions());
        graphics.drawString(font, font.plainSubstrByWidth(purposeText.getString(), innerWidth()), x, top + 34,
                MedievalGui.INK_SOFT, false);
        if (hiring) {
            renderServices(graphics, mouseX, mouseY);
        } else if (learning) {
            renderLessons(graphics, mouseX, mouseY);
        } else {
            renderShop(graphics, mouseX, mouseY);
        }
        renderFooter(graphics);
    }

    private void renderShop(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = innerLeft();
        var quantityLabel = Component.translatable(KEY + "quantity");
        MedievalGui.ink(graphics, font, quantityLabel, x, quantityY() + 2);
        int boxX = x + font.width(quantityLabel) + 6 + 14;
        MedievalGui.centered(graphics, font, Component.literal(Integer.toString(quantity)), boxX + 11, quantityY() + 2,
                MedievalGui.INK);
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "quantity_hint"), boxX + 40, quantityY() + 2,
                MedievalGui.INK_SOFT);

        var entries = entries();
        if (entries.isEmpty()) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + (buying ? "nothing_for_sale" : "buys_nothing")),
                    x + 6, listY() + 8, MedievalGui.INK_SOFT);
        }
        int textWidth = innerWidth() - ROW_BUTTON - 8 - 25 - 4;
        for (int row = 0; row < shownRows(); row++) {
            var entry = entries.get(scroll + row);
            int y = rowY(row);
            graphics.renderItem(entry.item(), x + 4, y + 4);
            graphics.renderItemDecorations(font, entry.item(), x + 4, y + 4);
            String name = font.plainSubstrByWidth(entry.item().getHoverName().getString(), textWidth);
            graphics.drawString(font, name, x + 25, y + 4, MedievalGui.INK, false);
            int priceEnd = x + 25 + MedievalGui.coins(graphics, font, entry.price(), x + 25, y + 14, MedievalGui.INK_SOFT);
            int stockX = Math.max(priceEnd + 2, x + 72);
            MedievalGui.icon(graphics, MedievalGui.ICON_STOCK, stockX, y + 13);
            boolean refused = entry.available() == TradePackets.Entry.REFUSED;
            boolean none = entry.available() <= 0;
            var stock = refused ? Component.translatable(KEY + "refused_short")
                    : Component.translatable(KEY + (buying ? (none ? "sold_out" : "stock_left")
                    : (none ? "wants_none" : "wants_more")), entry.available());
            graphics.drawString(font, font.plainSubstrByWidth(stock.getString(), x + 25 + textWidth - stockX - 11),
                    stockX + 11, y + 14, none ? MedievalGui.CRIMSON : MedievalGui.INK_SOFT, false);
            if (mouseX >= x + 3 && mouseX < x + 21 && mouseY >= y + 3 && mouseY < y + 21) {
                graphics.renderTooltip(font, entry.item(), mouseX, mouseY);
            }
        }
    }

    private void renderFooter(GuiGraphics graphics) {
        int x = innerLeft();
        int y = footerY();
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "your_money"), x, y + 5, MedievalGui.INK_SOFT);
        MedievalGui.coins(graphics, font, offer.funds(), x, y + 17, MedievalGui.INK);
        if (hasShop()) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + "their_money"), x + 92, y + 5, MedievalGui.INK_SOFT);
            MedievalGui.coins(graphics, font, offer.capital(), x + 92, y + 17, MedievalGui.INK);
        }
        String hint = hiring ? KEY + "hint_services" : learning ? PROFESSION + "tab_hint"
                : KEY + (buying ? "hint_buy" : "hint_sell");
        MedievalGui.hint(graphics, font, Component.translatable(hint), x, y + 32, innerWidth());
    }
}
