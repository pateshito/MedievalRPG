package rpg.medievalrpg.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import rpg.medievalrpg.player.character.Betrayal;
import rpg.medievalrpg.player.character.Side;

import java.util.List;

/** What a king writes to those of the other side who would come over to his: reading it is swearing to do so. */
public final class OathLetterItem extends Item {
    private final Side side;

    public OathLetterItem(Properties properties, Side side) {
        super(properties);
        this.side = side;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer reader)) return InteractionResultHolder.success(stack);
        var problem = Betrayal.begin(reader, side);
        if (problem != null) {
            reader.displayClientMessage(Component.translatable("betrayal.medievalrpg.problem." + problem).withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        stack.consume(1, reader);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
    }
}
