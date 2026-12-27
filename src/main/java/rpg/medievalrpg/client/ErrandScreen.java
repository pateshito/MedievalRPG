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
    /** With a fourth line, for where the errand leads, when the screen has room for it. */
    private static final int ROOMY_ROW = 47;
    private boolean roomy;
    /** Guild contracts have two more lines: the rank and reputation, and why they cannot be taken yet. */
    private static final int CONTRACT_ROW = 54;
    /** Width of the guild header's buttons, with their gaps. */
    private int guildButtons;
    /** The guild header (guild, rank, reputation) wrapped to fit beside its buttons. */
    private List<net.minecraft.util.FormattedCharSequence> guildLines = List.of();
    private static final String[] RANKS = {"E", "D", "C", "B", "A", "S", "SS"};
    /** Board filter: hide the contracts the player cannot take yet. Kept while the game runs. */
    private static boolean onlyAvailable;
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
        if (journal.guild().isPresent() && journal.guild().get().board()) return Component.translatable("guild.medievalrpg.board");
        return journal.villager().isEmpty() ? Component.translatable(KEY + "journal")
                : Component.translatable(KEY + "from", journal.villager());
    }

    private boolean showsOffers() {
        return journal.entityId() != -1;
    }

    private List<ErrandPackets.View> offers() {
        if (!onlyAvailable) return journal.offers();
        return journal.offers().stream().filter(view -> view.problem().isEmpty()).toList();
    }

    private int row() {
        if (journal.guild().isPresent()) return CONTRACT_ROW;
        return roomy ? ROOMY_ROW : ROW;
    }

    /** Height of the guild header, as many lines as it needs but at least as tall as its buttons. */
    private int guildHeight() {
        return journal.guild().isPresent() ? Math.max(22, guildLines.size() * 10 + 6) : 0;
    }

    private Component guildLine() {
        var guild = journal.guild().orElseThrow();
        Component line = guild.member()
                ? guild.next() < 0 ? Component.translatable("guild.medievalrpg.rank_top", rank(guild.rank()), guild.reputation())
                : Component.translatable("guild.medievalrpg.rank", rank(guild.rank()), guild.reputation(), guild.next())
                : Component.translatable("guild.medievalrpg.not_member");
        if (!guild.theme().isEmpty()) {
            line = Component.translatable("guild.medievalrpg.theme." + guild.theme()).append(" · ").append(line);
        }
        return line;
    }

    private static String rank(int index) {
        return RANKS[Math.clamp(index, 0, RANKS.length - 1)];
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
        int sections = (showsOffers() ? 1 : 0) + 1;
        int count = Math.max(1, offers().size()) * (showsOffers() ? 1 : 0)
                + Math.max(1, journal.mine().size());
        roomy = 40 + sections * 16 + count * ROOMY_ROW + 14 <= height - 8
                && journal.mine().stream().anyMatch(view -> view.contract() || ErrandClient.way(view.id()) != null);
        int preferredWidth = journal.guild().isPresent() ? 360 : 320;
        guildButtons = journal.guild().isPresent() ? 64 + 8 + 52 + (journal.guild().get().board() ? 78 : 0) : 0;
        guildLines = journal.guild().isPresent()
                ? font.split(guildLine(), Math.min(width - 8, preferredWidth) - 32 - guildButtons) : List.of();
        int guildHeight = guildHeight();
        layout(preferredWidth, 40 + guildHeight + sections * 16 + count * row() + 14);
        int maxRows = Math.max(1, (panelHeight - 40 - guildHeight - sections * 16) / row());
        int y = top + 24;
        if (journal.guild().isPresent()) {
            var guild = journal.guild().get();
            int buttonX = left + panelWidth - 16;
            buttonX -= 64;
            guildButton(Component.translatable("guild.medievalrpg." + (guild.member() ? "leave" : "join")),
                    guild.member() ? ErrandPackets.LEAVE : ErrandPackets.JOIN, buttonX, y);
            buttonX -= 52;
            var hall = guildButton(Component.translatable("guild.medievalrpg.hall"), ErrandPackets.HALL, buttonX, y);
            hall.setWidth(48);
            hall.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("guild.medievalrpg.hall.hint")));
            if (guild.board()) {
                buttonX -= 78;
                guildButton(Component.translatable("guild.medievalrpg.class_quests"), ErrandPackets.CLASS_QUESTS, buttonX, y)
                        .setWidth(74);
            }
            y += guildHeight;
        }
        if (showsOffers()) {
            if (journal.guild().isPresent()) {
                var filter = button(Component.translatable("guild.medievalrpg.filter." + (onlyAvailable ? "available" : "all")),
                        ignored -> {
                            onlyAvailable = !onlyAvailable;
                            rebuildWidgets();
                        }, left + panelWidth - 16 - 110, y, 110, 14);
                filter.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.translatable("guild.medievalrpg.filter.hint")));
            }
            y += 16;
            if (offers().isEmpty()) {
                y += row();
            }
            for (var view : offers()) {
                if (rows.size() >= maxRows) break;
                rows.add(new Row(view, true, y));
                var accept = action(Component.translatable(KEY + "accept"), view, ErrandPackets.ACCEPT, y, 0);
                accept.active = !waiting && mine() < journal.maxActive() && view.problem().isEmpty();
                if (!view.problem().isEmpty()) {
                    accept.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                            Component.translatable(KEY + "problem." + view.problem())));
                }
                y += row();
            }
        }
        y += 16;
        for (var view : journal.mine()) {
            if (rows.size() >= maxRows) break;
            rows.add(new Row(view, false, y));
            var turnIn = action(Component.translatable(KEY + "turn_in"), view, ErrandPackets.TURN_IN, y, 0);
            turnIn.active = !waiting && view.ready();
            action(Component.translatable(KEY + "abandon"), view, ErrandPackets.ABANDON, y, 1).active = !waiting;
            y += row();
        }
    }

    private MedievalButton guildButton(Component label, int action, int x, int y) {
        var button = button(label, ignored -> {
            waiting = true;
            rebuildWidgets();
            PacketDistributor.sendToServer(new ErrandPackets.Action(new java.util.UUID(0, 0), action));
        }, x, y, 64, 16);
        button.active = !waiting;
        return button;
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
        if (journal.guild().isPresent()) {
            int lineY = y + 4;
            for (var line : guildLines) {
                graphics.drawString(font, line, x, lineY, MedievalGui.INK, false);
                lineY += 10;
            }
            y += guildHeight();
        }
        if (showsOffers()) {
            graphics.drawString(font, Component.translatable(journal.guild().isPresent() ? "guild.medievalrpg.contracts"
                    : KEY + "offers"), x, y + 2, MedievalGui.CRIMSON, false);
            y += 16;
            if (offers().isEmpty()) {
                graphics.drawString(font, Component.translatable(journal.guild().isPresent() ? "guild.medievalrpg.no_contracts"
                        : KEY + "no_offers"), x + 4, y + 6, MedievalGui.INK_SOFT, false);
                y += row();
            } else {
                y += row() * (int) rows.stream().filter(Row::offer).count();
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
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), textWidth), textX, y + 2,
                view.contract() && !view.problem().isEmpty() && row.offer() ? MedievalGui.INK_SOFT : MedievalGui.INK, false);
        Component reward = Component.translatable(KEY + "reward", TradeScreen.money(view.copper()), view.xp());
        int lineY = y + 13;
        graphics.drawString(font, font.plainSubstrByWidth(reward.getString(), textWidth), textX, lineY, MedievalGui.INK_SOFT, false);
        // Of a contract already taken, where it leads matters more than the rank it asked for.
        var way = row.offer() ? null : ErrandClient.way(view.id());
        if (way != null) {
            lineY += 10;
            graphics.drawString(font, font.plainSubstrByWidth(way.getString(), textWidth), textX, lineY, MedievalGui.CRIMSON, false);
        } else if (view.contract()) {
            lineY += 10;
            var standing = Component.translatable("guild.medievalrpg.contract_rank", rank(view.rank()), view.reputation());
            graphics.drawString(font, font.plainSubstrByWidth(standing.getString(), textWidth), textX, lineY,
                    MedievalGui.INK_SOFT, false);
        }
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
        lineY += 11;
        graphics.drawString(font, font.plainSubstrByWidth(status.getString(), textWidth), textX, lineY, colour, false);
        // Why a contract cannot be taken yet, instead of only a greyed-out button.
        if (row.offer() && !view.problem().isEmpty()) {
            var problem = Component.translatable(KEY + "problem." + view.problem());
            graphics.drawString(font, font.plainSubstrByWidth(problem.getString(), panelWidth - 16 - (textX - left)),
                    textX, lineY + 10, MedievalGui.CRIMSON, false);
        }
    }

    private int secondsLeft(ErrandPackets.View view) {
        if (view.secondsLeft() < 0) return -1;
        return (int) Math.max(0, view.secondsLeft() - (Util.getMillis() - received) / 1000);
    }

    private static String clock(int seconds) {
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
