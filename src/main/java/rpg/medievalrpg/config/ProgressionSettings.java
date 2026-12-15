package rpg.medievalrpg.config;

import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import org.slf4j.Logger;
import rpg.medievalrpg.player.progression.ProgressionRules;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;

public final class ProgressionSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> REQUIRED = Set.of("schema_version", "max_level", "first_level_xp",
            "extra_xp_per_level", "points_per_level");
    /** Added after the first release: files written before it keep working with the default value. */
    private static final String OPTIONAL = "quadratic_xp_per_level";
    private final Path path;
    private ProgressionRules rules = ProgressionRules.DEFAULT;

    public ProgressionSettings(Path path) {
        this.path = path;
    }

    public ProgressionRules rules() {
        return rules;
    }

    public void loadAtStartup() {
        rules = ProgressionRules.DEFAULT;
        try {
            try {
                rules = read();
                return;
            } catch (NoSuchFileException missing) {
                Files.createDirectories(path.getParent());
                String defaults = ProgressionRules.CODEC.encodeStart(JsonOps.INSTANCE, rules).getOrThrow().toString();
                try {
                    Files.writeString(path, defaults + "\n", StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException supplied) {
                    // Load the file supplied by the other writer below.
                }
            }
            rules = read();
        } catch (IOException | IllegalStateException ex) {
            LOGGER.error("Unable to load RPG progression settings from {}: {}", path, ex.getMessage());
        }
    }

    private ProgressionRules read() throws IOException {
        try (var reader = new JsonReader(Files.newBufferedReader(path))) {
            var values = new JsonObject();
            reader.beginObject();
            while (reader.hasNext()) {
                String field = reader.nextName();
                if (!(REQUIRED.contains(field) || field.equals(OPTIONAL)) || values.has(field)) {
                    throw new IOException("Unexpected or duplicate field: " + field);
                }
                if (reader.peek() != JsonToken.NUMBER) {
                    throw new IOException("Expected integer in " + field);
                }
                String number = reader.nextString();
                if (!number.matches("[0-9]{1,7}")) {
                    throw new IOException("Expected integer in " + field);
                }
                values.addProperty(field, Integer.parseInt(number));
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT || !values.keySet().containsAll(REQUIRED)) {
                throw new IOException("Expected one object with fields " + REQUIRED + " and optionally " + OPTIONAL);
            }
            return ProgressionRules.CODEC.parse(JsonOps.INSTANCE, values).getOrThrow(message -> new IOException(message));
        }
    }
}
