package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A village that has been planned and is still to be built: its jobs, done in order over as many ticks as they need, and
 * what the village is once they are done. The order never changes, so neither does the village.
 */
final class Works<T> {
    /** What a tick with players in the world can spare. */
    private static final long NANOS = 12_000_000L;
    private final ServerLevel level;
    private final ArrayDeque<Runnable> jobs;
    /** The blocks of this village waiting to be joined to their neighbours, apart from those of any other. */
    private final List<BlockPos> joined;
    private final Supplier<T> done;
    private T result;

    Works(ServerLevel level, List<Runnable> jobs, Supplier<T> done) {
        this(level, new ArrayDeque<>(jobs), new ArrayList<>(), done);
        this.jobs.add(() -> ProceduralRooms.settle(level));
    }

    private Works(ServerLevel level, ArrayDeque<Runnable> jobs, List<BlockPos> joined, Supplier<T> done) {
        this.level = level;
        this.jobs = jobs;
        this.joined = joined;
        this.done = done;
    }

    /** The same work, with {@code next} done to what comes out of it. */
    <U> Works<U> then(Function<T, U> next) {
        return new Works<>(level, jobs, joined, () -> next.apply(done.get()));
    }

    /** Does a tick's share of the work (one job more at most); true once finished. */
    boolean advance() {
        // With nobody in the world yet there is no game to slow down.
        return work(level.players().isEmpty() ? NANOS * 4 : NANOS);
    }

    /** Does all that is left. */
    T finish() {
        work(Long.MAX_VALUE);
        return result;
    }

    T result() {
        return result;
    }

    private boolean work(long nanos) {
        long started = System.nanoTime();
        while (!jobs.isEmpty()) {
            ProceduralRooms.joining(joined, jobs.poll());
            if (System.nanoTime() - started > nanos) break;
        }
        if (!jobs.isEmpty()) return false;
        if (result == null) result = done.get();
        return true;
    }
}
