package rpg.medievalrpg.special;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/** What the special classes set in the ground. {@code interval}: seconds between one thing it does and the next. */
public enum FixtureKind {
    RUNE_FIRE(Family.RUNE, 0xFF7A20, 1, false),
    RUNE_WARD(Family.RUNE, 0xF2C84B, 1, true),
    RUNE_FROST(Family.RUNE, 0x7FD8FF, 1, false),
    RUNE_MEND(Family.RUNE, 0x6BE07A, 1, true),
    RUNE_THUNDER(Family.RUNE, 0xB58CFF, 3, false),
    RUNE_ANCHOR(Family.RUNE, 0x3FD0C0, 0.5, false),
    TOTEM_HEAL(Family.TOTEM, 0x6BE07A, 2, true),
    TOTEM_STORM(Family.TOTEM, 0x8FB8FF, 1.5, false),
    TOTEM_WAR(Family.TOTEM, 0xE0402E, 1, true),
    TOTEM_EARTH(Family.TOTEM, 0xB07A3E, 1.5, false),
    TOTEM_FIRE(Family.TOTEM, 0xFF8A20, 2, false),
    TOTEM_WIND(Family.TOTEM, 0xDFF4F4, 1, true),
    TRAP_SNARE(Family.TRAP, 0xC8B48A, 0.1, false),
    TRAP_FIRE(Family.TRAP, 0xFF7A20, 0.1, false),
    TRAP_SPIKES(Family.TRAP, 0xB8BCC4, 0.1, false),
    PLAGUE_CLOUD(Family.CLOUD, 0x8CD926, 1, false),
    DEATH_CLOUD(Family.CLOUD, 0x3E3448, 1, false);

    /** {@code limit}: how many of it stand at once, without the passives that raise it. */
    public enum Family {
        RUNE(2, "runes"), TOTEM(2, "totems"), TRAP(2, "traps"), CLOUD(3, null);

        final int limit;
        @Nullable
        final String extra;

        Family(int limit, @Nullable String extra) {
            this.limit = limit;
            this.extra = extra;
        }
    }

    public final Family family;
    public final int colour;
    final double interval;
    /** Whether it is for the owner and theirs, not against their enemies. */
    final boolean kind;

    FixtureKind(Family family, int colour, double interval, boolean kind) {
        this.family = family;
        this.colour = colour;
        this.interval = interval;
        this.kind = kind;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    static FixtureKind of(String id) {
        for (var kind : values()) if (kind.id().equals(id)) return kind;
        return null;
    }
}
