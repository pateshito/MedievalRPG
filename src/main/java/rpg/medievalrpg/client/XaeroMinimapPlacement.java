package rpg.medievalrpg.client;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModList;

/**
 * Reads which screen corner Xaero's minimap is anchored to, so the mod's HUD can keep out of its way. Xaero's maps are optional:
 * nothing of theirs may be touched unless {@link #LOADED}, and then only from a nested class.
 */
final class XaeroMinimapPlacement {
    static final boolean LOADED = ModList.get().isLoaded("xaerominimap");
    private static boolean disabled;

    private XaeroMinimapPlacement() {}

    /** The corner holding the minimap, or null when there is none, it is hidden or centred, or its position cannot be read. */
    static HudSettings.Corner corner() {
        if (!LOADED || disabled) return null;
        try {
            return Xaero.corner();
        } catch (LinkageError | RuntimeException failure) {
            disabled = true;
            LogUtils.getLogger().warn("Could not read the position of Xaero's minimap; the HUD stays top left", failure);
            return null;
        }
    }

    /** Kept apart so that Xaero's classes load only when this runs. */
    private static final class Xaero {
        static HudSettings.Corner corner() {
            var minimap = xaero.hud.minimap.BuiltInHudModules.MINIMAP;
            var session = minimap.getCurrentSession();
            if (session == null || !session.isActive()) return null;
            var transform = minimap.getUsedTransform();
            if (transform == null || transform.centered) return null;
            if (transform.fromBottom) {
                return transform.fromRight ? HudSettings.Corner.BOTTOM_RIGHT : HudSettings.Corner.BOTTOM_LEFT;
            }
            return transform.fromRight ? HudSettings.Corner.TOP_RIGHT : HudSettings.Corner.TOP_LEFT;
        }
    }
}
