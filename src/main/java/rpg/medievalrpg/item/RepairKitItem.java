package rpg.medievalrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** With the kit on the cursor, right-click a damaged tool, weapon or armour piece to restore a quarter of it. */
public final class RepairKitItem extends Item {
    public static final int REPAIR_PERCENT = 25;

    public RepairKitItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack kit, Slot slot, ClickAction action, Player player) {
        var target = slot.getItem();
        if (action != ClickAction.SECONDARY || !target.isDamageableItem() || !target.isDamaged()
                || target.getCount() != 1 || !slot.allowModification(player)) {
            return false;
        }
        if (!player.level().isClientSide()) {
            int repaired = Math.max(1, target.getMaxDamage() * REPAIR_PERCENT / 100);
            target.setDamageValue(Math.max(0, target.getDamageValue() - repaired));
            kit.shrink(1);
            if (player instanceof net.minecraft.server.level.ServerPlayer owner) {
                rpg.medievalrpg.manual.Manual.done(owner, rpg.medievalrpg.manual.FirstStep.REPAIR);
            }
            slot.setChanged();
            player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.5F, 1.3F);
        }
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.medievalrpg.repair_kit.tooltip", REPAIR_PERCENT).withStyle(ChatFormatting.GRAY));
    }
}
