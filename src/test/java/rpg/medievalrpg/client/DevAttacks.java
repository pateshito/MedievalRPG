package rpg.medievalrpg.client;

import net.bettercombat.client.animation.PlayerAttackAnimatable;
import net.bettercombat.logic.AnimatedHand;
import net.bettercombat.logic.WeaponRegistry;
import net.minecraft.client.player.AbstractClientPlayer;

/** The attacks of Better Combat for the photographs of {@link DevMotion}: apart, because that mod may not be there. */
final class DevAttacks {
    private DevAttacks() {}

    /** The one that comes after {@code before} others; false if what the player holds has none. */
    static boolean strike(AbstractClientPlayer player, int before, float length) {
        var weapon = WeaponRegistry.getAttributes(player.getMainHandItem());
        if (weapon == null || weapon.attacks() == null || weapon.attacks().length == 0) return false;
        var attack = weapon.attacks()[before % weapon.attacks().length];
        ((PlayerAttackAnimatable) player).playAttackAnimation(attack.animation(), AnimatedHand.from(before % 2 == 1 && !player.getOffhandItem().isEmpty(), weapon.isTwoHanded()), length, (float) attack.upswing());
        return true;
    }
}
