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
    /** Breathes and sees under water, on coal. */
    DIVING_HELMET(EquipmentSlot.HEAD),
    /** Short flights on coal. */
    JETPACK(EquipmentSlot.CHEST),
    REINFORCED_PLATES(EquipmentSlot.CHEST),
    /** Mends the scrap armour worn with scrap from the inventory. */
    MENDING_ARM(EquipmentSlot.CHEST),
    /** Bursts on the enemies around when its wearer is badly hurt. */
    SAFETY_VALVE(EquipmentSlot.CHEST),
    /** More room for things: see {@link GadgetStorage}. */
    BACKPACK(EquipmentSlot.CHEST, 18),
    /** Faster, and climbs whole blocks without jumping. */
    LEG_PISTONS(EquipmentSlot.LEGS),
    /** A smaller backpack. */
    LEG_POCKETS(EquipmentSlot.LEGS, 9),
    /** Higher jumps and softer falls. */
    BOOT_SPRINGS(EquipmentSlot.FEET),
    /** Draws in what lies on the ground. */
    SCRAP_MAGNET(EquipmentSlot.FEET),
    /** Climbs walls. */
    CLIMBING_CLAWS(EquipmentSlot.FEET);

    public static final Codec<Gadget> CODEC = StringRepresentable.fromEnum(Gadget::values);
    public static final StreamCodec<ByteBuf, Gadget> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(Gadget::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Gadget::ordinal);
    private final EquipmentSlot slot;
    private final int slots;

    Gadget(EquipmentSlot slot) {
        this(slot, 0);
    }

    Gadget(EquipmentSlot slot, int slots) {
        this.slot = slot;
        this.slots = slots;
    }

    public EquipmentSlot slot() {
        return slot;
    }

    /** How many things it holds, if it is for that. */
    public int slots() {
        return slots;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
