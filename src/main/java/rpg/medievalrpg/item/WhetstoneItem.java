package rpg.medievalrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import rpg.medievalrpg.registry.ModComponents;

import java.util.List;

/** With the whetstone on the cursor, right-click a sword or axe: it deals extra melee damage for a while. */
public final class WhetstoneItem extends Item {
    public static final int DURATION_TICKS = 6_000;
    public static final float BONUS_DAMAGE = 2.0F;

    public WhetstoneItem(Properties properties) {
        super(properties);
    }

    public static boolean sharpenable(ItemStack stack) {
        return stack.getCount() == 1 && (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || rpg.medievalrpg.arsenal.Armed.kind(stack) != null && rpg.medievalrpg.arsenal.Armed.kind(stack).melee());
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack whetstone, Slot slot, ClickAction action, Player player) {
        var weapon = slot.getItem();
        if (action != ClickAction.SECONDARY || !sharpenable(weapon) || !slot.allowModification(player)) {
            return false;
        }
        if (!player.level().isClientSide()) {
            weapon.set(ModComponents.SHARPENED_UNTIL.get(), player.level().getGameTime() + DURATION_TICKS);
            whetstone.shrink(1);
            slot.setChanged();
            player.level().playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.6F, 1.4F);
        }
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.medievalrpg.whetstone.tooltip", (int) BONUS_DAMAGE, DURATION_TICKS / 1_200)
                .withStyle(ChatFormatting.GRAY));
    }
}
