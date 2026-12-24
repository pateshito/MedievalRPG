package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.hunter.HunterItems;

/** The screens of the hunter and the bow that bends as it is drawn. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class HunterClient {
    private HunterClient() {}

    @SubscribeEvent
    static void screens(RegisterMenuScreensEvent event) {
        event.register(HunterItems.MENU.get(), HunterTableScreen::new);
    }

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        HunterItems.BestiaryItem.setScreenHandler(() -> Minecraft.getInstance().setScreen(new BestiaryScreen()));
        event.enqueueWork(() -> {
            var bow = HunterItems.BOW.get();
            ItemProperties.register(bow, ResourceLocation.withDefaultNamespace("pull"), (stack, level, holder, seed) ->
                    holder == null || holder.getUseItem() != stack ? 0 : (stack.getUseDuration(holder) - holder.getUseItemRemainingTicks()) / 20F);
            ItemProperties.register(bow, ResourceLocation.withDefaultNamespace("pulling"), (stack, level, holder, seed) ->
                    holder != null && holder.isUsingItem() && holder.getUseItem() == stack ? 1 : 0);
        });
    }
}
