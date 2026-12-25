package rpg.medievalrpg.sound;

import java.util.Locale;

/** What a player is living, among what has music of its own; the later ones give way to the earlier ones. */
public enum Mood {
    KING(64, 0, 0), BOSS(65, 0, 0), DRAGON(72, 0, 0), CORSAIRS(49, 0, 0), WAR(76, 0, 0), MARGIN(71, 0, 0), FESTIVAL(50, 3, 30), FESTIVAL_DARK(60, 3, 30), DUNGEON(87, 2, 60), CROWN(90, 1, 240), LEGION(83, 1, 240), SEA(90, 1, 200), NONE(0, 0, 0);

    /** How long the piece is, in seconds, how many times it is played before a rest (0: for as long as it lasts) and how long that rest is. */
    public final int seconds, times, rest;

    Mood(int seconds, int times, int rest) {
        this.seconds = seconds;
        this.times = times;
        this.rest = rest;
    }

    /** Its music in sounds.json. */
    public String track() {
        return "music." + name().toLowerCase(Locale.ROOT);
    }

    /** Whether somebody is fighting. */
    public boolean fight() {
        return this == KING || this == BOSS || this == DRAGON || this == CORSAIRS || this == WAR;
    }
}
