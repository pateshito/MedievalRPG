package rpg.medievalrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A back accessory: it only takes effect while worn in the back slot (or a Curios back slot). */
public final class TravelersCloakItem extends Item {
    public static final double SPEED_BONUS = 0.10;

    public TravelersCloakItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.medievalrpg.travelers_cloak.tooltip", (int) Math.round(SPEED_BONUS * 100))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("accessory.medievalrpg.back_slot").withStyle(ChatFormatting.DARK_GRAY));
    }
}
