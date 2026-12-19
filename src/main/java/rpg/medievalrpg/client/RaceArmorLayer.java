package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import rpg.medievalrpg.client.model.RaceModel;

import java.util.function.BiPredicate;

/**
 * The armour of a race model. {@link RaceModel#copyPropertiesTo} already stretches the armour to the race's
 * proportions; this layer leaves out the pieces the entity hides (a player's choice per slot).
 */
final class RaceArmorLayer<T extends LivingEntity> extends HumanoidArmorLayer<T, RaceModel<T>, HumanoidModel<T>> {
    private final BiPredicate<T, EquipmentSlot> hidden;
    private T current;

    RaceArmorLayer(RenderLayerParent<T, RaceModel<T>> parent, HumanoidModel<T> inner, HumanoidModel<T> outer,
                   ModelManager models, BiPredicate<T, EquipmentSlot> hidden) {
        super(parent, inner, outer, models);
        this.hidden = hidden;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float swing, float intensity,
                       float partialTick, float age, float yaw, float pitch) {
        current = entity;
        try {
            super.render(pose, buffers, light, entity, swing, intensity, partialTick, age, yaw, pitch);
        } finally {
            current = null;
        }
    }

    @Override
    protected void setPartVisibility(HumanoidModel<T> model, EquipmentSlot slot) {
        super.setPartVisibility(model, slot);
        if (current != null && hidden.test(current, slot)) {
            model.setAllVisible(false);
        }
    }
}
