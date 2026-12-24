package rpg.medievalrpg.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.family.Genes;
import rpg.medievalrpg.player.character.Breed;

import java.util.Optional;
import java.util.UUID;

public record NpcIdentity(String name, ResourceLocation race, String trait, boolean female, int years,
                          Optional<String> skinUrl, Optional<Breed> known, Optional<Genes> genes) {
    public static final Codec<NpcIdentity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(NpcIdentity::name),
            ResourceLocation.CODEC.fieldOf("race").forGetter(NpcIdentity::race),
            Codec.STRING.fieldOf("trait").forGetter(NpcIdentity::trait),
            Codec.BOOL.fieldOf("female").forGetter(NpcIdentity::female),
            Codec.intRange(0, 1000).fieldOf("years").forGetter(NpcIdentity::years),
            Codec.STRING.optionalFieldOf("skin").forGetter(NpcIdentity::skinUrl),
            Breed.CODEC.optionalFieldOf("breed").forGetter(NpcIdentity::known),
            Genes.CODEC.optionalFieldOf("genes").forGetter(NpcIdentity::genes)
    ).apply(instance, NpcIdentity::new));

    /** Somebody whose species, if of the beastfolk, comes from their id. */
    public NpcIdentity(String name, ResourceLocation race, String trait, boolean female, int years, Optional<String> skinUrl) {
        this(name, race, trait, female, years, skinUrl, Optional.empty(), Optional.empty());
    }

    /** Somebody born of known parents: their race is that of their head. */
    public static NpcIdentity born(String name, String trait, boolean female, Genes genes) {
        var head = genes.part(Genes.HEAD);
        return new NpcIdentity(name, head.race(), trait, female, 0, Optional.empty(), head.race().equals(Breed.RACE) ? Optional.of(head.breed()) : Optional.empty(), Optional.of(genes));
    }

    public NpcIdentity aged(int value) {
        return new NpcIdentity(name, race, trait, female, value, skinUrl, known, genes);
    }

    public NpcIdentity named(String value) {
        return new NpcIdentity(value, race, trait, female, years, skinUrl, known, genes);
    }

    /** The same person, with {@code value} written down. */
    public NpcIdentity with(Genes value) {
        return new NpcIdentity(name, race, trait, female, years, skinUrl, known, Optional.of(value));
    }

    /** What {@code id}, who has this identity, hands down to their children. */
    public Genes heritage(UUID id) {
        return genes.orElseGet(() -> Genes.villager(id, race, female, breed(id)));
    }

    /** The species of {@code id}, who has this identity: that of a parent for those born in a village. It only counts for the beastfolk. */
    public Breed breed(UUID id) {
        return known.orElseGet(() -> Breed.of(id));
    }
}
