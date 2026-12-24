package rpg.medievalrpg.player.character;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/** Whom a character fights for: the Crown and its villages, or the Legion and its dark capital. */
public enum Side implements StringRepresentable {
    GOOD, EVIL;

    public static final Codec<Side> CODEC = StringRepresentable.fromEnum(Side::values);
    public static final StreamCodec<ByteBuf, Side> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(Side::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Side::ordinal);

    public Side other() {
        return this == GOOD ? EVIL : GOOD;
    }

    /** Name used in the translation keys and in the save. */
    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
