package rpg.medievalrpg.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client options of the mod's HUD, editable in Mods → Medieval RPG → Config (file medievalrpg-client.toml). */
public final class HudSettings {
    /** AUTO puts the plate at the top, on the side away from Xaero's minimap. */
    public enum Corner { AUTO, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    public static final ModConfigSpec SPEC;
    /** How this player is drawn, for everybody: with the model of the race or their own skin, and moving as the mod or as the game. */
    public static final ModConfigSpec.BooleanValue RACE_MODEL, MOD_MOTION, OWN_MUSIC;
    public static final ModConfigSpec.IntValue SCALE;
    public static final ModConfigSpec.EnumValue<Corner> CORNER;
    public static final ModConfigSpec.IntValue MARK_SCALE;
    public static final ModConfigSpec.IntValue MARK_DISTANCE;
    public static final ModConfigSpec.BooleanValue VILLAGE_WELCOME;
    public static final ModConfigSpec.BooleanValue STORY_TRACKER;

    static {
        var builder = new ModConfigSpec.Builder();
        RACE_MODEL = builder.comment("Draw your character with the model of its race. Off: with your own skin and the armour you wear. Only your character changes.")
                .translation("medievalrpg.configuration.raceModel")
                .define("raceModel", true);
        MOD_MOTION = builder.comment("Move your character with the animations of the mod. Off: with those of the game. Your own skin always uses those of the game.")
                .translation("medievalrpg.configuration.modMotion")
                .define("modMotion", true);
        SCALE = builder.comment("Size of the level, XP, mana and stamina plate, in percent of its full size.")
                .translation("medievalrpg.configuration.hudScale")
                .defineInRange("hudScale", 75, 50, 150);
        CORNER = builder.comment("Screen corner where the plate is drawn. AUTO: at the top, on the side away from the minimap.")
                .translation("medievalrpg.configuration.hudCorner")
                .defineEnum("hudCorner", Corner.AUTO);
        MARK_SCALE = builder.comment("Size of the errand marks over villagers' heads, in percent.")
                .translation("medievalrpg.configuration.errandMarkScale")
                .defineInRange("errandMarkScale", 100, 50, 300);
        MARK_DISTANCE = builder.comment("Errand marks farther than this many blocks are not drawn (the server sends up to 64).")
                .translation("medievalrpg.configuration.errandMarkDistance")
                .defineInRange("errandMarkDistance", 64, 8, 64);
        VILLAGE_WELCOME = builder.comment("Show a \"Welcome to ...\" sign with the village's name on arriving at a village.")
                .translation("medievalrpg.configuration.villageWelcome")
                .define("villageWelcome", true);
        STORY_TRACKER = builder.comment("Show the present step of the main story and the way to it.")
                .translation("medievalrpg.configuration.storyTracker")
                .define("storyTracker", true);
        OWN_MUSIC = builder.comment("Play the music of the mod in the fights with lords and kings, the battles, the capitals, the guild vaults and the feasts. Its volume is that of the game's music.")
                .translation("medievalrpg.configuration.ownMusic")
                .define("ownMusic", true);
        SPEC = builder.build();
    }

    private HudSettings() {}

    static boolean raceModel() {
        return !SPEC.isLoaded() || RACE_MODEL.get();
    }

    static boolean modMotion() {
        return !SPEC.isLoaded() || MOD_MOTION.get();
    }

    /** Tells the server, if there is one, how this player wants to be drawn. */
    static void tellServer() {
        if (net.minecraft.client.Minecraft.getInstance().getConnection() != null) rpg.medievalrpg.networking.RaceLooks.drawAs(!raceModel(), !modMotion());
    }

    /** Current scale, safe to call before the config file has loaded. */
    static float scale() {
        return SPEC.isLoaded() ? SCALE.get() / 100f : 0.75f;
    }

    static float markScale() {
        return SPEC.isLoaded() ? MARK_SCALE.get() / 100f : 1f;
    }

    static boolean villageWelcome() {
        return !SPEC.isLoaded() || VILLAGE_WELCOME.get();
    }

    static boolean storyTracker() {
        return !SPEC.isLoaded() || STORY_TRACKER.get();
    }

    static boolean ownMusic() {
        return !SPEC.isLoaded() || OWN_MUSIC.get();
    }

    static int markDistance() {
        return SPEC.isLoaded() ? MARK_DISTANCE.get() : 64;
    }

    /** The corner to draw in now: a fixed choice, or for AUTO the top corner the minimap does not use. */
    static Corner corner() {
        var chosen = SPEC.isLoaded() ? CORNER.get() : Corner.AUTO;
        return chosen == Corner.AUTO ? away(XaeroMinimapPlacement.corner()) : chosen;
    }

    static Corner away(Corner minimap) {
        return minimap == Corner.TOP_LEFT ? Corner.TOP_RIGHT : Corner.TOP_LEFT;
    }
}
