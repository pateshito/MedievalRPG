package rpg.medievalrpg.manual;

import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The first things worth doing, in the order the manual lists them. Each ticks itself the first time the player does it. */
public enum FirstStep implements StringRepresentable {
    TALK("key.use"),
    TRADE(),
    ERRAND("key.medievalrpg.errands"),
    ATTRIBUTE("key.medievalrpg.progression"),
    GUILD(),
    SKILL("key.medievalrpg.skill_1", "key.medievalrpg.skill_2", "key.medievalrpg.skill_3"),
    REPAIR(),
    /** Only for gnomes: a robot of their own, working. */
    ROBOT();

    static final StringRepresentable.EnumCodec<FirstStep> CODEC = StringRepresentable.fromEnum(FirstStep::values);
    private final String[] keys;

    FirstStep(String... keys) {
        this.keys = keys;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The steps of a gnome, or of anybody else. */
    public static List<FirstStep> of(boolean gnome) {
        return Arrays.stream(values()).filter(step -> gnome || step != ROBOT).toList();
    }

    public String translationKey() {
        return "manual.medievalrpg.step." + getSerializedName();
    }

    /** How to do it, with the keys the reader has set. */
    public Component how() {
        return ManualChapter.text(translationKey() + ".how", keys);
    }

    public int keys() {
        return keys.length;
    }
}
