package rpg.medievalrpg.player.training;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Which resident teaches each profession and what the player must hand over to learn it (DISEÑO_PROGRESION.md,
 * section 4). Loaded from {@code professions.json}. Learning costs no money; a player keeps at most
 * {@link #maxProfessions} professions at a time.
 */
public record ProfessionCatalog(int maxProfessions, Map<TrainingTrack, Profession> professions) {
    public static final int SCHEMA_VERSION = 1;
    public static final Codec<ProfessionCatalog> CODEC = RecordCodecBuilder.<ProfessionCatalog>create(instance -> instance.group(
            Codec.INT.validate(version -> version == SCHEMA_VERSION
                    ? DataResult.success(version)
                    : DataResult.error(() -> "Unsupported professions version: " + version))
                    .fieldOf("schema_version").forGetter(catalog -> SCHEMA_VERSION),
            Codec.intRange(1, TrainingTrack.values().length).fieldOf("max_professions").forGetter(ProfessionCatalog::maxProfessions),
            Codec.unboundedMap(TrainingTrack.CODEC, Profession.CODEC).fieldOf("professions").forGetter(ProfessionCatalog::professions)
    ).apply(instance, (version, max, professions) -> new ProfessionCatalog(max, professions))).validate(catalog -> {
        for (var track : catalog.professions.keySet()) {
            if (!track.profession()) {
                return DataResult.error(() -> track.getSerializedName() + " is a weapon mastery, not a profession");
            }
        }
        return DataResult.success(catalog);
    });

    public static final ProfessionCatalog DEFAULT = new ProfessionCatalog(2, defaults());

    public ProfessionCatalog {
        professions = Map.copyOf(professions);
    }

    /**
     * Emeralds are not money in this mod. A lesson that asks for them in any of its costs falls back to the default
     * cost of that profession; files written by older versions asked for an emerald for trading.
     */
    public ProfessionCatalog withoutEmeralds() {
        var fixed = new java.util.EnumMap<TrainingTrack, Profession>(TrainingTrack.class);
        boolean changed = false;
        for (var entry : professions.entrySet()) {
            var profession = entry.getValue();
            var fallback = DEFAULT.professions.get(entry.getKey());
            if (fallback != null && profession.costs().stream().anyMatch(Cost::emerald)) {
                profession = new Profession(profession.master(), fallback.costs());
                changed = true;
            }
            fixed.put(entry.getKey(), profession);
        }
        return changed ? new ProfessionCatalog(maxProfessions, fixed) : this;
    }

    /** Professions taught by residents with {@code role}, in a stable order. */
    public List<TrainingTrack> taughtBy(String role) {
        var taught = new ArrayList<TrainingTrack>();
        for (var track : TrainingTrack.values()) {
            var profession = professions.get(track);
            if (profession != null && profession.master().equals(role)) {
                taught.add(track);
            }
        }
        return taught;
    }

    /** One way to pay for a lesson: {@code count} of an item or of any item in a tag. */
    public record Cost(Optional<ResourceLocation> item, Optional<ResourceLocation> tag, int count) {
        static final Codec<Cost> CODEC = RecordCodecBuilder.<Cost>create(instance -> instance.group(
                ResourceLocation.CODEC.optionalFieldOf("item").forGetter(Cost::item),
                ResourceLocation.CODEC.optionalFieldOf("tag").forGetter(Cost::tag),
                Codec.intRange(1, 64 * 36).fieldOf("count").forGetter(Cost::count)
        ).apply(instance, Cost::new)).validate(cost -> cost.item.isPresent() != cost.tag.isPresent()
                ? DataResult.success(cost) : DataResult.error(() -> "A cost needs either an item or a tag"));

        /** True for emeralds, emerald blocks and any tag about emeralds. */
        boolean emerald() {
            return item.map(id -> id.getPath().contains("emerald")).orElse(false)
                    || tag.map(id -> id.getPath().contains("emerald")).orElse(false);
        }

        static Cost item(String id, int count) {
            return new Cost(Optional.of(ResourceLocation.parse(id)), Optional.empty(), count);
        }

        static Cost tag(String id, int count) {
            return new Cost(Optional.empty(), Optional.of(ResourceLocation.parse(id)), count);
        }

        public boolean matches(ItemStack stack) {
            if (stack.isEmpty()) {
                return false;
            }
            if (item.isPresent()) {
                return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(item.get());
            }
            return stack.is(TagKey.create(Registries.ITEM, tag.orElseThrow()));
        }

        /** A stack to show in the interface: the item itself or the first item of the tag. */
        public ItemStack icon() {
            Item shown = item.map(BuiltInRegistries.ITEM::get).orElseGet(() -> BuiltInRegistries.ITEM
                    .getTag(TagKey.create(Registries.ITEM, tag.orElseThrow()))
                    .flatMap(set -> set.stream().findFirst()).map(holder -> holder.value())
                    .orElse(net.minecraft.world.item.Items.BARRIER));
            return new ItemStack(shown, Math.min(count, 99));
        }
    }

    /** {@code master} is the village role that teaches it; any one of the {@code costs} is enough. */
    public record Profession(String master, List<Cost> costs) {
        static final Codec<Profession> CODEC = RecordCodecBuilder.<Profession>create(instance -> instance.group(
                Codec.STRING.fieldOf("master").forGetter(Profession::master),
                Cost.CODEC.listOf().fieldOf("costs").forGetter(Profession::costs)
        ).apply(instance, Profession::new)).validate(profession -> profession.costs.isEmpty() || profession.costs.size() > 4
                ? DataResult.error(() -> "A profession needs between one and four ways to pay")
                : DataResult.success(profession));

        public Profession {
            costs = List.copyOf(costs);
        }
    }

    private static Map<TrainingTrack, Profession> defaults() {
        var map = new LinkedHashMap<TrainingTrack, Profession>();
        map.put(TrainingTrack.SMITHING, new Profession("smithy", List.of(Cost.item("minecraft:iron_ingot", 8))));
        map.put(TrainingTrack.MINING, new Profession("smithy", List.of(Cost.item("minecraft:coal", 16))));
        map.put(TrainingTrack.FARMING, new Profession("farm", List.of(Cost.item("minecraft:wheat", 16))));
        map.put(TrainingTrack.TAILORING, new Profession("market", List.of(Cost.tag("minecraft:wool", 8))));
        map.put(TrainingTrack.COOKING, new Profession("inn", List.of(Cost.tag("c:foods/raw_fish", 8),
                Cost.tag("c:foods/raw_meat", 8))));
        map.put(TrainingTrack.TRADING, new Profession("guild", List.of(Cost.item("minecraft:paper", 16))));
        map.put(TrainingTrack.HUNTING, new Profession("barracks", List.of(Cost.item("minecraft:leather", 8))));
        // There is no woodcutter building yet: the storehouse keeper, who stores the village timber, teaches it.
        map.put(TrainingTrack.WOODCUTTING, new Profession("storehouse", List.of(Cost.tag("minecraft:logs", 16))));
        return map;
    }
}
