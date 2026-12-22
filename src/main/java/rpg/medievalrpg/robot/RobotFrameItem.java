package rpg.medievalrpg.robot;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;

/** The trunk of a robot. On the ground it takes the other pieces ({@link RobotPart}), and then scrap, like a wreck. */
public final class RobotFrameItem extends Item {
    public RobotFrameItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
        }
        if (!Gnomes.is(player)) return refuse(player, Component.translatable("robot.medievalrpg.only_gnomes"));
        var ledger = RobotLedger.get(level.getServer());
        if (ledger.of(player.getUUID()).isPresent()) return refuse(player, ledger.whereabouts(player));
        var at = context.getClickedPos().relative(context.getClickedFace()).getBottomCenter();
        var robot = SteamRobot.place(level, at, context.getRotation() + 180, player.getUUID());
        if (robot == null) return refuse(player, Component.translatable("robot.medievalrpg.no_room"));
        context.getItemInHand().consume(1, player);
        level.playSound(null, context.getClickedPos(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.7F, 0.7F);
        player.displayClientMessage(Component.translatable("robot.medievalrpg.placed"), true);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult refuse(ServerPlayer player, Component why) {
        player.displayClientMessage(why, true);
        return InteractionResult.FAIL;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.medievalrpg.robot_frame.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
