package rpg.medievalrpg.gadget;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.entity.EntityTypeTest;

/** Puts a {@link SteamMine} on the ground. */
public final class SteamMineItem extends GnomeTool {
    /** Most mines a gnome can have waiting. */
    static final int MOST = 6;

    public SteamMineItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
        }
        if (Gadgets.refuses(player)) return InteractionResult.FAIL;
        if (level.getEntities(EntityTypeTest.forClass(SteamMine.class), mine -> mine.isAlive() && player.getUUID().equals(mine.getOwnerUUID())).size() >= MOST) {
            player.displayClientMessage(Component.translatable("gadget.medievalrpg.too_many_mines", MOST), true);
            return InteractionResult.FAIL;
        }
        var spot = Gadgets.spot(context);
        var mine = new SteamMine(Gadgets.MINE.get(), level);
        mine.setOwner(player.getUUID());
        mine.moveTo(spot.x, spot.y, spot.z, player.getYRot(), 0);
        if (!level.noCollision(mine)) return Gadgets.noRoom(player);
        level.addFreshEntity(mine);
        level.playSound(null, mine.blockPosition(), SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.7F, 1.5F);
        context.getItemInHand().consume(1, player);
        return InteractionResult.CONSUME;
    }
}
