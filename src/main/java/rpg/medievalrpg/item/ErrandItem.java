package rpg.medievalrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.UUID;

/**
 * Something carried for an errand: a parcel for another resident or a keepsake a resident lost. It belongs to one
 * errand, named in its custom data, and is worth nothing once that errand is over. Both use vanilla textures until
 * the mod has its own.
 */
public final class ErrandItem extends Item {
    static final String ERRAND = "medievalrpg_errand";
    static final String OWNER = "medievalrpg_for";

    public ErrandItem(Properties properties) {
        super(properties);
    }

    /** A copy of {@code item} tied to {@code errand}, with the name of who it is for or whose it is. */
    public static ItemStack of(Item item, UUID errand, String person) {
        var stack = new ItemStack(item);
        var tag = new CompoundTag();
        tag.putUUID(ERRAND, errand);
        tag.putString(OWNER, person);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    /** The errand this stack belongs to, or null. */
    public static UUID errand(ItemStack stack) {
        if (!(stack.getItem() instanceof ErrandItem)) return null;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        var tag = data.copyTag();
        return tag.hasUUID(ERRAND) ? tag.getUUID(ERRAND) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        String person = data == null ? "" : data.copyTag().getString(OWNER);
        if (!person.isEmpty()) {
            lines.add(Component.translatable(getDescriptionId() + ".person", person).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("item.medievalrpg.errand_item.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
