package rpg.medievalrpg.gadget;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;

/** Puts a {@link RivetTurret} on the ground. Its uses are the health of the turret. */
public final class RivetTurretItem extends GnomeTool {
    public RivetTurretItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
        }
        if (Gadgets.refuses(player)) return InteractionResult.FAIL;
        var turret = new RivetTurret(Gadgets.TURRET.get(), level);
        var spot = Gadgets.spot(context);
        turret.moveTo(spot.x, spot.y, spot.z, player.getYRot(), 0);
        if (!level.noCollision(turret)) return Gadgets.noRoom(player);
        turret.setUp(player, context.getItemInHand().copyWithCount(1));
        level.addFreshEntity(turret);
        context.getItemInHand().consume(1, player);
        level.playSound(null, turret.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.6F, 1.3F);
        player.displayClientMessage(turret.load(), true);
        return InteractionResult.CONSUME;
    }
}
