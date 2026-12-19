package rpg.medievalrpg.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModels;

/** Draws the mod's villagers with the low-poly model of their race and sex. */
public final class NpcRenderer extends MobRenderer<Villager, RaceModel<Villager>> {
    private final String key;

    public NpcRenderer(EntityRendererProvider.Context context, String key) {
        super(context, new RaceModel<>(context.bakeLayer(RaceModels.layer(key)), key), 0.45F);
        this.key = key;
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(Villager villager) {
        return RaceModels.texture(key, villager);
    }
}
