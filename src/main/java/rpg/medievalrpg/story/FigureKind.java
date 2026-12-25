package rpg.medievalrpg.story;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.NpcVoice;
import rpg.medievalrpg.stronghold.GuildHalls;

import java.util.Locale;

/** Those who only live in the main story: who they are, what they look like and how they sound. */
public enum FigureKind {
    /** She travels, and everybody forgets her: the guide of the story. */
    CHRONICLER("human", true, "ranger", "chronicler", NpcVoice.SOFT, 1.02, null),
    /** He crosses people out, with the best of manners. */
    CORRECTOR("human", false, "sorcerer", "corrector", NpcVoice.WARM, 1.16, null),
    /** What is left of the founders once they have been beaten. */
    ECHO_ADVENTURERS("human", false, "knight", "fallen_champion", NpcVoice.GRUFF, 1.2, GuildHalls.Guild.ADVENTURERS),
    ECHO_MERCHANTS("beastfolk", true, "ranger", "smuggler_queen", NpcVoice.BRIGHT, 1.1, GuildHalls.Guild.MERCHANTS),
    ECHO_SMITHS("dwarf", false, "engineer", "forge_master", NpcVoice.DEEP, 1.25, GuildHalls.Guild.SMITHS),
    ECHO_MAGES("elf", true, "sorcerer", "lost_archmage", NpcVoice.SWEET, 1.15, GuildHalls.Guild.MAGES),
    /** The kings have bodies of their own: these two only speak. */
    KING("human", false, "", "", NpcVoice.WARM, 1, null),
    DARK_KING("demon", false, "", "", NpcVoice.DEEP, 1, null);

    public final ResourceLocation race;
    public final boolean female;
    /** The class whose way of wearing it suits them, and the name of what they wear in {@code armor_looks.json}. */
    public final String job, attire;
    public final NpcVoice voice;
    public final double scale;
    @Nullable
    public final GuildHalls.Guild guild;

    FigureKind(String race, boolean female, String job, String attire, NpcVoice voice, double scale, @Nullable GuildHalls.Guild guild) {
        this.race = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, race);
        this.female = female;
        this.job = job;
        this.attire = attire;
        this.voice = voice;
        this.scale = scale;
        this.guild = guild;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Whether they are only a memory, and light goes through them. */
    public boolean echo() {
        return guild != null;
    }

    public static FigureKind echo(GuildHalls.Guild guild) {
        for (var kind : values()) if (kind.guild == guild) return kind;
        throw new IllegalArgumentException("Nobody remembers " + guild);
    }

    public static FigureKind byId(int id) {
        return values()[Math.floorMod(id, values().length)];
    }
}
