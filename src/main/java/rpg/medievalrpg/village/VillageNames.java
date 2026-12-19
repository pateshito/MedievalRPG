package rpg.medievalrpg.village;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Nombres de pueblos, de {@code data/medievalrpg/village_names.json}; si existe
 * {@code config/medieval_rpg/village_names.json} con el mismo formato, se usa en su lugar.
 *
 * <p>Un nombre es una raíz unida a un adjetivo que concuerda con ella (Villa + nueva = Villanueva, Castro + rubio =
 * Castrorrubio) o uno de los nombres sueltos, y en un {@value #EPITHET_PERCENT} % de los casos lleva detrás una coletilla
 * (del Río, de los Lobos). Con las listas incluidas salen cientos de miles de nombres distintos; además
 * {@link VillageNameData} evita repetir uno ya usado en el mismo mundo.
 */
public final class VillageNames {
    private static final String BUNDLED = "/data/medievalrpg/village_names.json";
    static final int EPITHET_PERCENT = 40;
    static final int STANDALONE_PERCENT = 30;
    private static volatile VillageNames instance;
    private static Path override;

    final List<String> masculineRoots;
    final List<String> feminineRoots;
    /** Cada adjetivo como {masculino, femenino}. */
    final List<String[]> adjectives;
    final List<String> standalone;
    final List<String> epithets;

    VillageNames(List<String> masculineRoots, List<String> feminineRoots, List<String[]> adjectives,
                 List<String> standalone, List<String> epithets) {
        this.masculineRoots = masculineRoots;
        this.feminineRoots = feminineRoots;
        this.adjectives = adjectives;
        this.standalone = standalone;
        this.epithets = epithets;
    }

    /** Fija el archivo opcional de la carpeta de configuración; se lee la primera vez que se pide un nombre. */
    public static void setOverride(Path path) {
        override = path;
        instance = null;
    }

    static VillageNames get() {
        var names = instance;
        if (names == null) {
            synchronized (VillageNames.class) {
                if (instance == null) instance = load();
                names = instance;
            }
        }
        return names;
    }

    private static VillageNames load() {
        if (override != null && Files.isRegularFile(override)) {
            try (var reader = Files.newBufferedReader(override)) {
                return parse(reader);
            } catch (IOException | RuntimeException ex) {
                LogUtils.getLogger().warn("Unable to read village names from {}: {}. Using the bundled list.",
                        override, ex.getMessage());
            }
        }
        try (var stream = VillageNames.class.getResourceAsStream(BUNDLED)) {
            if (stream == null) throw new IOException("missing " + BUNDLED);
            return parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("Unable to read the bundled village names", ex);
        }
    }

    static VillageNames parse(Reader reader) {
        var root = JsonParser.parseReader(reader).getAsJsonObject();
        var adjectives = new ArrayList<String[]>();
        for (String entry : list(root, "adjectives")) {
            var forms = entry.split("\\|", 2);
            String masculine = forms[0].strip().toLowerCase(Locale.ROOT);
            String feminine = forms.length > 1 ? forms[1].strip().toLowerCase(Locale.ROOT) : masculine;
            if (!masculine.isEmpty() && !feminine.isEmpty()) adjectives.add(new String[]{masculine, feminine});
        }
        if (adjectives.isEmpty()) throw new IllegalArgumentException("adjectives must list at least one entry");
        return new VillageNames(list(root, "masculine_roots"), list(root, "feminine_roots"), List.copyOf(adjectives),
                list(root, "standalone"), list(root, "epithets"));
    }

    private static List<String> list(JsonObject root, String key) {
        var values = new ArrayList<String>();
        if (!root.has(key)) throw new IllegalArgumentException("missing " + key);
        for (var value : root.getAsJsonArray(key)) {
            String text = value.getAsString().strip();
            if (!text.isEmpty() && text.length() <= 32 && !values.contains(text)) values.add(text);
        }
        if (values.isEmpty()) throw new IllegalArgumentException(key + " must list at least one entry");
        return List.copyOf(values);
    }

    /** Un nombre al azar. */
    String draw(RandomSource random) {
        String base;
        int roots = masculineRoots.size() + feminineRoots.size();
        if (random.nextInt(100) >= STANDALONE_PERCENT) {
            int index = random.nextInt(roots);
            boolean feminine = index >= masculineRoots.size();
            String root = feminine ? feminineRoots.get(index - masculineRoots.size()) : masculineRoots.get(index);
            var adjective = adjectives.get(random.nextInt(adjectives.size()));
            base = join(root, feminine ? adjective[1] : adjective[0]);
        } else {
            base = standalone.get(random.nextInt(standalone.size()));
        }
        if (random.nextInt(100) < EPITHET_PERCENT) {
            String epithet = epithets.get(random.nextInt(epithets.size()));
            if (fits(base, epithet)) return base + " " + epithet;
        }
        return base;
    }

    /**
     * Une raíz y adjetivo como en los topónimos: la «r» tras vocal se dobla (Villarrubia), dos «a» seguidas se funden
     * (Villalta, Peñalba) y la raíz pierde la tilde (Peñonfrío).
     */
    static String join(String root, String adjective) {
        String tail = adjective.toLowerCase(Locale.ROOT);
        char last = Character.toLowerCase(root.charAt(root.length() - 1));
        boolean vowel = "aeiouáéíóú".indexOf(last) >= 0;
        if (vowel && tail.startsWith("r") && !tail.startsWith("rr")) {
            tail = "r" + tail;
        } else if (last == 'a' && tail.startsWith("a")) {
            tail = tail.substring(1);
        }
        return unstressed(root) + tail;
    }

    /** La raíz pierde la tilde al dejar de llevar el acento: Torreón + salado = Torreonsalado. */
    private static String unstressed(String root) {
        var plain = new StringBuilder(root.length());
        for (char letter : root.toCharArray()) {
            int index = "áéíóúÁÉÍÓÚ".indexOf(letter);
            plain.append(index < 0 ? letter : "aeiouAEIOU".charAt(index));
        }
        return plain.toString();
    }

    /** La coletilla no repite una palabra del nombre: nada de «Fuentefría de la Fuente» o «Torrealta de las Torres». */
    static boolean fits(String base, String epithet) {
        String noun = plain(epithet.substring(epithet.lastIndexOf(' ') + 1));
        if (noun.length() > 4 && noun.endsWith("s")) noun = noun.substring(0, noun.length() - 1);
        return !plain(base).contains(noun);
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    /** Cuántos nombres distintos pueden salir como mucho. */
    long variety() {
        long bases = (long) (masculineRoots.size() + feminineRoots.size()) * adjectives.size() + standalone.size();
        return bases * (1 + epithets.size());
    }
}
