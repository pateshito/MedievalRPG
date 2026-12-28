package rpg.medievalrpg.manual;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The chapters of the adventurer's manual, in order. The text of each is in the language files, a key for every
 * paragraph ({@code manual.medievalrpg.<chapter>.<n>}, from 1). The keys to press are named here and shown as the reader
 * has them set.
 */
public enum ManualChapter {
    /** Written by the screen for the race and the class of the reader. */
    YOU,
    /** The list of {@link FirstStep}, after its introduction. */
    STEPS(p()),
    STORY(p("key.medievalrpg.story"), p(), p()),
    /** Only for gnomes. */
    ROBOT(p(), p(), p("key.use"), p("key.use"), p("key.inventory", "key.attack", "key.use", "key.jump"), p(), p("key.medievalrpg.robot_view"),
            p("key.medievalrpg.steam_rush"), p("key.medievalrpg.progression"), p()),
    /** Only for humans. */
    HUNTER(p(), p(), p(), p(), p(), p("key.use"), p()),
    /** Only for dwarves. */
    RUNES(p(), p(), p(), p(), p(), p()),
    /** Only for the beastfolk. */
    BREEDS(p(), p(), p(), p("key.medievalrpg.species"), p()),
    CHARACTER(p("key.medievalrpg.progression"), p(), p(), p("key.medievalrpg.hud")),
    APPEARANCE(p("key.medievalrpg.appearance"), p(), p(), p(), p()),
    SKILLS(p(), p(), p("key.medievalrpg.skill_1", "key.medievalrpg.skill_2", "key.medievalrpg.skill_3"), p("key.medievalrpg.progression")),
    VILLAGES(p("key.use"), p(), p("key.medievalrpg.pouch"), p(), p(), p("key.use"), p(), p(), p(), p("key.medievalrpg.war")),
    MOUNTS(p("key.use"), p("key.use"), p("key.medievalrpg.mount", "key.medievalrpg.mount"), p("key.medievalrpg.mount_gift"), p(), p(), p(), p()),
    DRAGONS(p(), p("key.sneak"), p(), p(), p(), p(), p(), p("key.use"), p("key.jump", "key.medievalrpg.mount_gift")),
    SEA(p(), p("key.use"), p("key.attack"), p(), p(), p("key.use"), p(), p()),
    HOLD(p("key.use"), p(), p(), p(), p("key.use"), p(), p(), p(), p()),
    FAMILY(p(), p("key.use"), p(), p(), p("key.use"), p(), p()),
    ERRANDS(p(), p("key.medievalrpg.errands"), p(), p(), p(), p(), p()),
    PROFESSIONS(p(), p(), p(), p(), p()),
    DANGERS(p(), p(), p(), p()),
    KING(p(), p(), p("key.medievalrpg.ultimate")),
    PARTY(p("key.medievalrpg.party"), p(), p()),
    ARSENAL(p(), p(), p(), p(), p(), p("key.use", "key.use"), p(), p()),
    ACCESSORIES(p("key.curios.open.desc"), p(), p(), p(), p(), p()),
    SIDES(p(), p(), p(), p(), p(), p("key.medievalrpg.war"), p());

    private final List<String[]> paragraphs;

    ManualChapter(String[]... paragraphs) {
        this.paragraphs = List.of(paragraphs);
    }

    private static String[] p(String... keys) {
        return keys;
    }

    /** What somebody of {@code race}, null if it is not known, finds in the book. */
    public static List<ManualChapter> of(@org.jetbrains.annotations.Nullable net.minecraft.resources.ResourceLocation race) {
        return Arrays.stream(values()).filter(chapter -> switch (chapter) {
            case ROBOT -> rpg.medievalrpg.robot.Gnomes.RACE.equals(race);
            case HUNTER -> rpg.medievalrpg.hunter.Hunter.RACE.equals(race);
            case RUNES -> rpg.medievalrpg.rune.RuneSmith.RACE.equals(race);
            case BREEDS -> rpg.medievalrpg.player.character.Breed.RACE.equals(race);
            default -> true;
        }).toList();
    }

    public String translationKey() {
        return "manual.medievalrpg." + name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable(translationKey());
    }

    /** How many keys each paragraph names. */
    public List<Integer> keys() {
        return paragraphs.stream().map(keys -> keys.length).toList();
    }

    public List<Component> paragraphs() {
        var out = new java.util.ArrayList<Component>();
        for (var keys : paragraphs) out.add(text(translationKey() + "." + (out.size() + 1), keys));
        return out;
    }

    static Component text(String translation, String... keys) {
        return Component.translatable(translation, Arrays.stream(keys)
                .map(key -> Component.keybind(key).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)).toArray());
    }
}
