package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import rpg.medievalrpg.Medievalrpg;

/** Client entry point: the HUD options and the "Config" button of the mods list. */
@Mod(value = Medievalrpg.MODID, dist = Dist.CLIENT)
public final class MedievalrpgClient {
    public MedievalrpgClient(ModContainer container, IEventBus bus) {
        container.registerConfig(ModConfig.Type.CLIENT, HudSettings.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        bus.addListener((ModConfigEvent.Reloading event) -> {
            if (event.getConfig().getSpec() == HudSettings.SPEC) Minecraft.getInstance().execute(HudSettings::tellServer);
        });
    }
}
