package rpg.medievalrpg.story;

import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.manual.FirstStep;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The steps of the main story, in order. The first ones teach the game: they are those of the manual, and whoever has already
 * done them passes over them. The words of each are in the language files, {@code story.medievalrpg.step.<id>.*}.
 */
public enum StoryStep implements StringRepresentable {
    MEET(1, Goal.TALK, FigureKind.CHRONICLER, 60, 40),
    ASK_AROUND(1, FirstStep.TALK, 60, 40),
    FIRST_COIN(1, FirstStep.TRADE, 80, 60),
    SMALL_FAVOUR(1, FirstStep.ERRAND, 80, 60),
    THE_LINE(1, Goal.TALK, FigureKind.CHRONICLER, 100, 100),

    GROW(2, FirstStep.ATTRIBUTE, 80, 60),
    FIVE_CHAIRS(2, FirstStep.GUILD, 100, 80),
    OWN_HAND(2, FirstStep.SKILL, 150, 100),
    MEND(2, FirstStep.REPAIR, 100, 80),
    CROSSED_OUT(2, Goal.BLOTS, null, 200, 150),
    POLITE_MAN(2, Goal.TALK, FigureKind.CORRECTOR, 100, 0),
    FIVE(2, Goal.TALK, FigureKind.CHRONICLER, 200, 200),

    TORN_PAGE(3, Goal.CAPTAIN, null, 500, 600),
    THE_HALL(3, Goal.HALL, null, 300, 200),
    CHAMPION(3, Goal.FOUNDER, null, 1_000, 1_000),
    FIRST_ECHO(3, Goal.ECHO, FigureKind.ECHO_ADVENTURERS, 400, 500),

    THREE(4, Goal.ECHOES, null, 2_500, 3_000),

    BARGAIN(5, Goal.TALK, FigureKind.CORRECTOR, 500, 0),
    THE_PASS(5, Goal.PASS, null, 1_000, 1_000),
    THE_KING(5, Goal.KING, null, 1_000, 1_000),
    THE_NAME(5, Goal.TALK, FigureKind.CHRONICLER, 1_000, 0),

    MARGIN(6, Goal.CORRECTOR, null, 5_000, 5_000),
    THE_CHAIR(6, Goal.CHOICE, FigureKind.CHRONICLER, 3_000, 0),
    EPILOGUE(6, Goal.TALK, null, 1_000, 2_500),
    DONE(6, Goal.NOTHING, null, 0, 0);

    /** What has to be done. */
    public enum Goal { TALK, FIRST, BLOTS, CAPTAIN, HALL, FOUNDER, ECHO, ECHOES, PASS, KING, CORRECTOR, CHOICE, NOTHING }

    /** How many blots have to be wiped out, and how many founders are left after the first one. */
    public static final int BLOTS = 3, OTHERS = 3;
    static final StringRepresentable.EnumCodec<StoryStep> CODEC = StringRepresentable.fromEnum(StoryStep::values);

    public final int chapter;
    public final Goal goal;
    /** Who has to be spoken to, if anybody. */
    @Nullable
    public final FigureKind figure;
    /** The step of the manual it teaches, if any. */
    @Nullable
    public final FirstStep lesson;
    public final int xp, copper;

    StoryStep(int chapter, Goal goal, @Nullable FigureKind figure, int xp, int copper) {
        this(chapter, goal, figure, null, xp, copper);
    }

    StoryStep(int chapter, FirstStep lesson, int xp, int copper) {
        this(chapter, Goal.FIRST, null, lesson, xp, copper);
    }

    StoryStep(int chapter, Goal goal, @Nullable FigureKind figure, @Nullable FirstStep lesson, int xp, int copper) {
        this.chapter = chapter;
        this.goal = goal;
        this.figure = figure;
        this.lesson = lesson;
        this.xp = xp;
        this.copper = copper;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String key() {
        return "story.medievalrpg.step." + getSerializedName();
    }

    /** How many times something has to be done, or 1. */
    public int count() {
        return this == CROSSED_OUT ? BLOTS : this == THREE ? OTHERS : 1;
    }

    public StoryStep next() {
        return this == DONE ? DONE : values()[ordinal() + 1];
    }

    public boolean before(StoryStep other) {
        return ordinal() < other.ordinal();
    }

    public static List<StoryStep> of(int chapter) {
        return Arrays.stream(values()).filter(step -> step.chapter == chapter && step != DONE).toList();
    }

    public static int chapters() {
        return DONE.chapter;
    }
}
