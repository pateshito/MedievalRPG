package rpg.medievalrpg.rune;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import rpg.medievalrpg.hunter.HunterGear;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** The runes dwarves engrave, with the forging level each asks for. What each does is in {@link RunePowers}. */
public enum Rune implements StringRepresentable {
    TEMPER(1, 0xC9CED8, Kind.WEAPON, Kind.TOOL, Kind.ARMOR),
    FURY(1, 0xE0483C, Kind.WEAPON),
    STONE(1, 0xA59A8C, Kind.ARMOR),
    HASTE(1, 0xE08A4C, Kind.TOOL),
    FROST(2, 0x8AD8F0, Kind.WEAPON),
    MOUNTAIN(2, 0x7C9A5C, Kind.ARMOR),
    EMBER(3, 0xFF9A30, Kind.WEAPON),
    HEARTH(3, 0xF06A3A, Kind.ARMOR),
    SEAM(3, 0xF4CC48, Kind.TOOL),
    THIRST(4, 0xB02848, Kind.WEAPON),
    THUNDER(5, 0xB08CFF, Kind.WEAPON),
    OATH(5, 0xFFE9A0, Kind.ARMOR);

    /** What a rune is engraved in. An axe is both a weapon and a tool. */
    public enum Kind { WEAPON, TOOL, ARMOR }

    public static final Codec<Rune> CODEC = StringRepresentable.fromEnum(Rune::values);
    public static final StreamCodec<ByteBuf, Rune> STREAM_CODEC = ByteBufCodecs.idMapper(
            ByIdMap.continuous(Rune::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Rune::ordinal);
    private final int level, color;
    private final Set<Kind> kinds;

    Rune(int level, int color, Kind first, Kind... others) {
        this.level = level;
        this.color = color;
        this.kinds = EnumSet.of(first, others);
    }

    /** What {@code stack} is for a rune; nothing if it takes none. Hunting gear has the essences of its monsters instead. */
    public static Set<Kind> kinds(ItemStack stack) {
        var kinds = EnumSet.noneOf(Kind.class);
        var item = stack.getItem();
        if (stack.isEmpty() || item instanceof HunterGear) return kinds;
        if (item instanceof ArmorItem) kinds.add(Kind.ARMOR);
        var kind = rpg.medievalrpg.arsenal.Armed.kind(stack);
        // What is thrown by the handful takes none.
        if (kind != null && stack.getMaxStackSize() == 1) kinds.add(Kind.WEAPON);
        if (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || item instanceof ProjectileWeaponItem || item instanceof TridentItem || item instanceof MaceItem) kinds.add(Kind.WEAPON);
        if (stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES) || stack.is(ItemTags.SHOVELS)) kinds.add(Kind.TOOL);
        return kinds;
    }

    /** Whether it can be engraved in {@code stack}. What never wears down has no use for being tempered. */
    public boolean canGoIn(ItemStack stack) {
        return kinds(stack).stream().anyMatch(kinds::contains) && (this != TEMPER || stack.isDamageableItem());
    }

    /** The forging level that knows how to engrave it. */
    public int level() {
        return level;
    }

    public int color() {
        return color;
    }

    public MutableComponent title() {
        return Component.translatable("rune.medievalrpg." + getSerializedName()).withStyle(style -> style.withColor(color));
    }

    public MutableComponent effect() {
        return Component.translatable("rune.medievalrpg." + getSerializedName() + ".effect");
    }

    /** The things it is engraved in, for its tooltip. */
    public MutableComponent places() {
        var text = Component.empty();
        for (var kind : kinds) {
            if (!text.getSiblings().isEmpty()) text.append(", ");
            text.append(Component.translatable("rune.medievalrpg.kind." + kind.name().toLowerCase(Locale.ROOT)));
        }
        return text;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
