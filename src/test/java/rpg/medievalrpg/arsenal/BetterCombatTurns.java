package rpg.medievalrpg.arsenal;

import net.bettercombat.logic.WeaponRegistry;
import net.minecraft.world.item.ItemStack;

/** What Better Combat has for a weapon: apart, because that mod may not be there. */
final class BetterCombatTurns {
    private BetterCombatTurns() {}

    static int count(ItemStack stack) {
        var weapon = WeaponRegistry.getAttributes(stack);
        return weapon == null || weapon.attacks() == null ? 0 : weapon.attacks().length;
    }
}
