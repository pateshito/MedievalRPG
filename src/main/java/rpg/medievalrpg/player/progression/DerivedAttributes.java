package rpg.medievalrpg.player.progression;

import java.util.function.ToDoubleFunction;

public record DerivedAttributes(double healthBonus, double physicalDamageBonus, double armorBonus, double speedBonus,
                                double mana, double stamina, double magicalDamage, double criticalChance,
                                double criticalDamage, double magicalResistance, double manaRegen) {
    public static DerivedAttributes calculate(ToDoubleFunction<RpgAttribute> points) {
        return new DerivedAttributes(
                clamp(points.applyAsDouble(RpgAttribute.VITALITY) * 0.5, -5, 100),
                clamp(points.applyAsDouble(RpgAttribute.STRENGTH) * 0.2, -0.75, 20),
                clamp(points.applyAsDouble(RpgAttribute.RESISTANCE) * 0.25, 0, 15),
                clamp(points.applyAsDouble(RpgAttribute.AGILITY) * 0.001, -0.02, 0.04),
                20 + 2.0 * points.applyAsDouble(RpgAttribute.INTELLIGENCE),
                20 + points.applyAsDouble(RpgAttribute.RESISTANCE) + points.applyAsDouble(RpgAttribute.VITALITY) * 0.5,
                1 + points.applyAsDouble(RpgAttribute.INTELLIGENCE) * 0.2,
                Math.min(50, 5 + points.applyAsDouble(RpgAttribute.DEXTERITY) * 0.3 + points.applyAsDouble(RpgAttribute.LUCK) * 0.2),
                Math.min(250, 150 + points.applyAsDouble(RpgAttribute.DEXTERITY) * 0.5),
                Math.min(50, points.applyAsDouble(RpgAttribute.WISDOM) * 0.5),
                1 + points.applyAsDouble(RpgAttribute.WISDOM) * 0.1
        );
    }
    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
