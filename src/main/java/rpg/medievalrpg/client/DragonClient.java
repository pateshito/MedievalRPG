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
import rpg.medievalrpg.dragon.DragonStage;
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
        DragonPackets.setSpikes(DragonSpikes::add);
        NeoForge.EVENT_BUS.addListener(DragonGear::onTooltip);
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        for (var kind : DragonKind.values()) event.registerEntityRenderer(Dragons.wild(kind), context -> new Renderer(context, kind));
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (var kind : DragonKind.values()) for (int stage = DragonStage.YOUNG; stage <= DragonStage.LAST; stage++) {
            var body = body(kind, stage);
            event.registerLayerDefinition(layer(kind, stage), () -> MountModel.layer(body));
        }
    }

    /** The name of the model and the textures of a stage: those that are ridden have the same. */
    static String body(DragonKind kind, int stage) {
        return kind.id() + "_" + Math.max(DragonStage.YOUNG, stage);
    }

    static net.minecraft.client.model.geom.ModelLayerLocation layer(DragonKind kind, int stage) {
        return new net.minecraft.client.model.geom.ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dragon_" + body(kind, stage)), "main");
    }

    static ResourceLocation texture(DragonKind kind, int stage, String which) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/entity/mount/" + body(kind, stage) + "_" + which + ".png");
    }

    /** How large the head of each stage is for its body; that of a cub shrinks as it grows. */
    static float head(int stage, float grown) {
        return stage == DragonStage.CUB ? Mth.lerp(grown, 1.6F, 1.25F) : 1 + 0.06F * (DragonStage.LAST - stage);
    }

    /** How much the ground shakes under whoever looks, from 0 to 1. */
    private static float shakes, shook;

    @SubscribeEvent
    static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        shook = shakes;
        shakes *= 0.82F;
        if (game.level == null || game.player == null) {
            shakes = 0;
            return;
        }
        if (game.isPaused()) return;
        for (var entity : game.level.entitiesForRendering()) if (entity instanceof Dragon dragon) {
            float near = Mth.clamp(1 - dragon.distanceTo(game.player) / 50, 0, 1) * dragon.size() / DragonStage.size(DragonStage.LAST);
            if (near > 0) shakes = Math.max(shakes, quake(dragon) * near);
        }
    }

    private static float quake(Dragon dragon) {
        float since = dragon.since(0) - dragon.move().warns;
        if (dragon.deathTime > 0) return dragon.deathTime > 44 && dragon.deathTime < 50 ? 1 : 0.15F;
        if (dragon.state() == Dragon.State.STUNNED && dragon.stands() < 5) return 1;
        return switch (dragon.move()) {
            case ROAR -> since > 0 && since < 36 ? 0.8F : 0;
            case GUST -> since >= 0 && since < 5 ? 1 : 0;
            case TAIL, BITE -> since >= 0 && since < 3 ? 0.4F : 0;
            case BREATH -> since > 0 ? 0.25F : 0;
            case CHARGE -> since > 0 ? 0.55F : 0.12F;
            // One heavy step after another.
            default -> dragon.onGround() && dragon.pace(1) > 0.3F && Mth.frac(dragon.paces(1) * 4) < 0.3F ? 0.3F : 0;
        };
    }

    @SubscribeEvent
    static void camera(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        var game = Minecraft.getInstance();
        float partial = (float) event.getPartialTick(), much = Mth.lerp(partial, shook, shakes);
        // As much as each player wants the screen to move.
        much *= much * game.options.screenEffectScale().get().floatValue();
        if (much < 0.004F || game.player == null) return;
        float time = game.player.tickCount + partial;
        event.setPitch(event.getPitch() + Mth.sin(time * 2.9F) * 1.7F * much);
        event.setYaw(event.getYaw() + Mth.sin(time * 2.3F + 1) * 1.3F * much);
        event.setRoll(event.getRoll() + Mth.sin(time * 3.7F + 2) * 1.6F * much);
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
        /** It is not red all the while it takes to die. */
        private boolean dying;

        Model(DragonKind kind, int stage, ModelPart root) {
            this.root = root;
            for (var name : MountModel.names(body(kind, stage))) {
                var part = root;
                for (var step : name.split("/")) part = part.getChild(step);
                var own = name.substring(name.lastIndexOf('/') + 1);
                parts.put(own, part);
                // What only those with an owner wear.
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
            pose.head = head(dragon.stage(), 1);
            pose.step = dragon.paces(partial) * Mth.TWO_PI;
            pose.much = dragon.pace(partial);
            pose.age = age * 0.75F;
            pose.yaw = yaw * Mth.DEG_TO_RAD;
            pose.pitch = Mth.clamp(pitch, -30, 50) * Mth.DEG_TO_RAD;
            pose.open = dragon.wings(partial);
            pose.asleep = dragon.asleep(partial);
            pose.dazed = dragon.dazed(partial);
            pose.fury = dragon.deathTime > 0 ? 0 : dragon.fury(partial);
            pose.loom = dragon.looms(partial);
            pose.dive = dragon.state() == Dragon.State.DIVE ? Mth.clamp(-dragon.lean(partial) * 1.6F, 0, 1) : 0;
            pose.dies = dragon.deathTime > 0 ? dragon.deathTime + partial : 0;
            dying = dragon.deathTime > 6;
            pose.lean = dragon.lean(partial);
            pose.flies = dragon.state().flies() || pose.open > 0.5F && !dragon.onGround();
            pose.move = dragon.deathTime > 0 ? Dragon.Move.NONE : dragon.move();
            pose.since = dragon.since(partial);
            pose.apply();
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int colour) {
            root.render(pose, buffer, light, dying ? OverlayTexture.NO_OVERLAY : overlay, colour);
        }
    }

    private static final class Renderer extends MobRenderer<Dragon, Model> {
        private final DragonKind kind;
        /** One for each stage. */
        private final Model[] models = new Model[DragonStage.LAST + 1];

        Renderer(EntityRendererProvider.Context context, DragonKind kind) {
            super(context, new Model(kind, DragonStage.LAST, context.bakeLayer(layer(kind, DragonStage.LAST))), 4.6F);
            this.kind = kind;
            for (int stage = DragonStage.YOUNG; stage < DragonStage.LAST; stage++) models[stage] = new Model(kind, stage, context.bakeLayer(layer(kind, stage)));
            models[DragonStage.LAST] = model;
            addLayer(new RenderLayer<>(this) {
                @Override
                public void render(PoseStack pose, MultiBufferSource buffers, int light, Dragon dragon, float walk, float much, float partial, float age, float yaw, float pitch) {
                    if (!dragon.isInvisible()) getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(texture(kind, dragon.stage(), "glow"))), 15728640, OverlayTexture.NO_OVERLAY, shine(dragon, partial, age));
                }
            });
        }

        /** What burns inside it: hardly anything while it sleeps, more the angrier it is, and nothing once dead. */
        private static int shine(Dragon dragon, float partial, float age) {
            float much = 0.72F + 0.28F * dragon.fury(partial) * (0.75F + 0.25F * Mth.sin(age * 0.35F));
            if (dragon.move() == Dragon.Move.BREATH || dragon.move() == Dragon.Move.ROAR) much = 1;
            much = Mth.lerp(dragon.asleep(partial), much, 0.24F + 0.1F * Mth.sin(age * 0.05F));
            if (dragon.deathTime > 0) much *= Math.max(0, 1 - (dragon.deathTime + partial) / 60);
            int light = (int) (255 * Mth.clamp(much, 0, 1));
            return 0xFF000000 | light << 16 | light << 8 | light;
        }

        @Override
        public void render(Dragon dragon, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            model = models[dragon.stage()];
            shadowRadius = 2.4F * dragon.size();
            super.render(dragon, yaw, partial, pose, buffers, light);
        }

        @Override
        protected void scale(Dragon dragon, PoseStack pose, float partial) {
            float size = dragon.size();
            pose.scale(size, size, size);
        }

        /** It does not roll over when it dies: it falls where it stands. */
        @Override
        protected float getFlipDegrees(Dragon dragon) {
            return 0;
        }

        @Override
        public ResourceLocation getTextureLocation(Dragon dragon) {
            return texture(kind, dragon.stage(), String.valueOf(dragon.coat()));
        }
    }
}
