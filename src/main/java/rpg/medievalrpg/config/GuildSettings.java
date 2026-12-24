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
    /** The default contracts of version 2 that asked for illagers, with what they asked for. */
    private static final java.util.Map<String, String> ILLAGER_CONTRACTS = java.util.Map.of("b_evoker", "minecraft:evoker",
            "a_ravager", "minecraft:ravager", "c_raid_party", "minecraft:pillager");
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
                migrateVersionOne();
                migrateVersionTwo();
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

    /**
     * Version 1 had only the adventurers' guild. Keep it as a backup and add the default themed and shared contracts
     * whose ids the file does not use; everything else stays as it was.
     */
    private void migrateVersionOne() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        if (!json.isJsonObject() || !json.getAsJsonObject().has("schema_version")
                || json.getAsJsonObject().get("schema_version").getAsInt() != 1) {
            return;
        }
        var root = json.getAsJsonObject();
        var contracts = root.has("contracts") && root.get("contracts").isJsonArray()
                ? root.getAsJsonArray("contracts") : new com.google.gson.JsonArray();
        var ids = new java.util.HashSet<String>();
        for (var element : contracts) {
            if (element.isJsonObject() && element.getAsJsonObject().has("id")) {
                ids.add(element.getAsJsonObject().get("id").getAsString());
            }
        }
        int added = 0;
        for (var contract : GuildCatalog.DEFAULT.contracts()) {
            if ((contract.guild().isEmpty() && !contract.coop()) || !ids.add(contract.id())) continue;
            var encoded = GuildCatalog.Contract.CODEC.encodeStart(JsonOps.INSTANCE, contract).getOrThrow();
            contracts.add(encoded);
            added++;
        }
        root.add("contracts", contracts);
        root.addProperty("schema_version", 2);
        var backup = path.resolveSibling("guilds.v1.json");
        Files.copy(path, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
        LOGGER.warn("Upgraded the guild catalog to version {} with {} new contracts; the old file is {}",
                2, added, backup);
    }

    /**
     * Version 2 asked for illagers whose towers and mansions are no longer built. Those contracts, if the file still has
     * them as they came, give way to the ones of the strongholds; everything else stays as it was.
     */
    private void migrateVersionTwo() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        if (!json.isJsonObject() || !json.getAsJsonObject().has("schema_version")
                || json.getAsJsonObject().get("schema_version").getAsInt() < 2
                || json.getAsJsonObject().get("schema_version").getAsInt() >= GuildCatalog.SCHEMA_VERSION) {
            return;
        }
        int old = json.getAsJsonObject().get("schema_version").getAsInt();
        var root = json.getAsJsonObject();
        var kept = new com.google.gson.JsonArray();
        var ids = new java.util.HashSet<String>();
        if (root.has("contracts") && root.get("contracts").isJsonArray()) {
            for (var element : root.getAsJsonArray("contracts")) {
                if (element.isJsonObject() && element.getAsJsonObject().has("id") && element.getAsJsonObject().has("target")) {
                    var contract = element.getAsJsonObject();
                    var id = contract.get("id").getAsString();
                    if (old == 2 && contract.get("target").getAsString().equals(ILLAGER_CONTRACTS.get(id))) continue;
                    ids.add(id);
                }
                kept.add(element);
            }
        }
        for (var contract : GuildCatalog.DEFAULT.contracts()) {
            if (!rpg.medievalrpg.stronghold.Foes.inStrongholds(contract.target()) || old > 2 && !rpg.medievalrpg.stronghold.Foes.founder(contract.target()) || !ids.add(contract.id())) continue;
            kept.add(GuildCatalog.Contract.CODEC.encodeStart(JsonOps.INSTANCE, contract).getOrThrow());
        }
        root.add("contracts", kept);
        root.addProperty("schema_version", GuildCatalog.SCHEMA_VERSION);
        var backup = path.resolveSibling("guilds.v" + old + ".json");
        Files.copy(path, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(path, new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n");
        LOGGER.warn("Upgraded the guild catalog to version {} with the new contracts; the old file is {}",
                GuildCatalog.SCHEMA_VERSION, backup);
    }

    private GuildCatalog read() throws IOException {
        var json = JsonParser.parseString(Files.readString(path));
        return GuildCatalog.CODEC.parse(JsonOps.INSTANCE, json)
                .flatMap(GuildCatalog::validateTargets)
                .getOrThrow(IOException::new);
    }
}
