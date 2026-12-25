package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.sea.SeaThings;

import java.util.function.Predicate;

/** The hat of a captain on a head of any race. The players without a race have it from the game, which draws whatever is worn there. */
final class HatLayer<T extends LivingEntity> extends RenderLayer<T, RaceModel<T>> {
    private final ItemInHandRenderer items;
    private final Predicate<T> hidden;

    HatLayer(RenderLayerParent<T, RaceModel<T>> parent, ItemInHandRenderer items, Predicate<T> hidden) {
        super(parent);
        this.items = items;
        this.hidden = hidden;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T one, float swing, float intensity, float partial, float age, float yaw, float pitch) {
        var hat = one.getItemBySlot(EquipmentSlot.HEAD);
        if (!hat.is(SeaThings.TRICORNE.get()) || hidden.test(one)) return;
        float size = getParentModel().headSize() * 0.55F;
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        // As the game does it for a head of eight pixels, on top of one of any height.
        pose.translate(0, 0.22F - getParentModel().headTop(), 0);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(size, -size, -size);
        items.renderItem(one, hat, ItemDisplayContext.HEAD, false, pose, buffers, light);
        pose.popPose();
    }
}
