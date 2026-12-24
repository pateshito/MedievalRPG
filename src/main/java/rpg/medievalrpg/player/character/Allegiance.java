package rpg.medievalrpg.player.character;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** Where a whole people stands. Those in the middle have some on each {@link Side}, and each of them chooses. */
public enum Allegiance implements StringRepresentable {
    GOOD, NEUTRAL, EVIL;

    public static final Codec<Allegiance> CODEC = StringRepresentable.fromEnum(Allegiance::values);

    public boolean allows(Side side) {
        return this == NEUTRAL || (this == EVIL) == (side == Side.EVIL);
    }

    /** The side of someone who has not chosen: a people in the middle starts with the Crown. */
    public Side usual() {
        return this == EVIL ? Side.EVIL : Side.GOOD;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
