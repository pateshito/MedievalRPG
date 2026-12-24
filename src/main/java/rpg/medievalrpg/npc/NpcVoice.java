package rpg.medievalrpg.npc;

import java.util.List;
import java.util.UUID;

/**
 * Voz de un aldeano al hablar: un balbuceo de una sílaba por letra. Cada raza tiene sus propias muestras (su timbre
 * y su tono de partida) y su ritmo; dentro de ella, cada tipo fija cuánto sube o baja el tono, cuánto varía entre
 * letras y la velocidad. Los hombres solo reciben voces masculinas y las mujeres femeninas; dentro de su
 * género la voz se sortea una vez a partir del UUID del aldeano, así que siempre suena igual.
 */
public enum NpcVoice {
    DEEP(false, 0.60F, 0.05F, 24),
    GRUFF(false, 0.70F, 0.12F, 27),
    WARM(false, 0.82F, 0.07F, 28),
    LIVELY(false, 0.94F, 0.15F, 33),
    SOFT(true, 1.12F, 0.06F, 26),
    SWEET(true, 1.28F, 0.09F, 29),
    BRIGHT(true, 1.45F, 0.13F, 33),
    SHRILL(true, 1.62F, 0.16F, 36);

    private static final List<NpcVoice> MALE = List.of(DEEP, GRUFF, WARM, LIVELY);
    private static final List<NpcVoice> FEMALE = List.of(SOFT, SWEET, BRIGHT, SHRILL);

    public final boolean female;
    /** Multiplicador del tono de las muestras (Minecraft lo limita a 0,5–2). */
    public final float pitch;
    /** Variación de tono de una letra a otra. */
    public final float spread;
    /** Letras por segundo. */
    public final int speed;

    NpcVoice(boolean female, float pitch, float spread, int speed) {
        this.female = female;
        this.pitch = pitch;
        this.spread = spread;
        this.speed = speed;
    }

    public static NpcVoice of(UUID id, boolean female) {
        var options = female ? FEMALE : MALE;
        long mix = id.getMostSignificantBits() * 31 + id.getLeastSignificantBits();
        mix ^= mix >>> 29;
        return options.get(Math.floorMod(mix, options.size()));
    }

    /** Races with their own syllable samples, made by tools/villager_voice.py. */
    public static final java.util.Set<String> RACES =
            java.util.Set.of("human", "elf", "dark_elf", "dwarf", "orc", "beastfolk", "goblin", "giant", "gnome",
                    "undead", "ratman", "lizardman", "demon", "troll");

    public static boolean knownRace(String race) {
        return RACES.contains(race);
    }

    /** How fast each race talks, against a human: giants slowly, goblins in a rush. */
    public static float raceSpeed(String race) {
        return switch (race) {
            case "giant", "troll" -> 0.78F;
            case "orc", "undead" -> 0.88F;
            case "dark_elf" -> 0.9F;
            case "elf", "beastfolk", "demon", "lizardman" -> 0.95F;
            case "goblin", "ratman" -> 1.25F;
            case "gnome" -> 1.18F;
            default -> 1F;
        };
    }

    public static NpcVoice byId(int id) {
        var values = values();
        return values[Math.floorMod(id, values.length)];
    }
}
