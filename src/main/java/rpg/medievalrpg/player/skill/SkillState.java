package rpg.medievalrpg.player.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A player's skills: the ones unlocked by class quests, the three active skills on Z, X and C, the passives turned
 * off, and the class quests in progress. Immutable; every change returns a new state.
 */
public record SkillState(Set<ResourceLocation> unlocked, List<Optional<ResourceLocation>> slots,
                         Set<ResourceLocation> disabled, Map<ResourceLocation, QuestProgress> quests) {
    public static final int SLOTS = 3;
    /** The place after the slots: the ultimate skill, which has a key of its own and needs no equipping. */
    public static final int ULTIMATE = SLOTS;
    public static final int MAX_QUESTS = 3;
    public static final SkillState EMPTY = new SkillState(Set.of(), emptySlots(), Set.of(), Map.of());

    private static final Codec<Optional<ResourceLocation>> SLOT = Codec.STRING.xmap(
            text -> Optional.ofNullable(text.isEmpty() ? null : ResourceLocation.tryParse(text)),
            slot -> slot.map(ResourceLocation::toString).orElse(""));
    public static final Codec<SkillState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.listOf().<Set<ResourceLocation>>xmap(LinkedHashSet::new, List::copyOf)
                    .optionalFieldOf("unlocked", Set.of()).forGetter(SkillState::unlocked),
            SLOT.listOf().optionalFieldOf("slots", List.of()).forGetter(SkillState::slots),
            ResourceLocation.CODEC.listOf().<Set<ResourceLocation>>xmap(LinkedHashSet::new, List::copyOf)
                    .optionalFieldOf("disabled", Set.of()).forGetter(SkillState::disabled),
            Codec.unboundedMap(ResourceLocation.CODEC, QuestProgress.CODEC).optionalFieldOf("quests", Map.of())
                    .forGetter(SkillState::quests)
    ).apply(instance, SkillState::new));

    public SkillState {
        unlocked = Set.copyOf(new LinkedHashSet<>(unlocked));
        var fixed = new ArrayList<>(slots);
        while (fixed.size() < SLOTS) fixed.add(Optional.empty());
        slots = List.copyOf(fixed.subList(0, SLOTS));
        disabled = Set.copyOf(disabled);
        quests = Map.copyOf(new LinkedHashMap<>(quests));
    }

    private static List<Optional<ResourceLocation>> emptySlots() {
        var empty = new ArrayList<Optional<ResourceLocation>>();
        for (int i = 0; i < SLOTS; i++) empty.add(Optional.empty());
        return empty;
    }

    public boolean knows(ResourceLocation skill) {
        return unlocked.contains(skill);
    }

    public Optional<ResourceLocation> slot(int index) {
        return index < 0 || index >= SLOTS ? Optional.empty() : slots.get(index);
    }

    /** A passive is on unless the player turned it off. */
    public boolean enabled(ResourceLocation skill) {
        return unlocked.contains(skill) && !disabled.contains(skill);
    }

    public SkillState unlock(ResourceLocation skill) {
        var next = new LinkedHashSet<>(unlocked);
        next.add(skill);
        var remaining = new LinkedHashMap<>(quests);
        remaining.remove(skill);
        return new SkillState(next, slots, disabled, remaining);
    }

    /** Puts {@code skill} (or nothing) in a slot; a skill already in another slot moves. */
    public SkillState equip(int index, Optional<ResourceLocation> skill) {
        var next = new ArrayList<>(slots);
        skill.ifPresent(id -> {
            for (int i = 0; i < next.size(); i++) {
                if (next.get(i).filter(id::equals).isPresent()) next.set(i, Optional.empty());
            }
        });
        next.set(index, skill);
        return new SkillState(unlocked, next, disabled, quests);
    }

    /** Equips {@code skill} in the first free slot, if there is one and it is not equipped yet. */
    public SkillState equipIfFree(ResourceLocation skill) {
        if (slots.contains(Optional.of(skill))) return this;
        for (int i = 0; i < SLOTS; i++) {
            if (slots.get(i).isEmpty()) return equip(i, Optional.of(skill));
        }
        return this;
    }

    public SkillState toggle(ResourceLocation passive, boolean on) {
        var next = new LinkedHashSet<>(disabled);
        if (on) next.remove(passive);
        else next.add(passive);
        return new SkillState(unlocked, slots, next, quests);
    }

    public SkillState withQuest(ResourceLocation skill, QuestProgress progress) {
        var next = new LinkedHashMap<>(quests);
        next.put(skill, progress);
        return new SkillState(unlocked, slots, disabled, next);
    }

    public SkillState withoutQuest(ResourceLocation skill) {
        var next = new LinkedHashMap<>(quests);
        next.remove(skill);
        return new SkillState(unlocked, slots, disabled, next);
    }

    /** Steps done towards a class quest's objective and, for a visit, the place to reach. */
    public record QuestProgress(int progress, Optional<BlockPos> destination) {
        public static final Codec<QuestProgress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, 100_000).fieldOf("progress").forGetter(QuestProgress::progress),
                BlockPos.CODEC.optionalFieldOf("destination").forGetter(QuestProgress::destination)
        ).apply(instance, QuestProgress::new));

        public QuestProgress advance(int goal) {
            return new QuestProgress(Math.min(goal, progress + 1), destination);
        }
    }
}
