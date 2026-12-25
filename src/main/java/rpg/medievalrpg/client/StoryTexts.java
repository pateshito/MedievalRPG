package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.registry.ModAttachments;

/**
 * The words of the main story, all of them in the language files. Those that have a version of their own for a race or for the
 * Legion, {@code <key>.<race>} or {@code <key>.evil}, are told in that one. All of them know who listens and the keys they use.
 */
final class StoryTexts {
    static final String KEY = "story.medievalrpg.";
    private static final String[] KEYS = {"key.medievalrpg.errands", "key.medievalrpg.progression", "key.medievalrpg.skill_1", "key.medievalrpg.species", "key.medievalrpg.mount",
            "key.medievalrpg.war", "key.medievalrpg.story", "key.medievalrpg.party", "key.use"};

    private StoryTexts() {}

    private static CharacterIdentity identity() {
        var player = Minecraft.getInstance().player;
        return player == null ? null : player.getData(ModAttachments.CHARACTER_STATUS).identity().orElse(null);
    }

    static boolean evil() {
        return KingScreen.side() == rpg.medievalrpg.player.character.Side.EVIL;
    }

    /** The version of {@code key} for whoever plays, or null if there is none at all. */
    private static String version(String key) {
        var identity = identity();
        if (identity != null && I18n.exists(key + "." + identity.race().getPath())) return key + "." + identity.race().getPath();
        if (evil() && I18n.exists(key + ".evil")) return key + ".evil";
        return I18n.exists(key) ? key : null;
    }

    static boolean has(String key) {
        return version(KEY + key) != null;
    }

    static Component get(String key) {
        var version = version(KEY + key);
        if (version == null) return Component.literal(KEY + key);
        var player = Minecraft.getInstance().player;
        var identity = identity();
        var args = new Object[3 + KEYS.length];
        args[0] = player == null ? "" : player.getName();
        args[1] = identity == null ? "" : CharacterCreationScreen.optionName("races", identity.race());
        args[2] = identity == null ? "" : CharacterCreationScreen.optionName("classes", identity.archetype());
        for (int i = 0; i < KEYS.length; i++) args[3 + i] = Component.keybind(KEYS[i]);
        return Component.translatable(version, args);
    }
}
