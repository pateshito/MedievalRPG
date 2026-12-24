package rpg.medievalrpg.player.skill;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.player.progression.Vitals;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Class skills and the class quest that unlocks each one (DISEÑO_PROGRESION.md, section 6). Built into the mod, so
 * server and client read the same file. Skills keep the file's order, which is the order the quest board shows.
 */
public record SkillCatalog(List<Skill> list) {
    private static final String RESOURCE = "/data/medievalrpg/skills/skills.json";
    /** One more skill per class, taught by the king (rpg.medievalrpg.king) instead of a class quest. */
    private static final String ULTIMATES = "/data/medievalrpg/skills/ultimates.json";
    public static final Set<String> ACTIVE_EFFECTS = Set.of("strike", "cleave", "bolt", "dash", "heal", "buff", "nova",
            "robot_repair", "robot_pressure", "robot_boost", "robot_burst", "robot_call", "robot_charge", "robot_volley",
            "raise", "minion_buff", "minion_heal", "minion_burst", "minion_strike", "beast_call", "beast_pack", "throw", "grab", "quake",
            "place", "trigger", "mark", "oil", "flurry", "finisher", "lunge");
    public static final Set<String> PASSIVE_EFFECTS = Set.of("attribute", "bonus", "extra");
    public static final Set<String> BONUSES = Set.of("damage_taken", "arrow_damage", "technique_damage", "spell_damage",
            "healing", "cost", "cooldown", "robot_damage", "robot_armor", "robot_fuel", "robot_repair", "robot_pressure", "scrap_find",
            "minion_health", "minion_damage", "minion_time", "beast_guard", "beast_xp", "drain", "throw_damage", "plague_damage", "plague_spread",
            "fixture_damage", "fixture_time", "fixture_radius", "night", "offhand", "step_damage", "prey_damage", "oil_time");
    /** What an {@code extra} passive gives one or more of. */
    public static final Set<String> EXTRAS = Set.of("thralls", "runes", "totems", "traps", "steps");
    /** What {@code robot_boost} can raise for a while. */
    public static final Set<String> ROBOT_BOOSTS = Set.of("damage", "speed", "armor", "repair");
    public static final Set<String> OBJECTIVES = Set.of("kill", "gather", "visit");
    /** Kill target that counts every hostile creature. */
    public static final String ANY_MONSTER = "monster";

    private static final Codec<SkillCatalog> CODEC = RecordCodecBuilder.<SkillCatalog>create(instance -> instance.group(
            Skill.CODEC.listOf().fieldOf("skills").forGetter(SkillCatalog::list)
    ).apply(instance, SkillCatalog::new)).validate(SkillCatalog::validate);

    private static SkillCatalog builtIn;

    public SkillCatalog {
        list = List.copyOf(list);
    }

    public static synchronized SkillCatalog get() {
        if (builtIn == null) {
            var all = new java.util.ArrayList<>(load(RESOURCE).list());
            for (var skill : load(ULTIMATES).list()) all.add(skill.asUltimate());
            builtIn = validate(new SkillCatalog(all)).getOrThrow(IllegalStateException::new);
        }
        return builtIn;
    }

    private static SkillCatalog load(String resource) {
        var stream = SkillCatalog.class.getResourceAsStream(resource);
        if (stream == null) {
            throw new IllegalStateException("Missing " + resource);
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                    .getOrThrow(message -> new IllegalStateException(resource + ": " + message));
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read " + resource, ex);
        }
    }

    public Optional<Skill> skill(ResourceLocation id) {
        return list.stream().filter(skill -> skill.id().equals(id)).findFirst();
    }

    /** The skills of a class learnt with class quests, in board order. */
    public List<Skill> of(ResourceLocation archetype) {
        return list.stream().filter(skill -> !skill.ultimate() && skill.archetype().equals(archetype)).toList();
    }

    /** The ultimate skill of a class: its quest is part of the last one the king gives. */
    public Optional<Skill> ultimate(ResourceLocation archetype) {
        return list.stream().filter(skill -> skill.ultimate() && skill.archetype().equals(archetype)).findFirst();
    }

    private static DataResult<SkillCatalog> validate(SkillCatalog catalog) {
        var ids = new HashSet<ResourceLocation>();
        var byId = new LinkedHashMap<ResourceLocation, Skill>();
        for (var skill : catalog.list) {
            if (!ids.add(skill.id())) {
                return DataResult.error(() -> "Duplicate skill " + skill.id());
            }
            byId.put(skill.id(), skill);
            String problem = skill.problem();
            if (problem != null) {
                return DataResult.error(() -> skill.id() + ": " + problem);
            }
        }
        for (var skill : catalog.list) {
            var after = skill.quest().after();
            if (after.isPresent()) {
                var previous = byId.get(after.get());
                if (previous == null || !previous.archetype().equals(skill.archetype())
                        || catalog.list.indexOf(previous) > catalog.list.indexOf(skill)) {
                    return DataResult.error(() -> skill.id() + " follows an unknown, foreign or later skill");
                }
            }
        }
        return DataResult.success(catalog);
    }

    public enum Kind { ACTIVE, PASSIVE }

    public record Cost(Vitals.Resource resource, double amount) {
        static final Codec<Vitals.Resource> RESOURCE_CODEC = Codec.STRING.comapFlatMap(name -> switch (name) {
            case "mana" -> DataResult.success(Vitals.Resource.MANA);
            case "stamina" -> DataResult.success(Vitals.Resource.STAMINA);
            default -> DataResult.error(() -> "Unknown resource " + name);
        }, resource -> resource == Vitals.Resource.MANA ? "mana" : "stamina");
        static final Codec<Cost> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                RESOURCE_CODEC.fieldOf("resource").forGetter(Cost::resource),
                Codec.doubleRange(0, 1000).fieldOf("amount").forGetter(Cost::amount)
        ).apply(instance, Cost::new));
    }

    /**
     * What a skill does. {@code target} is a mob effect for active skills, a vanilla attribute for {@code attribute}
     * passives, what to raise for {@code robot_boost} and a bonus name for {@code bonus} passives. {@code kind} is what is
     * thrown, set in the ground or set off by the special classes. {@code stat} is the attribute that scales the power.
     */
    public record Effect(String type, Optional<RpgAttribute> stat, Optional<String> kind, Optional<String> target, Map<String, Double> values) {
        static final Codec<Effect> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("type").forGetter(Effect::type),
                RpgAttribute.CODEC.optionalFieldOf("stat").forGetter(Effect::stat),
                Codec.STRING.optionalFieldOf("kind").forGetter(Effect::kind),
                Codec.STRING.optionalFieldOf("target").forGetter(Effect::target),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("values", Map.of()).forGetter(Effect::values)
        ).apply(instance, Effect::new));

        public Effect {
            values = Map.copyOf(values);
        }

        public double value(String key) {
            return values.getOrDefault(key, 0.0);
        }

        /**
         * Damage or healing before bonuses: {@code base + per_point × points}, plus {@code weapon ×} the weapon's
         * attack damage when the skill uses it. {@code points} are the stat's effective points (never below 0).
         */
        public double power(String baseKey, double points, double weaponDamage) {
            double total = value(baseKey) + value("per_point") * Math.max(0, points);
            return total + value("weapon") * weaponDamage;
        }

        /** Spells (Intelligence or Wisdom) deal magic damage; techniques (Strength or Dexterity) physical damage. */
        public boolean magical() {
            return stat.map(attribute -> attribute == RpgAttribute.INTELLIGENCE || attribute == RpgAttribute.WISDOM)
                    .orElse(false);
        }
    }

    public record Objective(String type, Optional<String> target, int count, int minDistance, int maxDistance) {
        public static final Codec<Objective> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("type").forGetter(Objective::type),
                Codec.STRING.optionalFieldOf("target").forGetter(Objective::target),
                Codec.intRange(1, 1000).optionalFieldOf("count", 1).forGetter(Objective::count),
                Codec.intRange(0, 10_000).optionalFieldOf("min_distance", 0).forGetter(Objective::minDistance),
                Codec.intRange(0, 10_000).optionalFieldOf("max_distance", 0).forGetter(Objective::maxDistance)
        ).apply(instance, Objective::new));

        /** How many steps finish the objective: a visit is one step, reaching the place. */
        public int goal() {
            return type.equals("visit") ? 1 : count;
        }

        /** Target without the leading {@code #} of a tag. */
        public String targetId() {
            var value = target.orElse("");
            return value.startsWith("#") ? value.substring(1) : value;
        }

        public boolean tag() {
            return target.orElse("").startsWith("#");
        }

        /** Why the objective is unusable, or null if it is fine. */
        public String problem() {
            if (!OBJECTIVES.contains(type)) return "unknown objective " + type;
            boolean visit = type.equals("visit");
            if (!visit && target.isEmpty()) return "the objective needs a target";
            if (visit && (minDistance < 32 || maxDistance < minDistance)) return "a visit needs 32 <= min_distance <= max_distance";
            if (!visit && target.filter(ANY_MONSTER::equals).isEmpty() && ResourceLocation.tryParse(targetId()) == null) {
                return "bad objective target";
            }
            return null;
        }
    }

    public record Quest(int minLevel, Optional<ResourceLocation> after, Objective objective, int xp, long copper) {
        static final Codec<Quest> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, 500).fieldOf("min_level").forGetter(Quest::minLevel),
                ResourceLocation.CODEC.optionalFieldOf("after").forGetter(Quest::after),
                Objective.CODEC.fieldOf("objective").forGetter(Quest::objective),
                Codec.intRange(0, 100_000).optionalFieldOf("xp", 0).forGetter(Quest::xp),
                Codec.LONG.optionalFieldOf("copper", 0L).forGetter(Quest::copper)
        ).apply(instance, Quest::new));
    }

    /** {@code extra} are effects that follow the main one, with its own numbers each. */
    public record Skill(ResourceLocation id, ResourceLocation archetype, Kind kind, ResourceLocation icon,
                        Optional<Cost> cost, double cooldown, Effect effect, Quest quest, List<Effect> extra, boolean ultimate) {
        static final Codec<Kind> KIND = Codec.STRING.comapFlatMap(name -> switch (name) {
            case "active" -> DataResult.success(Kind.ACTIVE);
            case "passive" -> DataResult.success(Kind.PASSIVE);
            default -> DataResult.error(() -> "Unknown skill kind " + name);
        }, kind -> kind == Kind.ACTIVE ? "active" : "passive");
        static final Codec<Skill> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(Skill::id),
                ResourceLocation.CODEC.fieldOf("class").forGetter(Skill::archetype),
                KIND.fieldOf("kind").forGetter(Skill::kind),
                ResourceLocation.CODEC.fieldOf("icon").forGetter(Skill::icon),
                Cost.CODEC.optionalFieldOf("cost").forGetter(Skill::cost),
                Codec.doubleRange(0, 3600).optionalFieldOf("cooldown", 0.0).forGetter(Skill::cooldown),
                Effect.CODEC.fieldOf("effect").forGetter(Skill::effect),
                Quest.CODEC.fieldOf("quest").forGetter(Skill::quest),
                Effect.CODEC.listOf().optionalFieldOf("extra", List.of()).forGetter(Skill::extra)
        ).apply(instance, (id, archetype, kind, icon, cost, cooldown, effect, quest, extra) ->
                new Skill(id, archetype, kind, icon, cost, cooldown, effect, quest, extra, false)));

        Skill asUltimate() {
            return new Skill(id, archetype, kind, icon, cost, cooldown, effect, quest, extra, true);
        }

        public boolean active() {
            return kind == Kind.ACTIVE;
        }

        public String translationKey() {
            return "skill." + id.getNamespace() + "." + id.getPath();
        }

        /** Why the definition is unusable, or null if it is fine. */
        String problem() {
            if (ultimate && !active()) return "an ultimate is an active skill";
            if (active() && (cost.isEmpty() || cooldown <= 0)) return "an active skill needs a cost and a cooldown";
            if (!active() && !extra.isEmpty()) return "a passive has a single effect";
            for (var each : extra) {
                String problem = problem(each);
                if (problem != null) return problem;
            }
            String problem = problem(effect);
            return problem != null ? problem : quest.objective().problem();
        }

        private String problem(Effect effect) {
            var type = effect.type();
            if (active()) {
                if (!ACTIVE_EFFECTS.contains(type)) return "unknown active effect " + type;
                if (Set.of("strike", "cleave", "bolt", "heal", "nova", "robot_repair", "robot_burst", "robot_charge", "robot_volley").contains(type) && effect.stat().isEmpty()) {
                    return type + " needs a stat";
                }
                String special = rpg.medievalrpg.special.SpecialSkills.problem(effect);
                if (special != null) return special;
                if (Set.of("buff").contains(type) && effect.target().isEmpty()) return "buff needs a mob effect";
                if (Set.of("strike", "bolt").contains(type) && effect.value("range") <= 0) return type + " needs a range";
                if (Set.of("cleave", "nova", "robot_burst").contains(type) && effect.value("radius") <= 0) return type + " needs a radius";
                if (type.equals("robot_boost") && (effect.target().filter(ROBOT_BOOSTS::contains).isEmpty()
                        || effect.value("amount") <= 0 || effect.value("seconds") <= 0)) return "robot_boost needs what to raise, an amount and seconds";
                if (type.equals("robot_pressure") && effect.value("amount") <= 0) return "robot_pressure needs an amount";
                if (type.equals("dash") && effect.value("distance") == 0) return "dash needs a distance";
            } else {
                if (!PASSIVE_EFFECTS.contains(type)) return "unknown passive effect " + type;
                if (cost.isPresent() || cooldown > 0) return "a passive skill has no cost or cooldown";
                if (effect.target().isEmpty()) return "a passive needs a target";
                if (type.equals("extra")) return !EXTRAS.contains(effect.target().get()) || effect.value("amount") < 1 ? "an extra is one more of something known" : null;
                if (type.equals("bonus") && !BONUSES.contains(effect.target().get())) return "unknown bonus";
                if (type.equals("bonus") && (effect.value("amount") <= 0 || effect.value("amount") >= 1)) {
                    return "a bonus is a fraction between 0 and 1";
                }
            }
            return null;
        }
    }
}
