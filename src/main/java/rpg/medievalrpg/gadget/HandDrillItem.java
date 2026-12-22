package rpg.medievalrpg.gadget;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.Robots;

import java.util.List;

/** Digs stone and earth like an iron tool, but faster, on coal from the inventory. Without it, or in other hands, it barely scratches. */
public final class HandDrillItem extends Item {
    static final float SPEED = 9;
    /** Blocks dug with a piece of coal. */
    public static final int COAL = 40;

    public HandDrillItem(Properties properties) {
        super(properties);
    }

    public static int fuel(ItemStack drill) {
        return drill.getOrDefault(Gadgets.DRILL_FUEL.get(), 0);
    }

    @Override
    public float getDestroySpeed(ItemStack drill, BlockState state) {
        return fuel(drill) > 0 ? super.getDestroySpeed(drill, state) : 1;
    }

    /** Loaded in the hand of a gnome, before it is needed: the client has to know how fast it digs. */
    @Override
    public void inventoryTick(ItemStack drill, Level level, Entity holder, int slot, boolean selected) {
        if (selected && fuel(drill) <= 0 && holder instanceof ServerPlayer player && Gnomes.is(player) && Gadgets.takeCoal(player)) {
            drill.set(Gadgets.DRILL_FUEL.get(), COAL);
            level.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.3F, 1.4F);
        }
    }

    @Override
    public boolean mineBlock(ItemStack drill, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        if (!level.isClientSide() && state.getDestroySpeed(level, pos) != 0 && fuel(drill) > 0) drill.set(Gadgets.DRILL_FUEL.get(), fuel(drill) - 1);
        return super.mineBlock(drill, level, state, pos, miner);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack now, boolean slotChanged) {
        return slotChanged || !now.is(before.getItem());
    }

    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack before, ItemStack now) {
        return !now.is(before.getItem());
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack with) {
        return with.is(Robots.SCRAP.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("gadget.medievalrpg.drill_fuel", fuel(stack)).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("gadget.medievalrpg.gnomes").withStyle(ChatFormatting.DARK_GRAY));
    }
}
