package rpg.medievalrpg.village;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

/** Where a new character appears for the first time, chosen by the player on the character sheet. */
public enum StartPlace {
    CAPITAL, RACE_VILLAGE, RANDOM;

    public static final StreamCodec<ByteBuf, StartPlace> CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(StartPlace::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), StartPlace::ordinal);

    /** Name used in the translation keys. */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
