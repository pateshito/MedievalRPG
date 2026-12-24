package rpg.medievalrpg.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.PartyPackets;
import rpg.medievalrpg.party.Parties;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** The party: who is in it, who may be asked to join and, if somebody asks, whether to go with them. */
final class PartyScreen extends MedievalScreen {
    private static final String KEY = "party.medievalrpg.";
    private static final int ROW = 23, ROWS = 6;
    private record Guest(UUID id, String name) {}

    private PartyPackets.State state = PartyPackets.shown();
    private List<Guest> guests = List.of();
    private int page;

    PartyScreen() {
        super(Component.translatable(KEY + "title"));
    }

    private void act(int action, UUID who) {
        PacketDistributor.sendToServer(new PartyPackets.Act(action, who));
    }

    private boolean member(UUID id) {
        return state.members().stream().anyMatch(member -> member.id().equals(id));
    }

    private boolean leads() {
        return state.members().isEmpty() || state.members().getFirst().id().equals(minecraft.player.getUUID());
    }

    private List<Guest> online() {
        return minecraft.getConnection().getOnlinePlayers().stream().map(info -> new Guest(info.getProfile().getId(), info.getProfile().getName()))
                .filter(guest -> !guest.id().equals(minecraft.player.getUUID()) && !member(guest.id())).sorted(Comparator.comparing(Guest::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    @Override
    protected void init() {
        layout(372, ROWS * ROW + 82);
        guests = online();
        int half = (panelWidth - 32) / 2, right = left + 20 + half, y = top + 32;
        for (int i = 1; i < state.members().size() && leads(); i++) {
            var id = state.members().get(i).id();
            button(Component.literal("✕"), pressed -> act(PartyPackets.KICK, id), left + 12 + half - 22, y + i * ROW, 18, 18).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(KEY + "kick")));
        }
        page = Math.clamp(page, 0, Math.max(0, (guests.size() - 1) / ROWS));
        boolean room = leads() && state.members().size() < Parties.MOST;
        for (int i = 0; i < ROWS && page * ROWS + i < guests.size(); i++) {
            var id = guests.get(page * ROWS + i).id();
            button(Component.translatable(KEY + "invite"), pressed -> {
                act(PartyPackets.INVITE, id);
                pressed.active = false;
            }, right + half - 60, y + i * ROW, 56, 18).active = room;
        }
        int foot = top + panelHeight - 30;
        if (!state.invitedBy().isEmpty()) {
            button(Component.translatable(KEY + "accept"), pressed -> act(PartyPackets.ACCEPT, Util.NIL_UUID), left + panelWidth - 172, foot, 78, 20);
            button(Component.translatable(KEY + "decline"), pressed -> act(PartyPackets.DECLINE, Util.NIL_UUID), left + panelWidth - 90, foot, 78, 20);
            return;
        }
        if (!state.members().isEmpty()) button(Component.translatable(KEY + "leave"), pressed -> act(PartyPackets.LEAVE, Util.NIL_UUID), left + 12, foot, 100, 20);
        button(Component.translatable("gui.done"), pressed -> onClose(), left + panelWidth / 2 - 44, foot, 88, 20);
        if (guests.size() > ROWS) {
            button(Component.literal("‹"), pressed -> turn(-1), left + panelWidth - 62, foot, 24, 20).active = page > 0;
            button(Component.literal("›"), pressed -> turn(1), left + panelWidth - 36, foot, 24, 20).active = (page + 1) * ROWS < guests.size();
        }
    }

    private void turn(int by) {
        page += by;
        rebuildWidgets();
    }

    @Override
    public void tick() {
        var next = PartyPackets.shown();
        // The bars move by themselves; the buttons only change with the people.
        boolean same = next.invitedBy().equals(state.invitedBy()) && next.members().stream().map(PartyPackets.Member::id).toList().equals(state.members().stream().map(PartyPackets.Member::id).toList());
        state = next;
        if (!same || !online().equals(guests)) rebuildWidgets();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        int half = (panelWidth - 32) / 2;
        MedievalGui.inset(graphics, left + 12, top + 28, half, ROWS * ROW + 6);
        MedievalGui.inset(graphics, left + 20 + half, top + 28, half, ROWS * ROW + 6);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int half = (panelWidth - 32) / 2, right = left + 20 + half, y = top + 32;
        MedievalGui.centered(graphics, font, Component.translatable(KEY + "yours", state.members().size(), Parties.MOST), left + 12 + half / 2, top + 17, MedievalGui.CRIMSON);
        MedievalGui.centered(graphics, font, Component.translatable(KEY + "others"), right + half / 2, top + 17, MedievalGui.CRIMSON);
        if (state.members().isEmpty()) MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "empty"), left + 12 + half / 2, y + 8, half - 16, MedievalGui.INK_SOFT);
        if (guests.isEmpty()) MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "nobody"), right + half / 2, y + 8, half - 16, MedievalGui.INK_SOFT);
        for (int i = 0; i < state.members().size(); i++) {
            var member = state.members().get(i);
            var shown = new PartyPackets.Member(member.id(), (i == 0 ? "★ " : "") + member.name() + (member.level() == 0 ? "" : "  " + Component.translatable("hud.medievalrpg.level", member.level()).getString()), member.distance(), member.health(), member.most(), member.level());
            PartyClient.row(graphics, shown, left + 14, y + i * ROW, half - (i > 0 && leads() ? 26 : 6), false);
        }
        for (int i = 0; i < ROWS && page * ROWS + i < guests.size(); i++) {
            graphics.drawString(font, font.plainSubstrByWidth(guests.get(page * ROWS + i).name(), half - 72), right + 6, y + i * ROW + 5, MedievalGui.INK, false);
        }
        if (!state.invitedBy().isEmpty()) graphics.drawString(font, font.plainSubstrByWidth(Component.translatable(KEY + "asks", state.invitedBy()).getString(), panelWidth - 190), left + 14, top + panelHeight - 24, MedievalGui.CRIMSON, false);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (PartyClient.OPEN.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
