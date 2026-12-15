package rpg.medievalrpg.player.progression;

import java.util.function.ToDoubleFunction;

/**
 * Secondary statistics derived from the effective attribute offsets (effective value minus {@link RpgAttribute#BASE}).
 * Every bonus is a flat number. Points have diminishing returns ({@link #curve}): full value up to
 * {@link #FULL_VALUE_POINTS}, then a smooth decline down to {@link #FLOOR} of the initial value. There are no hard caps;
 * values that would break the game at 100 % approach it without reaching it. A negative offset (racial or class
 * penalty) is applied linearly. See DISEÑO_PROGRESION.md, section 1.
 */
public record DerivedAttributes(double healthBonus, double healthRegen, double meleeDamage, double knockback,
                                double armor, double knockbackResistance, double stamina, double staminaRegen,
                                double arrowDamage,
                                double criticalChance, double criticalDamage, double speedBonus, double attackSpeed,
                                double safeFall, double mana, double magicalDamage, double magicWard, double manaRegen,
                                double tradeBonus, double luck) {
    public static final double FULL_VALUE_POINTS = 10;
    public static final double SLOPE = 40;
    public static final double FLOOR = 0.25;
    /** Point at which a point is worth exactly {@link #FLOOR}. */
    private static final double FLOOR_START = FULL_VALUE_POINTS + SLOPE * (1 / FLOOR - 1);
    private static final double FLOOR_TOTAL = FULL_VALUE_POINTS + SLOPE * Math.log(1 / FLOOR);
    public static final double BASE_STAMINA = 20;
    public static final double BASE_MANA = 20;
    public static final double BASE_MANA_REGEN = 1;
    public static final double BASE_STAMINA_REGEN = 2;
    public static final double BASE_CRIT_CHANCE = 0.05;
    public static final double BASE_CRIT_DAMAGE = 1;

    public static DerivedAttributes calculate(ToDoubleFunction<RpgAttribute> offsets) {
        double strength = curve(offsets.applyAsDouble(RpgAttribute.STRENGTH));
        double dexterity = curve(offsets.applyAsDouble(RpgAttribute.DEXTERITY));
        double vitality = curve(offsets.applyAsDouble(RpgAttribute.VITALITY));
        double intelligence = curve(offsets.applyAsDouble(RpgAttribute.INTELLIGENCE));
        double wisdom = curve(offsets.applyAsDouble(RpgAttribute.WISDOM));
        double agility = curve(offsets.applyAsDouble(RpgAttribute.AGILITY));
        double resistance = curve(offsets.applyAsDouble(RpgAttribute.RESISTANCE));
        double charisma = curve(offsets.applyAsDouble(RpgAttribute.CHARISMA));
        double luck = curve(offsets.applyAsDouble(RpgAttribute.LUCK));

        double critChance = Math.max(0, BASE_CRIT_CHANCE + dexterity * 0.005 + luck * 0.001);
        double critDamage = Math.max(0, BASE_CRIT_DAMAGE + dexterity * 0.05);
        if (critChance > 1) {
            // Each percentage point above a certain critical becomes 0.1 extra critical damage.
            critDamage += (critChance - 1) * 10;
            critChance = 1;
        }
        return new DerivedAttributes(
                vitality * 0.2,
                Math.max(0, vitality * 0.02),
                strength * 0.1,
                strength * 0.02,
                resistance * 0.075,
                resistance <= 0 ? 0 : resistance / (resistance + 100),
                Math.max(0, BASE_STAMINA + resistance),
                Math.max(0, BASE_STAMINA_REGEN + (resistance + vitality) * 0.05),
                dexterity * 0.05,
                critChance,
                critDamage,
                agility * 0.002,
                agility * 0.02,
                agility * 0.1,
                Math.max(0, BASE_MANA + intelligence * 2),
                intelligence * 0.1,
                wisdom * 0.1,
                Math.max(0, BASE_MANA_REGEN + wisdom * 0.05),
                charisma <= 0 ? Math.max(-0.5, charisma * 0.01) : 0.5 * charisma / (charisma + 40),
                luck * 0.1
        );
    }

    /**
     * Accumulated value of {@code points} effective points, in units of the value of one of the first points.
     * 10 → 10, 50 → 37.7, 250 → 95.5, 1000 → 283. Negative offsets stay linear.
     */
    public static double curve(double points) {
        if (points <= FULL_VALUE_POINTS) {
            return points;
        }
        if (points <= FLOOR_START) {
            return FULL_VALUE_POINTS + SLOPE * Math.log1p((points - FULL_VALUE_POINTS) / SLOPE);
        }
        return FLOOR_TOTAL + FLOOR * (points - FLOOR_START);
    }
}
