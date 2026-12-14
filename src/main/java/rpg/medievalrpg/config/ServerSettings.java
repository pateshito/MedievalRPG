package rpg.medievalrpg.config;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class ServerSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DEFAULT_JSON = """
            {
              "schema_version": 1,
              "log_player_sync": false
            }
            """;

    private final Path path;
    private boolean logPlayerSync;

    public ServerSettings(Path path) {
        this.path = path;
    }

    public boolean logPlayerSync() {
        return logPlayerSync;
    }

    public void loadAtStartup() {
        logPlayerSync = false;
        reload();
    }

    public boolean reload() {
        try {
            logPlayerSync = readOrCreate();
            return true;
        } catch (IOException | IllegalStateException ex) {
            LOGGER.error("Unable to load Medieval RPG settings from {}: {}", path, ex.getMessage());
            return false;
        }
    }

    private boolean readOrCreate() throws IOException {
        try {
            return read();
        } catch (NoSuchFileException ex) {
            Files.createDirectories(path.getParent());
            try {
                Files.writeString(path, DEFAULT_JSON, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } catch (FileAlreadyExistsException alreadyCreated) {
                // Another process supplied the file while we were creating it.
            }
            return read();
        }
    }

    private boolean read() throws IOException {
        try (var reader = new JsonReader(Files.newBufferedReader(path))) {
            boolean hasVersion = false;
            Boolean logSync = null;
            reader.beginObject();
            while (reader.hasNext()) {
                String field = reader.nextName();
                switch (field) {
                    case "schema_version" -> {
                        if (hasVersion || reader.peek() != JsonToken.NUMBER || !reader.nextString().equals("1")) {
                            throw new IOException("schema_version must appear once and be the integer 1");
                        }
                        hasVersion = true;
                    }
                    case "log_player_sync" -> {
                        if (logSync != null || reader.peek() != JsonToken.BOOLEAN) {
                            throw new IOException("log_player_sync must appear once and be a boolean");
                        }
                        logSync = reader.nextBoolean();
                    }
                    default -> throw new IOException("Unknown field: " + field);
                }
            }
            reader.endObject();
            if (!hasVersion || logSync == null) {
                throw new IOException("Expected schema_version and log_player_sync");
            }
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IOException("Unexpected content after settings object");
            }
            return logSync;
        }
    }
}
