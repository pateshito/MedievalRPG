package rpg.medievalrpg.client;

import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.item.Unusable;

/** A red veil over whatever is unusable, in any slot and from any mod. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class UnusableOverlay {
    private static final int VEIL = 0x90B01010;

    private UnusableOverlay() {}

    @SubscribeEvent
    static void decorations(RegisterItemDecorationsEvent event) {
        IItemDecorator veil = (graphics, font, stack, x, y) -> {
            if (!Unusable.shown(stack)) return false;
            graphics.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), x, y, x + 16, y + 16, VEIL);
            return true;
        };
        BuiltInRegistries.ITEM.forEach(item -> event.register(item, veil));
    }
}
