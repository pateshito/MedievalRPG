package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.networking.SkillPackets;
import rpg.medievalrpg.player.skill.ClassQuests;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillState;
import rpg.medievalrpg.stronghold.Foes;

import java.util.List;

/**
 * Class quests offered by an instructor or a guild board: one row per skill of the player's class, with the quest,
 * what it asks for and its progress, the reward and the action that applies (accept, hand in or abandon). The server
 * validates every action; this screen only reflects the last snapshot it sent.
 */
final class QuestScreen extends MedievalScreen {
    private static final String KEY = "quest.medievalrpg.";
    private static final int WIDTH = 270;
    private static final int HEIGHT = 222;
    private static final int ROW = 46;
    private static final int BUTTON = 58;
    private static final int FOOTER = 40;
    private final String giver;
    private SkillPackets.Snapshot shown;
    private int scroll;
    private int ticks;

    QuestScreen(String giver) {
        super(Component.translatable(KEY + "title"));
        this.giver = giver;
    }

    // ---- layout

    private int innerLeft() {
        return left + 12;
    }

    private int innerWidth() {
        return panelWidth - 24;
    }

    private int listY() {
        return top + 34;
    }

    private int footerY() {
        return top + panelHeight - FOOTER + 4;
    }

    private int rowY(int row) {
        return listY() + 2 + row * ROW;
    }

    private int visibleRows() {
        return Math.max(1, (footerY() - 6 - listY()) / ROW);
    }

    private List<SkillCatalog.Skill> skills() {
        var snapshot = SkillClient.snapshot();
        var archetype = snapshot == null ? null : ResourceLocation.tryParse(snapshot.archetype());
        return archetype == null ? List.of() : SkillCatalog.get().of(archetype);
    }

    private int maxScroll() {
        return Math.max(0, skills().size() - visibleRows());
    }

    @Override
    protected Component heading() {
        return giver.isEmpty() ? Component.translatable(KEY + "board")
                : Component.translatable(KEY + "instructor", giver);
    }

    @Override
    protected void init() {
        layout(WIDTH, HEIGHT);
        shown = SkillClient.snapshot();
        scroll = Math.clamp(scroll, 0, maxScroll());
        var skills = skills();
        for (int row = 0; row < Math.min(visibleRows(), skills.size() - scroll); row++) {
            var skill = skills.get(scroll + row);
            int buttonX = innerLeft() + innerWidth() - BUTTON - 4;
            int y = rowY(row) + 6;
            var status = status(skill);
            switch (status) {
                case AVAILABLE -> button(Component.translatable(KEY + "accept"),
                        pressed -> send(SkillPackets.QuestAction.Action.ACCEPT, skill), buttonX, y, BUTTON, 16)
                        .setTooltip(Tooltip.create(Component.translatable(KEY + "accept_hint")));
                case ACTIVE, READY -> {
                    var turnIn = button(Component.translatable(KEY + "turn_in"),
                            pressed -> send(SkillPackets.QuestAction.Action.TURN_IN, skill), buttonX, y, BUTTON, 16);
                    turnIn.active = status == Status.READY;
                    turnIn.setTooltip(Tooltip.create(Component.translatable(KEY + (status == Status.READY
                            ? "turn_in_hint" : "unfinished_hint"))));
                    button(Component.translatable(KEY + "abandon"),
                            pressed -> send(SkillPackets.QuestAction.Action.ABANDON, skill), buttonX, y + 18, BUTTON, 14)
                            .setTooltip(Tooltip.create(Component.translatable(KEY + "abandon_hint")));
                }
                default -> {}
            }
        }
        button(Component.translatable("trade.medievalrpg.close"), button -> onClose(),
                innerLeft() + innerWidth() - 46, footerY() + 8, 46, 16);
    }

    private void send(SkillPackets.QuestAction.Action action, SkillCatalog.Skill skill) {
        PacketDistributor.sendToServer(new SkillPackets.QuestAction(action, skill.id()));
    }

    @Override
    public void tick() {
        super.tick();
        // Gather quests depend on the inventory, so refresh the buttons twice a second as well.
        if (SkillClient.snapshot() != shown || ++ticks % 10 == 0) rebuildWidgets();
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

    // ---- state

    enum Status { LEARNED, READY, ACTIVE, AVAILABLE, LOCKED }

    private Status status(SkillCatalog.Skill skill) {
        var snapshot = SkillClient.snapshot();
        if (snapshot == null) return Status.LOCKED;
        if (snapshot.unlocked().contains(skill.id())) return Status.LEARNED;
        var quest = snapshot.quest(skill.id());
        if (quest.isPresent()) return done(skill, quest.get()) >= skill.quest().objective().goal() ? Status.READY : Status.ACTIVE;
        return lockReason(skill) == null ? Status.AVAILABLE : Status.LOCKED;
    }

    /** Progress to show: kills or visit from the server, items carried for a gather quest. */
    private int done(SkillCatalog.Skill skill, SkillPackets.Quest quest) {
        var objective = Foes.facing(skill.quest().objective(), KingScreen.side());
        if (objective.type().equals("gather")) {
            var player = Minecraft.getInstance().player;
            return player == null ? 0 : Math.min(objective.count(),
                    Wallet.plainCount(player.getInventory().items, ClassQuests.matcher(objective)));
        }
        return quest.progress();
    }

    private Component lockReason(SkillCatalog.Skill skill) {
        var snapshot = SkillClient.snapshot();
        var progression = ProgressionClient.snapshot(Minecraft.getInstance());
        int level = progression == null ? 0 : progression.state().level();
        var after = skill.quest().after();
        if (after.isPresent() && !snapshot.unlocked().contains(after.get())) {
            return Component.translatable(KEY + "locked_after", Component.translatable(ClassQuests.questKey(after.get(), KingScreen.side())));
        }
        if (level < skill.quest().minLevel()) return Component.translatable(KEY + "locked_level", skill.quest().minLevel());
        if (snapshot.quests().size() >= SkillState.MAX_QUESTS) {
            return Component.translatable(KEY + "locked_full", SkillState.MAX_QUESTS);
        }
        return null;
    }

    static Component objectiveText(SkillCatalog.Objective objective) {
        if (objective.type().equals("visit")) {
            return Component.translatable(KEY + "objective.visit", objective.minDistance(), objective.maxDistance());
        }
        return Component.translatable(KEY + "objective." + objective.type(), objective.count(), targetName(objective));
    }

    static Component targetName(SkillCatalog.Objective objective) {
        if (objective.target().filter(SkillCatalog.ANY_MONSTER::equals).isPresent() || objective.tag()) {
            var id = objective.target().filter(SkillCatalog.ANY_MONSTER::equals).isPresent() ? SkillCatalog.ANY_MONSTER
                    : objective.targetId().replace(':', '.');
            return Component.translatable(KEY + "target." + id);
        }
        if (Foes.role(objective.targetId())) return Component.translatable(KEY + "target." + objective.targetId().replace(':', '.'));
        var id = ResourceLocation.tryParse(objective.targetId());
        if (id == null) return Component.literal(objective.targetId());
        if (objective.type().equals("kill")) return BuiltInRegistries.ENTITY_TYPE.get(id).getDescription();
        return BuiltInRegistries.ITEM.get(id).getDescription();
    }

    // ---- drawing

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = innerLeft();
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "purpose"), x + 2, top + 18, MedievalGui.INK_SOFT);
        MedievalGui.rule(graphics, x, listY() - 3, innerWidth());
        var skills = skills();
        if (skills.isEmpty()) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + "no_class"), x + 4, rowY(0) + 8, MedievalGui.INK_SOFT);
        }
        for (int row = 0; row < Math.min(visibleRows(), skills.size() - scroll); row++) {
            renderRow(graphics, skills.get(scroll + row), row, mouseX, mouseY);
        }
        if (maxScroll() > 0) {
            String more = (scroll + 1) + "–" + Math.min(skills.size(), scroll + visibleRows()) + " / " + skills.size();
            graphics.drawString(font, more, x + innerWidth() - font.width(more) - 2, top + 18, MedievalGui.INK_SOFT, false);
        }
        int footer = footerY();
        MedievalGui.rule(graphics, x, footer - 2, innerWidth());
        var snapshot = SkillClient.snapshot();
        int active = snapshot == null ? 0 : snapshot.quests().size();
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "active_count", active, SkillState.MAX_QUESTS),
                x + 2, footer + 5, MedievalGui.INK);
        MedievalGui.hint(graphics, font, Component.translatable(KEY + "hint"), x + 2, footer + 19, innerWidth() - 54);
    }

    private void renderRow(GuiGraphics graphics, SkillCatalog.Skill skill, int row, int mouseX, int mouseY) {
        int x = innerLeft();
        int y = rowY(row);
        MedievalGui.stripe(graphics, x, y, innerWidth(), ROW - 2, row);
        MedievalGui.itemFrame(graphics, x + 3, y + 5);
        SkillIcons.draw(graphics, skill, x + 4, y + 6);
        int textX = x + 26;
        int textWidth = innerWidth() - 26 - BUTTON - 10;
        var status = status(skill);
        var quest = skill.quest();
        graphics.drawString(font, font.plainSubstrByWidth(Component.translatable(ClassQuests.questKey(skill.id(), KingScreen.side())).getString(),
                textWidth), textX, y + 3, status == Status.LOCKED ? MedievalGui.INK_SOFT : MedievalGui.INK, false);
        var unlocks = Component.translatable(KEY + "unlocks", Component.translatable(skill.translationKey()),
                Component.translatable(KEY + (skill.active() ? "kind_active" : "kind_passive")));
        graphics.drawString(font, font.plainSubstrByWidth(unlocks.getString(), textWidth), textX, y + 13,
                MedievalGui.CRIMSON, false);
        var objective = Foes.facing(quest.objective(), KingScreen.side());
        Component line = objectiveText(objective);
        var snapshot = SkillClient.snapshot();
        var active = snapshot == null ? java.util.Optional.<SkillPackets.Quest>empty() : snapshot.quest(skill.id());
        if (active.isPresent()) {
            if (objective.type().equals("visit")) {
                line = active.get().progress() >= 1 ? Component.translatable(KEY + "visit_done")
                        : active.get().destination().map(this::distanceText).orElse(line);
            } else {
                line = Component.empty().append(line).append("  " + done(skill, active.get()) + "/" + objective.count());
            }
        }
        graphics.drawString(font, font.plainSubstrByWidth(line.getString(), textWidth), textX, y + 23,
                status == Status.READY ? 0xFF2F6B2A : MedievalGui.INK_SOFT, false);
        int rewardX = textX;
        if (quest.xp() > 0) {
            var xp = Component.translatable(KEY + "reward_xp", quest.xp());
            graphics.drawString(font, xp, rewardX, y + 33, MedievalGui.INK_SOFT, false);
            rewardX += font.width(xp) + 6;
        }
        if (quest.copper() > 0) MedievalGui.coins(graphics, font, quest.copper(), rewardX, y + 33, MedievalGui.INK_SOFT);
        int statusX = x + innerWidth() - BUTTON - 4;
        if (status == Status.LEARNED) {
            MedievalGui.centered(graphics, font, Component.translatable(KEY + "learned"), statusX + BUTTON / 2, y + 10, 0xFF2F6B2A);
        } else if (status == Status.LOCKED) {
            var reason = lockReason(skill);
            var text = font.split(reason == null ? Component.empty() : reason, BUTTON + 4);
            for (int i = 0; i < Math.min(3, text.size()); i++) {
                graphics.drawString(font, text.get(i), statusX + BUTTON / 2 - font.width(text.get(i)) / 2, y + 6 + i * 10,
                        MedievalGui.INK_SOFT, false);
            }
        }
        if (mouseX >= x + 3 && mouseX < x + 21 && mouseY >= y + 5 && mouseY < y + 23) {
            graphics.renderComponentTooltip(font, SkillText.describe(skill, Minecraft.getInstance().player), mouseX, mouseY);
        }
    }

    private Component distanceText(net.minecraft.core.BlockPos destination) {
        var player = Minecraft.getInstance().player;
        if (player == null) return Component.empty();
        double dx = destination.getX() + 0.5 - player.getX();
        double dz = destination.getZ() + 0.5 - player.getZ();
        int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        return Component.translatable(KEY + "visit_distance", distance, SkillText.bearing(dx, dz));
    }
}
