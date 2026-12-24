package rpg.medievalrpg.item;

import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import rpg.medievalrpg.registry.ModComponents;

public final class WeaponEffects {
    private WeaponEffects() {}

    /** Adds the whetstone bonus to direct melee hits made with a sharpened weapon. */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (!(source.getEntity() instanceof Player player) || source.getDirectEntity() != player
                || !source.is(DamageTypes.PLAYER_ATTACK)) {
            return;
        }
        var weapon = rpg.medievalrpg.special.Dance.striking(player);
        Long until = weapon.get(ModComponents.SHARPENED_UNTIL.get());
        if (until != null && until > player.level().getGameTime() && !Unusable.is(weapon)) {
            event.setAmount(event.getAmount() + WhetstoneItem.BONUS_DAMAGE);
        }
    }
}
