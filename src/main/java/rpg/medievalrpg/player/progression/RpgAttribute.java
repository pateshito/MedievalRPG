package rpg.medievalrpg.player.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.Locale;

public enum RpgAttribute {
    STRENGTH, DEXTERITY, VITALITY, INTELLIGENCE, WISDOM, AGILITY, RESISTANCE, CHARISMA, LUCK;

    public static final int BASE = 10;
    public static final Codec<RpgAttribute> CODEC = Codec.STRING.comapFlatMap(id -> {
        for (var attribute : values()) {
            if (attribute.id().equals(id)) {
                return DataResult.success(attribute);
            }
        }
        return DataResult.error(() -> "Unknown RPG attribute: " + id);
    }, RpgAttribute::id);

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "attribute.medievalrpg." + id();
    }
}
