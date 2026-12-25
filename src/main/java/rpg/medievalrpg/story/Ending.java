package rpg.medievalrpg.story;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** What the player writes at the foot of the page. */
public enum Ending implements StringRepresentable {
    /** Her name, again: she is somebody, and the oath can be read. */
    NAME,
    /** Nothing: the page burns, and one day the kings will die. */
    BURN,
    /** Their own name: they keep the secret, and she goes free without remembering it. */
    CHAIR;

    static final StringRepresentable.EnumCodec<Ending> CODEC = StringRepresentable.fromEnum(Ending::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
