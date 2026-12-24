package rpg.medievalrpg.player.character;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.regex.Pattern;

public record CharacterIdentity(String name, ResourceLocation race, ResourceLocation archetype, CharacterAppearance appearance, Side side) {
    /** The player's account name (letters, digits and underscores), or a name written before accounts were used. */
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N}_][\\p{L}\\p{M}\\p{N}_ '’-]{0,31}");
    private static final Codec<String> NAME_CODEC = Codec.STRING.validate(name ->
            validName(name) ? DataResult.success(name) : DataResult.error(() -> "Invalid character name"));

    public static final Codec<CharacterIdentity> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            NAME_CODEC.fieldOf("name").forGetter(CharacterIdentity::name),
            ResourceLocation.CODEC.fieldOf("race").forGetter(CharacterIdentity::race),
            ResourceLocation.CODEC.fieldOf("class").forGetter(CharacterIdentity::archetype),
            CharacterAppearance.CODEC.optionalFieldOf("appearance", CharacterAppearance.DEFAULT).forGetter(CharacterIdentity::appearance),
            // Characters from before there were two sides all belong to the Crown.
            Side.CODEC.optionalFieldOf("side", Side.GOOD).forGetter(CharacterIdentity::side)
    ).apply(instance, CharacterIdentity::new));

    public CharacterIdentity(String name, ResourceLocation race, ResourceLocation archetype, CharacterAppearance appearance) {
        this(name, race, archetype, appearance, Side.GOOD);
    }

    /** A character with the default look (characters saved before looks existed load this way). */
    public CharacterIdentity(String name, ResourceLocation race, ResourceLocation archetype) {
        this(name, race, archetype, CharacterAppearance.DEFAULT);
    }

    /** The same character under another name. */
    public CharacterIdentity withName(String value) {
        return new CharacterIdentity(value, race, archetype, appearance, side);
    }

    /** The same character fighting for {@code value}. */
    public CharacterIdentity withSide(Side value) {
        return new CharacterIdentity(name, race, archetype, appearance, value);
    }

    public static boolean validName(String name) {
        return NAME.matcher(name).matches() && name.strip().equals(name);
    }
}
