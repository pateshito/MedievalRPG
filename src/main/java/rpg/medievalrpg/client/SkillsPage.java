package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.networking.SkillPackets;
import rpg.medievalrpg.player.skill.ClassQuests;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillState;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.robot.Specialty;

import java.util.ArrayList;
import java.util.List;

/**
 * «Habilidades» tab of the character menu, design A «Libro»: a grid with every skill of the class (actives above,
 * passives below), the ultimate skill beside the key slots, a page with the details of the selected one, and the Z, X and C slots. Unlocked active skills are
 * dragged onto a slot to equip them; dragging a skill off a slot or right-clicking the slot empties it. Unlocked
 * passives are turned on and off from their page. The server checks every change.
 */
final class SkillsPage {
    private static final String KEY = "progression.medievalrpg.skills.";
    private static final String ENGINEER = "medievalrpg:engineer";
    private static final int CELL = 20;
    private static final int PITCH = 23;
    private static final int COLUMNS = 5;
    private static final int GRID_CELLS = 10;
    private static final int GREEN = 0xFF2F6B2A;
    private static final int DRAG_DISTANCE = 3;
    private final ProgressionScreen screen;
    private ResourceLocation selected;
    private SkillPackets.Snapshot shown;
    /** Skill being dragged, where it comes from (a key slot, or -1 for the grid) and where the press started. */
    private ResourceLocation pressed;
    private int pressedSlot = -1;
    private double pressX;
    private double pressY;
    private boolean dragging;
    /** First line shown on the details page, and how far it can go for the skill shown last. */
    private int pageScroll;
    private int pageMaxScroll;

    SkillsPage(ProgressionScreen screen) {
        this.screen = screen;
    }

    // ---- layout

    private int x() {
        return screen.left() + 12;
    }

    private int width() {
        return screen.panelWidth() - 24;
    }

    private int y0() {
        return screen.top() + 34;
    }

    private int cellX(int index) {
        return x() + (index % COLUMNS) * PITCH;
    }

    private int cellY(boolean active, int index) {
        return y0() + (active ? 10 : 68) + (index / COLUMNS) * PITCH;
    }

    private int pageX() {
        return x() + 122;
    }

    private int pageWidth() {
        return width() - 122;
    }

    private int pageY() {
        return y0() - 2;
    }

    private static final int PAGE_HEIGHT = 116;

    private int keysY() {
        return y0() + 124;
    }

    private int keyX(int index) {
        return x() + 36 + index * PITCH + (index == SkillState.ULTIMATE ? 4 : 0);
    }

    private static SkillCatalog.Skill ultimate() {
        return SkillClient.ultimate(snapshot()).orElse(null);
    }

    // ---- data

    private static SkillPackets.Snapshot snapshot() {
        return SkillClient.snapshot();
    }

    private static List<SkillCatalog.Skill> skills(boolean active) {
        var snapshot = snapshot();
        var archetype = snapshot == null ? null : ResourceLocation.tryParse(snapshot.archetype());
        if (archetype == null) return List.of();
        return SkillCatalog.get().of(archetype).stream().filter(skill -> skill.active() == active).toList();
    }

    private static boolean learned(SkillCatalog.Skill skill) {
        var snapshot = snapshot();
        return snapshot != null && snapshot.unlocked().contains(skill.id());
    }

    private SkillCatalog.Skill selectedSkill() {
        var all = new ArrayList<>(skills(true));
        all.addAll(skills(false));
        if (ultimate() != null) all.add(ultimate());
        if (all.isEmpty()) return null;
        return all.stream().filter(skill -> skill.id().equals(selected)).findFirst().orElse(all.getFirst());
    }

    /** The skill under the mouse in the grid, or null. */
    private SkillCatalog.Skill cellAt(double mouseX, double mouseY) {
        for (boolean active : new boolean[]{true, false}) {
            var list = skills(active);
            for (int i = 0; i < Math.min(list.size(), GRID_CELLS); i++) {
                if (inside(mouseX, mouseY, cellX(i), cellY(active, i), CELL)) return list.get(i);
            }
        }
        if (inside(mouseX, mouseY, keyX(SkillState.ULTIMATE), keysY(), CELL)) return ultimate();
        return null;
    }

    private int keyAt(double mouseX, double mouseY) {
        for (int i = 0; i < SkillState.SLOTS; i++) {
            if (inside(mouseX, mouseY, keyX(i), keysY(), CELL)) return i;
        }
        return -1;
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int size) {
        return mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
    }

    // ---- widgets and input

    /** Engineers have a specialty to choose, in the place of the second hint. */
    private static boolean engineer() {
        return snapshot() != null && ENGINEER.equals(snapshot().archetype());
    }

    void init() {
        shown = snapshot();
        if (engineer()) {
            int x = keyX(SkillState.ULTIMATE) + PITCH + 1;
            var mine = Minecraft.getInstance().player.getData(ModAttachments.SPECIALTY);
            screen.add(MedievalButton.create(mine.<Component>map(Specialty::title).orElse(Component.translatable("specialty.medievalrpg.title")),
                    button -> Minecraft.getInstance().setScreen(new SpecialtyScreen(screen)), x, keysY() + 11, x() + width() - x, 13));
        }
        var skill = selectedSkill();
        if (skill != null && !skill.active() && learned(skill)) {
            boolean on = !snapshot().disabled().contains(skill.id());
            var toggle = MedievalButton.create(Component.translatable(KEY + (on ? "turn_off" : "turn_on")),
                    button -> PacketDistributor.sendToServer(new SkillPackets.Toggle(skill.id(), !on)),
                    pageX() + 4, pageY() + PAGE_HEIGHT - 19, pageWidth() - 8, 15);
            toggle.setTooltip(Tooltip.create(Component.translatable(KEY + (on ? "turn_off_hint" : "turn_on_hint"))));
            screen.add(toggle);
        }
    }

    void tick() {
        if (snapshot() != shown) screen.refresh();
    }

    boolean mouseClicked(double mouseX, double mouseY, int button) {
        var snapshot = snapshot();
        if (snapshot == null) return false;
        int key = keyAt(mouseX, mouseY);
        if (key >= 0) {
            var equipped = snapshot.slot(key);
            if (button == 1) {
                if (equipped.isPresent()) equip(key, null);
                return true;
            }
            if (button == 0 && equipped.isPresent()) {
                press(equipped.get(), key, mouseX, mouseY);
                return true;
            }
            return key >= 0;
        }
        var skill = cellAt(mouseX, mouseY);
        if (skill != null && button == 0) {
            if (!skill.id().equals(selected)) {
                selected = skill.id();
                pageScroll = 0;
                screen.refresh();
            }
            if (skill.active() && !skill.ultimate() && learned(skill)) press(skill.id(), -1, mouseX, mouseY);
            return true;
        }
        return false;
    }

    private void press(ResourceLocation skill, int slot, double mouseX, double mouseY) {
        pressed = skill;
        pressedSlot = slot;
        pressX = mouseX;
        pressY = mouseY;
        dragging = false;
    }

    boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (pressed == null || button != 0) return false;
        var skill = pressed;
        int from = pressedSlot;
        boolean moved = dragging;
        pressed = null;
        pressedSlot = -1;
        dragging = false;
        int target = keyAt(mouseX, mouseY);
        if (target >= 0 && target != from) {
            equip(target, skill);
        } else if (moved && from >= 0 && target < 0) {
            equip(from, null);
        } else if (!moved && from >= 0) {
            if (!skill.equals(selected)) pageScroll = 0;
            selected = skill;
            screen.refresh();
        }
        return true;
    }

    /** The mouse wheel scrolls the details page when its text does not fit. */
    boolean mouseScrolled(double scrollY) {
        int next = Math.clamp(pageScroll - (int) Math.signum(scrollY), 0, pageMaxScroll);
        if (next == pageScroll) return false;
        pageScroll = next;
        return true;
    }

    private void equip(int slot, ResourceLocation skill) {
        PacketDistributor.sendToServer(new SkillPackets.Equip(slot, skill == null ? "" : skill.toString()));
    }

    // ---- drawing

    void render(GuiGraphics graphics, int mouseX, int mouseY) {
        var font = screen.font();
        var snapshot = snapshot();
        if (pressed != null && !dragging && Math.hypot(mouseX - pressX, mouseY - pressY) > DRAG_DISTANCE) dragging = true;
        if (snapshot == null || snapshot.archetype().isEmpty()) {
            MedievalGui.ink(graphics, font, Component.translatable("quest.medievalrpg.no_class"), x() + 2, y0() + 4,
                    MedievalGui.INK_SOFT);
            return;
        }
        var actives = skills(true);
        var passives = skills(false);
        var current = selectedSkill();
        grid(graphics, true, actives, current);
        grid(graphics, false, passives, current);
        page(graphics, current);

        int ky = keysY();
        MedievalGui.rule(graphics, x(), ky - 4, width());
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "keys"), x() + 2, ky + 6, MedievalGui.CRIMSON);
        for (int i = 0; i < SkillState.SLOTS; i++) {
            SkillClient.drawSlot(graphics, snapshot, i, keyX(i), ky);
            if (dragging && keyAt(mouseX, mouseY) == i) outline(graphics, keyX(i) - 1, ky - 1, CELL + 2, MedievalGui.GOLD);
        }
        var ultimate = ultimate();
        if (ultimate != null) {
            int ux = keyX(SkillState.ULTIMATE);
            SkillClient.drawSlot(graphics, snapshot, SkillState.ULTIMATE, ux, ky);
            if (!learned(ultimate)) {
                SkillIcons.draw(graphics, ultimate, ux + 2, ky + 2);
                locked(graphics, ux, ky);
            }
            outline(graphics, ux - 1, ky - 1, CELL + 2, current == ultimate ? MedievalGui.GOLD : MedievalGui.CRIMSON);
        }
        int hintX = keyX(SkillState.ULTIMATE) + PITCH + 1;
        MedievalGui.hint(graphics, font, Component.translatable(KEY + "drag_hint"), hintX, ky + 2, x() + width() - hintX);
        if (!engineer()) MedievalGui.hint(graphics, font, Component.translatable(KEY + "clear_hint"), hintX, ky + 13, x() + width() - hintX);

        if (dragging && pressed != null) {
            SkillCatalog.get().skill(pressed).ifPresent(skill -> {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 300);
                SkillIcons.draw(graphics, skill, mouseX - 8, mouseY - 8);
                graphics.pose().popPose();
            });
        } else {
            var hovered = cellAt(mouseX, mouseY);
            if (hovered != null) {
                graphics.renderComponentTooltip(font, List.of(Component.translatable(hovered.translationKey()),
                        SkillText.kindLine(hovered)), mouseX, mouseY);
            }
        }
    }

    private void grid(GuiGraphics graphics, boolean active, List<SkillCatalog.Skill> list, SkillCatalog.Skill current) {
        var font = screen.font();
        long known = list.stream().filter(SkillsPage::learned).count();
        var label = Component.translatable(KEY + (active ? "actives" : "passives"), known, Math.max(GRID_CELLS, list.size()));
        MedievalGui.ink(graphics, font, label, x() + 2, y0() + (active ? 0 : 58), MedievalGui.CRIMSON);
        for (int i = 0; i < GRID_CELLS; i++) {
            int cx = cellX(i);
            int cy = cellY(active, i);
            graphics.blitSprite(MedievalGui.SLOT, cx, cy, CELL, CELL);
            if (i >= list.size()) {
                // Skills of later batches: an empty, faded frame.
                graphics.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, 0x46301A0C);
                continue;
            }
            var skill = list.get(i);
            SkillIcons.draw(graphics, skill, cx + 2, cy + 2);
            boolean learned = learned(skill);
            boolean off = learned && !skill.active() && snapshot().disabled().contains(skill.id());
            if (!learned) locked(graphics, cx, cy);
            if (off) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, 0x5A140C08);
                graphics.pose().popPose();
            }
            if (current != null && current.id().equals(skill.id())) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                outline(graphics, cx - 1, cy - 1, CELL + 2, MedievalGui.GOLD);
                graphics.pose().popPose();
            }
        }
    }

    /** Darkens the cell of a skill not learned yet and puts a small padlock in its corner. */
    private static void locked(GuiGraphics graphics, int cx, int cy) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        graphics.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, 0x96140C08);
        graphics.fill(cx + CELL - 7, cy + CELL - 8, cx + CELL - 2, cy + CELL - 4, 0xFFC8AA5A);
        graphics.fill(cx + CELL - 6, cy + CELL - 10, cx + CELL - 3, cy + CELL - 8, 0xFFC8AA5A);
        graphics.pose().popPose();
    }

    private static void outline(GuiGraphics graphics, int x, int y, int size, int color) {
        graphics.fill(x, y, x + size, y + 1, color);
        graphics.fill(x, y + size - 1, x + size, y + size, color);
        graphics.fill(x, y, x + 1, y + size, color);
        graphics.fill(x + size - 1, y, x + size, y + size, color);
    }

    private void page(GuiGraphics graphics, SkillCatalog.Skill skill) {
        var font = screen.font();
        int px = pageX();
        int pw = pageWidth();
        int py = pageY();
        MedievalGui.inset(graphics, px, py, pw, PAGE_HEIGHT);
        if (skill == null) return;
        var player = Minecraft.getInstance().player;
        var snapshot = snapshot();
        MedievalGui.itemFrame(graphics, px + 4, py + 4);
        SkillIcons.draw(graphics, skill, px + 5, py + 5);
        graphics.drawString(font, font.plainSubstrByWidth(Component.translatable(skill.translationKey()).getString(), pw - 30),
                px + 26, py + 5, MedievalGui.INK, false);
        var status = status(skill, snapshot);
        graphics.drawString(font, font.plainSubstrByWidth(status.getString(), pw - 30), px + 26, py + 15,
                status.getStyle().getColor() == null ? MedievalGui.INK_SOFT : 0xFF000000 | status.getStyle().getColor().getValue(), false);

        boolean toggle = !skill.active() && learned(skill);
        int bottom = py + PAGE_HEIGHT - (toggle ? 21 : 4);
        var lines = new ArrayList<Line>();
        add(lines, font, SkillText.kindLine(skill), pw - 16, MedievalGui.INK_SOFT);
        add(lines, font, Component.translatable(skill.translationKey() + ".description"), pw - 16, MedievalGui.INK);
        add(lines, font, SkillText.effectLine(skill, player), pw - 16, MedievalGui.INK);
        skill.effect().stat().ifPresent(stat -> add(lines, font, Component.translatable("skill.medievalrpg.scaling",
                Component.translatable(stat.translationKey()), SkillText.number(skill.effect().value("per_point")),
                SkillText.number(SkillText.points(player, stat))), pw - 16, MedievalGui.INK_SOFT));
        if (skill.effect().value("weapon") > 0) {
            add(lines, font, Component.translatable("skill.medievalrpg.weapon",
                    SkillText.number(skill.effect().value("weapon") * 100)), pw - 16, MedievalGui.INK_SOFT);
        }
        for (var extra : skill.extra()) add(lines, font, SkillText.effectLine(extra, player), pw - 16, MedievalGui.INK);
        if (!learned(skill) && skill.ultimate()) {
            add(lines, font, Component.translatable(KEY + "how"), pw - 16, MedievalGui.CRIMSON);
            var royal = KingScreen.snapshot();
            var catalog = rpg.medievalrpg.king.KingCatalog.get();
            String step = royal == null || !royal.pass() ? "pass" : !royal.approved() ? "duel"
                    : catalog.level(royal.trust()) < catalog.last().level() ? "trust" : "oath";
            add(lines, font, Component.translatable("king.medievalrpg.road." + step, royal == null ? 0 : royal.trust(),
                    catalog.threshold(catalog.last().level())), pw - 16, MedievalGui.INK);
        } else if (!learned(skill)) {
            var quest = skill.quest();
            add(lines, font, Component.translatable(KEY + "how"), pw - 16, MedievalGui.CRIMSON);
            add(lines, font, Component.translatable(KEY + "quest", Component.translatable(ClassQuests.questKey(skill.id()))),
                    pw - 16, MedievalGui.INK);
            var active = snapshot.quest(skill.id());
            if (active.isPresent()) {
                add(lines, font, Component.translatable(KEY + "in_progress", SkillText.progress(skill, active.get(), player)),
                        pw - 16, GREEN);
            } else {
                add(lines, font, Component.translatable(KEY + "where", quest.minLevel()), pw - 16, MedievalGui.INK_SOFT);
                quest.after().ifPresent(after -> add(lines, font, Component.translatable("quest.medievalrpg.locked_after",
                        Component.translatable(ClassQuests.questKey(after))), pw - 16, MedievalGui.INK_SOFT));
            }
        }
        int textTop = py + 28;
        int visible = Math.max(1, (bottom - textTop) / 10);
        pageMaxScroll = Math.max(0, lines.size() - visible);
        pageScroll = Math.clamp(pageScroll, 0, pageMaxScroll);
        for (int i = 0; i < visible && pageScroll + i < lines.size(); i++) {
            var line = lines.get(pageScroll + i);
            graphics.drawString(font, line.text(), px + 5, textTop + i * 10, line.color(), false);
        }
        if (pageMaxScroll > 0) {
            // A thin scrollbar on the right edge of the page.
            int trackX = px + pw - 6;
            int trackHeight = visible * 10 - 2;
            graphics.fill(trackX, textTop, trackX + 3, textTop + trackHeight, 0x40301A0C);
            int thumb = Math.max(8, trackHeight * visible / lines.size());
            int thumbY = textTop + (trackHeight - thumb) * pageScroll / pageMaxScroll;
            graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumb, MedievalGui.CRIMSON);
        }
    }

    private record Line(FormattedCharSequence text, int color) {}

    private static void add(List<Line> lines, net.minecraft.client.gui.Font font, Component text, int width, int color) {
        for (var part : font.split(Component.literal(text.getString()), width)) lines.add(new Line(part, color));
    }

    private static Component status(SkillCatalog.Skill skill, SkillPackets.Snapshot snapshot) {
        if (!learned(skill)) {
            return Component.translatable(KEY + (snapshot.quest(skill.id()).isPresent() ? "status_quest" : "status_locked"))
                    .withColor(MedievalGui.CRIMSON & 0xFFFFFF);
        }
        if (!skill.active()) {
            boolean on = !snapshot.disabled().contains(skill.id());
            return on ? Component.translatable(KEY + "status_on").withColor(GREEN & 0xFFFFFF)
                    : Component.translatable(KEY + "status_off");
        }
        for (int i = 0; i <= SkillState.ULTIMATE; i++) {
            if (SkillClient.skillOn(snapshot, i).filter(skill.id()::equals).isPresent()) {
                return Component.translatable(KEY + "status_key", SkillClient.KEYS[i].getTranslatedKeyMessage())
                        .withColor(GREEN & 0xFFFFFF);
            }
        }
        return Component.translatable(KEY + "status_unequipped");
    }
}
