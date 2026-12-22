package rpg.medievalrpg.gadget;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A gadget out of the armour. */
public final class GadgetItem extends Item {
    private final Gadget gadget;

    public GadgetItem(Properties properties, Gadget gadget) {
        super(properties);
        this.gadget = gadget;
    }

    public Gadget gadget() {
        return gadget;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("gadget.medievalrpg.slot." + gadget.slot().getName()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("gadget.medievalrpg.where").withStyle(ChatFormatting.DARK_GRAY));
    }
}
