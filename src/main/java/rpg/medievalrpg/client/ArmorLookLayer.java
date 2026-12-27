package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import rpg.medievalrpg.client.model.ArmorLooks;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.player.wardrobe.Wardrobe;

/** The armour looks a player chose in the wardrobe, over the clothes of the class. What the player really wears is not drawn. */
final class ArmorLookLayer extends RenderLayer<AbstractClientPlayer, RaceModel<AbstractClientPlayer>> {
    ArmorLookLayer(RenderLayerParent<AbstractClientPlayer, RaceModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float intensity, float partialTick,
                       float age, float yaw, float pitch) {
        if (player.isInvisible() || player.isSpectator()) return;
        var look = RaceLooks.look(player.getId()).orElse(null);
        if (look == null) return;
        int cloth = ArmorLooks.cloth(getParentModel().key(), look.appearance()), overlay = LivingEntityRenderer.getOverlayCoords(player, 0);
        for (var slot : Wardrobe.SLOTS) {
            var worn = ArmorLooks.shown(player.getId(), slot);
            if (worn == null || slot == net.minecraft.world.entity.EquipmentSlot.HEAD && TrinketLayer.hatted(player)) continue;
            ArmorLooks.draw(getParentModel(), worn, pose, buffers.getBuffer(RenderType.entityCutoutNoCull(ArmorLooks.texture(worn, cloth))), light, overlay);
        }
    }
}
