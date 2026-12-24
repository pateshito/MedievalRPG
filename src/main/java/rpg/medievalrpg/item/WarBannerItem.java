package rpg.medievalrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import rpg.medievalrpg.npc.Siege;

import java.util.List;

/** Planted in the square of a village of the Crown, it calls the Legion to take it ({@link Siege}). */
public final class WarBannerItem extends Item {
    public WarBannerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        var problem = Siege.begin(level, player, context.getClickedPos().relative(context.getClickedFace()));
        if (problem != null) {
            player.displayClientMessage(Component.translatable("siege.medievalrpg.problem." + problem).withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        context.getItemInHand().consume(1, player);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.medievalrpg.war_banner.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
