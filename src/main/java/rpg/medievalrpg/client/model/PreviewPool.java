package rpg.medievalrpg.client.model;

import java.util.LinkedHashMap;

/** Which of a set of numbered places to use again: the one unused for longest, never one used in this frame. */
final class PreviewPool {
    /** The frame each place was last used in, the least recently used first. */
    private final LinkedHashMap<Integer, Long> used = new LinkedHashMap<>(32, 0.75F, true);
    private long frame;

    void frame() {
        frame++;
    }

    void use(int place) {
        used.put(place, frame);
    }

    /** A place for something new: an old one, or the next number when all of them are in this frame. */
    int take() {
        var oldest = used.entrySet().iterator();
        if (oldest.hasNext()) {
            var entry = oldest.next();
            if (entry.getValue() < frame) {
                int place = entry.getKey();
                use(place);
                return place;
            }
        }
        int place = used.size();
        use(place);
        return place;
    }

    void forget(int place) {
        used.remove(place);
    }

    int size() {
        return used.size();
    }

    void clear() {
        used.clear();
    }
}
