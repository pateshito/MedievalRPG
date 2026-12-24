package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.special.Fixture;
import rpg.medievalrpg.special.FixtureKind;
import rpg.medievalrpg.special.Gauge;
import rpg.medievalrpg.special.Minion;
import rpg.medievalrpg.special.Missile;
import rpg.medievalrpg.special.Specials;

import java.util.Map;
import java.util.WeakHashMap;

/** What the special classes put in the world. tools/special_art.py paints the textures with these boxes. */
final class SpecialRenderers {
    private static final ModelLayerLocation TOTEM = layer("totem"), TRAP = layer("trap"), RAT = layer("rat");

    private SpecialRenderers() {}

    @EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(Specials.MINION.get(), Puppet::new);
            event.registerEntityRenderer(Specials.FIXTURE.get(), Ground::new);
            event.registerEntityRenderer(Specials.MISSILE.get(), Flying::new);
        }

        @SubscribeEvent
        static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(TOTEM, SpecialRenderers::totem);
            event.registerLayerDefinition(TRAP, SpecialRenderers::trap);
            event.registerLayerDefinition(RAT, SpecialRenderers::rat);
        }

    }

    @EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
    static final class Leaving {
        @SubscribeEvent
        static void out(ClientPlayerNetworkEvent.LoggingOut event) {
            Gauge.clear();
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(id("special_" + name), "main");
    }

    /** Standing on the ground at y 24, as every model. */
    private static LayerDefinition totem() {
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("totem", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5, 22, -5, 10, 2, 10)
                .texOffs(0, 12).addBox(-4, 13, -4, 8, 9, 8)
                .texOffs(0, 30).addBox(-3.5F, 5, -3.5F, 7, 8, 7)
                .texOffs(32, 12).addBox(-1, 9, -6, 2, 2, 3)
                .texOffs(32, 30).addBox(-1.5F, 1, -1.5F, 3, 4, 3), PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild("right_wing", CubeListBuilder.create().texOffs(32, 18).addBox(-8, -2, -0.5F, 8, 5, 1), PartPose.offsetAndRotation(-3.5F, 8, 0, 0, 0, 0.35F));
        mesh.getRoot().addOrReplaceChild("left_wing", CubeListBuilder.create().texOffs(32, 18).mirror().addBox(0, -2, -0.5F, 8, 5, 1), PartPose.offsetAndRotation(3.5F, 8, 0, 0, 0, -0.35F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static LayerDefinition trap() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("plate", CubeListBuilder.create().texOffs(0, 0).addBox(-7, 23.2F, -7, 14, 1, 14), PartPose.ZERO);
        var teeth = CubeListBuilder.create().texOffs(0, 16);
        for (int i = 0; i < 9; i++) teeth.addBox(i % 3 * 4 - 4.5F, 20.5F + (i % 2) * 0.6F, i / 3 * 4 - 4.5F, 1, 3, 1);
        root.addOrReplaceChild("teeth", teeth, PartPose.ZERO);
        root.addOrReplaceChild("keg", CubeListBuilder.create().texOffs(8, 16).addBox(-2, 21, -2, 4, 3, 4), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32);
    }

    /** Head to the north, as every creature. */
    private static LayerDefinition rat() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-2, 18.5F, -2, 4, 4, 7).texOffs(0, 11).addBox(-1.5F, 19, -4, 3, 3, 2), PartPose.ZERO);
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(22, 0).addBox(-1.5F, -1.5F, -3, 3, 3, 3).texOffs(22, 6).addBox(-1, -0.2F, -5, 2, 1.6F, 2)
                .texOffs(34, 0).addBox(-2.6F, -3, -1, 2, 2, 0.5F).texOffs(34, 0).mirror().addBox(0.6F, -3, -1, 2, 2, 0.5F), PartPose.offset(0, 20.2F, -4));
        root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(10, 11).addBox(-0.5F, -0.5F, 0, 1, 1, 8), PartPose.offset(0, 21, 5));
        for (int i = 0; i < 4; i++) root.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(0, 16).addBox(-0.5F, 0, -1, 1, 2, 2), PartPose.offset(i % 2 == 0 ? -1.6F : 1.6F, 22, i < 2 ? -1 : 4));
        return LayerDefinition.create(mesh, 48, 24);
    }

    // ---- creatures

    /** Draws a minion as the creature in its form: a puppet that only this client has, moved like the minion. */
    private static final class Puppet extends EntityRenderer<Minion> {
        private record Doll(CompoundTag form, @Nullable LivingEntity body, int[] ticked) {}

        private final Map<Minion, Doll> dolls = new WeakHashMap<>();
        private final ModelPart rat;

        Puppet(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.45F;
            rat = context.bakeLayer(RAT);
        }

        /** Its legs go two and two, and its tail from side to side. */
        private void scurry(Minion minion, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            float way = minion.walkAnimation.position(partial), speed = Math.min(1, minion.walkAnimation.speed(partial));
            for (int i = 0; i < 4; i++) rat.getChild("leg" + i).xRot = Mth.cos(way * 1.8F + (i == 0 || i == 3 ? 0 : Mth.PI)) * 1.1F * speed;
            float age = minion.tickCount + partial;
            rat.getChild("tail").yRot = Mth.sin(age * 0.35F + minion.getId()) * 0.45F;
            rat.getChild("tail").xRot = 0.15F;
            rat.getChild("head").yRot = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, minion.yHeadRotO, minion.yHeadRot) - Mth.rotLerp(partial, minion.yBodyRotO, minion.yBodyRot)), -45, 45) * Mth.DEG_TO_RAD;
            rat.getChild("head").xRot = minion.getAttackAnim(partial) * -0.6F;
            pose.pushPose();
            float scale = minion.getScale();
            pose.scale(scale, scale, scale);
            pose.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, minion.yBodyRotO, minion.yBodyRot)));
            if (minion.deathTime > 0) pose.mulPose(Axis.ZP.rotationDegrees(Math.min(1, (minion.deathTime + partial) / 12) * 90));
            pose.scale(-1, -1, 1);
            pose.translate(0, -1.5F, 0);
            rat.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(id("textures/entity/special/rat.png"))), light, OverlayTexture.pack(0, OverlayTexture.v(minion.hurtTime > 0 || minion.deathTime > 0)));
            pose.popPose();
        }

        @Nullable
        private LivingEntity doll(Minion minion) {
            var doll = dolls.get(minion);
            if (doll == null || doll.form() != minion.form()) dolls.put(minion, doll = new Doll(minion.form(), make(minion), new int[]{minion.tickCount}));
            return doll.body();
        }

        @Nullable
        private static LivingEntity make(Minion minion) {
            var form = minion.form();
            if (form.isEmpty()) return null;
            var type = EntityType.byString(form.getString("id")).orElse(null);
            if (type == null || !(type.create(minion.level()) instanceof LivingEntity body)) return null;
            try {
                body.readAdditionalSaveData(form);
            } catch (RuntimeException unlikely) {
                // Another mod's creature may need more than its looks: it is drawn as it comes.
            }
            if (form.hasUUID("Was")) body.setUUID(form.getUUID("Was"));
            if (minion.kind() == Minion.Kind.BEAST && body instanceof Wolf wolf) wolf.setTame(true, false);
            if (body.getAttribute(Attributes.SCALE) != null) body.getAttribute(Attributes.SCALE).setBaseValue(1);
            return body;
        }

        @Override
        public void render(Minion minion, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            if (minion.kind() == Minion.Kind.RAT) {
                scurry(minion, partial, pose, buffers, light);
                super.render(minion, yaw, partial, pose, buffers, light);
                return;
            }
            var body = doll(minion);
            if (body != null) {
                follow(minion, body, dolls.get(minion).ticked());
                float scale = minion.getScale();
                pose.pushPose();
                pose.scale(scale, scale, scale);
                draw(body, yaw, partial, pose, switch (minion.kind()) {
                    case RISEN -> tinted(buffers, 0x8FC4B4);
                    case SPIRIT -> tinted(buffers, 0x7FD0FF);
                    default -> buffers;
                }, minion.kind() == Minion.Kind.SPIRIT ? LightTexture.FULL_BRIGHT : light);
                pose.popPose();
            }
            super.render(minion, yaw, partial, pose, buffers, light);
        }

        @SuppressWarnings("unchecked")
        private void draw(LivingEntity body, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            ((EntityRenderer<LivingEntity>) entityRenderDispatcher.<LivingEntity>getRenderer(body)).render(body, yaw, partial, pose, buffers, light);
        }

        /** The puppet does what the minion does. */
        private static void follow(Minion minion, LivingEntity body, int[] ticked) {
            body.setPos(minion.position());
            body.xo = minion.xo;
            body.yo = minion.yo;
            body.zo = minion.zo;
            body.yBodyRot = minion.yBodyRot;
            body.yBodyRotO = minion.yBodyRotO;
            body.yHeadRot = minion.yHeadRot;
            body.yHeadRotO = minion.yHeadRotO;
            body.setYRot(minion.getYRot());
            body.yRotO = minion.yRotO;
            body.setXRot(minion.getXRot());
            body.xRotO = minion.xRotO;
            body.attackAnim = minion.attackAnim;
            body.oAttackAnim = minion.oAttackAnim;
            body.swinging = minion.swinging;
            body.hurtTime = minion.hurtTime;
            body.deathTime = minion.deathTime;
            body.setOnGround(minion.onGround());
            body.setDeltaMovement(minion.getDeltaMovement());
            body.setInvisible(minion.isInvisible());
            if (body instanceof Mob mob) mob.setAggressive(minion.isAggressive());
            for (int behind = Mth.clamp(minion.tickCount - ticked[0], 0, 5); behind > 0; behind--) body.walkAnimation.update(minion.walkAnimation.speed(), 1);
            ticked[0] = minion.tickCount;
            body.tickCount = minion.tickCount;
        }

        @Override
        protected float getShadowRadius(Minion minion) {
            return Math.min(1.2F, minion.getBbWidth() * 0.7F);
        }

        @Override
        protected boolean shouldShowName(Minion minion) {
            return minion.hasCustomName() && super.shouldShowName(minion);
        }

        @Override
        public ResourceLocation getTextureLocation(Minion minion) {
            var body = doll(minion);
            return body == null ? net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS : entityRenderDispatcher.getRenderer(body).getTextureLocation(body);
        }
    }

    private static MultiBufferSource tinted(MultiBufferSource buffers, int colour) {
        return type -> new Tinted(buffers.getBuffer(type), (colour >> 16 & 255) / 255F, (colour >> 8 & 255) / 255F, (colour & 255) / 255F);
    }

    private record Tinted(VertexConsumer to, float red, float green, float blue) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor((int) (r * red), (int) (g * green), (int) (b * blue), a);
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

    // ---- what stands in the ground

    private static final class Ground extends EntityRenderer<Fixture> {
        private final ModelPart totem, trap;

        Ground(EntityRendererProvider.Context context) {
            super(context);
            totem = context.bakeLayer(TOTEM);
            trap = context.bakeLayer(TRAP);
        }

        @Override
        public ResourceLocation getTextureLocation(Fixture fixture) {
            return id("textures/entity/special/" + fixture.kind().id() + ".png");
        }

        @Override
        public boolean shouldRender(Fixture fixture, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
            return fixture.kind().family != FixtureKind.Family.CLOUD && frustum.isVisible(fixture.getBoundingBox().inflate(fixture.radius()));
        }

        @Override
        public void render(Fixture fixture, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            float age = fixture.tickCount + partial, grown = Math.min(1, age / 6);
            pose.pushPose();
            switch (fixture.kind().family) {
                case RUNE -> {
                    float half = fixture.radius() * grown;
                    // Several circles in the same place are not drawn at the same height.
                    pose.translate(0, 0.03F + fixture.getId() % 7 * 0.004F, 0);
                    pose.mulPose(Axis.YP.rotationDegrees(age * 0.6F));
                    var last = pose.last();
                    int colour = (int) (190 + 50 * Mth.sin(age * 0.12F)) << 24 | fixture.kind().colour;
                    var buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(getTextureLocation(fixture)));
                    for (int side = 0; side < 2; side++) {
                        for (int i = 0; i < 4; i++) {
                            int corner = side == 0 ? i : 3 - i;
                            float x = corner == 0 || corner == 3 ? -1 : 1, z = corner < 2 ? 1 : -1;
                            buffer.addVertex(last, x * half, 0, z * half).setColor(colour).setUv((x + 1) / 2, (z + 1) / 2).setOverlay(OverlayTexture.NO_OVERLAY)
                                    .setLight(LightTexture.FULL_BRIGHT).setNormal(last, 0, side == 0 ? 1 : -1, 0);
                        }
                    }
                }
                case TOTEM -> {
                    // It comes out of the ground.
                    pose.translate(0, (grown - 1) * 2, 0);
                    // Its faces look at who planted it.
                    pose.mulPose(Axis.YP.rotationDegrees(-fixture.getYRot()));
                    pose.scale(-1.35F, -1.35F, 1.35F);
                    pose.translate(0, -1.5F, 0);
                    totem.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(fixture))), light, OverlayTexture.NO_OVERLAY);
                }
                case TRAP -> {
                    pose.mulPose(Axis.YP.rotationDegrees(180 - fixture.getYRot()));
                    pose.scale(-1, -1, 1);
                    pose.translate(0, -1.5F, 0);
                    trap.getChild("teeth").visible = fixture.kind() == FixtureKind.TRAP_SPIKES;
                    trap.getChild("keg").visible = fixture.kind() == FixtureKind.TRAP_FIRE;
                    trap.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(fixture))), light, OverlayTexture.NO_OVERLAY);
                }
                default -> {}
            }
            pose.popPose();
            super.render(fixture, yaw, partial, pose, buffers, light);
        }
    }

    // ---- what flies

    /** Rocks as blocks that turn, the rest as items. */
    private static final class Flying extends ThrownItemRenderer<Missile> {
        Flying(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(Missile missile, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            float size = missile.kind().size;
            if (size <= 0) {
                super.render(missile, yaw, partial, pose, buffers, light);
                return;
            }
            float age = missile.tickCount + partial;
            pose.pushPose();
            pose.translate(0, missile.getBbHeight() / 2, 0);
            pose.mulPose(Axis.YP.rotationDegrees(age * 9 + missile.getId() * 40));
            pose.mulPose(Axis.XP.rotationDegrees(age * 13));
            pose.scale(size, size, size);
            pose.translate(-0.5F, -0.5F, -0.5F);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(missile.stone(), pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
}
