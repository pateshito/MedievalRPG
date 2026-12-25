package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.HoldPackets;

/** The screens of the villages of the players. */
@EventBusSubscriber(modid = Medievalrpg.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
final class HoldClient {
    private HoldClient() {}

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        HoldPackets.setScreenHandler(packet -> {
            var game = Minecraft.getInstance();
            if (packet instanceof HoldPackets.Found found && game.screen == null) game.setScreen(new FoundScreen(found));
            if (packet instanceof HoldPackets.View view) HoldScreen.receive(view);
        });
    }
}
