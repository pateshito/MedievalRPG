package rpg.medievalrpg.mount;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;

/** The steam car of the gnomes, folded: on the ground it is a mount of whoever puts it there. */
public final class SteamCarItem extends Item {
    public SteamCarItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
        var car = MountKind.STEAM_CAR.type().create(level);
        if (car == null) return InteractionResult.FAIL;
        var at = context.getClickedPos().relative(context.getClickedFace()).getBottomCenter();
        car.moveTo(at.x, at.y, at.z, context.getRotation(), 0);
        if (!Mount.room(car, at)) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.no_room"), true);
            return InteractionResult.FAIL;
        }
        car.finalizeSpawn(level, level.getCurrentDifficultyAt(car.blockPosition()), MobSpawnType.SPAWN_EGG, null);
        car.setAge(0);
        car.setYBodyRot(context.getRotation());
        car.setYHeadRot(context.getRotation());
        if (Stable.full(player)) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.full", Stable.MOST), true);
            return InteractionResult.FAIL;
        }
        if (!level.addFreshEntity(car) || !car.tameWithName(player)) {
            car.discard();
            return InteractionResult.FAIL;
        }
        context.getItemInHand().consume(1, player);
        level.playSound(null, car.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.6F, 1.2F);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.medievalrpg.steam_car.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
