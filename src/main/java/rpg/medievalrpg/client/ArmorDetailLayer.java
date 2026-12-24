package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.gadget.ScrapArmorItem;
import rpg.medievalrpg.hunter.HunterGear;

import java.util.function.BiPredicate;

/**
 * What stands out of the armour of a race, so that it has the shape of its icon: crest, ear covers, gauge and shoulder plates
 * for scrap; horns and fur on the shoulders for hunters. tools/armor_details.py paints the texture with these boxes.
 */
final class ArmorDetailLayer<T extends LivingEntity> extends RenderLayer<T, RaceModel<T>> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(id("armor_details"), "main");
    private static final ResourceLocation TEXTURE = id("textures/entity/armor_details.png");
    private final HumanoidModel<T> figure;
    private final BiPredicate<T, EquipmentSlot> hidden;

    ArmorDetailLayer(RenderLayerParent<T, RaceModel<T>> parent, ModelPart root, BiPredicate<T, EquipmentSlot> hidden) {
        super(parent);
        figure = new HumanoidModel<>(root);
        this.hidden = hidden;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    static LayerDefinition create() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        for (var part : new String[]{"hat", "right_leg", "left_leg"}) root.addOrReplaceChild(part, CubeListBuilder.create(), PartPose.ZERO);
        var head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        head.addOrReplaceChild("scrap", CubeListBuilder.create().texOffs(0, 0).addBox(-1, -10.5F, -5.3F, 2, 2, 10)
                .texOffs(24, 0).addBox(-6, -5.7F, -2, 1, 4, 4).mirror().addBox(5, -5.7F, -2, 1, 4, 4), PartPose.ZERO);
        var horns = head.addOrReplaceChild("hunter", CubeListBuilder.create(), PartPose.ZERO);
        for (int side = -1; side <= 1; side += 2) {
            horns.addOrReplaceChild(side < 0 ? "right" : "left", CubeListBuilder.create().mirror(side > 0)
                    .texOffs(24, 8).addBox(side < 0 ? -7.6F : 4.6F, -9, -1.5F, 3, 2, 2)
                    .texOffs(48, 0).addBox(side < 0 ? -8.4F : 6.4F, -12, -1.5F, 2, 4, 2), PartPose.ZERO);
        }
        root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO)
                .addOrReplaceChild("gauge", CubeListBuilder.create().texOffs(34, 0).addBox(-4, 2, -3.8F, 4, 4, 1), PartPose.ZERO);
        for (int side = -1; side <= 1; side += 2) {
            var arm = root.addOrReplaceChild(side < 0 ? "right_arm" : "left_arm", CubeListBuilder.create(), PartPose.ZERO);
            float x = side < 0 ? -4.6F : -.4F;
            arm.addOrReplaceChild("scrap", CubeListBuilder.create().mirror(side > 0).texOffs(0, 12).addBox(x, -3.7F, -3.5F, 5, 3, 7), PartPose.ZERO);
            arm.addOrReplaceChild("hunter", CubeListBuilder.create().mirror(side > 0).texOffs(24, 12).addBox(x, -3.7F, -3.5F, 5, 3, 7), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    private boolean wears(T entity, EquipmentSlot slot, boolean scrap) {
        var item = entity.getItemBySlot(slot).getItem();
        return (scrap ? item instanceof ScrapArmorItem : item instanceof HunterGear.Armor) && !hidden.test(entity, slot);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float swing, float intensity, float partialTick, float age,
                       float yaw, float pitch) {
        if (entity.isInvisible()) return;
        boolean any = false;
        for (boolean scrap : new boolean[]{true, false}) {
            String name = scrap ? "scrap" : "hunter";
            boolean head = wears(entity, EquipmentSlot.HEAD, scrap), chest = wears(entity, EquipmentSlot.CHEST, scrap);
            figure.head.getChild(name).visible = head;
            figure.rightArm.getChild(name).visible = figure.leftArm.getChild(name).visible = chest;
            // The plates that a gnome fits over the chest cover the gauge.
            if (scrap) figure.body.getChild("gauge").visible = chest && !Gadgets.wears(entity, Gadget.REINFORCED_PLATES);
            any |= head || chest;
        }
        if (!any) return;
        getParentModel().copyPropertiesTo(figure);
        figure.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
    }
}
