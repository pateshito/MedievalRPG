package rpg.medievalrpg.special;

import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/** What the special classes leave going on for a moment: waves, thrown enemies, blows in a row. Nothing of it is saved. */
final class Later {
    interface Task {
        /** One more tick of it; false once it is over. */
        boolean tick();
    }

    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Task> NEW = new ArrayList<>();

    private Later() {}

    static void add(Task task) {
        NEW.add(task);
    }

    static void in(int ticks, Runnable what) {
        int[] left = {ticks};
        add(() -> {
            if (--left[0] > 0) return true;
            what.run();
            return false;
        });
    }

    static void onTick(ServerTickEvent.Post event) {
        TASKS.addAll(NEW);
        NEW.clear();
        TASKS.removeIf(task -> !task.tick());
    }

    static void onStopped(ServerStoppedEvent event) {
        TASKS.clear();
        NEW.clear();
    }
}
