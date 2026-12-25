package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.StoryPackets;
import rpg.medievalrpg.story.FigureKind;
import rpg.medievalrpg.story.StoryState;
import rpg.medievalrpg.story.StoryStep;
import rpg.medievalrpg.stronghold.GuildHalls;

import java.util.ArrayList;
import java.util.List;

/** The book of the main story: what has happened so far, what to do now, and the way to call whoever guides or to hide it all. */
final class StoryScreen extends MedievalScreen {
    private static final int WIDTH = 380, HEIGHT = 232, INDEX = 116, LINE = 10, GREEN = 0xFF2F6B2A;
    private final List<Piece> pieces = new ArrayList<>();
    private StoryState shown;
    private int chapter, length;
    /** It has just been opened, or the story has just gone on. */
    private boolean fresh = true;
    private double scroll;

    private record Piece(int x, int y, FormattedCharSequence line, int color) {}

    StoryScreen() {
        super(StoryTexts.get("title"));
        shown = StoryClient.state();
        chapter = shown.step().chapter;
    }

    private int pageX() {
        return left + 12 + INDEX + 8;
    }

    private int pageY() {
        return top + 18;
    }

    private int pageWidth() {
        return left + panelWidth - 14 - pageX();
    }

    private int pageHeight() {
        return panelHeight - 32;
    }

    /** Whether the present step may be passed over: its button stands under the words. */
    private boolean skips() {
        return shown.active() && shown.step().goal == StoryStep.Goal.FIRST && chapter == shown.step().chapter;
    }

    private int textHeight() {
        return pageHeight() - (skips() ? 20 : 0);
    }

    @Override
    protected void init() {
        layout(WIDTH, HEIGHT);
        shown = StoryClient.state();
        int y = pageY();
        for (int one = 1; one <= StoryStep.chapters(); one++) {
            int number = one;
            boolean known = one <= shown.step().chapter;
            var button = button(known ? StoryTexts.get("chapter." + one) : Component.literal("· · ·"), pressed -> {
                chapter = number;
                scroll = 0;
                rebuildWidgets();
            }, left + 12, y, INDEX, 17);
            button.selected(one == chapter);
            button.active = known;
            y += 18;
        }
        int bottom = pageY() + pageHeight() - 17;
        button(StoryTexts.get("journal.close"), pressed -> onClose(), left + 12, bottom, INDEX, 17);
        button(StoryTexts.get(shown.hidden() ? "journal.show" : "journal.hide"), pressed -> act(shown.hidden() ? StoryPackets.SHOW : StoryPackets.HIDE), left + 12, bottom - 18, INDEX, 17);
        button(StoryTexts.get(HudSettings.storyTracker() ? "journal.tracker_on" : "journal.tracker_off"), pressed -> {
            HudSettings.STORY_TRACKER.set(!HudSettings.storyTracker());
            HudSettings.STORY_TRACKER.save();
            rebuildWidgets();
        }, left + 12, bottom - 36, INDEX, 17).active = !shown.hidden();
        button(StoryTexts.get(StoryClient.guide(shown) == FigureKind.CORRECTOR ? "journal.call_corrector" : shown.named() ? "journal.call_named" : "journal.call"), pressed -> {
            act(StoryPackets.CALL);
            onClose();
        }, left + 12, bottom - 54, INDEX, 17).active = !shown.hidden();
        if (skips()) {
            button(StoryTexts.get("journal.skip"), pressed -> act(StoryPackets.SKIP), pageX() + pageWidth() - 116, bottom, 110, 17);
        }
        write();
    }

    private static void act(int action) {
        PacketDistributor.sendToServer(new StoryPackets.Act(action));
    }

    @Override
    public void tick() {
        super.tick();
        var now = StoryClient.state();
        if (now.equals(shown)) return;
        if (now.step() != shown.step()) {
            chapter = now.step().chapter;
            fresh = true;
        }
        rebuildWidgets();
    }

    private void write() {
        pieces.clear();
        length = 0;
        text(Component.translatable("story.medievalrpg.chapter", chapter).append(" · ").append(StoryTexts.get("chapter." + chapter)).withStyle(ChatFormatting.BOLD), 0, MedievalGui.CRIMSON);
        length += 4;
        if (shown.hidden()) {
            text(StoryTexts.get("journal.hidden"), 0, MedievalGui.INK_SOFT);
            length += 5;
        }
        for (var step : StoryStep.of(chapter)) {
            if (shown.step().before(step)) break;
            boolean done = step.before(shown.step());
            var key = "step." + step.getSerializedName();
            text(Component.literal(done ? "✔ " : "➤ ").append(StoryTexts.get(key + ".title")).withStyle(ChatFormatting.BOLD), 0, done ? GREEN : MedievalGui.INK);
            if (done) {
                text(StoryTexts.get(key + ".done"), 8, MedievalGui.INK_SOFT);
                if (StoryTexts.has(key + ".note")) text(StoryTexts.get(key + ".note").copy().withStyle(ChatFormatting.ITALIC), 8, 0xFF3E6A8C);
            } else {
                text(StoryTexts.get(key + ".text"), 8, MedievalGui.INK);
                length += 3;
                text(StoryClient.goal(shown), 8, MedievalGui.CRIMSON);
            }
            length += 5;
        }
        if (chapter >= 3 && !shown.heard().isEmpty() && !shown.named()) {
            text(StoryTexts.get("journal.letters"), 0, 0xFF3E6A8C);
            text(Component.literal(letters()).withStyle(ChatFormatting.BOLD), 8, 0xFF3E6A8C);
        }
        if (shown.step() == StoryStep.DONE && chapter == StoryStep.chapters()) shown.ending().ifPresent(ending -> text(StoryTexts.get("journal.ending." + ending.getSerializedName()), 0, 0xFF3E6A8C));
        // It opens where the story is.
        if (fresh && chapter == shown.step().chapter) scroll = limit();
        fresh = false;
        scroll = Math.clamp(scroll, 0, limit());
    }

    /** What is known of her name. */
    private String letters() {
        var out = new StringBuilder();
        for (var guild : List.of(GuildHalls.Guild.ADVENTURERS, GuildHalls.Guild.MAGES, GuildHalls.Guild.SMITHS, GuildHalls.Guild.MERCHANTS)) {
            out.append(out.isEmpty() ? "" : " · ").append(shown.heard().contains(guild) ? StoryTexts.get("letters." + guild.getSerializedName()).getString() : "…");
        }
        return out.toString();
    }

    private void text(Component text, int indent, int color) {
        for (var line : font.split(text, pageWidth() - 20 - indent)) {
            pieces.add(new Piece(indent, length, line, color));
            length += LINE;
        }
    }

    private int limit() {
        return Math.max(0, length - (textHeight() - 10));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        int x = pageX(), y = pageY(), bottom = y + textHeight();
        graphics.fill(x - 4, y, x - 3, bottom, 0x605A3A1E);
        graphics.enableScissor(x, y + 2, x + pageWidth(), bottom - 2);
        for (var piece : pieces) {
            int at = y + 5 + piece.y - (int) scroll;
            if (at + LINE >= y && at <= bottom) graphics.drawString(font, piece.line, x + 6 + piece.x, at, piece.color, false);
        }
        graphics.disableScissor();
        if (limit() > 0) {
            int track = textHeight() - 8, thumb = Math.max(12, track * (textHeight() - 10) / Math.max(1, length)), bar = x + pageWidth() - 4;
            graphics.fill(bar, y + 4, bar + 3, y + 4 + track, 0x405A3A1E);
            int thumbY = y + 4 + (int) ((track - thumb) * scroll / limit());
            graphics.fill(bar, thumbY, bar + 3, thumbY + thumb, 0xFF94682E);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.clamp(scroll - scrollY * 2 * LINE, 0, limit());
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (StoryClient.OPEN.matches(key, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }
}
