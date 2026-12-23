package rpg.medievalrpg.gadget;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Shoots a {@link CableHook}; used again, lets go of it. */
public final class CableHookItem extends GnomeTool {
    private static final int INTERVAL = 15;

    public CableHookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        var gun = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player)) return InteractionResultHolder.consume(gun);
        if (Gadgets.refuses(player) || player.isPassenger()) return InteractionResultHolder.fail(gun);
        player.getCooldowns().addCooldown(this, INTERVAL);
        if (CableHook.letGo(player)) return InteractionResultHolder.consume(gun);
        var hook = new CableHook(level, player);
        hook.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, CableHook.SPEED, 0);
        // Without what the player was moving: it goes where they look.
        hook.setDeltaMovement(player.getLookAngle().scale(CableHook.SPEED));
        level.addFreshEntity(hook);
        level.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.7F, 0.8F);
        level.playSound(null, player.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 0.8F, 1.4F);
        return InteractionResultHolder.consume(gun);
    }
}
