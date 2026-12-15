package rpg.medievalrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.registry.ModComponents;
import rpg.medievalrpg.registry.ModItems;

import java.util.List;

public final class CoinPouchItem extends Item {
    public CoinPouchItem(Properties properties) {
        super(properties);
    }

    private static long balance(ItemStack pouch) {
        return pouch.getOrDefault(ModComponents.POUCH_BALANCE, 0L);
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack pouch, ItemStack cursor, Slot slot, ClickAction action,
                                            Player player, SlotAccess cursorAccess) {
        if (pouch.getCount() != 1 || action != ClickAction.SECONDARY || !slot.allowModification(player)) {
            return false;
        }
        if (!cursor.isEmpty() && !(cursor.getItem() instanceof MedievalCoinItem)) {
            return false;
        }
        if (player.level().isClientSide()) {
            return true;
        }
        long current = balance(pouch);
        if (cursor.isEmpty()) {
            withdraw(pouch, current, cursorAccess);
        } else if (cursor.getItem() instanceof MedievalCoinItem coin) {
            var currency = coin.currency();
            int count = currency.acceptedCount(current, cursor.getCount());
            if (count > 0) {
                pouch.set(ModComponents.POUCH_BALANCE, current + (long) count * currency.copperValue());
                cursor.shrink(count);
            }
        }
        slot.setChanged();
        return true;
    }

    private static void withdraw(ItemStack pouch, long current, SlotAccess cursor) {
        for (var denomination : Currency.values()) {
            long units = denomination.units(current);
            if (units > 0) {
                var coin = ModItems.coin(denomination);
                int count = (int) Math.min(units, coin.getDefaultMaxStackSize());
                if (cursor.set(new ItemStack(coin, count))) {
                    pouch.set(ModComponents.POUCH_BALANCE, current - (long) count * denomination.copperValue());
                }
                return;
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        long amount = balance(stack);
        long gold = Currency.GOLD.units(amount);
        long silver = Currency.SILVER.units(amount % Currency.GOLD.copperValue());
        long copper = amount % Currency.SILVER.copperValue();
        tooltip.add(Component.translatable("pouch.medievalrpg.balance", gold, silver, copper).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("pouch.medievalrpg.deposit").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("pouch.medievalrpg.withdraw").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("accessory.medievalrpg.belt_slot").withStyle(ChatFormatting.DARK_GRAY));
    }
}
