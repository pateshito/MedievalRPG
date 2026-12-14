package rpg.medievalrpg.client.gui;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import rpg.medievalrpg.Medievalrpg;

/** Tiñe los tooltips de las pantallas del mod con cuero oscuro y ribete dorado. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class MedievalTooltips {
    private MedievalTooltips() {}

    @SubscribeEvent
    public static void color(RenderTooltipEvent.Color event) {
        if (Minecraft.getInstance().screen instanceof MedievalScreen) {
            event.setBackground(MedievalGui.TOOLTIP_BACKGROUND);
            event.setBorderStart(MedievalGui.TOOLTIP_BORDER_TOP);
            event.setBorderEnd(MedievalGui.TOOLTIP_BORDER_BOTTOM);
        }
    }
}
