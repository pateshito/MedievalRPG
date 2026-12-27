package rpg.medievalrpg.accessory;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

import java.util.List;

/** An accessory out of its slot. It never burns nor fades away on the ground: there may be no way to get another. */
public final class TrinketItem extends Item implements ICurioItem {
    public final Trinket trinket;

    TrinketItem(Properties properties, Trinket trinket) {
        super(properties.stacksTo(1).rarity(trinket.rarity).fireResistant());
        this.trinket = trinket;
    }

    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean canEquipFromUse(SlotContext context, ItemStack stack) {
        return true;
    }

    /** Two alike do no more than one, so the second does not take up a slot. */
    @Override
    public boolean canEquip(SlotContext context, ItemStack stack) {
        return !Trinkets.wornElsewhere(context, this);
    }

    @Override
    public boolean makesPiglinsNeutral(SlotContext context, ItemStack stack) {
        return trinket == Trinket.PIGLIN_RING;
    }

    @Override
    public boolean canWalkOnPowderedSnow(SlotContext context, ItemStack stack) {
        return trinket == Trinket.FUR_MANTLE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        if (trinket.people != null) {
            tooltip.add(Component.translatable("accessory.medievalrpg.people." + trinket.people).withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable(getDescriptionId() + ".source").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
