package rpg.medievalrpg.client;

import com.mojang.logging.LogUtils;
import xaero.hud.minimap.BuiltInHudModules;

/** Reads which screen corner Xaero's minimap is anchored to, so the mod's HUD can keep out of its way. */
final class XaeroMinimapPlacement {
    private static boolean disabled;

    private XaeroMinimapPlacement() {}

    /** The corner holding the minimap, or null when it is hidden, centred or its position cannot be read. */
    static HudSettings.Corner corner() {
        if (disabled) return null;
        try {
            var session = BuiltInHudModules.MINIMAP.getCurrentSession();
            if (session == null || !session.isActive()) return null;
            var transform = BuiltInHudModules.MINIMAP.getUsedTransform();
            if (transform == null || transform.centered) return null;
            if (transform.fromBottom) {
                return transform.fromRight ? HudSettings.Corner.BOTTOM_RIGHT : HudSettings.Corner.BOTTOM_LEFT;
            }
            return transform.fromRight ? HudSettings.Corner.TOP_RIGHT : HudSettings.Corner.TOP_LEFT;
        } catch (LinkageError | RuntimeException failure) {
            disabled = true;
            LogUtils.getLogger().warn("Could not read the position of Xaero's minimap; the HUD stays top left", failure);
            return null;
        }
    }
}
