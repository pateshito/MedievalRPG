package rpg.medievalrpg.king;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * How a player stands with the king: whether it holds the pass to the tower, whether he found it strong enough, the
 * day of its last duel, his trust, the quest in progress and the day each quest was last finished. Kept per player.
 * Immutable; every change returns a new state.
 */
public record RoyalState(boolean pass, boolean approved, long duelDay, int trust, Optional<Active> quest, Map<String, Long> done) {
    public static final long NEVER = -1;
    public static final RoyalState EMPTY = new RoyalState(false, false, NEVER, 0, Optional.empty(), Map.of());

    /** A quest in progress: steps done of each of its objectives (what is gathered is counted in the inventory). */
    public record Active(String id, List<Integer> progress) {
        static final Codec<Active> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Active::id),
                Codec.intRange(0, 100_000).listOf().optionalFieldOf("progress", List.of()).forGetter(Active::progress)
        ).apply(instance, Active::new));

        public Active {
            progress = List.copyOf(progress);
        }

        public int step(int objective) {
            return objective < progress.size() ? progress.get(objective) : 0;
        }

        Active advance(int objective) {
            var next = new ArrayList<>(progress);
            while (next.size() <= objective) next.add(0);
            next.set(objective, next.get(objective) + 1);
            return new Active(id, next);
        }
    }

    public static final Codec<RoyalState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("pass", false).forGetter(RoyalState::pass),
            Codec.BOOL.optionalFieldOf("approved", false).forGetter(RoyalState::approved),
            Codec.LONG.optionalFieldOf("duel_day", NEVER).forGetter(RoyalState::duelDay),
            Codec.intRange(0, KingCatalog.MAX_TRUST).optionalFieldOf("trust", 0).forGetter(RoyalState::trust),
            Active.CODEC.optionalFieldOf("quest").forGetter(RoyalState::quest),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("done", Map.of()).forGetter(RoyalState::done)
    ).apply(instance, RoyalState::new));

    public RoyalState {
        trust = Math.clamp(trust, 0, KingCatalog.MAX_TRUST);
        done = Map.copyOf(done);
    }

    public RoyalState withPass(boolean value) {
        return new RoyalState(value, approved, duelDay, trust, quest, done);
    }

    public RoyalState withApproval(boolean value) {
        return new RoyalState(pass, value, duelDay, trust, quest, done);
    }

    public RoyalState withDuelDay(long day) {
        return new RoyalState(pass, approved, day, trust, quest, done);
    }

    public RoyalState withTrust(int value) {
        return new RoyalState(pass, approved, duelDay, value, quest, done);
    }

    public RoyalState withQuest(Active active) {
        return new RoyalState(pass, approved, duelDay, trust, Optional.ofNullable(active), done);
    }

    /** The quest in progress, finished on {@code day}. */
    public RoyalState finish(long day) {
        var next = new LinkedHashMap<>(done);
        quest.ifPresent(active -> next.put(active.id(), day));
        return new RoyalState(pass, approved, duelDay, trust, Optional.empty(), next);
    }

    /** Days until a quest done before is offered again; 0 if it can be taken today. */
    public int daysLeft(String id, long today) {
        var day = done.get(id);
        // A day "in the future" means the clock was turned back: it does not make anyone wait longer.
        return day == null ? 0 : (int) Math.clamp(day + KingCatalog.REPEAT_DAYS - today, 0, KingCatalog.REPEAT_DAYS);
    }
}
