package rpg.medievalrpg.hold;

import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Locale;

/** How far a village of a player has come. Each step reaches farther, houses more people and asks for more of both. */
public enum Rank implements StringRepresentable {
    CAMP(32, 8, 0, 0, List.of()),
    VILLAGE(48, 16, 4, 3, List.of(Kind.STORE, Kind.FARM)),
    TOWN(64, 28, 12, 7, List.of(Kind.BARRACKS, Kind.INN)),
    CITY(80, 40, 24, 11, List.of(Kind.SCHOOL, Kind.SQUARE));

    /** How far from its table it reaches, the neighbours it may have, and what it takes to get here: neighbours, kinds of building and those that cannot be missing. */
    public final int radius, most, folk, kinds;
    public final List<Kind> musts;

    Rank(int radius, int most, int folk, int kinds, List<Kind> musts) {
        this.radius = radius;
        this.most = most;
        this.folk = folk;
        this.kinds = kinds;
        this.musts = musts;
    }

    public static Rank byId(int id) {
        return values()[Math.clamp(id, 0, values().length - 1)];
    }

    /** The one after this, or this if it is the last. */
    public Rank next() {
        return byId(ordinal() + 1);
    }

    /** How many guards may leave with their lord at once. */
    public int escort() {
        return 2 + ordinal() * 2;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
