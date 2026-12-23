package rpg.medievalrpg.gadget;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import rpg.medievalrpg.robot.Robots;

import java.util.List;

/** Something only gnomes know how to use, that is mended with scrap. */
abstract class GnomeTool extends Item {
    GnomeTool(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack with) {
        return with.is(Robots.SCRAP.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("gadget.medievalrpg.gnomes").withStyle(ChatFormatting.DARK_GRAY));
    }
}
