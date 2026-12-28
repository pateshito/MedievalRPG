package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.arsenal.Arsenal;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.arsenal.Make;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.manual.FirstStep;
import rpg.medievalrpg.manual.Manual;
import rpg.medievalrpg.manual.ManualChapter;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.rune.Rune;
import rpg.medievalrpg.rune.RuneItems;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The adventurer's manual: an index on the left and the open chapter on the right. The first chapter is about the race
 * and the class of the reader, and the list of first steps shows what the server says is done.
 */
final class ManualScreen extends MedievalScreen {
    private static final String KEY = "manual.medievalrpg.";
    private static final int WIDTH = 380, HEIGHT = 232, INDEX = 104, LINE = 10, GREEN = 0xFF2F6B2A;
    /** Where the book was left open. */
    private static ManualChapter open = ManualChapter.YOU;
    private static final int STEP = 17;
    /** The first chapter in sight in the index, and whether the reader has moved it. */
    private static int first;
    private boolean wheeled;
    private int chapters;
    private final List<Piece> pieces = new ArrayList<>();
    private Manual.State shown;
    private int length;
    private double scroll;
    private boolean dragging;

    /** Something on the page, {@code y} below its top: a line of text, a row of things or the box of a step. */
    private record Piece(int x, int y, FormattedCharSequence line, int color, List<ItemStack> items, Boolean ticked) {
        int height() {
            return items.isEmpty() ? LINE : 20;
        }
    }

    ManualScreen() {
        super(Component.translatable("item.medievalrpg.adventurers_manual"));
    }

    /** Opens the book at {@code chapter}, for the development screenshots. */
    static ManualScreen at(ManualChapter chapter) {
        open = chapter;
        return new ManualScreen();
    }

    private static CharacterIdentity identity() {
        var player = Minecraft.getInstance().player;
        return player == null ? null : player.getData(ModAttachments.CHARACTER_STATUS).identity().orElse(null);
    }

    private static boolean gnome() {
        var identity = identity();
        return identity != null && identity.race().equals(Gnomes.RACE);
    }

    private static Manual.State state() {
        var player = Minecraft.getInstance().player;
        return player == null ? Manual.State.EMPTY : player.getData(ModAttachments.MANUAL);
    }

    // ---- layout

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

    /** Width of the text, beside the scroll bar. */
    private int textWidth() {
        return pageWidth() - 18;
    }

    /** How many chapters are in sight at once; the wheel shows the others. */
    private int rows() {
        return (pageHeight() - STEP - 4) / STEP;
    }

    @Override
    protected void init() {
        layout(WIDTH, HEIGHT);
        shown = state();
        var chapters = ManualChapter.of(identity() == null ? null : identity().race());
        if (!chapters.contains(open)) open = ManualChapter.YOU;
        this.chapters = chapters.size();
        int most = Math.max(0, this.chapters - rows());
        // Opened from elsewhere, or by turning the page: its chapter is in sight.
        if (!wheeled) first = Math.clamp(first, chapters.indexOf(open) - rows() + 1, Math.max(0, chapters.indexOf(open)));
        first = Math.clamp(first, 0, most);
        for (int k = 0; k < rows() && k + first < this.chapters; k++) {
            var chapter = chapters.get(k + first);
            button(chapter.title(), pressed -> turn(chapter), left + 12, pageY() + k * STEP, INDEX - (most > 0 ? 6 : 0), STEP - 1).selected(chapter == open);
        }
        button(Component.translatable("trade.medievalrpg.close"), pressed -> onClose(), left + 12, pageY() + pageHeight() - STEP, INDEX, STEP - 1);
        write();
    }

    private void turn(ManualChapter chapter) {
        if (chapter == open) return;
        open = chapter;
        scroll = 0;
        wheeled = false;
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, 1));
        rebuildWidgets();
    }

    @Override
    public void tick() {
        super.tick();
        if (!state().equals(shown)) rebuildWidgets();
    }

    // ---- what the chapter says

    private void write() {
        pieces.clear();
        length = 0;
        text(open.title().copy().withStyle(ChatFormatting.BOLD), 0, MedievalGui.CRIMSON);
        length += 4;
        if (open == ManualChapter.YOU) you();
        for (var paragraph : open.paragraphs()) paragraph(paragraph);
        if (open == ManualChapter.STEPS) steps();
        if (open == ManualChapter.ROBOT) {
            items(new ItemStack(rpg.medievalrpg.registry.ModItems.item("robot_frame")), new ItemStack(rpg.medievalrpg.registry.ModItems.item("boiler")), new ItemStack(rpg.medievalrpg.registry.ModItems.item("robot_arm"), 2),
                    new ItemStack(rpg.medievalrpg.registry.ModItems.item("robot_leg"), 2), new ItemStack(rpg.medievalrpg.registry.ModItems.item("wrench")), new ItemStack(Robots.SCRAP.get()));
        }
        if (open == ManualChapter.HUNTER) {
            items(new ItemStack(rpg.medievalrpg.hunter.HunterItems.KNIFE.get()), new ItemStack(rpg.medievalrpg.hunter.HunterItems.TABLE.get()),
                    new ItemStack(rpg.medievalrpg.hunter.HunterItems.BESTIARY.get()), new ItemStack(rpg.medievalrpg.hunter.HunterItems.SWORD.get()),
                    new ItemStack(rpg.medievalrpg.hunter.HunterItems.BOW.get()), new ItemStack(rpg.medievalrpg.hunter.HunterItems.STAFF.get()));
        }
        if (open == ManualChapter.ARSENAL) {
            items(new ItemStack(Arsenal.TABLE.get()), new ItemStack(Arsenal.head(Kind.GREATSWORD, Make.STEEL)), new ItemStack(Arsenal.fitting(Make.STEEL)), new ItemStack(Arsenal.GRIP.get(), 2),
                    new ItemStack(Arsenal.item(Kind.GREATSWORD, Make.STEEL)));
        }
        if (open == ManualChapter.RUNES) {
            items(new ItemStack(RuneItems.RUNESTONE.get()), new ItemStack(RuneItems.FORGE.get()), new ItemStack(RuneItems.rune(Rune.TEMPER)), new ItemStack(RuneItems.rune(Rune.FURY)),
                    new ItemStack(RuneItems.rune(Rune.STONE)), new ItemStack(RuneItems.rune(Rune.HASTE)));
        }
        scroll = Math.clamp(scroll, 0, limit());
    }

    private void text(Component text, int indent, int color) {
        for (var line : font.split(text, textWidth() - indent)) {
            pieces.add(new Piece(indent, length, line, color, List.of(), null));
            length += LINE;
        }
    }

    private void paragraph(Component text) {
        text(text, 0, MedievalGui.INK);
        length += 5;
    }

    private void items(ItemStack... stacks) {
        pieces.add(new Piece(0, length, null, 0, List.of(stacks), null));
        length += 24;
    }

    private void you() {
        var identity = identity();
        if (identity == null) {
            paragraph(Component.translatable(KEY + "you.nobody"));
            return;
        }
        text(Component.translatable("progression.medievalrpg.summary.origin", CharacterCreationScreen.optionName("races", identity.race()),
                CharacterCreationScreen.optionName("classes", identity.archetype())).withStyle(ChatFormatting.BOLD), 0, MedievalGui.INK);
        length += 3;
        paragraph(Component.translatable(KEY + "race." + identity.race().getPath()));
        if (identity.race().equals(rpg.medievalrpg.player.character.Breed.RACE)) {
            var breed = identity.appearance().breed();
            paragraph(breed.title().copy().withStyle(ChatFormatting.BOLD).append(": ").append(breed.gift().copy().withStyle(style -> style.withBold(false))));
        }
        var power = rpg.medievalrpg.player.character.RacePower.of(identity.race());
        if (power != null) paragraph(power.title().copy().withStyle(ChatFormatting.BOLD).append(": ").append(power.about().copy().withStyle(style -> style.withBold(false))));
        paragraph(Component.translatable(KEY + "class." + identity.archetype().getPath()));
        var catalog = CharacterCreationScreen.CATALOG;
        var best = Arrays.stream(RpgAttribute.values()).filter(attribute -> catalog.multiplier(identity, attribute) > 1.001)
                .sorted(Comparator.comparingDouble(attribute -> -catalog.multiplier(identity, attribute))).limit(3).toList();
        var worst = Arrays.stream(RpgAttribute.values()).filter(attribute -> catalog.multiplier(identity, attribute) < 0.999)
                .sorted(Comparator.comparingDouble(attribute -> catalog.multiplier(identity, attribute))).limit(2).toList();
        if (!best.isEmpty()) paragraph(Component.translatable(KEY + "you.good", names(best)));
        if (!worst.isEmpty()) paragraph(Component.translatable(KEY + "you.bad", names(worst)));
        var skills = SkillCatalog.get().of(identity.archetype());
        if (!skills.isEmpty()) {
            var first = skills.getFirst();
            paragraph(Component.translatable(KEY + "you.skill", Component.translatable(first.translationKey()).withStyle(ChatFormatting.BOLD),
                    first.quest().minLevel()));
        }
    }

    private static String names(List<RpgAttribute> attributes) {
        return attributes.stream().map(attribute -> Component.translatable(attribute.translationKey()).getString())
                .collect(Collectors.joining(", "));
    }

    private void steps() {
        var steps = FirstStep.of(gnome());
        text(Component.translatable(KEY + "steps.count", shown.count(steps), steps.size()).withStyle(ChatFormatting.BOLD), 0, MedievalGui.INK_SOFT);
        length += 4;
        for (var step : steps) {
            boolean done = shown.done().contains(step);
            pieces.add(new Piece(0, length, null, 0, List.of(), done));
            text(Component.translatable(step.translationKey()).withStyle(ChatFormatting.BOLD), 14, done ? GREEN : MedievalGui.INK);
            if (!done) text(step.how(), 14, MedievalGui.INK_SOFT);
            length += 4;
        }
    }

    // ---- drawing

    private int limit() {
        return Math.max(0, length - (pageHeight() - 10));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        int x = pageX(), y = pageY(), bottom = y + pageHeight();
        graphics.fill(x - 4, y, x - 3, bottom, 0x605A3A1E);
        graphics.enableScissor(x, y + 2, x + pageWidth(), bottom - 2);
        for (var piece : pieces) {
            int at = y + 5 + piece.y - (int) scroll;
            if (at + piece.height() < y || at > bottom) continue;
            if (piece.line != null) graphics.drawString(font, piece.line, x + 6 + piece.x, at, piece.color, false);
            if (piece.ticked != null) {
                graphics.renderOutline(x + 6, at - 1, 9, 9, piece.ticked ? GREEN : MedievalGui.INK_SOFT);
                if (piece.ticked) tick(graphics, x + 6, at - 1);
            }
            for (int i = 0; i < piece.items.size(); i++) {
                MedievalGui.itemFrame(graphics, x + 6 + i * 22, at);
                graphics.renderItem(piece.items.get(i), x + 7 + i * 22, at + 1);
                graphics.renderItemDecorations(font, piece.items.get(i), x + 7 + i * 22, at + 1);
            }
        }
        graphics.disableScissor();
        if (limit() > 0) {
            int track = pageHeight() - 8, thumb = thumb();
            graphics.fill(barX(), y + 4, barX() + 3, y + 4 + track, 0x405A3A1E);
            int thumbY = y + 4 + (int) ((track - thumb) * scroll / limit());
            graphics.fill(barX(), thumbY, barX() + 3, thumbY + thumb, 0xFF94682E);
        }
    }

    private static void tick(GuiGraphics graphics, int x, int y) {
        int[][] dots = {{2, 4}, {3, 5}, {4, 4}, {5, 3}, {6, 2}};
        for (int[] dot : dots) graphics.fill(x + dot[0], y + dot[1], x + dot[0] + 1, y + dot[1] + 2, GREEN);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        if (chapters > rows()) {
            int high = rows() * STEP - 1, tall = high * rows() / chapters, x = left + 12 + INDEX - 4;
            graphics.fill(x, pageY(), x + 3, pageY() + high, 0x406B4A2C);
            int at = pageY() + (high - tall) * first / (chapters - rows());
            graphics.fill(x, at, x + 3, at + tall, 0xFF8A5F2C);
        }
        if (mouseY < pageY() || mouseY >= pageY() + pageHeight()) return;
        for (var piece : pieces) {
            int at = pageY() + 5 + piece.y - (int) scroll, slot = (mouseX - pageX() - 6) / 22;
            if (mouseY >= at && mouseY < at + 18 && mouseX >= pageX() + 6 && slot < piece.items.size() && (mouseX - pageX() - 6) % 22 < 18) {
                graphics.renderTooltip(font, piece.items.get(slot), mouseX, mouseY);
            }
        }
    }

    // ---- scrolling

    private int barX() {
        return pageX() + pageWidth() - 6;
    }

    private int thumb() {
        int track = pageHeight() - 8;
        return Math.max(12, track * (pageHeight() - 10) / Math.max(1, length));
    }

    private void drag(double mouseY) {
        int free = pageHeight() - 8 - thumb();
        scroll = Math.clamp((mouseY - pageY() - 4 - thumb() / 2.0) / free * limit(), 0, limit());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < pageX() - 4 && chapters > rows()) {
            wheeled = true;
            first = Math.clamp(first - (int) Math.signum(scrollY), 0, chapters - rows());
            rebuildWidgets();
            return true;
        }
        scroll = Math.clamp(scroll - scrollY * 2 * LINE, 0, limit());
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && limit() > 0 && mouseX >= barX() - 3 && mouseX < barX() + 6 && mouseY >= pageY() && mouseY < pageY() + pageHeight()) {
            dragging = true;
            drag(mouseY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!dragging) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        drag(mouseY);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }
}
