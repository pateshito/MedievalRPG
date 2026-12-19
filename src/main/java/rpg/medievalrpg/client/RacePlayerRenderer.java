package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModels;

/** Draws a player who has a character with the low-poly model of their race. */
public final class RacePlayerRenderer extends LivingEntityRenderer<AbstractClientPlayer, RaceModel<AbstractClientPlayer>> {
    private final String key;

    public RacePlayerRenderer(EntityRendererProvider.Context context, String key) {
        super(context, new RaceModel<>(context.bakeLayer(RaceModels.layer(key)), key), 0.5F);
        this.key = key;
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(AbstractClientPlayer player) {
        return RaceModels.texture(key, player);
    }

    @Override
    protected void scale(AbstractClientPlayer player, PoseStack pose, float partialTick) {
        pose.scale(0.9375F, 0.9375F, 0.9375F); // The same as the vanilla player renderer.
    }

    @Override
    protected boolean shouldShowName(AbstractClientPlayer player) {
        return super.shouldShowName(player) && player != entityRenderDispatcher.camera.getEntity();
    }
}
