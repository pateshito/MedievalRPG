package rpg.medievalrpg.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client options of the mod's HUD, editable in Mods → Medieval RPG → Config (file medievalrpg-client.toml). */
public final class HudSettings {
    /** AUTO puts the plate at the top, on the side away from Xaero's minimap. */
    public enum Corner { AUTO, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue SCALE;
    public static final ModConfigSpec.EnumValue<Corner> CORNER;

    static {
        var builder = new ModConfigSpec.Builder();
        SCALE = builder.comment("Size of the level, XP, mana and stamina plate, in percent of its full size.")
                .translation("medievalrpg.configuration.hudScale")
                .defineInRange("hudScale", 75, 50, 150);
        CORNER = builder.comment("Screen corner where the plate is drawn. AUTO: at the top, on the side away from the minimap.")
                .translation("medievalrpg.configuration.hudCorner")
                .defineEnum("hudCorner", Corner.AUTO);
        SPEC = builder.build();
    }

    private HudSettings() {}

    /** Current scale, safe to call before the config file has loaded. */
    static float scale() {
        return SPEC.isLoaded() ? SCALE.get() / 100f : 0.75f;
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
