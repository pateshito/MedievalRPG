package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.king.KingCatalog;
import rpg.medievalrpg.king.RoyalState;
import rpg.medievalrpg.networking.RoyalPackets;
import rpg.medievalrpg.npc.GuildCatalog;
import rpg.medievalrpg.player.skill.ClassQuests;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The audience with the king: the duel he asks for, and once he approves of the player, its trust and his quests. The
 * guild master of the capital opens the same screen for the pass to the tower. The server validates every action; this
 * only reflects the last snapshot it sent.
 */
final class KingScreen extends MedievalScreen {
    private static final String KEY = "king.medievalrpg.";
    private static final int WIDTH = 300, HEIGHT = 226, ROW = 48, BUTTON = 62, FOOTER = 26;
    private static final int GREEN = 0xFF2F6B2A;
    private final RoyalPackets.Open open;
    private RoyalPackets.Snapshot shown;
    private int scroll;
    private int ticks;

    KingScreen(RoyalPackets.Open open) {
        super(open.king() ? say("name", open.name()) : say("pass"));
        this.open = open;
    }

    /** The side the player fights for, as the server last told. */
    static Side side() {
        var snapshot = snapshot();
        return snapshot == null ? Side.GOOD : snapshot.side();
    }

    /** The quests of the king of the player's side. */
    static KingCatalog catalog() {
        return KingCatalog.get(side());
    }

    /** What the king of the player's side has to say about {@code key}: that of the Legion has words of his own for some things. */
    static MutableComponent say(String key, Object... arguments) {
        var snapshot = snapshot();
        String dark = KEY + "dark." + key;
        return Component.translatable(snapshot != null && snapshot.side() == Side.EVIL && I18n.exists(dark) ? dark : KEY + key, arguments);
    }

    static RoyalPackets.Snapshot snapshot() {
        var player = Minecraft.getInstance().player;
        return player == null ? null : player.getData(ModAttachments.CLIENT_ROYAL).orElse(null);
    }

    // ---- layout

    private int x() {
        return left + 12;
    }

    private int innerWidth() {
        return panelWidth - 24;
    }

    private int listY() {
        return top + 46;
    }

    private int footerY() {
        return top + panelHeight - FOOTER;
    }

    private int visibleRows() {
        return Math.max(1, (footerY() - 4 - listY()) / ROW);
    }

    private boolean list() {
        return open.king() && shown != null && shown.approved();
    }

    @Override
    protected void init() {
        layout(WIDTH, HEIGHT);
        shown = snapshot();
        button(Component.translatable("trade.medievalrpg.close"), pressed -> onClose(), x() + innerWidth() - 50, footerY() + 4, 50, 16);
        if (shown == null) return;
        if (list()) {
            var quests = quests();
            scroll = Math.clamp(scroll, 0, Math.max(0, quests.size() - visibleRows()));
            for (int row = 0; row < Math.min(visibleRows(), quests.size() - scroll); row++) {
                buttons(quests.get(scroll + row), x() + innerWidth() - BUTTON - 4, listY() + row * ROW + 5);
            }
        } else if (open.king()) {
            var duel = button(say("duel"), pressed -> {
                send(RoyalPackets.Action.Kind.DUEL, "");
                onClose();
            }, x(), footerY() + 4, 110, 16);
            duel.active = level() >= shown.neededLevel() && !shown.duelUsed();
            duel.setTooltip(Tooltip.create(Component.translatable(KEY + (shown.duelUsed() ? "problem.tomorrow"
                    : duel.active ? "duel_hint" : "problem.level"))));
        } else if (!shown.pass()) buttons(catalog().pass(), x(), footerY() + 4);
    }

    /** The button or buttons that act on a quest now. */
    private void buttons(KingCatalog.Quest quest, int x, int y) {
        var active = active(quest);
        if (active != null) {
            boolean ready = ready(quest, active);
            var turnIn = button(Component.translatable("quest.medievalrpg.turn_in"),
                    pressed -> send(RoyalPackets.Action.Kind.TURN_IN, quest.id()), x, y, BUTTON, 16);
            turnIn.active = ready;
            boolean beside = !list();
            button(Component.translatable("quest.medievalrpg.abandon"), pressed -> send(RoyalPackets.Action.Kind.ABANDON, quest.id()),
                    beside ? x + BUTTON + 4 : x, beside ? y : y + 18, BUTTON, 16)
                    .setTooltip(Tooltip.create(Component.translatable("quest.medievalrpg.abandon_hint")));
        } else if (lock(quest) == null) {
            button(Component.translatable("quest.medievalrpg.accept"), pressed -> send(RoyalPackets.Action.Kind.ACCEPT, quest.id()), x, y, BUTTON, 16);
        }
    }

    private static void send(RoyalPackets.Action.Kind kind, String quest) {
        PacketDistributor.sendToServer(new RoyalPackets.Action(kind, quest));
    }

    @Override
    public void tick() {
        super.tick();
        // What has to be gathered is counted in the inventory, so the buttons are refreshed twice a second as well.
        if (snapshot() != shown || ++ticks % 10 == 0) rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!list()) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        int next = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, quests().size() - visibleRows()));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    // ---- state

    private static int level() {
        var progression = ProgressionClient.snapshot(Minecraft.getInstance());
        return progression == null ? 0 : progression.state().level();
    }

    private static ResourceLocation archetype() {
        var skills = SkillClient.snapshot();
        return skills == null || skills.archetype().isEmpty() ? null : ResourceLocation.tryParse(skills.archetype());
    }

    /** Every quest of the king: the one in progress first, then what can be taken (the last one before the rest), what has to wait and what is locked. */
    private List<KingCatalog.Quest> quests() {
        var catalog = catalog();
        var all = new ArrayList<>(catalog.quests());
        all.add(archetype() == null ? catalog.last() : catalog.lastFor(archetype()));
        int trust = catalog.level(shown.trust());
        all.sort(Comparator.comparingInt(quest -> active(quest) != null ? 0 : quest.level() > trust ? 4
                : learned(quest) || !quest.id().equals(catalog.last().id()) && shown.waiting().getOrDefault(quest.id(), 0) > 0 ? 3
                : quest.id().equals(catalog.last().id()) ? 1 : 2));
        return all;
    }

    private RoyalState.Active active(KingCatalog.Quest quest) {
        return shown.quest().filter(active -> active.id().equals(quest.id())).orElse(null);
    }

    private static boolean learned(KingCatalog.Quest quest) {
        if (!quest.id().equals(catalog().last().id()) || archetype() == null) return false;
        return SkillCatalog.get().ultimate(archetype()).filter(skill -> SkillClient.snapshot().unlocked().contains(skill.id())).isPresent();
    }

    /** Why a quest that is not in progress cannot be taken, or null if it can. */
    private Component lock(KingCatalog.Quest quest) {
        if (quest.id().equals(catalog().pass().id())) {
            if (shown.rank() < shown.neededRank()) return say("problem.rank");
            if (shown.suspended()) return say("problem.wanted");
        } else {
            if (catalog().level(shown.trust()) < quest.level()) {
                return say("needs_trust", Component.translatable(KEY + "trust." + quest.level()));
            }
            if (learned(quest)) return Component.translatable("quest.medievalrpg.learned");
            boolean last = quest.id().equals(catalog().last().id());
            int days = last ? 0 : shown.waiting().getOrDefault(quest.id(), 0);
            if (days > 0) return Component.translatable(KEY + (days == 1 ? "again_tomorrow" : "again"), days);
        }
        return shown.quest().isPresent() ? say("one_at_a_time") : null;
    }

    static int done(SkillCatalog.Objective objective, RoyalState.Active active, int index) {
        var player = Minecraft.getInstance().player;
        if (!objective.type().equals("gather")) return active.step(index);
        return player == null ? 0 : Math.min(objective.count(), Wallet.plainCount(player.getInventory().items, ClassQuests.matcher(objective)));
    }

    private static boolean ready(KingCatalog.Quest quest, RoyalState.Active active) {
        for (int i = 0; i < quest.objectives().size(); i++) {
            if (done(quest.objectives().get(i), active, i) < quest.objectives().get(i).goal()) return false;
        }
        return true;
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        MedievalGui.rule(graphics, x(), footerY(), innerWidth());
        if (shown == null) return;
        if (list()) renderQuests(graphics, mouseX, mouseY);
        else if (open.king()) renderDuel(graphics);
        else renderPass(graphics);
    }

    private int text(GuiGraphics graphics, Component text, int y, int color) {
        for (var line : font.split(text, innerWidth() - 4)) {
            graphics.drawString(font, line, x() + 2, y, color, false);
            y += 10;
        }
        return y + 4;
    }

    private int requirement(GuiGraphics graphics, boolean met, Component text, int y) {
        return text(graphics, Component.literal(met ? "✔ " : "✘ ").append(text), y, met ? GREEN : MedievalGui.CRIMSON);
    }

    private void renderPass(GuiGraphics graphics) {
        int y = top + 22;
        if (shown.pass()) {
            y = text(graphics, say("pass_owned"), y, MedievalGui.INK);
            if (shown.suspended()) text(graphics, say("pass_suspended"), y, MedievalGui.CRIMSON);
            return;
        }
        var quest = catalog().pass();
        y = text(graphics, say("pass_about"), y, MedievalGui.INK);
        y = requirement(graphics, shown.rank() >= shown.neededRank(), say("need_rank",
                GuildCatalog.RANKS.get(shown.neededRank()), shown.rank() < 0 ? "–" : GuildCatalog.RANKS.get(shown.rank())), y);
        y = requirement(graphics, !shown.suspended(), say("need_law"), y);
        MedievalGui.rule(graphics, x(), y, innerWidth());
        y = text(graphics, Component.translatable(quest.translationKey()), y + 7, MedievalGui.CRIMSON);
        for (int i = 0; i < quest.objectives().size(); i++) {
            var line = objective(quest, i);
            y = text(graphics, line.text(), y, line.color()) - 3;
        }
        reward(graphics, quest, x() + 2, y + 5);
    }

    private void renderDuel(GuiGraphics graphics) {
        int y = top + 22;
        if (!open.race().isEmpty()) {
            y = text(graphics, say("race", CharacterCreationScreen.optionName("races", ResourceLocation.parse(open.race()))), y, MedievalGui.INK_SOFT);
        }
        y = text(graphics, say("duel_about"), y, MedievalGui.INK);
        y = requirement(graphics, level() >= shown.neededLevel(), say("need_level", shown.neededLevel(), level()), y);
        y = requirement(graphics, !shown.duelUsed(), say("need_day"), y);
        MedievalGui.rule(graphics, x(), y, innerWidth());
        y = text(graphics, say("duel_rules", shown.duelDamage(), shown.duelSeconds()), y + 7, MedievalGui.INK);
        text(graphics, say("duel_safe"), y, MedievalGui.INK_SOFT);
    }

    private void renderQuests(GuiGraphics graphics, int mouseX, int mouseY) {
        var catalog = catalog();
        int level = catalog.level(shown.trust());
        MedievalGui.ink(graphics, font, say("trust", Component.translatable(KEY + "trust." + level)), x() + 2, top + 19, MedievalGui.CRIMSON);
        boolean top = level >= KingCatalog.MAX_LEVEL;
        int from = catalog.threshold(level), to = top ? from : catalog.threshold(level + 1);
        String points = top ? String.valueOf(shown.trust()) : shown.trust() + " / " + to;
        graphics.drawString(font, points, x() + innerWidth() - font.width(points) - 2, this.top + 19, MedievalGui.INK_SOFT, false);
        MedievalGui.bar(graphics, x(), this.top + 31, innerWidth(), 7, top ? 1 : (shown.trust() - from) / (double) (to - from));
        var quests = quests();
        int rows = Math.min(visibleRows(), quests.size() - scroll);
        List<Component> tooltip = null;
        for (int row = 0; row < rows; row++) {
            var hovered = row(graphics, quests.get(scroll + row), row, mouseX, mouseY);
            if (hovered != null) tooltip = hovered;
        }
        String shownRows = (scroll + 1) + "–" + (scroll + rows) + " / " + quests.size();
        graphics.drawString(font, shownRows, x() + 2, footerY() + 9, MedievalGui.INK_SOFT, false);
        MedievalGui.hint(graphics, font, say("hint"), x() + 56, footerY() + 8, innerWidth() - 112);
        if (tooltip != null) graphics.renderComponentTooltip(font, tooltip, mouseX, mouseY);
    }

    private record Line(Component text, int color) {}

    private Line objective(KingCatalog.Quest quest, int index) {
        var objective = quest.objectives().get(index);
        var text = Component.literal("• ").append(QuestScreen.objectiveText(objective));
        var active = active(quest);
        if (active == null) return new Line(text, MedievalGui.INK_SOFT);
        int done = done(objective, active, index);
        return new Line(text.append("  " + done + "/" + objective.goal()), done >= objective.goal() ? GREEN : MedievalGui.INK_SOFT);
    }

    /** Draws one quest; returns the tooltip to show if the mouse is on it. */
    private List<Component> row(GuiGraphics graphics, KingCatalog.Quest quest, int row, int mouseX, int mouseY) {
        int x = x(), y = listY() + row * ROW;
        MedievalGui.stripe(graphics, x, y, innerWidth(), ROW - 2, row);
        int width = innerWidth() - BUTTON - 14;
        boolean last = quest.id().equals(catalog().last().id());
        var lock = active(quest) == null ? lock(quest) : null;
        graphics.drawString(font, font.plainSubstrByWidth(Component.translatable(quest.translationKey()).getString(), width), x + 4, y + 3,
                lock != null ? MedievalGui.INK_SOFT : last ? MedievalGui.CRIMSON : MedievalGui.INK, false);
        for (int i = 0; i < Math.min(2, quest.objectives().size()); i++) {
            var line = objective(quest, i);
            graphics.drawString(font, font.plainSubstrByWidth(line.text().getString(), width), x + 4, y + 13 + i * 10, line.color(), false);
        }
        reward(graphics, quest, x + 4, y + 35);
        if (lock != null) {
            var lines = font.split(lock, BUTTON + 4);
            int statusX = x + innerWidth() - BUTTON / 2 - 4;
            for (int i = 0; i < Math.min(4, lines.size()); i++) {
                graphics.drawString(font, lines.get(i), statusX - font.width(lines.get(i)) / 2, y + 4 + i * 10, MedievalGui.INK_SOFT, false);
            }
        }
        if (mouseX < x || mouseX > x + width || mouseY < y || mouseY >= y + ROW - 2) return null;
        var tooltip = new ArrayList<Component>();
        tooltip.add(Component.translatable(quest.translationKey()).withStyle(net.minecraft.ChatFormatting.GOLD));
        tooltip.add(Component.translatable(quest.translationKey() + ".description").withStyle(net.minecraft.ChatFormatting.GRAY));
        for (int i = 0; i < quest.objectives().size(); i++) tooltip.add(objective(quest, i).text());
        boolean before = shown.waiting().containsKey(quest.id());
        for (var item : quest.items()) {
            var stack = item.stack();
            var line = Component.literal("+ " + stack.getCount() + " × ").append(stack.getHoverName());
            tooltip.add(before ? line.append(" ").append(say("first_time")).withStyle(net.minecraft.ChatFormatting.DARK_GRAY)
                    : line.withStyle(net.minecraft.ChatFormatting.AQUA));
        }
        if (last && archetype() != null) SkillCatalog.get().ultimate(archetype()).ifPresent(skill -> {
            tooltip.add(say("teaches").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
            tooltip.addAll(SkillText.describe(skill, Minecraft.getInstance().player));
        });
        return tooltip;
    }

    private void reward(GuiGraphics graphics, KingCatalog.Quest quest, int x, int y) {
        var text = Component.translatable("quest.medievalrpg.reward_xp", quest.xp());
        graphics.drawString(font, text, x, y, MedievalGui.INK_SOFT, false);
        x += font.width(text) + 6;
        if (quest.trust() > 0) {
            var trust = say("reward_trust", quest.trust());
            graphics.drawString(font, trust, x, y, MedievalGui.CRIMSON, false);
            x += font.width(trust) + 6;
        }
        MedievalGui.coins(graphics, font, quest.copper(), x, y, MedievalGui.INK_SOFT);
    }
}
