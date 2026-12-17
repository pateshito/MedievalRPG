package rpg.medievalrpg.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import org.slf4j.Logger;
import rpg.medievalrpg.economy.TradeCatalog;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Loads {@code trade.json}. An invalid file keeps the built-in catalog and is never overwritten. */
public final class TradeSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final Path path;
    private TradeCatalog catalog = TradeCatalog.DEFAULT;

    public TradeSettings(Path path) {
        this.path = path;
    }

    public TradeCatalog catalog() {
        return catalog;
    }

    public void loadAtStartup() {
        catalog = TradeCatalog.DEFAULT;
        try {
            try {
                migrateVersionOne();
                catalog = read();
                return;
            } catch (NoSuchFileException missing) {
                Files.createDirectories(path.getParent());
                var json = TradeCatalog.CODEC.encodeStart(JsonOps.INSTANCE, TradeCatalog.DEFAULT).getOrThrow();
                try {
                    Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n",
                            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException supplied) {
                    // Another writer created it; read that file below.
                }
            }
            catalog = read();
        } catch (IOException | RuntimeException ex) {
            catalog = TradeCatalog.DEFAULT;
            LOGGER.error("Unable to load Medieval RPG trade catalog from {}: {}", path, ex.getMessage());
        }
    }

    /** Version 1 sold vanilla goods and had no production; keep it as a backup and start from the new defaults. */
    private void migrateVersionOne() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        if (json.isJsonObject() && json.getAsJsonObject().has("schema_version")
                && json.getAsJsonObject().get("schema_version").getAsInt() == 1) {
            var backup = path.resolveSibling("trade.v1.json");
            Files.move(path, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            LOGGER.warn("Moved the version 1 trade catalog to {} and generated the new defaults", backup);
            throw new NoSuchFileException(path.toString());
        }
    }

    private TradeCatalog read() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        return TradeCatalog.CODEC.parse(JsonOps.INSTANCE, json)
                .map(TradeCatalog::withMissingShops)
                .flatMap(TradeCatalog::validateItems)
                .getOrThrow(IOException::new);
    }
}
