package rpg.medievalrpg.gadget;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.Locale;

/** What a gnome can fit in a piece of scrap armour, one in each. What each does is in {@link Gadgets} and {@link Jetpack}. */
public enum Gadget implements StringRepresentable {
    /** Lights the surroundings. */
    HELMET_LAMP(EquipmentSlot.HEAD),
    /** Shows its wearer the enemies nearby through the walls. */
    SPY_GOGGLES(EquipmentSlot.HEAD),
    /** Short flights on coal. */
    JETPACK(EquipmentSlot.CHEST),
    REINFORCED_PLATES(EquipmentSlot.CHEST),
    /** Mends the scrap armour worn with scrap from the inventory. */
    MENDING_ARM(EquipmentSlot.CHEST),
    /** Faster, and climbs whole blocks without jumping. */
    LEG_PISTONS(EquipmentSlot.LEGS),
    /** Higher jumps and softer falls. */
    BOOT_SPRINGS(EquipmentSlot.FEET),
    /** Draws in what lies on the ground. */
    SCRAP_MAGNET(EquipmentSlot.FEET);

    public static final Codec<Gadget> CODEC = StringRepresentable.fromEnum(Gadget::values);
    public static final StreamCodec<ByteBuf, Gadget> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(Gadget::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Gadget::ordinal);
    private final EquipmentSlot slot;

    Gadget(EquipmentSlot slot) {
        this.slot = slot;
    }

    public EquipmentSlot slot() {
        return slot;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
