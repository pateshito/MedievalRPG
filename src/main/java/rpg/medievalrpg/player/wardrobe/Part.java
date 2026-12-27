package rpg.medievalrpg.player.wardrobe;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.arsenal.Armed;

import java.util.List;
import java.util.Locale;

/**
 * What a look is for: a part of the body or a sort of weapon. A weapon is only ever shown as another of its own sort, so
 * that whoever faces it knows what to expect.
 */
public enum Part implements StringRepresentable {
    HEAD(EquipmentSlot.HEAD), CHEST(EquipmentSlot.CHEST), LEGS(EquipmentSlot.LEGS), FEET(EquipmentSlot.FEET), SWORD(null), AXE(null), MACE(null),
    // A long weapon is seen to be long, and so on: each only as another of its sort.
    DAGGER(null), RAPIER(null), KATANA(null), SCIMITAR(null), GREATSWORD(null), BATTLEAXE(null), WARHAMMER(null), SPEAR(null), HALBERD(null), SCYTHE(null), QUARTERSTAFF(null);

    public static final Codec<Part> CODEC = StringRepresentable.fromEnum(Part::values);
    public static final StreamCodec<ByteBuf, Part> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(Part::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Part::ordinal);
    public static final List<Part> ARMOUR = List.of(HEAD, CHEST, LEGS, FEET);

    private final EquipmentSlot slot;

    Part(@Nullable EquipmentSlot slot) {
        this.slot = slot;
    }

    public boolean weapon() {
        return slot == null;
    }

    /** The slot of a part of the body; null for a weapon. */
    @Nullable
    public EquipmentSlot slot() {
        return slot;
    }

    @Nullable
    public static Part of(EquipmentSlot slot) {
        for (var part : ARMOUR) if (part.slot == slot) return part;
        return null;
    }

    /** Where {@code stack} is shown, or null if it has no look. */
    @Nullable
    public static Part of(ItemStack stack) {
        if (stack.getItem() instanceof ArmorItem armor) return of(armor.getEquipmentSlot());
        var kind = Armed.kind(stack);
        if (kind != null) return kind.melee() ? valueOf(kind.name()) : null;
        return stack.is(ItemTags.SWORDS) ? SWORD : stack.is(ItemTags.AXES) ? AXE : stack.getItem() instanceof MaceItem ? MACE : null;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
