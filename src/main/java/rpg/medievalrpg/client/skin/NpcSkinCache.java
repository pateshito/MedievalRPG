package rpg.medievalrpg.client.skin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.HttpTexture;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.mixin.LegacySkinAccess;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class NpcSkinCache {
    private static final int MEMORY_LIMIT = 48;
    private static final int DISK_LIMIT = 128;
    private static final Object DISK_WRITES = new Object();
    private static final long RETRY_MILLIS = Duration.ofMinutes(2).toMillis();
    private static final ThreadPoolExecutor DOWNLOADS = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16), runnable -> {
                var thread = new Thread(runnable, "Medieval RPG skin worker");
                thread.setDaemon(true);
                return thread;
            });
    private final LinkedHashMap<String, ResourceLocation> textures = new LinkedHashMap<>(16, 0.75F, true);
    private final LinkedHashMap<String, Long> failures = new LinkedHashMap<>();
    private final HashSet<String> pending = new HashSet<>();
    private final Minecraft game;
    private final Path directory;
    private int generation;

    public NpcSkinCache(Minecraft game) {
        this.game = game;
        directory = game.gameDirectory.toPath().resolve("medievalrpg-skins");
    }

    public ResourceLocation texture(String url, ResourceLocation fallback) {
        if (url == null || !Boolean.parseBoolean(System.getProperty("medievalrpg.remoteSkins", "true"))) {
            return fallback;
        }
        var cached = textures.get(url);
        if (cached != null) {
            return cached;
        }
        if (failures.getOrDefault(url, 0L) > System.currentTimeMillis() || !pending.add(url)) {
            return fallback;
        }
        int requestGeneration = generation;
        try {
            DOWNLOADS.execute(() -> load(url, fallback, requestGeneration));
        } catch (RejectedExecutionException ignored) {
            pending.remove(url);
            rememberFailure(url);
        }
        return fallback;
    }

    private void load(String url, ResourceLocation fallback, int requestGeneration) {
        NativeImage image = null;
        try {
            byte[] bytes = readOrDownload(url);
            var normalizer = new HttpTexture(null, "configured NPC skin", fallback, true, null);
            image = ((LegacySkinAccess) (Object) normalizer)
                    .medievalrpg$normalizeSkin(NativeImage.read(new ByteArrayInputStream(bytes)));
        } catch (IOException | RuntimeException ignored) {
            // A failed appearance uses the same local fallback as a missing one.
        }
        NativeImage completed = image;
        game.execute(() -> accept(url, requestGeneration, completed));
    }

    private byte[] readOrDownload(String url) throws IOException {
        Path path = directory.resolve(hash(url) + ".png");
        if (Files.isRegularFile(path) && Files.size(path) <= SkinDownload.MAX_BYTES) {
            try (var input = Files.newInputStream(path)) {
                var bytes = input.readNBytes(SkinDownload.MAX_BYTES + 1);
                if (SkinDownload.validPngHeader(bytes)) {
                    return bytes;
                }
            }
        }
        byte[] fetched = SkinDownload.fetch(url);
        try {
            Files.createDirectories(directory);
            synchronized (DISK_WRITES) {
                try (var entries = Files.list(directory)) {
                    if (entries.limit(DISK_LIMIT).count() < DISK_LIMIT || Files.isRegularFile(path)) {
                        Files.write(path, fetched);
                    }
                }
            }
        } catch (IOException ignored) {
            // A read-only cache still permits rendering this result.
        }
        return fetched;
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private void accept(String url, int requestGeneration, NativeImage image) {
        if (requestGeneration != generation) {
            if (image != null) {
                image.close();
            }
            return;
        }
        pending.remove(url);
        if (image == null) {
            rememberFailure(url);
            return;
        }
        if (textures.size() >= MEMORY_LIMIT) {
            var oldest = textures.pollFirstEntry();
            game.getTextureManager().release(oldest.getValue());
        }
        ResourceLocation texture = ResourceLocation.parse("medievalrpg:npc_skin/" + hash(url));
        game.getTextureManager().register(texture, new DynamicTexture(image));
        textures.put(url, texture);
    }

    private void rememberFailure(String url) {
        if (failures.size() >= 128) {
            failures.pollFirstEntry();
        }
        failures.put(url, System.currentTimeMillis() + RETRY_MILLIS);
    }

    public void clear() {
        generation++;
        textures.values().forEach(game.getTextureManager()::release);
        textures.clear();
        pending.clear();
        failures.clear();
    }
}
