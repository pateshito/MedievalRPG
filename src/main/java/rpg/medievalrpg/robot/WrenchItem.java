package rpg.medievalrpg.robot;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Mends a robot with scrap ({@link SteamRobot#mobInteract}), tells its owner where it is and takes old gear apart in
 * the crafting grid, where it is not used up.
 */
public final class WrenchItem extends Item {
    public WrenchItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player.getVehicle() instanceof SteamRobot) return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer owner) {
            owner.displayClientMessage(RobotLedger.get(owner.server).whereabouts(owner), false);
            owner.getCooldowns().addCooldown(this, 20);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return stack.copyWithCount(1);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.medievalrpg.wrench.tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.medievalrpg.wrench.tooltip_find").withStyle(ChatFormatting.GRAY));
    }
}
