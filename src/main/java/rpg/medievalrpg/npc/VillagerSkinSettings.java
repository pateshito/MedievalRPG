package rpg.medievalrpg.npc;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class VillagerSkinSettings {
    private static final Set<String> CATEGORIES = Set.of("male", "female", "boy", "girl");
    private static final String DEFAULT = """
            {
              "male": ["https://www.minecraftskins.com/uploads/skins/2026/07/01/anglo-saxon-villager-24163964.png?v980"],
              "female": ["https://www.minecraftskins.com/uploads/skins/2026/03/12/commoner-rimuru-23920421.png?v980"],
              "boy": [],
              "girl": []
            }
            """;

    private final Path path;
    private Map<String, List<String>> skins = Map.of();

    public VillagerSkinSettings(Path path) {
        this.path = path;
    }

    public boolean reload() {
        try {
            if (Files.notExists(path)) {
                Files.createDirectories(path.getParent());
                Files.writeString(path, DEFAULT, StandardOpenOption.CREATE_NEW);
            }
            var hostFile = path.resolveSibling("skin_allowed_hosts.txt");
            Set<String> allowedHosts = Files.isRegularFile(hostFile) ? readAllowedHosts(hostFile) : Set.of();
            var candidate = new HashMap<String, List<String>>();
            try (var reader = Files.newBufferedReader(path)) {
                var root = JsonParser.parseReader(reader);
                if (!root.isJsonObject() || !root.getAsJsonObject().keySet().equals(CATEGORIES)) {
                    throw new IllegalArgumentException("Expected exactly male, female, boy and girl");
                }
                for (var entry : root.getAsJsonObject().entrySet()) {
                    if (!entry.getValue().isJsonArray() || entry.getValue().getAsJsonArray().size() > 256) {
                        throw new IllegalArgumentException(entry.getKey() + " must be an array with up to 256 URLs");
                    }
                    var urls = new ArrayList<String>();
                    for (var value : entry.getValue().getAsJsonArray()) {
                        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                            throw new IllegalArgumentException(entry.getKey() + " entries must be URLs");
                        }
                        String url = value.getAsString();
                        URI parsed = validateUrl(url);
                        if (!allowedHosts.isEmpty() && !allowedHosts.contains(parsed.getHost().toLowerCase(Locale.ROOT))) {
                            throw new IllegalArgumentException("Skin domain is outside the configured allowlist");
                        }
                        urls.add(url);
                    }
                    candidate.put(entry.getKey(), List.copyOf(urls));
                }
            }
            skins = Map.copyOf(candidate);
            return true;
        } catch (IOException | IllegalArgumentException | com.google.gson.JsonParseException ex) {
            LogUtils.getLogger().warn("Unable to read Medieval RPG villager skin options from {}: {}", path, ex.getMessage());
            return false;
        }
    }

    private static Set<String> readAllowedHosts(Path file) throws IOException {
        var hosts = new java.util.HashSet<String>();
        try (var lines = Files.lines(file)) {
            for (String raw : lines.limit(129).toList()) {
                String host = raw.strip().toLowerCase(Locale.ROOT);
                if (host.isEmpty() || host.startsWith("#")) {
                    continue;
                }
                if (hosts.size() >= 128 || !host.matches("[a-z0-9-]+(\\.[a-z0-9-]+)+")) {
                    throw new IllegalArgumentException("Invalid or excessive skin domains");
                }
                hosts.add(host);
            }
        }
        return Set.copyOf(hosts);
    }

    public Optional<String> pick(boolean female, boolean child, RandomSource random) {
        String category = child ? (female ? "girl" : "boy") : (female ? "female" : "male");
        var candidates = skins.getOrDefault(category, List.of());
        return candidates.isEmpty() ? Optional.empty() : Optional.of(candidates.get(random.nextInt(candidates.size())));
    }

    public static URI validateUrl(String value) {
        if (value.length() > 1024 || value.chars().anyMatch(ch -> ch <= 32 || ch >= 127)) {
            throw new IllegalArgumentException("Invalid skin URL length or characters");
        }
        var url = URI.create(value);
        if (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null || url.getUserInfo() != null
                || url.getFragment() != null || url.getPort() != -1 && url.getPort() != 443
                || !url.getHost().toLowerCase(Locale.ROOT).matches("[a-z0-9-]+(\\.[a-z0-9-]+)+")) {
            throw new IllegalArgumentException("An HTTPS URL without credentials is required");
        }
        return url;
    }
}
