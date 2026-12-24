package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gadget.CableHook;
import rpg.medievalrpg.gadget.CableHookItem;
import rpg.medievalrpg.gadget.RivetTurret;
import rpg.medievalrpg.gadget.SteamMine;

/** The machines gnomes put on the ground and the hook of their cable. tools/gadget_art.py paints the texture with these boxes. */
final class MachineRenderers {
    static final ModelLayerLocation HOOK = layer("cable_hook");
    static final ModelLayerLocation MINE = layer("steam_mine");
    static final ModelLayerLocation WALKING_MINE = layer("walking_mine");
    static final ModelLayerLocation TURRET = layer("rivet_turret");
    private static final ResourceLocation TEXTURE = id("textures/entity/gadget_machines.png");

    private MachineRenderers() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(id(name), "main");
    }

    /** Pointing to +z, with the origin at the tip. */
    static LayerDefinition hook() {
        var mesh = new MeshDefinition();
        var prongs = CubeListBuilder.create().texOffs(0, 40).addBox(-0.5F, -0.5F, -5, 1, 1, 5).texOffs(14, 40).addBox(-1, -1, -6, 2, 2, 2);
        mesh.getRoot().addOrReplaceChild("hook", prongs, PartPose.ZERO);
        for (int i = 0; i < 3; i++) {
            mesh.getRoot().addOrReplaceChild("prong_" + i, CubeListBuilder.create().texOffs(24, 40).addBox(-0.5F, -3, -2, 1, 3, 1)
                    .texOffs(30, 40).addBox(-0.5F, -3, -1, 1, 1, 2), PartPose.rotation(0, 0, i * Mth.TWO_PI / 3));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** Upwards from the ground, y down as in every model. */
    static LayerDefinition mine() {
        return LayerDefinition.create(mineBox(0), 64, 64);
    }

    /** The same on six legs, which take the paint of the prongs of the hook. */
    static LayerDefinition walkingMine() {
        var mesh = mineBox(-2);
        for (int i = 0; i < 6; i++) {
            int side = i < 3 ? -1 : 1;
            mesh.getRoot().addOrReplaceChild("leg_" + i, CubeListBuilder.create().texOffs(24, 40).addBox(-0.5F, 0, -0.5F, 1, 3, 1),
                    PartPose.offsetAndRotation(side * 4, -2.6F, i % 3 * 3 - 3, 0, 0, -side * 0.5F));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static MeshDefinition mineBox(float up) {
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("mine", CubeListBuilder.create().texOffs(0, 48).addBox(-4, -2, -4, 8, 2, 8)
                .texOffs(32, 48).addBox(-1.5F, -3, -1.5F, 3, 1, 3).texOffs(44, 48).addBox(-3, -2.6F, -3, 1, 1, 1).addBox(2, -2.6F, -3, 1, 1, 1)
                .addBox(-3, -2.6F, 2, 1, 1, 1).addBox(2, -2.6F, 2, 1, 1, 1), PartPose.offset(0, up, 0));
        return mesh;
    }

    static LayerDefinition turret() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("stand", CubeListBuilder.create().texOffs(0, 0).addBox(-3, 14, -3, 6, 3, 6)
                .texOffs(24, 0).addBox(-1.5F, 12, -1.5F, 3, 2, 3), PartPose.ZERO);
        for (int i = 0; i < 3; i++) {
            root.addOrReplaceChild("leg_" + i, CubeListBuilder.create().texOffs(36, 0).addBox(-1, 0, -1, 2, 9, 2)
                    .texOffs(44, 0).addBox(-1.5F, 8, -2, 3, 1, 4), PartPose.offsetAndRotation(Mth.sin(i * Mth.TWO_PI / 3) * 2.5F, 15.5F,
                    -Mth.cos(i * Mth.TWO_PI / 3) * 2.5F, -0.35F, -i * Mth.TWO_PI / 3, 0));
        }
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 12).addBox(-3, -3, -4, 6, 5, 8)
                .texOffs(28, 12).addBox(-1, -1.5F, -11, 2, 2, 7).texOffs(46, 12).addBox(-1.5F, -2, -12, 3, 3, 2)
                .texOffs(0, 26).addBox(-1.5F, -6, 0.5F, 3, 3, 3).texOffs(12, 26).addBox(3, -2.5F, -1, 2, 4, 4)
                .texOffs(24, 26).addBox(-2.5F, -2.5F, -4.6F, 2, 2, 1), PartPose.offset(0, 10, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static final class TurretModel extends HierarchicalModel<RivetTurret> {
        private final ModelPart root;
        private final ModelPart head;

        TurretModel(ModelPart root) {
            this.root = root;
            head = root.getChild("head");
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(RivetTurret turret, float walk, float speed, float age, float yaw, float pitch) {
            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD;
        }
    }

    static final class Turret extends LivingEntityRenderer<RivetTurret, TurretModel> {
        Turret(EntityRendererProvider.Context context) {
            super(context, new TurretModel(context.bakeLayer(TURRET)), 0.4F);
        }

        @Override
        public ResourceLocation getTextureLocation(RivetTurret turret) {
            return TEXTURE;
        }

        @Override
        protected boolean shouldShowName(RivetTurret turret) {
            return turret.hasCustomName() && super.shouldShowName(turret);
        }
    }

    static final class Mine extends EntityRenderer<SteamMine> {
        private final ModelPart still;
        private final ModelPart walking;

        Mine(EntityRendererProvider.Context context) {
            super(context);
            still = context.bakeLayer(MINE);
            walking = context.bakeLayer(WALKING_MINE);
        }

        @Override
        public void render(SteamMine mine, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            pose.scale(-1, -1, 1);
            if (mine.walks()) {
                double moved = mine.position().subtract(mine.xOld, mine.yOld, mine.zOld).horizontalDistance();
                for (int i = 0; i < 6; i++) walking.getChild("leg_" + i).xRot = moved < 0.01 ? 0 : Mth.sin((mine.tickCount + partial) * 1.2F + i * Mth.PI) * 0.7F;
            }
            (mine.walks() ? walking : still).render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            super.render(mine, yaw, partial, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(SteamMine mine) {
            return TEXTURE;
        }
    }

    static final class Hook extends EntityRenderer<CableHook> {
        private final ModelPart model;

        Hook(EntityRendererProvider.Context context) {
            super(context);
            model = context.bakeLayer(HOOK);
        }

        /** As long as the cable is seen, even if the hook is not. */
        @Override
        public boolean shouldRender(CableHook hook, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
            return true;
        }

        @Override
        public void render(CableHook hook, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            if (!(hook.getOwner() instanceof Player player)) return;
            var cable = hand(player, partial).subtract(hook.getPosition(partial));
            pose.pushPose();
            // It points away from whoever shot it.
            var way = cable.scale(-1).normalize();
            pose.mulPose(Axis.YP.rotation((float) Mth.atan2(way.x, way.z)));
            pose.mulPose(Axis.XP.rotation((float) -Math.asin(way.y)));
            model.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            var line = buffers.getBuffer(RenderType.lines());
            var last = pose.last();
            var along = cable.normalize();
            line.addVertex(last, 0, 0, 0).setColor(0xFF4A403A).setNormal(last, (float) along.x, (float) along.y, (float) along.z);
            line.addVertex(last, (float) cable.x, (float) cable.y, (float) cable.z).setColor(0xFF4A403A)
                    .setNormal(last, (float) along.x, (float) along.y, (float) along.z);
            super.render(hook, yaw, partial, pose, buffers, light);
        }

        /** Where {@code player} holds the gun, more or less, as with a fishing rod. */
        private Vec3 hand(Player player, float partial) {
            int side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
            if (!(player.getMainHandItem().getItem() instanceof CableHookItem)) side = -side;
            var eye = player.getEyePosition(partial);
            if (Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON && player == Minecraft.getInstance().player) {
                double wide = 960.0 / entityRenderDispatcher.options.fov().get();
                return eye.add(entityRenderDispatcher.camera.getNearPlane().getPointOnPlane(side * 0.4F, -0.35F).scale(wide));
            }
            float yaw = Mth.lerp(partial, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD, scale = player.getScale();
            double sin = Mth.sin(yaw), cos = Mth.cos(yaw);
            return eye.add((-cos * side * 0.35 - sin * 0.6) * scale, -0.5 * scale, (-sin * side * 0.35 + cos * 0.6) * scale);
        }

        @Override
        public ResourceLocation getTextureLocation(CableHook hook) {
            return TEXTURE;
        }
    }
}
