package rpg.medievalrpg.player.character;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.regex.Pattern;

public record CharacterIdentity(String name, ResourceLocation race, ResourceLocation archetype) {
    private static final Pattern NAME = Pattern.compile("[\\p{L}][\\p{L}\\p{M} '’-]{1,31}");
    private static final Codec<String> NAME_CODEC = Codec.STRING.validate(name ->
            validName(name) ? DataResult.success(name) : DataResult.error(() -> "Invalid character name"));

    public static final Codec<CharacterIdentity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            NAME_CODEC.fieldOf("name").forGetter(CharacterIdentity::name),
            ResourceLocation.CODEC.fieldOf("race").forGetter(CharacterIdentity::race),
            ResourceLocation.CODEC.fieldOf("class").forGetter(CharacterIdentity::archetype)
    ).apply(instance, CharacterIdentity::new));

    public static boolean validName(String name) {
        return NAME.matcher(name).matches() && name.strip().equals(name);
    }
}
