package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.model.ArmorLooks;
import rpg.medievalrpg.client.model.Looks;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModelLayers;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.player.wardrobe.Wardrobe;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.story.Blot;
import rpg.medievalrpg.story.Figure;
import rpg.medievalrpg.story.FigureKind;
import rpg.medievalrpg.story.StoryThings;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Those of the main story: its people, the memories of the founders, light through them, and those who were crossed out. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class StoryRenderers {
    private static final ResourceLocation BLOT = texture("entity/blot"), STRIKE = texture("entity/blot_strike");
    private static final int GOLD = 0xFFFFC23A;
    /** The hair to the shoulders of the women of the human race, and the short one of its men. */
    private static final String SHOULDER = "shoulder", SHORT = "short";

    private StoryRenderers() {}

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/" + name + ".png");
    }

    @SubscribeEvent
    static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StoryThings.figure(), Figures::new);
        event.registerEntityRenderer(StoryThings.blot(), Blots::new);
    }

    @SubscribeEvent
    static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "margin"), new DimensionSpecialEffects(Float.NaN, false, DimensionSpecialEffects.SkyType.NONE, true, true) {
            @Override
            public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
                return color;
            }

            @Override
            public boolean isFoggyAt(int x, int z) {
                return false;
            }
        });
    }

    // ---- who is who

    private static int named(String key, int choice, CharacterAppearance look, String name) {
        for (int value = 0; value < Looks.count(key, look, choice); value++) if (Looks.name(key, look, choice, value).equals(name)) return value;
        return 0;
    }

    static CharacterAppearance corrector() {
        var look = RaceTextures.villager(new UUID(11, 7), "human_male").withFemale(false);
        return look.withChoice(CharacterAppearance.STYLE, named("human_male", CharacterAppearance.STYLE, look, SHORT)).withChoice(CharacterAppearance.BEARD, 0)
                .withColour(CharacterAppearance.CLOTH, 0x211C1E).withColour(CharacterAppearance.CLOTH2, 0x961A22).withColour(CharacterAppearance.HAIR, 0x3C383E).withColour(CharacterAppearance.SKIN, 0xDEC4B2);
    }

    private static CharacterAppearance chronicler() {
        var look = RaceTextures.villager(new UUID(5, 5), "human_female").withFemale(true);
        return look.withChoice(CharacterAppearance.STYLE, named("human_female", CharacterAppearance.STYLE, look, SHOULDER)).withChoice(CharacterAppearance.MARKS, 0).withChoice(CharacterAppearance.ACCESSORY, 0)
                .withColour(CharacterAppearance.CLOTH, 0x7E5C3A).withColour(CharacterAppearance.CLOTH2, 0x5C4E42).withColour(CharacterAppearance.HAIR, 0x965C32).withColour(CharacterAppearance.EYES, 0x3E8E6A);
    }

    private static CharacterAppearance look(FigureKind kind, String key) {
        return switch (kind) {
            case CHRONICLER -> chronicler();
            case CORRECTOR -> corrector();
            case ECHO_MERCHANTS -> RaceTextures.villager(new UUID(3, 9), key, Breed.FOX);
            default -> RaceTextures.villager(new UUID(kind.ordinal(), 4), key);
        };
    }

    // ---- the people of the story

    private static final class Figures extends EntityRenderer<Figure> {
        private final EntityRendererProvider.Context context;
        private final Map<FigureKind, Body> bodies = new HashMap<>();

        Figures(EntityRendererProvider.Context context) {
            super(context);
            this.context = context;
        }

        @Override
        public void render(Figure figure, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            var kind = figure.kind();
            bodies.computeIfAbsent(kind, key -> new Body(context, key)).render(figure, yaw, partialTick, pose, kind.echo() ? new Ghostly(buffers) : buffers, kind.echo() ? LightTexture.FULL_BRIGHT : light);
            if (!StoryClient.speaks(kind)) return;
            pose.pushPose();
            pose.translate(0, figure.getBbHeight() + 1.5 + Math.sin((figure.tickCount + partialTick) / 9.0) * 0.06, 0);
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            float scale = 0.065F * HudSettings.markScale();
            pose.scale(scale, -scale, scale);
            var font = getFont();
            font.drawInBatch8xOutline(net.minecraft.network.chat.Component.literal("!").getVisualOrderText(), -font.width("!") / 2F, 0, GOLD, 0xFF3A2008, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(Figure figure) {
            return BLOT;
        }
    }

    private static final class Body extends MobRenderer<Figure, RaceModel<Figure>> {
        private final FigureKind kind;
        private final String key;
        private final int outfit;
        private CharacterAppearance look;

        Body(EntityRendererProvider.Context context, FigureKind kind) {
            this(context, kind, RaceModels.key(kind.race, kind.female));
        }

        private Body(EntityRendererProvider.Context context, FigureKind kind, String key) {
            super(context, new RaceModel<Figure>(context.bakeLayer(RaceModels.layer(key)), key).forWorld(), kind.echo() ? 0 : 0.45F);
            this.kind = kind;
            this.key = key;
            outfit = Math.max(0, Arrays.asList(RaceModelLayers.OUTFITS).indexOf(kind == FigureKind.CHRONICLER ? "warrior" : kind.job));
            addLayer(new Attire(this, kind));
        }

        @Override
        public void render(Figure figure, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            if (look == null) look = look(kind, key);
            getModel().setLook(look, outfit);
            for (var slot : Wardrobe.SLOTS) {
                var worn = RenegadeRenderer.regalia(kind.job, kind.attire, slot);
                if (worn != null) getModel().wearingLook(slot, worn.keeps(), worn.closed());
            }
            super.render(figure, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(Figure figure) {
            if (look == null) look = look(kind, key);
            return RaceTextures.texture(key, look);
        }

        @Override
        protected RenderType getRenderType(Figure figure, boolean visible, boolean translucent, boolean glowing) {
            return kind.echo() ? RenderType.entityTranslucent(getTextureLocation(figure)) : super.getRenderType(figure, visible, translucent, glowing);
        }

        @Override
        protected boolean shouldShowName(Figure figure) {
            return entityRenderDispatcher.distanceToSqr(figure) < 12 * 12 && !Minecraft.getInstance().options.hideGui;
        }

        @Override
        protected void renderNameTag(Figure figure, net.minecraft.network.chat.Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
            // Above the hat.
            pose.pushPose();
            pose.translate(0, 0.42, 0);
            super.renderNameTag(figure, StoryClient.name(kind), pose, buffers instanceof Ghostly ghostly ? ghostly.buffers : buffers, light, partialTick);
            pose.popPose();
        }
    }

    private static final class Attire extends RenderLayer<Figure, RaceModel<Figure>> {
        private final FigureKind kind;

        Attire(RenderLayerParent<Figure, RaceModel<Figure>> parent, FigureKind kind) {
            super(parent);
            this.kind = kind;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Figure figure, float swing, float intensity, float partialTick, float age, float yaw, float pitch) {
            for (var slot : Wardrobe.SLOTS) {
                var worn = RenegadeRenderer.regalia(kind.job, kind.attire, slot);
                if (worn == null) continue;
                var texture = ArmorLooks.texture(worn, kind == FigureKind.CHRONICLER ? 0x5F88B0 : 0x961A22);
                ArmorLooks.draw(getParentModel(), worn, pose, buffers.getBuffer(kind.echo() ? RenderType.entityTranslucent(texture) : RenderType.entityCutoutNoCull(texture)), light, OverlayTexture.NO_OVERLAY);
            }
        }
    }

    /** Everything drawn through this is of a blue light that lets one see what is behind. */
    private record Ghostly(MultiBufferSource buffers) implements MultiBufferSource {
        @Override
        public VertexConsumer getBuffer(RenderType type) {
            return new Faded(buffers.getBuffer(type));
        }
    }

    private record Faded(VertexConsumer to) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            int light = (red * 3 + green * 6 + blue) / 10;
            to.setColor(Math.min(255, 40 + (red + light) * 2 / 5), Math.min(255, 80 + (green + light) * 9 / 20), Math.min(255, 110 + (blue + light) / 2), alpha * 165 / 255);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }

    // ---- those who were crossed out

    private static final class Blots extends EntityRenderer<Blot> {
        private final EntityRendererProvider.Context context;
        private final Map<String, Erased> bodies = new HashMap<>();

        Blots(EntityRendererProvider.Context context) {
            super(context);
            this.context = context;
            shadowRadius = 0.45F;
        }

        @Override
        public void render(Blot blot, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            bodies.computeIfAbsent(RaceModels.key(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, blot.race()), blot.female()), key -> new Erased(context, key))
                    .render(blot, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(Blot blot) {
            return BLOT;
        }
    }

    private static final class Erased extends MobRenderer<Blot, RaceModel<Blot>> {
        private final Map<UUID, CharacterAppearance> looks = new HashMap<>();
        private final String key;

        Erased(EntityRendererProvider.Context context, String key) {
            super(context, new RaceModel<Blot>(context.bakeLayer(RaceModels.layer(key)), key).forWorld(), 0.45F);
            this.key = key;
            addLayer(new Stroke(this));
        }

        @Override
        public void render(Blot blot, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            if (looks.size() > 64) looks.clear();
            getModel().setLook(looks.computeIfAbsent(blot.getUUID(), id -> RaceTextures.villager(id, key).withChoice(CharacterAppearance.BEARD, 0)), 0);
            super.render(blot, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(Blot blot) {
            return BLOT;
        }
    }

    /** The stroke of red over what was their face. */
    private static final class Stroke extends RenderLayer<Blot, RaceModel<Blot>> {
        Stroke(RenderLayerParent<Blot, RaceModel<Blot>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Blot blot, float swing, float intensity, float partialTick, float age, float yaw, float pitch) {
            if (blot.isInvisible()) return;
            pose.pushPose();
            getParentModel().head.translateAndRotate(pose);
            float wide = 5.6F / 16, high = -7.4F / 16, low = -1.6F / 16, front = -5.4F / 16;
            var buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(STRIKE));
            var last = pose.last();
            int overlay = LivingEntityRenderer.getOverlayCoords(blot, 0);
            corner(buffer, last, wide, high, front, 1, 0, overlay);
            corner(buffer, last, -wide, high, front, 0, 0, overlay);
            corner(buffer, last, -wide, low, front, 0, 1, overlay);
            corner(buffer, last, wide, low, front, 1, 1, overlay);
            pose.popPose();
        }

        private static void corner(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v, int overlay) {
            buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, -1);
        }
    }
}
