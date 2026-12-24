package rpg.medievalrpg.player.character;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.player.progression.RpgAttribute;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.List;
import java.util.Optional;

public record CharacterCatalog(Map<ResourceLocation, Race> races, Map<ResourceLocation, Archetype> classes, Map<ResourceLocation, Skill> skills) {
    private static final String RESOURCE = "/data/medievalrpg/character/catalog.json";
    private static final Codec<Map<RpgAttribute, Double>> MULTIPLIERS =
            Codec.unboundedMap(RpgAttribute.CODEC, Codec.doubleRange(0.25, 4));
    private static final Codec<Map<ResourceLocation, Double>> AFFINITIES =
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.doubleRange(0.25, 4));

    private static final Codec<CharacterCatalog> CODEC = RecordCodecBuilder.<CharacterCatalog>create(instance -> instance.group(
            Codec.unboundedMap(ResourceLocation.CODEC, Race.CODEC).fieldOf("races").forGetter(CharacterCatalog::races),
            Codec.unboundedMap(ResourceLocation.CODEC, Archetype.CODEC).fieldOf("classes").forGetter(CharacterCatalog::classes),
            Codec.unboundedMap(ResourceLocation.CODEC, Skill.CODEC).fieldOf("skills").forGetter(CharacterCatalog::skills)
    ).apply(instance, CharacterCatalog::new)).validate(catalog -> {
        var human = catalog.races.get(ResourceLocation.fromNamespaceAndPath("medievalrpg", "human"));
        var dwarf = catalog.races.get(ResourceLocation.fromNamespaceAndPath("medievalrpg", "dwarf"));
        if (human == null || human.standingScale != 1 || dwarf == null || dwarf.standingHeight(CharacterAppearance.STEPS) >= human.standingHeight()
                || catalog.classes.isEmpty()) {
            return DataResult.error(() -> "Catalog must include classes, a vanilla-sized human and a dwarf shorter than it");
        }
        for (var entry : catalog.classes.entrySet()) {
            var skills = entry.getValue().skills();
            if (skills.stream().distinct().count() != skills.size() || !catalog.skills.keySet().containsAll(skills)) {
                return DataResult.error(() -> "Duplicate or unknown skill in " + entry.getKey());
            }
            if (!catalog.races.keySet().containsAll(entry.getValue().onlyRaces())) {
                return DataResult.error(() -> "Unknown race of " + entry.getKey());
            }
        }
        return DataResult.success(catalog);
    });

    public CharacterCatalog {
        races = Map.copyOf(races);
        classes = Map.copyOf(classes);
        skills = Map.copyOf(skills);
    }

    /** Whether {@code race} can take the class: a special one is only for its races, and some of them have no other. */
    public boolean allows(ResourceLocation race, ResourceLocation archetype) {
        var chosen = classes.get(archetype);
        if (chosen == null || !races.containsKey(race)) return false;
        return chosen.special() ? chosen.onlyRaces().contains(race)
                : classes.values().stream().noneMatch(other -> other.sole() && other.onlyRaces().contains(race));
    }

    /** Whether someone of {@code race} can fight for {@code side}. */
    public boolean allows(ResourceLocation race, Side side) {
        var chosen = races.get(race);
        return chosen != null && chosen.allegiance().allows(side);
    }

    /** The races of one group of peoples, in the order of their names. */
    public List<ResourceLocation> racesOf(Allegiance allegiance) {
        return races.entrySet().stream().filter(entry -> entry.getValue().allegiance() == allegiance).map(Map.Entry::getKey).sorted().toList();
    }

    /** Whether the class is only for some races. */
    public boolean special(ResourceLocation archetype) {
        var chosen = classes.get(archetype);
        return chosen != null && chosen.special();
    }

    /** The classes a character of {@code race} can have: the special ones first, each group in the order of their names. */
    public List<ResourceLocation> classesFor(ResourceLocation race) {
        return classes.keySet().stream().filter(archetype -> allows(race, archetype))
                .sorted(java.util.Comparator.<ResourceLocation, Boolean>comparing(this::special).reversed().thenComparing(java.util.Comparator.naturalOrder())).toList();
    }

    public double multiplier(CharacterIdentity identity, RpgAttribute attribute) {
        var race = races.get(identity.race());
        var archetype = classes.get(identity.archetype());
        return (race == null ? 1 : race.multiplier(attribute)) * (archetype == null ? 1 : archetype.multiplier(attribute));
    }

    public static CharacterCatalog loadBuiltIn() {
        var stream = CharacterCatalog.class.getResourceAsStream(RESOURCE);
        if (stream == null) {
            throw new IllegalStateException("Missing " + RESOURCE);
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                    .getOrThrow(message -> new IllegalStateException(RESOURCE + ": " + message));
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read " + RESOURCE, ex);
        }
    }

    /**
     * {@code heightStep}: blocks each step of the chosen height adds to or takes from the body itself, collisions
     * included. At 0 the chosen height is only a small change of the drawing. {@code startingHealth}: health of a new
     * character of the race, whatever its class; without it, the usual 20 changed by its vitality. {@code allegiance}: the
     * side its people fight for.
     */
    public record Race(double standingScale, double heightStep, int lifeExpectancy, double spawnWeight, Optional<Double> startingHealth, Allegiance allegiance,
                       Map<RpgAttribute, Double> multipliers,
                       Map<ResourceLocation, Double> professionAffinities,
                       Map<ResourceLocation, Double> masteryAffinities) {
        static final Codec<Race> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.doubleRange(0.25, 2).fieldOf("standing_scale").forGetter(Race::standingScale),
                Codec.doubleRange(0, 0.2).optionalFieldOf("height_step", 0.0).forGetter(Race::heightStep),
                Codec.intRange(1, 1000).fieldOf("life_expectancy").forGetter(Race::lifeExpectancy),
                Codec.doubleRange(0, 100).fieldOf("spawn_weight").forGetter(Race::spawnWeight),
                Codec.doubleRange(1, 100).optionalFieldOf("starting_health").forGetter(Race::startingHealth),
                Allegiance.CODEC.optionalFieldOf("side", Allegiance.GOOD).forGetter(Race::allegiance),
                MULTIPLIERS.fieldOf("attribute_multipliers").forGetter(Race::multipliers),
                AFFINITIES.optionalFieldOf("profession_xp_multipliers", Map.of()).forGetter(Race::professionAffinities),
                AFFINITIES.optionalFieldOf("mastery_xp_multipliers", Map.of()).forGetter(Race::masteryAffinities)
        ).apply(instance, Race::new));

        public Race {
            multipliers = Map.copyOf(multipliers);
            professionAffinities = Map.copyOf(professionAffinities);
            masteryAffinities = Map.copyOf(masteryAffinities);
        }

        public double standingHeight() {
            return 1.8 * standingScale;
        }

        /** The height in blocks of someone whose appearance has {@code height}, from 0 to {@link CharacterAppearance#STEPS}. */
        public double standingHeight(int height) {
            return standingHeight() + heightStep * (height - CharacterAppearance.STEPS / 2);
        }

        /** The scale of someone whose appearance has {@code height}. */
        public double scale(int height) {
            return heightStep == 0 ? standingScale : standingHeight(height) / 1.8;
        }

        public double standingWidth() {
            return 0.6 * standingScale;
        }

        public double multiplier(RpgAttribute attribute) {
            return multipliers.getOrDefault(attribute, 1.0);
        }
    }

    /** {@code onlyRaces}: those that can take it, empty for all; {@code sole}: they can take no other. */
    public record Archetype(Map<RpgAttribute, Double> multipliers, List<ResourceLocation> skills, List<ResourceLocation> onlyRaces, boolean sole) {
        static final Codec<Archetype> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                MULTIPLIERS.fieldOf("attribute_multipliers").forGetter(Archetype::multipliers),
                ResourceLocation.CODEC.listOf().fieldOf("skills").forGetter(Archetype::skills),
                ResourceLocation.CODEC.listOf().optionalFieldOf("only_races", List.of()).forGetter(Archetype::onlyRaces),
                com.mojang.serialization.Codec.BOOL.optionalFieldOf("sole", false).forGetter(Archetype::sole)
        ).apply(instance, Archetype::new));

        public Archetype {
            multipliers = Map.copyOf(multipliers);
            skills = List.copyOf(skills);
            onlyRaces = List.copyOf(onlyRaces);
        }

        public boolean special() {
            return !onlyRaces.isEmpty();
        }

        public double multiplier(RpgAttribute attribute) {
            return multipliers.getOrDefault(attribute, 1.0);
        }
    }

    public record Skill(String kind, int unlockLevel) {
        static final Codec<Skill> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.validate(kind -> kind.equals("active") || kind.equals("passive")
                        ? DataResult.success(kind) : DataResult.error(() -> "Unknown skill kind: " + kind))
                        .fieldOf("kind").forGetter(Skill::kind),
                Codec.intRange(0, 500).fieldOf("unlock_level").forGetter(Skill::unlockLevel)
        ).apply(instance, Skill::new));
    }
}
