package rpg.medievalrpg.npc;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Nombres y apellidos de los aldeanos, de {@code data/medievalrpg/villager_names.json}. Si existe
 * {@code config/medievalrpg/villager_names.json} con el mismo formato, se usa en su lugar.
 */
public final class NpcNames {
    private static final String BUNDLED = "/data/medievalrpg/villager_names.json";
    private static final int MAX_TRIES = 12;
    private static volatile NpcNames instance;
    private static Path override;

    final List<String> male;
    final List<String> female;
    final List<String> surnames;

    private NpcNames(List<String> male, List<String> female, List<String> surnames) {
        this.male = male;
        this.female = female;
        this.surnames = surnames;
    }

    /** Fija el archivo opcional de la carpeta de configuración; se lee la primera vez que se pide un nombre. */
    public static void setOverride(Path path) {
        override = path;
        instance = null;
    }

    static NpcNames get() {
        var names = instance;
        if (names == null) {
            synchronized (NpcNames.class) {
                if (instance == null) instance = load();
                names = instance;
            }
        }
        return names;
    }

    private static NpcNames load() {
        if (override != null && Files.isRegularFile(override)) {
            try (var reader = Files.newBufferedReader(override)) {
                return parse(reader);
            } catch (IOException | RuntimeException ex) {
                LogUtils.getLogger().warn("Unable to read villager names from {}: {}. Using the bundled list.",
                        override, ex.getMessage());
            }
        }
        try (var stream = NpcNames.class.getResourceAsStream(BUNDLED)) {
            if (stream == null) throw new IOException("missing " + BUNDLED);
            return parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("Unable to read the bundled villager names", ex);
        }
    }

    private static NpcNames parse(java.io.Reader reader) {
        var root = JsonParser.parseReader(reader).getAsJsonObject();
        return new NpcNames(list(root, "male"), list(root, "female"), list(root, "surnames"));
    }

    private static List<String> list(com.google.gson.JsonObject root, String key) {
        var values = new ArrayList<String>();
        for (var value : root.getAsJsonArray(key)) {
            String name = value.getAsString().strip();
            if (!name.isEmpty() && name.length() <= 32 && !values.contains(name)) values.add(name);
        }
        if (values.isEmpty()) throw new IllegalArgumentException(key + " must list at least one name");
        return List.copyOf(values);
    }

    /** Un nombre al azar del género pedido, evitando si se puede los que ya están en {@code taken}. */
    static String firstName(boolean female, RandomSource random, Set<String> taken) {
        var names = get();
        return pick(female ? names.female : names.male, random, taken);
    }

    /** Un apellido al azar para una familia nueva, evitando si se puede los que ya hay en la aldea. */
    static String surname(RandomSource random, Set<String> taken) {
        return pick(get().surnames, random, taken);
    }

    /** Un nombre fijo para un aldeano sin identidad del mod, sacado de su UUID. */
    static String stableFirstName(boolean female, long seed) {
        var options = female ? get().female : get().male;
        return options.get(Math.floorMod(seed, options.size()));
    }

    static boolean isFemaleName(String name) {
        return get().female.contains(name);
    }

    private static String pick(List<String> options, RandomSource random, Set<String> taken) {
        String choice = options.get(random.nextInt(options.size()));
        for (int i = 0; i < MAX_TRIES && taken.contains(choice); i++) {
            choice = options.get(random.nextInt(options.size()));
        }
        return choice;
    }
}
