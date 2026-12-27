package rpg.medievalrpg.gadget;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Armour of copper and scrap. Anybody can wear it; gnomes also fit a {@link Gadget} in each piece. */
public final class ScrapArmorItem extends ArmorItem {
    public ScrapArmorItem(Holder<ArmorMaterial> material, Type type, Properties properties) {
        super(material, type, properties);
    }

    /** Two pieces joined in the crafting grid come out as a new one: not if something would be lost with them. */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return super.isRepairable(stack) && !OldStorage.holdsAnything(stack);
    }

    /** With things still in an old backpack it is a container. */
    @Override
    public boolean canFitInsideContainerItems(ItemStack stack) {
        return !OldStorage.holdsAnything(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var gadget = Gadgets.in(stack);
        if (gadget == null) {
            tooltip.add(Component.translatable("gadget.medievalrpg.none").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        var item = Gadgets.item(gadget);
        tooltip.add(Component.literal("⚙ ").append(item.getDescription()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(item.getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
    }
}
