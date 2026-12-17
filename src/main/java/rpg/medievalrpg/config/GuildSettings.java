package rpg.medievalrpg.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import org.slf4j.Logger;
import rpg.medievalrpg.npc.GuildCatalog;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Loads {@code guilds.json}. An invalid file keeps the built-in catalog and is never overwritten. */
public final class GuildSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final Path path;
    private GuildCatalog catalog = GuildCatalog.DEFAULT;

    public GuildSettings(Path path) {
        this.path = path;
    }

    public GuildCatalog catalog() {
        return catalog;
    }

    public void loadAtStartup() {
        catalog = GuildCatalog.DEFAULT;
        try {
            try {
                catalog = read();
                return;
            } catch (NoSuchFileException missing) {
                Files.createDirectories(path.getParent());
                var json = GuildCatalog.CODEC.encodeStart(JsonOps.INSTANCE, GuildCatalog.DEFAULT).getOrThrow();
                try {
                    Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n",
                            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException supplied) {
                    // Another writer created it; read that file below.
                }
            }
            catalog = read();
        } catch (IOException | RuntimeException ex) {
            catalog = GuildCatalog.DEFAULT;
            LOGGER.error("Unable to load Medieval RPG guilds from {}: {}", path, ex.getMessage());
        }
    }

    private GuildCatalog read() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        return GuildCatalog.CODEC.parse(JsonOps.INSTANCE, json)
                .flatMap(GuildCatalog::validateTargets)
                .getOrThrow(IOException::new);
    }
}
