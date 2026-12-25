package rpg.medievalrpg.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.StringRepresentable;
import rpg.medievalrpg.stronghold.GuildHalls;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * How far a player has come in the main story. {@code beaten} are the founders already beaten, also before the story asked
 * for it, and {@code heard} those whose echo has told its part. {@code back} is where they came into the Margin from.
 * Immutable; every change returns a new state.
 */
public record StoryState(StoryStep step, int progress, Set<GuildHalls.Guild> beaten, Set<GuildHalls.Guild> heard, boolean hidden, boolean told,
                         Optional<Ending> ending, Optional<GlobalPos> back) {
    public static final StoryState EMPTY = new StoryState(StoryStep.MEET, 0, Set.of(), Set.of(), false, false, Optional.empty(), Optional.empty());
    private static final Codec<Set<GuildHalls.Guild>> GUILDS = StringRepresentable.fromEnum(GuildHalls.Guild::values).listOf().xmap(Set::copyOf, List::copyOf);

    public static final Codec<StoryState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            StoryStep.CODEC.optionalFieldOf("step", StoryStep.MEET).forGetter(StoryState::step),
            Codec.intRange(0, 1_000).optionalFieldOf("progress", 0).forGetter(StoryState::progress),
            GUILDS.optionalFieldOf("beaten", Set.of()).forGetter(StoryState::beaten),
            GUILDS.optionalFieldOf("heard", Set.of()).forGetter(StoryState::heard),
            Codec.BOOL.optionalFieldOf("hidden", false).forGetter(StoryState::hidden),
            Codec.BOOL.optionalFieldOf("told", false).forGetter(StoryState::told),
            Ending.CODEC.optionalFieldOf("ending").forGetter(StoryState::ending),
            GlobalPos.CODEC.optionalFieldOf("back").forGetter(StoryState::back)
    ).apply(instance, StoryState::new));

    public StoryState {
        beaten = Set.copyOf(beaten);
        heard = Set.copyOf(heard);
    }

    public StoryState at(StoryStep next) {
        return new StoryState(next, 0, beaten, heard, hidden, told, ending, back);
    }

    public StoryState withProgress(int value) {
        return new StoryState(step, value, beaten, heard, hidden, told, ending, back);
    }

    public StoryState withBeaten(GuildHalls.Guild guild) {
        var next = new HashSet<>(beaten);
        next.add(guild);
        return new StoryState(step, progress, next, heard, hidden, told, ending, back);
    }

    public StoryState withHeard(GuildHalls.Guild guild) {
        var next = new HashSet<>(heard);
        next.add(guild);
        return new StoryState(step, progress, beaten, next, hidden, told, ending, back);
    }

    public StoryState withHidden(boolean value) {
        return new StoryState(step, progress, beaten, heard, value, told, ending, back);
    }

    /** The player has been told that there is a story. */
    public StoryState withTold() {
        return new StoryState(step, progress, beaten, heard, hidden, true, ending, back);
    }

    public StoryState withEnding(Ending value) {
        return new StoryState(step, progress, beaten, heard, hidden, told, Optional.of(value), back);
    }

    public StoryState withBack(Optional<GlobalPos> value) {
        return new StoryState(step, progress, beaten, heard, hidden, told, ending, value);
    }

    /** Whether the story is being told: neither hidden nor finished. */
    public boolean active() {
        return !hidden && step != StoryStep.DONE;
    }

    /** Whether her name is known. */
    public boolean named() {
        return !step.before(StoryStep.MARGIN);
    }

    /** How far the present step is, for whoever looks. */
    public int count() {
        return step == StoryStep.THREE ? Math.min(StoryStep.OTHERS, (int) heard.stream().filter(guild -> guild != GuildHalls.Guild.ADVENTURERS).count()) : progress;
    }
}
