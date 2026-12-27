package rpg.medievalrpg.client;

import net.bettercombat.BetterCombatMod;
import net.bettercombat.api.client.AttackRangeExtensions;

/** Better Combat gives somebody half as tall half the reach, and a gnome would touch nobody. The small races keep the reach of the weapon, as without that mod. */
final class BetterCombatReach {
    private BetterCombatReach() {}

    /** Only with Better Combat installed. */
    static void register() {
        AttackRangeExtensions.register(context -> new AttackRangeExtensions.Modifier(back(BetterCombatMod.config.getAttackRangeMultiplierForScale(context.player().getScale())),
                AttackRangeExtensions.Operation.MULTIPLY));
    }

    private static double back(double taken) {
        return taken > 0.05 && taken < 1 ? 1 / taken : 1;
    }
}
