package rpg.medievalrpg.client.model;

import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.ArrayList;
import java.util.HashSet;

/** Simulate client ticks and texture releases without a GPU or a real-time wait. */
public final class RaceTextureCacheChecks {
    private static final long SECOND = 1_000_000_000L;

    private RaceTextureCacheChecks() {}

    private static String id(int hair) {
        return RaceTextures.id("human_male", CharacterAppearance.DEFAULT.withColour(CharacterAppearance.HAIR, hair));
    }

    /** However many skins go by, the places are only as many as a frame shows, and none is taken twice in one. */
    private static void checkPreviews() {
        var pool = new PreviewPool();
        for (int frame = 0; frame < 500; frame++) {
            pool.frame();
            pool.use(0);
            var taken = new HashSet<Integer>();
            taken.add(0);
            for (int i = 0; i < 20; i++) if (!taken.add(pool.take())) throw new AssertionError("A preview was painted over in its own frame");
        }
        if (pool.size() != 21) throw new AssertionError("Dragging a colour left " + pool.size() + " previews");
    }

    public static void check() {
        checkPreviews();
        var released = new ArrayList<ResourceLocation>();
        var cache = new RaceTextureCache(released::add);
        var skins = new ArrayList<ResourceLocation>();
        for (int i = 0; i < 320; i++) {
            var id = id(i);
            var texture = ResourceLocation.fromNamespaceAndPath("medievalrpg", "dynamic/race/" + id);
            skins.add(texture);
            cache.put(id, texture, 0);
        }
        cache.trim(9 * SECOND);
        if (!released.isEmpty()) throw new AssertionError("New skins were evicted");

        // The first 200 are still visible. They must move to the back and renew their protection.
        for (int i = 0; i < 200; i++) {
            if (!skins.get(i).equals(cache.get(id(i), 9 * SECOND))) {
                throw new AssertionError("Missing visible skin");
            }
        }
        for (int tick = 0; tick < 20; tick++) {
            int before = released.size();
            cache.trim(11 * SECOND + tick * SECOND / 20);
            if (released.size() - before > 16) throw new AssertionError("Too many releases in a tick");
        }
        if (!released.equals(skins.subList(200, 320))) throw new AssertionError("Wrong skins evicted from crowd");

        // Leave the crowd. No more lookups or insertions are needed to return to the target.
        for (int tick = 0; tick < 20; tick++) cache.trim(20 * SECOND + tick * SECOND / 20);
        if (released.size() != 160 || !released.subList(120, 160).equals(skins.subList(0, 40))) {
            throw new AssertionError("Idle cache did not retain the 160 most recent skins");
        }
        cache.clear();
        cache.clear();
        if (released.size() != skins.size() || !new HashSet<>(released).containsAll(skins)) {
            throw new AssertionError("Each texture must be released exactly once");
        }
    }
}
