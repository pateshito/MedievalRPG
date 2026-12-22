package rpg.medievalrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.level.block.TntBlock;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import rpg.medievalrpg.registry.ModComponents;

/**
 * Nothing that wears out is lost: at its last use it becomes unusable and stays where it was until somebody repairs it.
 * It works for the items of any mod that wears them down with {@link ItemStack#hurtAndBreak}. An unusable item gives no
 * attributes or enchantments, digs like a bare hand and does nothing when used; {@code ItemStackWearMixin} does that
 * part. Only a break leaves the mark, so an item that another mod keeps at zero uses on purpose (an empty battery)
 * still works its own way.
 */
public final class Unusable {
    private Unusable() {}

    public static boolean is(ItemStack stack) {
        return stack.has(ModComponents.UNUSABLE.get()) && stack.isDamageableItem() && stack.getDamageValue() >= stack.getMaxDamage();
    }

    /** Leaves {@code stack} with no uses, in the hands of {@code holder} if anyone has it. */
    public static void mark(ItemStack stack, @org.jetbrains.annotations.Nullable LivingEntity holder) {
        stack.setDamageValue(stack.getMaxDamage());
        stack.set(ModComponents.UNUSABLE.get(), Unit.INSTANCE);
        if (holder instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("item.medievalrpg.unusable.now", stack.getHoverName()).withStyle(ChatFormatting.RED), true);
        }
    }

    /** Whether to show {@code stack} as unusable: elytra stop working with one use left, without ever breaking. */
    public static boolean shown(ItemStack stack) {
        return is(stack) || stack.getItem() instanceof ElytraItem && stack.isDamageableItem() && !ElytraItem.isFlyEnabled(stack);
    }

    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, (ItemAttributeModifierEvent event) -> {
            if (is(event.getItemStack())) event.clearModifiers();
        });
        bus.addListener(EventPriority.LOWEST, (GetEnchantmentLevelEvent event) -> {
            // Mending can still bring it back, and a curse does not go away by breaking the thing.
            if (is(event.getStack())) event.getEnchantments().removeIf(enchantment -> !enchantment.is(EnchantmentTags.CURSE)
                    && !enchantment.value().effects().has(EnchantmentEffectComponents.REPAIR_WITH_XP));
        });
        // The few things that look at the item in the hand instead of using it.
        bus.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            if (!is(event.getItemStack()) || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof TntBlock)) return;
            event.setCancellationResult(InteractionResult.PASS);
            event.setCanceled(true);
        });
        bus.addListener((PlayerInteractEvent.EntityInteract event) -> {
            if (!is(event.getItemStack()) || !(event.getTarget() instanceof Creeper) || !event.getItemStack().is(ItemTags.CREEPER_IGNITERS)) return;
            event.setCancellationResult(InteractionResult.PASS);
            event.setCanceled(true);
        });
        bus.addListener((ItemTooltipEvent event) -> {
            if (!shown(event.getItemStack())) return;
            event.getToolTip().add(1, Component.translatable("item.medievalrpg.unusable").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            event.getToolTip().add(2, Component.translatable("item.medievalrpg.unusable.hint").withStyle(ChatFormatting.GRAY));
        });
    }
}
