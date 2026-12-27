package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.caravan.CaravanBeast;
import rpg.medievalrpg.caravan.CaravanCart;
import rpg.medievalrpg.caravan.CaravanThings;
import rpg.medievalrpg.caravan.Carter;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.mount.Mount;
import rpg.medievalrpg.mount.MountKind;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/** The caravans of the villages. tools/caravan_art.py paints the cart with these boxes. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class CaravanRenderers {
    private static final ModelLayerLocation CART = new ModelLayerLocation(id("caravan_cart"), "main");
    /** Pixels from the middle of a wheel to its rim, and from the ground to the axle. */
    private static final float WHEEL = 9;

    private CaravanRenderers() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CaravanThings.BEAST.get(), Beast::new);
        event.registerEntityRenderer(CaravanThings.CART.get(), Cart::new);
        event.registerEntityRenderer(CaravanThings.CARTER.get(), context -> new SeaFolkRenderers.Races<>(context) {
            @Override
            String key(Carter one) {
                return RaceModels.key(one.race(), one.female());
            }

            @Override
            SeaFolkRenderers.Outward dress(Carter one, String key) {
                var random = new Random(one.getUUID().getLeastSignificantBits());
                var look = RaceTextures.villager(one.getUUID(), key);
                look = SeaFolkRenderers.with(key, look, CharacterAppearance.ACCESSORY, one.guards() ? "headband" : random.nextBoolean() ? "scarf" : "none");
                look = look.withColour(CharacterAppearance.CLOTH, colour(one.race())).withColour(CharacterAppearance.CLOTH2, one.guards() ? 0x4A4038 : 0xD8C8A0);
                return SeaFolkRenderers.Outward.of(key, look, one.guards() ? "warrior" : "commoner");
            }
        });
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(CART, CaravanRenderers::cart);
    }

    /** The colour of each race, on the canvas and on the clothes of its people. */
    private static int colour(ResourceLocation race) {
        return switch (race.getPath()) {
            case "elf" -> 0x4F8A4A;
            case "dark_elf" -> 0x6A3C96;
            case "dwarf" -> 0xB8722C;
            case "orc" -> 0x8C2F24;
            case "goblin" -> 0x9AA032;
            case "giant" -> 0x5E7C94;
            case "gnome" -> 0xC45A34;
            case "beastfolk" -> 0xD09030;
            case "undead" -> 0x4A8C84;
            case "ratman" -> 0x7A6248;
            case "lizardman" -> 0x3E8468;
            case "demon" -> 0x8E1E1E;
            case "troll" -> 0x6C7044;
            default -> 0x2F5C9E;
        };
    }

    /** Its head to the north and its wheels on the ground at y 24, as every model. */
    private static LayerDefinition cart() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        var body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-10, 12, -16, 20, 2, 32)
                .texOffs(0, 34).addBox(-11, 7, -16, 1, 6, 32)
                .texOffs(0, 34).mirror().addBox(10, 7, -16, 1, 6, 32).mirror(false)
                .texOffs(128, 38).addBox(-10, 7, -17, 20, 6, 1)
                .texOffs(128, 46).addBox(-10, 9, 15.5F, 20, 4, 1)
                .texOffs(128, 30).addBox(-9, 5, -14, 18, 2, 5)
                .texOffs(128, 52).addBox(-12, 14, -1, 24, 2, 2)
                .texOffs(212, 10).addBox(-12, -2, -15, 1, 9, 1), PartPose.ZERO);
        // Along the flanks of the beast.
        for (int side : new int[]{-1, 1}) body.addOrReplaceChild("shaft" + side, CubeListBuilder.create().texOffs(128, 0).addBox(-1, -1, -28, 2, 2, 28), PartPose.offsetAndRotation(8 * side, 12, -16, -0.03F, 0, 0));
        body.addOrReplaceChild("lantern", CubeListBuilder.create().texOffs(212, 0).addBox(-1.5F, 0, -1.5F, 3, 4, 3), PartPose.offset(-11.5F, -2, -16.5F));
        var hood = body.addOrReplaceChild("hood", CubeListBuilder.create()
                .texOffs(66, 34).addBox(-12, -2, -8, 1, 9, 24)
                .texOffs(66, 34).mirror().addBox(11, -2, -8, 1, 9, 24).mirror(false)
                .texOffs(50, 72).addBox(-6, -9, -8, 12, 1, 24), PartPose.ZERO);
        hood.addOrReplaceChild("slope_right", CubeListBuilder.create().texOffs(0, 72).addBox(0, 0, -8, 1, 9, 24), PartPose.offsetAndRotation(-6, -9, 0, 0, 0, 0.71F));
        hood.addOrReplaceChild("slope_left", CubeListBuilder.create().texOffs(0, 72).mirror().addBox(-1, 0, -8, 1, 9, 24), PartPose.offsetAndRotation(6, -9, 0, 0, 0, -0.71F));
        body.addOrReplaceChild("load1", CubeListBuilder.create().texOffs(128, 60).addBox(-9.5F, 3, 5, 10, 9, 9).texOffs(128, 80).addBox(1, 5, 6, 8, 7, 7), PartPose.ZERO);
        body.addOrReplaceChild("load2", CubeListBuilder.create().texOffs(168, 60).addBox(-9, 2, -4, 8, 10, 8).texOffs(160, 80).addBox(-0.5F, 4, -4, 10, 8, 8), PartPose.ZERO);
        body.addOrReplaceChild("load3", CubeListBuilder.create().texOffs(200, 60).addBox(12, 1, -4, 3, 3, 16).texOffs(200, 84).addBox(-7, -2, 7, 6, 5, 5), PartPose.ZERO);
        body.addOrReplaceChild("load4", CubeListBuilder.create().texOffs(200, 84).addBox(-8, 5.5F, 16.5F, 6, 5, 5).texOffs(200, 84).addBox(1, 6, 16.5F, 6, 5, 5), PartPose.ZERO);
        for (int side : new int[]{-1, 1}) {
            var wheel = root.addOrReplaceChild("wheel" + side, CubeListBuilder.create().texOffs(232, 0).addBox(-2, -1.5F, -1.5F, 4, 3, 3), PartPose.offset(13 * side, 24 - WHEEL, 0));
            for (int k = 0; k < 8; k++) {
                wheel.addOrReplaceChild("rim" + k, CubeListBuilder.create().texOffs(188, 0).addBox(-1, -WHEEL, -3.5F, 2, 2, 7), PartPose.rotation(k * Mth.PI / 4, 0, 0));
                if (k < 4) wheel.addOrReplaceChild("spoke" + k, CubeListBuilder.create().texOffs(228, 0).addBox(-0.5F, -7, -0.5F, 1, 14, 1), PartPose.rotation(k * Mth.PI / 4 + Mth.PI / 8, 0, 0));
            }
        }
        return LayerDefinition.create(mesh, 256, 128);
    }

    private static final class Cart extends EntityRenderer<CaravanCart> {
        private static final ResourceLocation ALL = id("textures/entity/caravan/cart.png"), TRIM = id("textures/entity/caravan/trim.png");
        private final ModelPart root, body, hood, lantern;

        Cart(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 1.1F;
            root = context.bakeLayer(CART);
            body = root.getChild("body");
            hood = body.getChild("hood");
            lantern = body.getChild("lantern");
        }

        @Override
        public void render(CaravanCart cart, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            float size = cart.size();
            double gone = cart.rolled(partial);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, cart.yRotO, cart.getYRot())));
            pose.scale(-size, -size, size);
            pose.translate(0, -1.5F, 0);
            // It leans on its wheels.
            pose.translate(0, (24 - WHEEL) / 16, 0);
            pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partial, cart.xRotO, cart.getXRot())));
            pose.translate(0, -(24 - WHEEL) / 16, 0);
            body.zRot = (float) Math.sin(gone * 2.3) * 0.012F;
            body.y = (float) Math.abs(Math.sin(gone * 3.1)) * -0.35F;
            for (int side : new int[]{-1, 1}) root.getChild("wheel" + side).xRot = (float) (gone * 16 / (WHEEL * size) % Mth.TWO_PI);
            for (int k = 1; k <= CaravanCart.FULL; k++) body.getChild("load" + k).visible = cart.load() >= k;
            lantern.xRot = (float) Math.sin(gone * 2.3) * 0.12F;
            hood.visible = lantern.visible = true;
            root.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(ALL)), light, OverlayTexture.NO_OVERLAY);
            pose.pushPose();
            root.translateAndRotate(pose);
            body.translateAndRotate(pose);
            hood.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TRIM)), light, OverlayTexture.NO_OVERLAY, 0xFF000000 | colour(cart.race()));
            lantern.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(ALL)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            pose.popPose();
            super.render(cart, yaw, partial, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(CaravanCart cart) {
            return ALL;
        }
    }

    /** Draws the beast as the mount of its race: one that only this client has, moved like the beast. */
    private static final class Beast extends EntityRenderer<CaravanBeast> {
        private record Doll(MountKind kind, @Nullable Mount body, int[] ticked) {}

        private final Map<CaravanBeast, Doll> dolls = new WeakHashMap<>();

        Beast(EntityRendererProvider.Context context) {
            super(context);
        }

        private Doll doll(CaravanBeast beast) {
            var doll = dolls.get(beast);
            if (doll != null && doll.kind() == beast.kind()) return doll;
            var body = beast.kind().type().create(beast.level());
            if (body != null) body.pose(Math.floorMod(beast.getUUID().hashCode(), Mount.COATS), false, 0, true, ItemStack.EMPTY);
            doll = new Doll(beast.kind(), body, new int[]{beast.tickCount});
            dolls.put(beast, doll);
            return doll;
        }

        @Override
        public void render(CaravanBeast beast, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            var doll = doll(beast);
            var body = doll.body();
            if (body != null) {
                body.setPos(beast.position());
                body.xo = beast.xo;
                body.yo = beast.yo;
                body.zo = beast.zo;
                body.yBodyRot = beast.yBodyRot;
                body.yBodyRotO = beast.yBodyRotO;
                body.yHeadRot = beast.yHeadRot;
                body.yHeadRotO = beast.yHeadRotO;
                body.setYRot(beast.yBodyRot);
                body.yRotO = beast.yBodyRotO;
                body.setXRot(beast.getXRot());
                body.xRotO = beast.xRotO;
                body.setOnGround(true);
                body.tickCount = beast.tickCount;
                for (int behind = Mth.clamp(beast.tickCount - doll.ticked()[0], 0, 5); behind > 0; behind--) {
                    body.walkAnimation.update(beast.walkAnimation.speed(), 1);
                    body.mimic();
                }
                doll.ticked()[0] = beast.tickCount;
                entityRenderDispatcher.getRenderer(body).render(body, yaw, partial, pose, buffers, light);
            }
            super.render(beast, yaw, partial, pose, buffers, light);
        }

        @Override
        protected float getShadowRadius(CaravanBeast beast) {
            return beast.kind().type().getWidth() * 0.5F;
        }

        @Override
        public ResourceLocation getTextureLocation(CaravanBeast beast) {
            var body = doll(beast).body();
            return body == null ? net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS : entityRenderDispatcher.getRenderer(body).getTextureLocation(body);
        }
    }
}
