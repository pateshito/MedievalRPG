package rpg.medievalrpg.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import org.slf4j.Logger;
import rpg.medievalrpg.npc.ErrandCatalog;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Loads {@code errands.json}. An invalid file keeps the built-in catalog and is never overwritten. */
public final class ErrandSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final Path path;
    private ErrandCatalog catalog = ErrandCatalog.DEFAULT;

    public ErrandSettings(Path path) {
        this.path = path;
    }

    public ErrandCatalog catalog() {
        return catalog;
    }

    public void loadAtStartup() {
        catalog = ErrandCatalog.DEFAULT;
        try {
            try {
                migrateVersionOne();
                migrateVersionTwo();
                catalog = read();
                return;
            } catch (NoSuchFileException missing) {
                Files.createDirectories(path.getParent());
                var json = ErrandCatalog.CODEC.encodeStart(JsonOps.INSTANCE, ErrandCatalog.DEFAULT).getOrThrow();
                try {
                    Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n",
                            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException supplied) {
                    // Another writer created it; read that file below.
                }
            }
            catalog = read();
        } catch (IOException | RuntimeException ex) {
            catalog = ErrandCatalog.DEFAULT;
            LOGGER.error("Unable to load Medieval RPG errands from {}: {}", path, ex.getMessage());
        }
    }

    /** Version 1 had only gather and hunt errands; keep it as a backup and start from the new defaults. */
    private void migrateVersionOne() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        if (json.isJsonObject() && json.getAsJsonObject().has("schema_version")
                && json.getAsJsonObject().get("schema_version").getAsInt() == 1) {
            var backup = path.resolveSibling("errands.v1.json");
            Files.move(path, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            LOGGER.warn("Moved the version 1 errand catalog to {} and generated the new defaults", backup);
            throw new NoSuchFileException(path.toString());
        }
    }

    /**
     * Version 2 lacked parcels, escorts and lost things. Keep it as a backup, add the new default errands whose ids the
     * file does not use, and leave every other value as it was.
     */
    private void migrateVersionTwo() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        if (!json.isJsonObject() || !json.getAsJsonObject().has("schema_version")
                || json.getAsJsonObject().get("schema_version").getAsInt() != 2) {
            return;
        }
        var root = json.getAsJsonObject();
        var definitions = root.has("definitions") && root.get("definitions").isJsonArray()
                ? root.getAsJsonArray("definitions") : new com.google.gson.JsonArray();
        var ids = new java.util.HashSet<String>();
        for (var element : definitions) {
            if (element.isJsonObject() && element.getAsJsonObject().has("id")) {
                ids.add(element.getAsJsonObject().get("id").getAsString());
            }
        }
        var defaults = ErrandCatalog.CODEC.encodeStart(JsonOps.INSTANCE, ErrandCatalog.DEFAULT).getOrThrow()
                .getAsJsonObject().getAsJsonArray("definitions");
        int added = 0;
        for (var element : defaults) {
            var definition = element.getAsJsonObject();
            if (ErrandCatalog.TYPES.indexOf(definition.get("type").getAsString()) >= ErrandCatalog.TYPES.indexOf(ErrandCatalog.TRANSPORT)
                    && ids.add(definition.get("id").getAsString())) {
                definitions.add(definition);
                added++;
            }
        }
        root.add("definitions", definitions);
        root.addProperty("schema_version", ErrandCatalog.SCHEMA_VERSION);
        var backup = path.resolveSibling("errands.v2.json");
        Files.copy(path, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
        LOGGER.warn("Upgraded the errand catalog to version {} with {} new errands; the old file is {}",
                ErrandCatalog.SCHEMA_VERSION, added, backup);
    }

    private ErrandCatalog read() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        return ErrandCatalog.CODEC.parse(JsonOps.INSTANCE, json)
                .flatMap(ErrandCatalog::validateTargets)
                .getOrThrow(IOException::new);
    }
}
