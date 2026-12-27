package rpg.medievalrpg.arsenal;

import net.bettercombat.api.EntityPlayer_BetterCombat;
import net.bettercombat.logic.PlayerAttackHelper;
import net.minecraft.world.entity.player.Player;

/** Somebody with a weapon in each hand strikes with one and then with the other, if Better Combat is there to do it. */
public final class BothHands {
    private BothHands() {}

    /** Whether both hands take turns. Without Better Combat they never do. */
    public static boolean takeTurns(Player player) {
        return Fighting.betterCombat() && Theirs.takeTurns(player);
    }

    /** Whether the blow being given is of the other hand. */
    public static boolean other(Player player) {
        return Fighting.betterCombat() && Theirs.other(player);
    }

    /** Apart, so that none of it is loaded without the mod. */
    private static final class Theirs {
        static boolean takeTurns(Player player) {
            return PlayerAttackHelper.isDualWielding(player);
        }

        static boolean other(Player player) {
            var attack = ((EntityPlayer_BetterCombat) player).getCurrentAttack();
            return attack != null && attack.isOffHand();
        }
    }
}
