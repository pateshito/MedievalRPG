package rpg.medievalrpg.hunter;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.StringRepresentable;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** What two essences in the same piece do together. They still do what each does alone. */
public enum Mix implements StringRepresentable {
    /** The venom burns and spreads. */
    BURNING_VENOM(Prey.SPIDER, Prey.BLAZE),
    /** Whoever vanishes leaves a blast behind. */
    PARTING_GIFT(Prey.ENDERMAN, Prey.CREEPER),
    /** The shards hold their targets. */
    BINDING_SHARDS(Prey.SKELETON, Prey.SPIDER),
    /** Blasts that feed their owner, and one more when death is cheated. */
    LAST_WORD(Prey.ZOMBIE, Prey.CREEPER),
    /** What burns is easier to hurt. */
    TAR(Prey.SLIME, Prey.BLAZE),
    /** The ailments of the dead jump to those around. */
    PLAGUE(Prey.WITHER_SKELETON, Prey.WITCH),
    /** Whoever has just vanished strikes harder, or is not seen. */
    DIVE(Prey.PHANTOM, Prey.ENDERMAN),
    /** The rays and the spines reach more than one. */
    ABYSSAL_STORM(Prey.GUARDIAN, Prey.SKELETON),
    /** Heavy blows that heal, and death cheated twice as often. */
    COLOSSUS(Prey.TROLL, Prey.ZOMBIE),
    /** Heavy blows that shake the ground. */
    AVALANCHE(Prey.TROLL, Prey.SLIME),
    /** Whoever falls to an execution frightens the rest. */
    TERROR(Prey.LORD, Prey.WITHER_SKELETON),
    /** The skulls leave fire behind. */
    BLACK_STAR(Prey.WITHER, Prey.BLAZE),
    /** The breath follows whoever fights from the air. */
    STORM_WINGS(Prey.DRAGON, Prey.PHANTOM);

    public static final Codec<Mix> CODEC = StringRepresentable.fromEnum(Mix::values);
    private final Prey first;
    private final Prey second;

    Mix(Prey first, Prey second) {
        this.first = first;
        this.second = second;
    }

    public Prey first() {
        return first;
    }

    public Prey second() {
        return second;
    }

    public boolean has(Prey prey) {
        return first == prey || second == prey;
    }

    /** The mixes in a piece with {@code essences}. */
    public static Set<Mix> in(Collection<Prey> essences) {
        var found = EnumSet.noneOf(Mix.class);
        for (var mix : values()) if (essences.contains(mix.first) && essences.contains(mix.second)) found.add(mix);
        return found;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public MutableComponent title() {
        return Component.translatable("hunter.medievalrpg.mix." + getSerializedName());
    }

    public MutableComponent effect(boolean weapon) {
        return Component.translatable("hunter.medievalrpg.mix." + getSerializedName() + (weapon ? ".weapon" : ".armor"));
    }
}
