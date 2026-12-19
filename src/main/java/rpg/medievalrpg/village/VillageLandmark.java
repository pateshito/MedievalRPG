package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;

import java.util.Locale;

/** A building of a village and the block in front of its door; shown on the client's world map. */
public record VillageLandmark(String role, BlockPos pos) {
    public static final int LIMIT = 128;
    /** Most landmarks sent to a client for its map, across all villages. */
    public static final int MAP_LIMIT = 2048;

    public VillageLandmark {
        role = role.toLowerCase(Locale.ROOT);
        pos = pos.immutable();
    }

    /** Plain houses have no shop or service, so the map leaves them out to keep the useful buildings readable. */
    public boolean shownOnMap() {
        return !role.equals("home");
    }
}
