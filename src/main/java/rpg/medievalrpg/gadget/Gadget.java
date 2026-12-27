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
    /** No longer made: see {@link OldStorage}. */
    BACKPACK(EquipmentSlot.CHEST, true),
    /** Faster, and climbs whole blocks without jumping. */
    LEG_PISTONS(EquipmentSlot.LEGS),
    /** No longer made either. */
    LEG_POCKETS(EquipmentSlot.LEGS, true),
    /** A rush of steam in any direction, on coal: see {@link SteamThrusters}. */
    STEAM_THRUSTERS(EquipmentSlot.LEGS),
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
    private final boolean old;

    Gadget(EquipmentSlot slot) {
        this(slot, false);
    }

    Gadget(EquipmentSlot slot, boolean old) {
        this.slot = slot;
        this.old = old;
    }

    public EquipmentSlot slot() {
        return slot;
    }

    /** Whether it is not made any more and only known so that those of older worlds can be given back. */
    public boolean old() {
        return old;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
