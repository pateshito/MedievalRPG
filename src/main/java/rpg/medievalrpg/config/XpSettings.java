package rpg.medievalrpg.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import org.slf4j.Logger;
import rpg.medievalrpg.player.progression.XpSources;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Loads {@code xp_sources.json}. An invalid file keeps the defaults and is never overwritten. */
public final class XpSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final Path path;
    private XpSources sources = XpSources.DEFAULT;

    public XpSettings(Path path) {
        this.path = path;
    }

    public XpSources sources() {
        return sources;
    }

    public void loadAtStartup() {
        sources = XpSources.DEFAULT;
        try {
            try {
                sources = read();
                return;
            } catch (NoSuchFileException missing) {
                Files.createDirectories(path.getParent());
                var json = XpSources.CODEC.encodeStart(JsonOps.INSTANCE, XpSources.DEFAULT).getOrThrow();
                try {
                    Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n",
                            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException supplied) {
                    // Another writer created it; read that file below.
                }
            }
            sources = read();
        } catch (IOException | RuntimeException ex) {
            sources = XpSources.DEFAULT;
            LOGGER.error("Unable to load Medieval RPG XP sources from {}: {}", path, ex.getMessage());
        }
    }

    private XpSources read() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        return XpSources.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(IOException::new);
    }
}
