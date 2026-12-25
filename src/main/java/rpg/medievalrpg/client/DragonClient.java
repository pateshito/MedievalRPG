package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.dragon.Dragon;
import rpg.medievalrpg.dragon.DragonGear;
import rpg.medievalrpg.dragon.DragonKind;
import rpg.medievalrpg.dragon.Dragons;
import rpg.medievalrpg.networking.DragonPackets;

import java.util.HashMap;
import java.util.Map;

/** The wild dragons as they are seen, and what they say. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DragonClient {
    private DragonClient() {}

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        DragonPackets.setHandler(DragonClient::receive);
        NeoForge.EVENT_BUS.addListener(DragonGear::onTooltip);
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        for (var kind : DragonKind.values()) event.registerEntityRenderer(Dragons.wild(kind), context -> new Renderer(context, kind));
    }

    private static void receive(DragonPackets.Line line) {
        var game = Minecraft.getInstance();
        if (line.answers().isEmpty()) {
            if (game.screen instanceof DragonTalkScreen) game.setScreen(null);
        } else if (game.screen instanceof DragonTalkScreen talk) talk.hear(line);
        else game.setScreen(new DragonTalkScreen(line));
    }

    private static final class Model extends EntityModel<Dragon> {
        private final ModelPart root;
        private final Map<String, ModelPart> parts = new HashMap<>();
        private float partial;

        Model(DragonKind kind, ModelPart root) {
            this.root = root;
            for (var name : MountModel.names(kind.mount())) {
                var part = root;
                for (var step : name.split("/")) part = part.getChild(step);
                var own = name.substring(name.lastIndexOf('/') + 1);
                parts.put(own, part);
                // Nobody has ever put a saddle on it.
                part.skipDraw = MountModel.Layer.of(own) != MountModel.Layer.BODY;
            }
        }

        @Override
        public void prepareMobModel(Dragon dragon, float walk, float much, float partial) {
            this.partial = partial;
        }

        @Override
        public void setupAnim(Dragon dragon, float walk, float much, float age, float yaw, float pitch) {
            root.resetPose();
            parts.values().forEach(ModelPart::resetPose);
            var pose = new DragonPose(root, parts);
            pose.step = walk * 0.34F;
            pose.much = Math.min(1, much * 1.3F);
            pose.age = age * 0.75F;
            pose.yaw = yaw * Mth.DEG_TO_RAD;
            pose.pitch = Mth.clamp(pitch, -30, 50) * Mth.DEG_TO_RAD;
            pose.open = dragon.wings(partial);
            pose.asleep = dragon.asleep(partial);
            pose.dazed = dragon.deathTime > 0 ? 1 : dragon.dazed(partial);
            pose.lean = dragon.lean(partial);
            pose.flies = dragon.state().flies() || pose.open > 0.5F && !dragon.onGround();
            pose.move = dragon.move();
            pose.since = dragon.since(partial);
            pose.apply();
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int colour) {
            root.render(pose, buffer, light, overlay, colour);
        }
    }

    private static final class Renderer extends MobRenderer<Dragon, Model> {
        private final DragonKind kind;

        Renderer(EntityRendererProvider.Context context, DragonKind kind) {
            super(context, new Model(kind, context.bakeLayer(MountClient.layer(kind.mount()))), 2.4F);
            this.kind = kind;
            var glow = texture(kind, "glow");
            addLayer(new RenderLayer<>(this) {
                @Override
                public void render(PoseStack pose, MultiBufferSource buffers, int light, Dragon dragon, float walk, float much, float partial, float age, float yaw, float pitch) {
                    if (!dragon.isInvisible()) getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(glow)), 15728640, OverlayTexture.NO_OVERLAY, dragon.asleep(partial) > 0.5F ? 0xFF585858 : -1);
                }
            });
        }

        private static ResourceLocation texture(DragonKind kind, String which) {
            return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/entity/mount/" + kind.id() + "_" + which + ".png");
        }

        @Override
        protected void scale(Dragon dragon, PoseStack pose, float partial) {
            pose.scale(Dragon.SIZE, Dragon.SIZE, Dragon.SIZE);
        }

        /** It does not roll over when it dies: it falls where it stands. */
        @Override
        protected float getFlipDegrees(Dragon dragon) {
            return 0;
        }

        @Override
        public ResourceLocation getTextureLocation(Dragon dragon) {
            return texture(kind, String.valueOf(dragon.coat()));
        }
    }
}
