package rpg.medievalrpg.client.model;

import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.function.Consumer;

/** Painted skins in access order. A visible crowd can exceed the target without repainting every frame. */
final class RaceTextureCache {
    private static final int TARGET = 160;
    private static final long KEEP_NANOS = 10_000_000_000L;
    private static final int RELEASES_PER_TICK = 16;

    private final LinkedHashMap<String, Skin> skins = new LinkedHashMap<>(64, 0.75F, true);
    private final Consumer<ResourceLocation> release;

    private static final class Skin {
        final ResourceLocation texture;
        long used;

        Skin(ResourceLocation texture, long now) {
            this.texture = texture;
            this.used = now;
        }
    }

    RaceTextureCache(Consumer<ResourceLocation> release) {
        this.release = release;
    }

    ResourceLocation get(String id, long now) {
        var skin = skins.get(id);
        if (skin == null) return null;
        skin.used = now;
        return skin.texture;
    }

    void put(String id, ResourceLocation texture, long now) {
        skins.put(id, new Skin(texture, now));
    }

    /** Drain excess skins even when no new ones are made. Spread texture releases over client ticks. */
    void trim(long now) {
        int count = Math.min(RELEASES_PER_TICK, skins.size() - TARGET);
        if (count <= 0) return;
        var oldest = skins.values().iterator();
        for (int i = 0; i < count; i++) {
            var skin = oldest.next();
            if (now - skin.used < KEEP_NANOS) break;
            oldest.remove();
            release.accept(skin.texture);
        }
    }

    void clear() {
        for (var skin : skins.values()) release.accept(skin.texture);
        skins.clear();
    }
}
