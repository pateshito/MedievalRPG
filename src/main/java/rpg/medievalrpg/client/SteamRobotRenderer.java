package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.model.SteamRobotModel;
import rpg.medievalrpg.robot.RobotChassis;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.robot.Specialty;
import rpg.medievalrpg.robot.SteamRobot;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Draws a steam robot with the metal of its chassis, and its furnace and eyes alight while it burns. */
final class SteamRobotRenderer extends LivingEntityRenderer<SteamRobot, SteamRobotModel> {
    private static final List<ResourceLocation> TEXTURES = Arrays.stream(RobotChassis.values())
            .map(chassis -> texture(chassis.name().toLowerCase(Locale.ROOT))).toList();
    private static final List<ResourceLocation> PAINT = Arrays.stream(Specialty.values()).map(specialty -> texture(specialty.getSerializedName())).toList();
    private static final ResourceLocation GLOW = texture("glow");

    @EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(Robots.ROBOT.get(), SteamRobotRenderer::new);
            event.registerEntityRenderer(Robots.SHOT.get(), ThrownItemRenderer::new);
        }

        @SubscribeEvent
        static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(SteamRobotModel.LAYER, SteamRobotModel::layer);
        }
    }

    private SteamRobotRenderer(EntityRendererProvider.Context context) {
        super(context, new SteamRobotModel(context.bakeLayer(SteamRobotModel.LAYER)), 0.85F);
        // The paint of what its engineer specialises in.
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, SteamRobot robot, float walk, float speed, float partial,
                               float age, float yaw, float pitch) {
                if (robot.specialty() == null || robot.isInvisible()) return;
                getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(PAINT.get(robot.specialty().ordinal()))), light,
                        LivingEntityRenderer.getOverlayCoords(robot, 0));
            }
        });
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, SteamRobot robot, float walk, float speed, float partial,
                               float age, float yaw, float pitch) {
                if (robot.wrecked() || robot.fire() <= 0 || robot.isInvisible()) return;
                getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
        });
    }

    @Override
    public void render(SteamRobot robot, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        getModel().showBody(!RobotClient.within(robot));
        super.render(robot, yaw, partial, pose, buffers, light);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/entity/robot/" + name + ".png");
    }

    @Override
    public ResourceLocation getTextureLocation(SteamRobot robot) {
        return TEXTURES.get(robot.chassis().ordinal());
    }

    @Override
    protected boolean shouldShowName(SteamRobot robot) {
        return robot.hasCustomName() && super.shouldShowName(robot);
    }
}
