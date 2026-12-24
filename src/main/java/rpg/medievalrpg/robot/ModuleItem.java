package rpg.medievalrpg.robot;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A module, before or after it is fitted. */
public final class ModuleItem extends Item {
    private final RobotModule module;

    public ModuleItem(Properties properties, RobotModule module) {
        super(properties);
        this.module = module;
    }

    public RobotModule module() {
        return module;
    }

    static RobotModule of(ItemStack stack) {
        return stack.getItem() instanceof ModuleItem item ? item.module : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("robot.medievalrpg.module." + module.kind()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        if (module.specialty() != null) tooltip.add(module.specialty().only(module.rank()).withStyle(ChatFormatting.DARK_AQUA));
    }
}
