package rpg.medievalrpg.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import org.slf4j.Logger;
import rpg.medievalrpg.player.training.ProfessionCatalog;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Loads {@code professions.json}. An invalid file keeps the defaults and is never overwritten. */
public final class ProfessionSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final Path path;
    private ProfessionCatalog catalog = ProfessionCatalog.DEFAULT;

    public ProfessionSettings(Path path) {
        this.path = path;
    }

    public ProfessionCatalog catalog() {
        return catalog;
    }

    public void loadAtStartup() {
        catalog = ProfessionCatalog.DEFAULT;
        try {
            try {
                catalog = read();
                return;
            } catch (NoSuchFileException missing) {
                Files.createDirectories(path.getParent());
                var json = ProfessionCatalog.CODEC.encodeStart(JsonOps.INSTANCE, ProfessionCatalog.DEFAULT).getOrThrow();
                try {
                    Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n",
                            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException supplied) {
                    // Another writer created it; read that file below.
                }
            }
            catalog = read();
        } catch (IOException | RuntimeException ex) {
            catalog = ProfessionCatalog.DEFAULT;
            LOGGER.error("Unable to load Medieval RPG professions from {}: {}", path, ex.getMessage());
        }
    }

    private ProfessionCatalog read() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        var read = ProfessionCatalog.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(IOException::new);
        var fixed = read.withoutEmeralds();
        if (fixed != read) {
            LOGGER.warn("Medieval RPG professions in {} asked for emeralds, which are not used as payment; "
                    + "those lessons now use their default cost and the file was updated", path);
            var updated = ProfessionCatalog.CODEC.encodeStart(JsonOps.INSTANCE, fixed).getOrThrow();
            Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(updated) + "\n");
        }
        return fixed;
    }
}
