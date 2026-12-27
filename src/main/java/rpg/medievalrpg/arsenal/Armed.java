package rpg.medievalrpg.arsenal;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** An item of the arsenal: of which sort, of what it is made and, if it is one of a kind, which. */
public interface Armed extends Make.Made {
    Kind kind();

    @Nullable
    Relic relic();

    @Nullable
    static Kind kind(ItemStack stack) {
        return stack.getItem() instanceof Armed armed ? armed.kind() : null;
    }

    @Nullable
    static Relic relic(ItemStack stack) {
        return stack.getItem() instanceof Armed armed ? armed.relic() : null;
    }

    static void describe(Make make, List<Component> tooltip) {
        if (make == Make.SILVER || make == Make.MITHRIL) tooltip.add(Component.translatable("arsenal.medievalrpg.make." + make.id()).withStyle(ChatFormatting.AQUA));
    }

    /** What it does, in the words of who sells it. */
    default void describe(ItemStack stack, List<Component> tooltip) {
        var relic = relic();
        if (relic != null) {
            String key = "item.medievalrpg." + relic.id();
            tooltip.add(Component.translatable(key + ".tooltip").withStyle(ChatFormatting.GOLD));
            if (relic == Relic.PUPIL) tooltip.add(Component.translatable(key + ".learned", RelicPowers.learned(stack), RelicPowers.lessons(stack)).withStyle(ChatFormatting.YELLOW));
        }
        tooltip.add(Component.translatable("arsenal.medievalrpg.kind." + kind().id()).withStyle(ChatFormatting.GRAY));
        describe(make(), tooltip);
        if (kind().twoHanded && kind().melee()) tooltip.add(Component.translatable("arsenal.medievalrpg.two_hands").withStyle(ChatFormatting.DARK_GRAY));
        if (relic != null) {
            if (relic.people != null) tooltip.add(Component.translatable("accessory.medievalrpg.people." + relic.people).withStyle(ChatFormatting.DARK_AQUA));
            tooltip.add(Component.translatable("item.medievalrpg." + relic.id() + ".source").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }
}
