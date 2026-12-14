package rpg.medievalrpg.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

public record NpcIdentity(String name, ResourceLocation race, String trait, boolean female, int years,
                          Optional<String> skinUrl) {
    public static final Codec<NpcIdentity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(NpcIdentity::name),
            ResourceLocation.CODEC.fieldOf("race").forGetter(NpcIdentity::race),
            Codec.STRING.fieldOf("trait").forGetter(NpcIdentity::trait),
            Codec.BOOL.fieldOf("female").forGetter(NpcIdentity::female),
            Codec.intRange(0, 1000).fieldOf("years").forGetter(NpcIdentity::years),
            Codec.STRING.optionalFieldOf("skin").forGetter(NpcIdentity::skinUrl)
    ).apply(instance, NpcIdentity::new));
}
