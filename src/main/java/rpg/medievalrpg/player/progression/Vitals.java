package rpg.medievalrpg.player.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Current mana and stamina of a player. A negative value means "full": a new or respawned player starts full without
 * having to know its maximum yet. Only skills spend them (DISEÑO_PROGRESION.md, section 5).
 */
public record Vitals(double mana, double stamina) {
    public static final Vitals FULL = new Vitals(-1, -1);
    public static final double LIMIT = 1_000_000;
    public static final Codec<Vitals> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.doubleRange(-1, LIMIT).fieldOf("mana").forGetter(Vitals::mana),
            Codec.doubleRange(-1, LIMIT).fieldOf("stamina").forGetter(Vitals::stamina)
    ).apply(instance, Vitals::new));

    public enum Resource { MANA, STAMINA }

    /** Actual values, with "full" resolved and everything clamped to the current maxima. */
    public Vitals resolve(double maxMana, double maxStamina) {
        return new Vitals(clamp(mana, maxMana), clamp(stamina, maxStamina));
    }

    private static double clamp(double value, double max) {
        return value < 0 ? max : Math.min(value, max);
    }

    public double get(Resource resource) {
        return resource == Resource.MANA ? mana : stamina;
    }

    public Vitals with(Resource resource, double value) {
        return resource == Resource.MANA ? new Vitals(value, stamina) : new Vitals(mana, value);
    }

    /** One second of regeneration, never above the maxima. */
    public Vitals regenerate(double manaPerSecond, double staminaPerSecond, double maxMana, double maxStamina) {
        return new Vitals(Math.min(maxMana, mana + manaPerSecond), Math.min(maxStamina, stamina + staminaPerSecond));
    }
}
