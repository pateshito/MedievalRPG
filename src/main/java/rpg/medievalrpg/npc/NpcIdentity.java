package rpg.medievalrpg.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.player.character.Breed;

import java.util.Optional;
import java.util.UUID;

public record NpcIdentity(String name, ResourceLocation race, String trait, boolean female, int years,
                          Optional<String> skinUrl, Optional<Breed> known) {
    public static final Codec<NpcIdentity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(NpcIdentity::name),
            ResourceLocation.CODEC.fieldOf("race").forGetter(NpcIdentity::race),
            Codec.STRING.fieldOf("trait").forGetter(NpcIdentity::trait),
            Codec.BOOL.fieldOf("female").forGetter(NpcIdentity::female),
            Codec.intRange(0, 1000).fieldOf("years").forGetter(NpcIdentity::years),
            Codec.STRING.optionalFieldOf("skin").forGetter(NpcIdentity::skinUrl),
            Breed.CODEC.optionalFieldOf("breed").forGetter(NpcIdentity::known)
    ).apply(instance, NpcIdentity::new));

    /** Somebody whose species, if of the beastfolk, comes from their id. */
    public NpcIdentity(String name, ResourceLocation race, String trait, boolean female, int years, Optional<String> skinUrl) {
        this(name, race, trait, female, years, skinUrl, Optional.empty());
    }

    /** The species of {@code id}, who has this identity: that of a parent for those born in a village. It only counts for the beastfolk. */
    public Breed breed(UUID id) {
        return known.orElseGet(() -> Breed.of(id));
    }
}
