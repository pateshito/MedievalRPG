package rpg.medievalrpg.dragon;

import net.minecraft.sounds.SoundEvent;
import rpg.medievalrpg.sound.ModSounds;

import java.util.Locale;

/** What a dragon says. Each kind has a voice of its own, made by tools/sounds.py, that breaks as it grows. */
public enum DragonVoice {
    ROAR(true), GROWL(true), HURT(true), DEATH(true), SCREAM(false), INHALE(false), BREATH(false), FLAP(false), SNORE(false);

    /** How much higher the young ones do what sounds alike in all the stages. */
    private static final float[] HIGHER = {1.8F, 1.4F, 1.25F, 1.1F, 1};
    /** Whether each stage has its own. */
    private final boolean staged;

    DragonVoice(boolean staged) {
        this.staged = staged;
    }

    /** That of its sound: dragon.fire.roar_4. */
    private String key(DragonKind kind, int stage) {
        return "dragon." + kind.getSerializedName() + "." + name().toLowerCase(Locale.ROOT) + (staged ? "_" + stage : "");
    }

    /** All the sounds there are, by their names. */
    public static java.util.Set<String> keys() {
        var all = new java.util.LinkedHashSet<String>();
        for (var kind : DragonKind.values()) for (var voice : values()) for (int stage = DragonStage.CUB; stage <= DragonStage.LAST; stage++) all.add(voice.key(kind, stage));
        return all;
    }

    public SoundEvent of(DragonKind kind, int stage) {
        return ModSounds.dragon(key(kind, stage));
    }

    /** How high it has to be played for one of {@code stage}: what was made for each stage is as it should be. */
    public float pitch(int stage) {
        return staged ? 1 : HIGHER[stage];
    }

    /** The same for any sound of a dragon, its own or of the game. */
    static float pitch(SoundEvent sound, int stage) {
        return sound.getLocation().getPath().endsWith("_" + stage) ? 1 : HIGHER[stage];
    }
}
