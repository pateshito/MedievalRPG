package rpg.medievalrpg.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import rpg.medievalrpg.Medievalrpg;

/** Client entry point: the HUD options and the "Config" button of the mods list. */
@Mod(value = Medievalrpg.MODID, dist = Dist.CLIENT)
public final class MedievalrpgClient {
    public MedievalrpgClient(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, HudSettings.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
