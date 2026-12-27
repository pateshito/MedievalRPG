package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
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
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.Gadgets;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;

/**
 * The gadgets that show over the scrap armour. They hang from the head and the body of an empty human-sized figure, which
 * {@link rpg.medievalrpg.client.model.RaceModel#copyPropertiesTo} fits to the race like the armour. tools/gadget_art.py paints the texture with these boxes.
 */
final class GadgetLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(id("gadgets"), "main");
    private static final ResourceLocation TEXTURE = id("textures/entity/gadgets.png");
    private final HumanoidModel<T> figure;
    private final List<ModelPart> thrusters;
    private final Map<Gadget, ModelPart> shown = new EnumMap<>(Gadget.class);
    private final BiPredicate<T, EquipmentSlot> hidden;
    /** The slots with nothing but clothes on them, a bit for each: what hangs there comes nearer the body. */
    private final ToIntFunction<T> bare;

    GadgetLayer(RenderLayerParent<T, M> parent, ModelPart root, BiPredicate<T, EquipmentSlot> hidden, ToIntFunction<T> bare) {
        super(parent);
        figure = new HumanoidModel<>(root);
        this.hidden = hidden;
        this.bare = bare;
        for (var gadget : List.of(Gadget.HELMET_LAMP, Gadget.SPY_GOGGLES, Gadget.DIVING_HELMET)) shown.put(gadget, figure.head.getChild(gadget.getSerializedName()));
        for (var gadget : List.of(Gadget.JETPACK, Gadget.REINFORCED_PLATES, Gadget.MENDING_ARM, Gadget.SAFETY_VALVE)) {
            shown.put(gadget, figure.body.getChild(gadget.getSerializedName()));
        }
        thrusters = List.of(figure.rightLeg.getChild("thruster"), figure.leftLeg.getChild("thruster"));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static CubeListBuilder thruster(float x) {
        return CubeListBuilder.create().texOffs(0, 26).addBox(x, -0.6F, -2, 2, 5, 3).texOffs(12, 26).addBox(x - 0.1F, 2, 1, 2, 2, 2, new CubeDeformation(-0.1F))
                .texOffs(22, 26).addBox(x + 0.25F, 1.75F, 2.6F, 2, 3, 1, new CubeDeformation(0.05F)).texOffs(30, 26).addBox(x + 0.5F, -1.5F, -1, 1, 1, 1);
    }

    static LayerDefinition create() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        for (var part : List.of("hat", "right_arm", "left_arm")) root.addOrReplaceChild(part, CubeListBuilder.create(), PartPose.ZERO);
        var head = root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        head.addOrReplaceChild("helmet_lamp", CubeListBuilder.create().texOffs(28, 4).addBox(-1.5F, -8, -7, 3, 3, 2), PartPose.ZERO);
        head.addOrReplaceChild("spy_goggles", CubeListBuilder.create().texOffs(28, 10).addBox(-3.5F, -5.5F, -6, 3, 3, 1).addBox(0.5F, -5.5F, -6, 3, 3, 1)
                .texOffs(38, 10).addBox(-0.5F, -4.5F, -5.8F, 1, 1, 1), PartPose.ZERO);
        head.addOrReplaceChild("diving_helmet", CubeListBuilder.create().texOffs(0, 18).addBox(-3.5F, -6, -6, 7, 5, 1)
                .texOffs(16, 18).addBox(-2, -5, 5, 4, 4, 2), PartPose.ZERO);
        // A little boiler at each hip, with its nozzle turned back.
        root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.ZERO)
                .addOrReplaceChild("thruster", thruster(-4.6F), PartPose.ZERO);
        root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.ZERO)
                .addOrReplaceChild("thruster", thruster(2.6F), PartPose.ZERO);
        var body = root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        body.addOrReplaceChild("jetpack", CubeListBuilder.create().texOffs(0, 0).addBox(-3.5F, 1.5F, 3.1F, 3, 8, 3).addBox(0.5F, 1.5F, 3.1F, 3, 8, 3)
                .texOffs(0, 12).addBox(-3, 9.5F, 3.6F, 2, 2, 2).addBox(1, 9.5F, 3.6F, 2, 2, 2)
                .texOffs(12, 0).addBox(-4, 4, 2.6F, 8, 1, 1), PartPose.ZERO);
        body.addOrReplaceChild("reinforced_plates", CubeListBuilder.create().texOffs(12, 4).addBox(-3, 1.5F, -3.7F, 6, 6, 1), PartPose.ZERO);
        body.addOrReplaceChild("mending_arm", CubeListBuilder.create().texOffs(40, 0).addBox(2.5F, -4, 3.1F, 1, 8, 1)
                .texOffs(46, 0).addBox(2, -5.5F, 1.2F, 2, 2, 3), PartPose.ZERO);
        body.addOrReplaceChild("safety_valve", CubeListBuilder.create().texOffs(30, 18).addBox(1, 2, -4, 2, 5, 2)
                .texOffs(40, 18).addBox(0, 0.5F, -4.4F, 4, 4, 1), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float swing, float intensity, float partialTick, float age,
                       float yaw, float pitch) {
        if (entity.isInvisible()) return;
        boolean any = false;
        for (var each : shown.entrySet()) {
            boolean worn = Gadgets.wears(entity, each.getKey()) && !hidden.test(entity, each.getKey().slot());
            each.getValue().visible = worn;
            any |= worn;
        }
        boolean thrusting = Gadgets.wears(entity, Gadget.STEAM_THRUSTERS) && !hidden.test(entity, EquipmentSlot.LEGS);
        for (var thruster : thrusters) thruster.visible = thrusting;
        if (!any && !thrusting) return;
        getParentModel().copyPropertiesTo(figure);
        int near = bare.applyAsInt(entity);
        if ((near >> EquipmentSlot.HEAD.getIndex() & 1) != 0) figure.head.zScale *= .87F;
        if ((near >> EquipmentSlot.CHEST.getIndex() & 1) != 0) figure.body.zScale *= .87F;
        figure.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
    }
}
