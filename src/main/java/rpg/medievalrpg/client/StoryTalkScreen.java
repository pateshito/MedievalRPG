package rpg.medievalrpg.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.StoryPackets;
import rpg.medievalrpg.story.FigureKind;

import java.util.ArrayList;
import java.util.List;

/**
 * Somebody of the main story speaks, page by page, and sometimes waits for an answer. What is said, {@code talk.<scene>.<page>},
 * and the answers, {@code .choice.<n>} and what they say to that, {@code .answer.<n>}, are in the language files. Besides what
 * they have to tell, the one who guides can be asked about how things work.
 */
final class StoryTalkScreen extends MedievalScreen {
    /** What can be asked, in the order of the menu: {@code advice.<topic>.title} and its pages. */
    static final List<String> TOPICS = List.of("coins", "errands", "level", "power", "guild", "forts", "halls", "mounts", "war", "family", "feasts", "king");
    private static final int LINES = 5, WIDTH = 360;
    private final StoryPackets.Talk talk;
    private final FigureKind kind;
    private final Speech speech;
    private final List<Integer> picks = new ArrayList<>();
    /** What is being told, without the number of the page, and how many pages it has. */
    private String telling;
    private int page, pages;
    /** The answer to what the player chose is being told, and not a page. */
    private boolean answering;
    private boolean asking, menu, done;

    StoryTalkScreen(StoryPackets.Talk talk) {
        super(StoryClient.name(FigureKind.byId(talk.figure())));
        this.talk = talk;
        kind = FigureKind.byId(talk.figure());
        speech = new Speech(kind.voice, kind.race.getPath(), 1, 1.12F);
        menu = talk.scene().equals("idle");
        if (menu) {
            String all = "idle." + kind.id();
            page = RandomSource.create().nextInt(Math.max(1, count("talk." + all)));
            telling = "talk." + all;
            pages = page + 1;
        } else {
            telling = "talk." + talk.scene();
            pages = count(telling);
        }
        say(telling + "." + page);
    }

    private static int count(String of) {
        int count = 0;
        while (StoryTexts.has(of + "." + count)) count++;
        return count;
    }

    private void say(String key) {
        speech.say(StoryTexts.get(key).getString());
        if (font != null) speech.wrap(font, textWidth());
    }

    private int textWidth() {
        return Math.min(width - 8, WIDTH) - 32;
    }

    private int choices() {
        return answering || asking ? 0 : count(telling + "." + page + ".choice");
    }

    @Override
    protected void init() {
        int choices = choices(), rows = asking ? (TOPICS.size() + 2) / 3 + 1 : choices > 0 ? choices : 1;
        panelWidth = Math.min(width - 8, WIDTH);
        speech.wrap(font, textWidth());
        panelHeight = 12 + LINES * Speech.LINE + 10 + rows * 21 + 8;
        left = (width - panelWidth) / 2;
        top = height - panelHeight - 6;
        int y = top + 12 + LINES * Speech.LINE + 10, right = left + panelWidth - 14, wide = panelWidth - 28;
        if (asking) {
            int each = (wide - 8) / 3;
            for (int i = 0; i < TOPICS.size(); i++) {
                var topic = TOPICS.get(i);
                button(StoryTexts.get("advice." + topic + ".title"), pressed -> ask(topic), left + 14 + i % 3 * (each + 4), y + i / 3 * 21, each, 18);
            }
            button(StoryTexts.get("talk.back"), pressed -> {
                asking = false;
                rebuildWidgets();
            }, right - 90, y + (rows - 1) * 21, 90, 18);
        } else if (choices > 0) {
            for (int i = 0; i < choices; i++) {
                int pick = i;
                button(StoryTexts.get(telling + "." + page + ".choice." + i), pressed -> pick(pick), left + 14, y + i * 21, wide, 18);
            }
        } else if (menu && page + 1 >= pages) {
            int each = (wide - 8) / 3;
            button(StoryTexts.get("talk.what_now"), pressed -> whatNow(), left + 14, y, each, 18).active = StoryClient.state().active();
            button(StoryTexts.get("talk.ask"), pressed -> {
                asking = true;
                rebuildWidgets();
            }, left + 18 + each, y, each, 18);
            button(StoryTexts.get("talk.bye"), pressed -> onClose(), left + 22 + each * 2, y, each, 18);
        } else {
            boolean last = page + 1 >= pages;
            button(StoryTexts.get(last ? "talk.end" : "talk.next"), pressed -> next(), right - 90, y, 90, 18);
            if (!last || answering) button(StoryTexts.get("talk.skip"), pressed -> skipAll(), left + 14, y, 70, 18);
        }
    }

    // ---- going on

    private void pick(int choice) {
        if (!speech.finished()) {
            speech.skip();
            return;
        }
        picks.add(choice);
        String answer = telling + "." + page + ".answer." + choice;
        if (StoryTexts.has(answer)) {
            answering = true;
            say(answer);
            rebuildWidgets();
        } else turn();
    }

    private void next() {
        if (!speech.finished()) speech.skip();
        else turn();
    }

    private void turn() {
        answering = false;
        if (++page >= pages) {
            finish();
            return;
        }
        say(telling + "." + page);
        rebuildWidgets();
    }

    /** To the next question, or to the end if there is none. */
    private void skipAll() {
        answering = false;
        while (++page < pages) if (choices() > 0) {
            say(telling + "." + page);
            speech.skip();
            rebuildWidgets();
            return;
        }
        finish();
    }

    private void finish() {
        if (menu) {
            page = pages - 1;
            rebuildWidgets();
            return;
        }
        if (done) return;
        done = true;
        // The server may have more to say: then another of these opens.
        super.onClose();
        PacketDistributor.sendToServer(new StoryPackets.Finish(talk.entity(), talk.scene(), List.copyOf(picks)));
    }

    /** Whoever leaves in the middle hears it again another time, unless there is nothing left to answer. */
    @Override
    public void onClose() {
        boolean asked = menu;
        for (int rest = page + (answering ? 1 : 0); rest < pages && !asked; rest++) asked = StoryTexts.has(telling + "." + rest + ".choice.0");
        if (asked) super.onClose();
        else finish();
    }

    private void ask(String topic) {
        asking = false;
        telling = "advice." + topic;
        page = 0;
        pages = count(telling);
        say(telling + ".0");
        rebuildWidgets();
    }

    private void whatNow() {
        telling = "step." + StoryClient.state().step().getSerializedName() + ".text";
        page = 0;
        pages = 1;
        speech.say(StoryTexts.get(telling).getString());
        speech.wrap(font, textWidth());
        rebuildWidgets();
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft == null || minecraft.level == null || minecraft.player == null || !(minecraft.level.getEntity(talk.entity()) instanceof LivingEntity speaker) || !speaker.isAlive()
                || minecraft.player.distanceToSqr(speaker) > 16 * 16) super.onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (mouseX < left || mouseX >= left + panelWidth || mouseY < top || mouseY >= top + panelHeight) return false;
        advance();
        return true;
    }

    private void advance() {
        if (!speech.finished()) speech.skip();
        else if (!asking && choices() == 0 && !(menu && page + 1 >= pages)) turn();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            advance();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    // ---- drawing

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fillGradient(0, top - 40, width, height, 0x00140D08, 0xB0120B07);
        MedievalGui.panel(graphics, left, top, panelWidth, panelHeight);
        int banner = Math.min(190, panelWidth / 2 + 20);
        MedievalGui.banner(graphics, font, title, left + 16 + banner / 2, top - 8, banner);
        MedievalGui.inset(graphics, left + 10, top + 12, panelWidth - 20, LINES * Speech.LINE + 4);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        speech.render(graphics, font, left + 16, top + 17, LINES, MedievalGui.INK, 1);
        if (speech.finished() && !asking && choices() == 0 && Util.getMillis() / 400 % 2 == 0) {
            graphics.drawString(font, "▼", left + panelWidth - 22, top + 12 + LINES * Speech.LINE - 8, MedievalGui.CRIMSON, false);
        }
    }
}
