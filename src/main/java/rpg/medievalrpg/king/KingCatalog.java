package rpg.medievalrpg.king;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.skill.SkillCatalog;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/**
 * The quests of the king and the one that earns the pass to his tower. Built into the mod, so server and client read
 * the same file. The trust a player has earned gives its level, 1 to {@link #MAX_LEVEL}; a quest is offered from the
 * level it names. The final quest asks for its own objectives and for the one of the ultimate skill of the player's
 * class ({@link SkillCatalog#ultimate}).
 */
public record KingCatalog(List<Integer> trustLevels, Quest pass, List<Quest> quests, Quest last) {
    private static final String FOLDER = "/data/medievalrpg/king/";
    public static final int MAX_LEVEL = 5;
    /** The king keeps count of no more trust than this. */
    public static final int MAX_TRUST = 200;
    /** Days before a quest already done is offered again, without its items. */
    public static final int REPEAT_DAYS = 3;

    public record Reward(ResourceLocation item, int count) {
        static final Codec<Reward> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Reward::item),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Reward::count)
        ).apply(instance, Reward::new));

        public ItemStack stack() {
            return new ItemStack(BuiltInRegistries.ITEM.get(item), count);
        }
    }

    public record Quest(String id, int level, List<SkillCatalog.Objective> objectives, int xp, long copper, int trust,
                        List<Reward> items) {
        static final Codec<Quest> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(Quest::id),
                Codec.intRange(0, MAX_LEVEL).fieldOf("level").forGetter(Quest::level),
                SkillCatalog.Objective.CODEC.listOf().fieldOf("objectives").forGetter(Quest::objectives),
                Codec.intRange(0, 100_000).optionalFieldOf("xp", 0).forGetter(Quest::xp),
                Codec.LONG.optionalFieldOf("copper", 0L).forGetter(Quest::copper),
                Codec.intRange(0, MAX_TRUST).optionalFieldOf("trust", 0).forGetter(Quest::trust),
                Reward.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Quest::items)
        ).apply(instance, Quest::new));

        public String translationKey() {
            return "king.medievalrpg.quest." + id;
        }
    }

    private static final Codec<KingCatalog> CODEC = RecordCodecBuilder.<KingCatalog>create(instance -> instance.group(
            Codec.INT.listOf().fieldOf("trust_levels").forGetter(KingCatalog::trustLevels),
            Quest.CODEC.fieldOf("pass").forGetter(KingCatalog::pass),
            Quest.CODEC.listOf().fieldOf("quests").forGetter(KingCatalog::quests),
            Quest.CODEC.fieldOf("final").forGetter(KingCatalog::last)
    ).apply(instance, KingCatalog::new)).validate(KingCatalog::validate);

    private static final java.util.EnumMap<Side, KingCatalog> BUILT_IN = new java.util.EnumMap<>(Side.class);

    /** The quests of the king of the Crown. */
    public static KingCatalog get() {
        return get(Side.GOOD);
    }

    /** The quests of the king of {@code side}: as many, of the same levels and as well paid. */
    public static synchronized KingCatalog get(Side side) {
        return BUILT_IN.computeIfAbsent(side, wanted -> load(FOLDER + (wanted == Side.EVIL ? "dark_quests.json" : "quests.json")));
    }

    private static KingCatalog load(String path) {
        var stream = KingCatalog.class.getResourceAsStream(path);
        if (stream == null) throw new IllegalStateException("Missing " + path);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                    .getOrThrow(message -> new IllegalStateException(path + ": " + message));
        } catch (IOException ex) {
            throw new IllegalStateException("Cannot read " + path, ex);
        }
    }

    private static DataResult<KingCatalog> validate(KingCatalog catalog) {
        if (catalog.trustLevels.size() != MAX_LEVEL - 1) return DataResult.error(() -> "trust_levels needs " + (MAX_LEVEL - 1) + " values");
        for (int i = 0; i < catalog.trustLevels.size(); i++) {
            int before = i == 0 ? 0 : catalog.trustLevels.get(i - 1);
            if (catalog.trustLevels.get(i) <= before || catalog.trustLevels.get(i) > MAX_TRUST) return DataResult.error(() -> "trust_levels must rise");
        }
        var all = new ArrayList<>(catalog.quests);
        all.add(catalog.pass);
        all.add(catalog.last);
        var ids = new HashSet<String>();
        for (var quest : all) {
            if (!ids.add(quest.id)) return DataResult.error(() -> "Duplicate quest " + quest.id);
            if (quest.objectives.isEmpty()) return DataResult.error(() -> quest.id + " has no objective");
            for (var objective : quest.objectives) {
                // The king sends nobody to an unmarked place: his quests are hunts and deliveries.
                String problem = objective.type().equals("visit") ? "visits are not supported" : objective.problem();
                if (problem != null) return DataResult.error(() -> quest.id + ": " + problem);
            }
        }
        return DataResult.success(catalog);
    }

    /** The trust level, from 1, that {@code trust} points give. */
    public int level(int trust) {
        int level = 1;
        for (int threshold : trustLevels) if (trust >= threshold) level++;
        return level;
    }

    /** The points at which {@code level} starts. */
    public int threshold(int level) {
        return level <= 1 ? 0 : trustLevels.get(Math.min(level, MAX_LEVEL) - 2);
    }

    /** The last quest as asked of a class: with the objective of its ultimate skill. */
    public Quest lastFor(ResourceLocation archetype) {
        var objectives = new ArrayList<>(last.objectives);
        SkillCatalog.get().ultimate(archetype).ifPresent(skill -> objectives.add(rpg.medievalrpg.stronghold.Foes.facing(skill.quest().objective(), this == get(Side.EVIL) ? Side.EVIL : Side.GOOD)));
        return new Quest(last.id, last.level, List.copyOf(objectives), last.xp, last.copper, last.trust, last.items);
    }

    /** The quest called {@code id}, as asked of a class (null for none). */
    public Optional<Quest> quest(String id, ResourceLocation archetype) {
        if (id.equals(pass.id)) return Optional.of(pass);
        if (id.equals(last.id)) return Optional.of(archetype == null ? last : lastFor(archetype));
        return quests.stream().filter(quest -> quest.id.equals(id)).findFirst();
    }
}
