package rpg.medievalrpg.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.ErrandPackets;
import rpg.medievalrpg.npc.NpcErrands;

import java.util.ArrayList;
import java.util.List;

/**
 * Errand journal. Opened from a villager it shows first what that villager offers, with a button to accept; below are
 * the player's own errands, with their progress, a button to hand in and one to give up. The times count down here
 * from the moment the server sent them; the server alone decides when an errand expires.
 */
final class ErrandScreen extends MedievalScreen {
    private static final String KEY = "errand.medievalrpg.";
    private static final int ROW = 40;
    private ErrandPackets.Journal journal;
    private long received;
    private boolean waiting;
    /** Each row drawn, in order: an offer or one of the player's errands. */
    private final List<Row> rows = new ArrayList<>();

    private record Row(ErrandPackets.View view, boolean offer, int y) {}

    ErrandScreen(ErrandPackets.Journal journal) {
        super(title(journal));
        this.journal = journal;
        this.received = Util.getMillis();
    }

    private static Component title(ErrandPackets.Journal journal) {
        return journal.villager().isEmpty() ? Component.translatable(KEY + "journal")
                : Component.translatable(KEY + "from", journal.villager());
    }

    void update(ErrandPackets.Journal next) {
        journal = next;
        received = Util.getMillis();
        waiting = false;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        rows.clear();
        int sections = (journal.entityId() >= 0 ? 1 : 0) + 1;
        int count = Math.max(1, journal.offers().size()) * (journal.entityId() >= 0 ? 1 : 0)
                + Math.max(1, journal.mine().size());
        layout(320, 40 + sections * 16 + count * ROW + 14);
        int maxRows = Math.max(1, (panelHeight - 40 - sections * 16) / ROW);
        int y = top + 24;
        if (journal.entityId() >= 0) {
            y += 16;
            if (journal.offers().isEmpty()) {
                y += ROW;
            }
            for (var view : journal.offers()) {
                if (rows.size() >= maxRows) break;
                rows.add(new Row(view, true, y));
                var accept = action(Component.translatable(KEY + "accept"), view, ErrandPackets.ACCEPT, y, 0);
                accept.active = !waiting && mine() < journal.maxActive();
                y += ROW;
            }
        }
        y += 16;
        for (var view : journal.mine()) {
            if (rows.size() >= maxRows) break;
            rows.add(new Row(view, false, y));
            var turnIn = action(Component.translatable(KEY + "turn_in"), view, ErrandPackets.TURN_IN, y, 0);
            turnIn.active = !waiting && view.ready();
            action(Component.translatable(KEY + "abandon"), view, ErrandPackets.ABANDON, y, 1).active = !waiting;
            y += ROW;
        }
    }

    private int mine() {
        return journal.mine().size();
    }

    /** A button at the right end of a row; {@code slot} 0 is the upper one, 1 the lower. */
    private MedievalButton action(Component label, ErrandPackets.View view, int action, int y, int slot) {
        return button(label, ignored -> {
            waiting = true;
            rebuildWidgets();
            PacketDistributor.sendToServer(new ErrandPackets.Action(view.id(), action));
        }, left + panelWidth - 16 - 64, y + 2 + slot * 18, 64, 16);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = left + 16;
        int y = top + 24;
        if (journal.entityId() >= 0) {
            graphics.drawString(font, Component.translatable(KEY + "offers"), x, y + 2, MedievalGui.CRIMSON, false);
            y += 16;
            if (journal.offers().isEmpty()) {
                graphics.drawString(font, Component.translatable(KEY + "no_offers"), x + 4, y + 6, MedievalGui.INK_SOFT, false);
                y += ROW;
            } else {
                y += ROW * (int) rows.stream().filter(Row::offer).count();
            }
            MedievalGui.divider(graphics, left + 12, y - 4, panelWidth - 24);
        }
        graphics.drawString(font, Component.translatable(KEY + "mine", mine(), journal.maxActive()), x, y + 2,
                MedievalGui.CRIMSON, false);
        if (journal.mine().isEmpty()) {
            graphics.drawString(font, Component.translatable(KEY + "none"), x + 4, y + 22, MedievalGui.INK_SOFT, false);
        }
        for (var row : rows) renderRow(graphics, row, mouseX, mouseY);
    }

    private void renderRow(GuiGraphics graphics, Row row, int mouseX, int mouseY) {
        var view = row.view();
        int x = left + 16;
        int y = row.y();
        MedievalGui.itemFrame(graphics, x, y + 2);
        graphics.renderItem(view.icon(), x + 3, y + 5);
        int textX = x + 26;
        int textWidth = panelWidth - 16 - 64 - 8 - (textX - left);
        boolean travel = view.type().equals("explore") || view.type().equals("visit");
        var title = Component.translatable(KEY + "title." + view.type(), view.count(),
                travel ? Component.literal(view.label()) : Component.translatable(view.label()));
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), textWidth), textX, y + 2, MedievalGui.INK, false);
        var reward = Component.translatable(KEY + "reward", TradeScreen.money(view.copper()), view.xp());
        graphics.drawString(font, reward, textX, y + 13, MedievalGui.INK_SOFT, false);
        Component status;
        int colour = MedievalGui.INK_SOFT;
        int seconds = secondsLeft(view);
        if (row.offer()) {
            status = Component.translatable(KEY + "expires", clock(seconds));
        } else {
            var state = NpcErrands.State.values()[Math.clamp(view.state(), 0, NpcErrands.State.values().length - 1)];
            status = Component.translatable(KEY + "status." + state.name().toLowerCase(java.util.Locale.ROOT),
                    view.progress(), view.count(), view.giver());
            if (view.ready()) colour = 0xFF2E7D32;
            if (seconds >= 0) {
                status = Component.translatable(KEY + "with_deadline", status, clock(seconds));
            }
        }
        graphics.drawString(font, font.plainSubstrByWidth(status.getString(), textWidth), textX, y + 24, colour, false);
    }

    private int secondsLeft(ErrandPackets.View view) {
        if (view.secondsLeft() < 0) return -1;
        return (int) Math.max(0, view.secondsLeft() - (Util.getMillis() - received) / 1000);
    }

    private static String clock(int seconds) {
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
