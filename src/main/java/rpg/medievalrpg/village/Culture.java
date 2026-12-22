package rpg.medievalrpg.village;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.Biome;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * How a race lives: the kind of settlement it builds ({@link Habitat}), how often its villages appear in the world and
 * in which biomes. Every village is of a single race. Read from {@code data/medievalrpg/village/cultures.json}.
 */
public record Culture(ResourceLocation race, Habitat habitat, int worldWeight, List<TagKey<Biome>> biomes) {
    private static final String RESOURCE = "/data/medievalrpg/village/cultures.json";
    private static Map<ResourceLocation, Culture> builtIn;

    /** The kind of settlement, its terrain and its look. */
    public enum Habitat implements StringRepresentable {
        /** Humans: Towns and Towers buildings around a plaza on open ground. */
        TOWNS,
        /** Elves: light wooden houses among the trees of a forest. */
        GROVE,
        /** Orcs: a palisaded camp of hide and log huts on dry grassland. */
        CAMP,
        /** Beastfolk: thatched lodges on stilts in jungles and taigas. */
        LODGE,
        /** Dwarves: halls carved inside a mountain, entered through a gate in its side. */
        HOLD,
        /** Goblins: a warren of tunnels under a meadow or a small hill. */
        WARREN,
        /** Dark elves: a lit cavern deep underground, reached by a spiral shaft. */
        CAVERN,
        /** Giants: big stone halls on the top of a high mountain. */
        PEAK,
        /** Gnomes: a cavern under hot land, warmed by lava, with houses of brick and tuff among veins of coal and copper. */
        WORKSHOP;

        static final Codec<Habitat> CODEC = StringRepresentable.fromEnum(Habitat::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** Built below the surface: the district reaches down, not up. */
        public boolean underground() {
            return this == HOLD || this == WARREN || this == CAVERN || this == WORKSHOP;
        }
    }

    private record Entry(Habitat habitat, int worldWeight, List<ResourceLocation> biomes) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Habitat.CODEC.fieldOf("habitat").forGetter(Entry::habitat),
                Codec.intRange(0, 1000).fieldOf("world_weight").forGetter(Entry::worldWeight),
                ResourceLocation.CODEC.listOf().fieldOf("biomes").forGetter(Entry::biomes)
        ).apply(instance, Entry::new));
    }

    static final Codec<Map<ResourceLocation, Culture>> CODEC = Codec.unboundedMap(ResourceLocation.CODEC, Entry.CODEC)
            .xmap(entries -> {
                var cultures = new LinkedHashMap<ResourceLocation, Culture>();
                entries.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> cultures.put(entry.getKey(),
                        new Culture(entry.getKey(), entry.getValue().habitat(), entry.getValue().worldWeight(),
                                entry.getValue().biomes().stream().map(id -> TagKey.create(Registries.BIOME, id)).toList())));
                return Map.copyOf(cultures);
            }, cultures -> {
                var entries = new LinkedHashMap<ResourceLocation, Entry>();
                cultures.forEach((race, culture) -> entries.put(race, new Entry(culture.habitat(), culture.worldWeight(),
                        culture.biomes().stream().map(TagKey::location).toList())));
                return entries;
            });

    public Culture {
        biomes = List.copyOf(biomes);
    }

    /** All cultures, by race, in a stable order. */
    public static synchronized Map<ResourceLocation, Culture> all() {
        if (builtIn == null) {
            var stream = Culture.class.getResourceAsStream(RESOURCE);
            if (stream == null) throw new IllegalStateException("Missing " + RESOURCE);
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                var parsed = CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                        .getOrThrow(message -> new IllegalStateException(RESOURCE + ": " + message));
                var sorted = new LinkedHashMap<ResourceLocation, Culture>();
                parsed.entrySet().stream().sorted(Map.Entry.comparingByKey())
                        .forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
                builtIn = java.util.Collections.unmodifiableMap(sorted);
            } catch (IOException ex) {
                throw new IllegalStateException("Cannot read " + RESOURCE, ex);
            }
        }
        return builtIn;
    }

    /** The culture of {@code race}; races without one live like humans. */
    public static Culture of(ResourceLocation race) {
        var culture = all().get(race);
        if (culture != null) return culture;
        return Optional.ofNullable(all().get(HUMAN)).map(human -> new Culture(race, human.habitat(), 0, human.biomes()))
                .orElseGet(() -> new Culture(race, Habitat.TOWNS, 0, List.of()));
    }

    public static final ResourceLocation HUMAN = ResourceLocation.fromNamespaceAndPath("medievalrpg", "human");

    /** Whether a village of this culture may stand in {@code biome}. */
    public boolean suits(Holder<Biome> biome) {
        return biomes.stream().anyMatch(biome::is);
    }
}
