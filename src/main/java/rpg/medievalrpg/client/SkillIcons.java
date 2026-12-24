package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.skill.SkillCatalog;

import java.util.HashMap;
import java.util.Map;

/**
 * The picture of a skill, {@code textures/gui/skill/<skill>.png}, drawn by {@code tools/skill_icons.py}. A skill without
 * one, as those a data pack may add, shows the item of its {@code icon}.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class SkillIcons {
    public static final int SIZE = 16;
    /** Which skills have a picture in the resource packs in use. */
    private static final Map<ResourceLocation, Boolean> DRAWN = new HashMap<>();

    private SkillIcons() {}

    @SubscribeEvent
    static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> DRAWN.clear());
    }

    static ResourceLocation texture(ResourceLocation skill) {
        return skill.withPath(path -> "textures/gui/skill/" + path + ".png");
    }

    static void draw(GuiGraphics graphics, SkillCatalog.Skill skill, int x, int y) {
        var texture = texture(skill.id());
        if (DRAWN.computeIfAbsent(skill.id(), id -> Minecraft.getInstance().getResourceManager().getResource(texture).isPresent())) {
            graphics.blit(texture, x, y, 0, 0, SIZE, SIZE, SIZE, SIZE);
        } else {
            graphics.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(skill.icon())), x, y);
        }
    }
}
