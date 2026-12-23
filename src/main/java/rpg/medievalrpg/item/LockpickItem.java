package rpg.medievalrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Spent on the locked chests of the villages ({@link rpg.medievalrpg.npc.VillageLocks}). */
public final class LockpickItem extends Item {
    public LockpickItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.medievalrpg.lockpick.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
