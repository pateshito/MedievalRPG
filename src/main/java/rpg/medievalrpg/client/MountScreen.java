package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.dragon.DragonStage;
import rpg.medievalrpg.mount.Mount;
import rpg.medievalrpg.mount.MountKind;
import rpg.medievalrpg.networking.MountPackets;
import rpg.medievalrpg.networking.MountPackets.Info;

import java.util.UUID;

/** The stable: on the left all the mounts of the player, and on the right the chosen one, what it is like and what to ask of it. */
final class MountScreen extends MedievalScreen {
    private static final String KEY = "mount.medievalrpg.";
    private static final int ROW = 24, LIST = 150;

    private MountPackets.State state;
    @Nullable private UUID chosen;
    @Nullable private Mount portrait;
    private boolean sure;
    private int scroll;

    private MountScreen(MountPackets.State state) {
        super(Component.translatable(KEY + "stable"));
        take(state);
    }

    static void receive(MountPackets.State state) {
        var game = Minecraft.getInstance();
        if (game.screen instanceof MountScreen open) {
            open.take(state);
            open.rebuildWidgets();
        } else if (game.player != null && game.screen == null) {
            game.setScreen(new MountScreen(state));
        }
    }

    private void take(MountPackets.State state) {
        this.state = state;
        portrait = null;
        if (info() == null) chosen = state.mounts().stream().filter(Info::chosen).findFirst().or(() -> state.mounts().stream().findFirst()).map(Info::id).orElse(null);
    }

    @Nullable
    private Info info() {
        for (var one : state.mounts()) if (one.id().equals(chosen)) return one;
        return null;
    }

    private static MountKind kind(Info one) {
        return MountKind.values()[Math.floorMod(one.kind(), MountKind.values().length)];
    }

    @Override
    protected void init() {
        layout(400, 232);
        int foot = top + panelHeight - 28;
        button(Component.translatable("gui.done"), pressed -> onClose(), left + panelWidth - 12 - 62, foot, 62, 20);
        var one = info();
        if (one == null) return;
        int x = left + 18 + LIST;
        var call = button(Component.translatable(KEY + "call"), pressed -> {
            act(MountPackets.CALL);
            onClose();
        }, x, foot, 62, 20);
        call.active = one.state() != MountPackets.HEALING;
        call.setTooltip(Tooltip.create(Component.translatable(KEY + "call.about", MountClient.CALL.getTranslatedKeyMessage())));
        var send = button(Component.translatable(KEY + "send"), pressed -> act(MountPackets.SEND), x + 65, foot, 48, 20);
        send.active = one.state() == MountPackets.HERE || one.state() == MountPackets.AWAY;
        send.setTooltip(Tooltip.create(Component.translatable(KEY + "send.about")));
        button(Component.translatable(KEY + (sure ? "release_sure" : "release")), pressed -> {
            if (sure) act(MountPackets.RELEASE);
            sure = !sure;
            rebuildWidgets();
        }, x + 116, foot, 42, 20).setTooltip(Tooltip.create(Component.translatable(KEY + "release.about")));
    }

    private void act(int action) {
        if (chosen != null) PacketDistributor.sendToServer(new MountPackets.Act(action, chosen));
    }

    private int rows() {
        return (panelHeight - 58) / ROW;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.inset(graphics, left + 12, top + 16, LIST, panelHeight - 28);
        MedievalGui.inset(graphics, left + 18 + LIST, top + 16, panelWidth - LIST - 30, panelHeight - 50);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        graphics.drawString(font, Component.translatable(KEY + "count", state.mounts().size(), rpg.medievalrpg.mount.Stable.MOST), left + 18, top + panelHeight - 24, MedievalGui.INK_SOFT, false);
        for (int i = 0; i < rows() && i + scroll < state.mounts().size(); i++) row(graphics, state.mounts().get(i + scroll), top + 20 + i * ROW, mouseX, mouseY);
        var one = info();
        int x = left + 18 + LIST, wide = panelWidth - LIST - 30;
        if (one == null) {
            MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "empty"), x + wide / 2, top + 50, wide - 20, MedievalGui.INK_SOFT);
            return;
        }
        detail(graphics, one, x, top + 22, wide, mouseX, mouseY);
    }

    private void row(GuiGraphics graphics, Info one, int y, int mouseX, int mouseY) {
        int x = left + 16, wide = LIST - 8;
        boolean over = mouseX >= x && mouseX < x + wide && mouseY >= y && mouseY < y + ROW - 2, mine = one.id().equals(chosen);
        graphics.fill(x, y, x + wide, y + ROW - 2, mine ? MedievalGui.CRIMSON : over ? MedievalGui.GOLD : 0xFF8B6B47);
        graphics.fill(x + 1, y + 1, x + wide - 1, y + ROW - 3, one.state() == MountPackets.HEALING ? 0xFFE2C0A4 : 0xFFF3E3BE);
        graphics.blit(MountClient.icon(kind(one)), x + 3, y + 3, 16, 16, 0, 0, 32, 32, 32, 32);
        graphics.drawString(font, font.plainSubstrByWidth(one.name().getString(), wide - 26), x + 23, y + 3, MedievalGui.INK, false);
        var small = Component.translatable(KEY + "row", one.grade(), Component.translatable(KEY + "state." + one.state()));
        graphics.drawString(font, font.plainSubstrByWidth(small.getString(), wide - 26), x + 23, y + 12, one.state() == MountPackets.HEALING ? MedievalGui.CRIMSON : MedievalGui.INK_SOFT, false);
    }

    private void detail(GuiGraphics graphics, Info one, int x, int y, int wide, int mouseX, int mouseY) {
        var kind = kind(one);
        MedievalGui.centered(graphics, font, Component.literal(font.plainSubstrByWidth(one.name().getString(), wide - 10)), x + wide / 2, y, MedievalGui.CRIMSON);
        y += 13;
        var body = portrait(one, kind);
        if (body != null) {
            graphics.fill(x + 6, y, x + 86, y + 74, 0x30503018);
            // However large a dragon is, it fits.
            float most = kind.dragon() ? body.getBbHeight() * 1.9F : Math.max(kind.type().getHeight() * 1.25F, kind.type().getWidth() * 1.7F) * (one.baby() ? 0.6F : 1);
            InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x + 6, y, x + 86, y + 74, (int) (66 / most), 0.0625F, mouseX, mouseY, body);
        }
        int at = x + 92, line = y;
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "level_of", one.grade(), Mount.TOP), at, line);
        int needed = Mount.needed(one.grade());
        MedievalGui.bar(graphics, at, line + 10, wide - 100, 5, needed == 0 ? 1 : one.xp() / (double) needed);
        line += 19;
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "health", one.health(), one.most()), at, line, MedievalGui.INK_SOFT);
        line += 12;
        String[] talents = {"speed", "health_talent", "jump"};
        // A dragon does not leap: instead, how old it is.
        for (int i = 0; i < (kind.dragon() ? 2 : 3); i++) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + "talent." + talents[i]), at, line, MedievalGui.INK_SOFT);
            graphics.drawString(font, "★".repeat(one.stars().get(i)) + "☆".repeat(5 - one.stars().get(i)), x + wide - 50, line, 0xFFB07A1E, false);
            line += 11;
        }
        if (kind.dragon()) {
            MedievalGui.ink(graphics, font, one.stage() == DragonStage.LAST ? Component.translatable(KEY + "stage_last", one.stage()) : Component.translatable(KEY + "stage", one.stage(), one.grown()), at, line, MedievalGui.CRIMSON);
            line += 11;
        }
        var where = one.state() == MountPackets.HEALING ? Component.translatable(KEY + "heals_in", String.format("%d:%02d", one.heals() / 60, one.heals() % 60)) : Component.translatable(KEY + "state." + one.state());
        MedievalGui.ink(graphics, font, where, at, line + 1, one.state() == MountPackets.HEALING ? MedievalGui.CRIMSON : MedievalGui.INK);
        y += 78;
        y = text(graphics, kind.about(), x + 7, y, wide - 14, MedievalGui.INK_SOFT) + 3;
        text(graphics, Component.translatable(KEY + "with_key", MountClient.GIFT.getTranslatedKeyMessage(), kind.gift()), x + 7, y, wide - 14, MedievalGui.INK);
        if (mouseX >= x + 6 && mouseX < x + 86 && mouseY >= top + 35 && mouseY < top + 109) {
            graphics.renderTooltip(font, font.split(Component.translatable(KEY + (kind.made() ? "mended" : "eats"), kind.food().getHoverName()), 170), mouseX, mouseY);
        }
    }

    private int text(GuiGraphics graphics, Component text, int x, int y, int wide, int colour) {
        for (var line : font.split(text, wide)) {
            graphics.drawString(font, line, x, y, colour, false);
            y += 9;
        }
        return y;
    }

    @Nullable
    private Mount portrait(Info one, MountKind kind) {
        if (portrait == null && minecraft != null && minecraft.level != null) {
            portrait = kind.type().create(minecraft.level);
            if (portrait != null) portrait.pose(one.coat(), one.baby(), one.stage(), one.saddled(), one.armor());
        }
        return portrait;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int row = (int) Math.floor((mouseY - top - 20) / ROW);
        if (mouseX >= left + 16 && mouseX < left + 8 + LIST && row >= 0 && row < rows() && row + scroll < state.mounts().size()) {
            chosen = state.mounts().get(row + scroll).id();
            portrait = null;
            sure = false;
            rebuildWidgets();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double byX, double byY) {
        scroll = Math.clamp(scroll - (int) Math.signum(byY), 0, Math.max(0, state.mounts().size() - rows()));
        return true;
    }
}
