package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.dragon.DragonStage;
import rpg.medievalrpg.mount.Mount;
import rpg.medievalrpg.mount.MountKind;
import rpg.medievalrpg.networking.MountPackets;

/** The mounts as they are seen, their two keys and the slot of what the one ridden can do. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class MountClient {
    /** It only counts while riding a mount, so it may share its key with what is of no use then. */
    private static final IKeyConflictContext RIDING = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return KeyConflictContext.IN_GAME.isActive() && ridden() != null;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return this == other;
        }
    };
    static final KeyMapping CALL = new KeyMapping("key.medievalrpg.mount", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, "key.categories.medievalrpg");
    static final KeyMapping GIFT = new KeyMapping("key.medievalrpg.mount_gift", RIDING, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.medievalrpg");

    private MountClient() {}

    @Nullable
    static Mount ridden() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof Mount mount ? mount : null;
    }

    static ResourceLocation icon(MountKind kind) {
        return id("textures/gui/mount/" + kind.id() + ".png");
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    static ModelLayerLocation layer(MountKind kind) {
        return new ModelLayerLocation(id("mount_" + kind.id()), "main");
    }

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(CALL);
        event.register(GIFT);
    }

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        MountPackets.setScreenHandler(MountScreen::receive);
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        for (var kind : MountKind.values()) event.registerEntityRenderer(kind.type(), context -> new Renderer(context, kind));
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (var kind : MountKind.values()) if (!kind.dragon()) event.registerLayerDefinition(layer(kind), () -> MountModel.layer(kind.id()));
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        boolean plays = game.player != null && game.screen == null && game.getConnection() != null && !game.player.isSpectator();
        while (CALL.consumeClick()) if (plays) {
            // With the key of running as well, or on the back of one, the whole stable.
            boolean all = Screen.hasShiftDown() || ridden() != null;
            PacketDistributor.sendToServer(new MountPackets.Act(all ? MountPackets.LIST : MountPackets.CALL_LAST, Util.NIL_UUID));
        }
        while (GIFT.consumeClick()) if (plays && ridden() != null) PacketDistributor.sendToServer(new MountPackets.Act(MountPackets.GIFT, Util.NIL_UUID));
    }

    @SubscribeEvent
    static void camera(CalculateDetachedCameraDistanceEvent event) {
        var mount = ridden();
        if (mount != null && mount.getBbHeight() > 1.7F) event.setDistance((4 + mount.getBbHeight() * 0.7F) / event.getEntityScalingFactor());
    }

    @SubscribeEvent
    static void hud(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, id("mount"), (graphics, delta) -> slot(graphics));
    }

    /** On the left of the hotbar: what it can do, how long it still rests and its level. */
    private static void slot(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        var mount = ridden();
        if (mount == null || game.options.hideGui || !mount.isTamed() || game.player.isSpectator()) return;
        int size = SkillClient.SLOT, x = graphics.guiWidth() / 2 - 91 - 8 - size, y = graphics.guiHeight() - size - 1;
        if (game.player.getMainArm() == HumanoidArm.RIGHT ? !game.player.getOffhandItem().isEmpty() : game.options.attackIndicator().get() == net.minecraft.client.AttackIndicatorStatus.HOTBAR) x -= 29;
        graphics.blitSprite(MedievalGui.SLOT, x, y, size, size);
        graphics.blit(icon(mount.kind()), x + 2, y + 2, 16, 16, 0, 0, 32, 32, 32, 32);
        long left = mount.ready() - game.level.getGameTime();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        if (left > 0 && left <= mount.rest()) graphics.fill(x + 1, y + size - 1 - (int) Math.ceil((size - 2) * left / (double) mount.rest()), x + size - 1, y + size - 1, 0xA0100A06);
        var label = GIFT.getTranslatedKeyMessage().getString();
        if (label.length() > 2) label = label.substring(0, 2);
        graphics.drawString(game.font, label, x + size - 1 - game.font.width(label), y + size - 8, MedievalGui.CREAM, true);
        var grade = Component.translatable("mount.medievalrpg.grade", mount.grade());
        graphics.drawString(game.font, grade, x + size / 2 - game.font.width(grade) / 2, y - 10, MedievalGui.GOLD, true);
        graphics.pose().popPose();
    }

    // ---- the body

    private static ResourceLocation texture(Mount mount, String which) {
        return mount.kind().dragon() ? DragonClient.texture(mount.kind().element(), mount.stage(), which) : id("textures/entity/mount/" + mount.kind().id() + "_" + which + ".png");
    }

    private static final class Renderer extends MobRenderer<Mount, MountModel> {
        private final MountKind kind;
        /** Of a dragon, its body in each stage. */
        private final MountModel[] stages = new MountModel[DragonStage.LAST + 1];

        Renderer(EntityRendererProvider.Context context, MountKind kind) {
            super(context, first(context, kind), kind.type().getWidth() * 0.5F);
            this.kind = kind;
            if (kind.dragon()) for (int stage = 0; stage < stages.length; stage++) stages[stage] = stage <= DragonStage.YOUNG ? model : dragon(context, kind, stage);
            addLayer(new Worn(this, kind));
        }

        private static MountModel first(EntityRendererProvider.Context context, MountKind kind) {
            return kind.dragon() ? dragon(context, kind, DragonStage.YOUNG) : new MountModel(kind, context.bakeLayer(layer(kind)));
        }

        private static MountModel dragon(EntityRendererProvider.Context context, MountKind kind, int stage) {
            return new MountModel(kind, DragonClient.body(kind.element(), stage), context.bakeLayer(DragonClient.layer(kind.element(), stage)));
        }

        @Override
        public void render(Mount mount, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            if (kind.dragon()) {
                model = stages[mount.stage()];
                shadowRadius = 2.2F * mount.size();
            }
            model.only(MountModel.Layer.BODY, mount.isSaddled());
            super.render(mount, yaw, partial, pose, buffers, light);
        }

        @Override
        protected void setupRotations(Mount mount, PoseStack pose, float bob, float yaw, float partial, float scale) {
            super.setupRotations(mount, pose, bob, yaw, partial, scale);
            float climbing = mount.climbing(partial);
            if (climbing > 0.01F) {
                pose.translate(0, 0.3F * climbing, 0);
                pose.mulPose(Axis.XP.rotationDegrees(50 * climbing));
            }
        }

        @Override
        protected void scale(Mount mount, PoseStack pose, float partial) {
            float size = kind.dragon() ? mount.size() : mount.getAgeScale();
            if (size != 1) pose.scale(size, size, size);
        }

        @Nullable
        @Override
        protected RenderType getRenderType(Mount mount, boolean visible, boolean through, boolean glows) {
            return visible && mount.ghost() ? RenderType.entityTranslucent(getTextureLocation(mount)) : super.getRenderType(mount, visible, through, glows);
        }

        /** What is for sale says so. */
        @Override
        protected boolean shouldShowName(Mount mount) {
            return mount.price() > 0 ? entityRenderDispatcher.distanceToSqr(mount) < 64 : super.shouldShowName(mount);
        }

        @Override
        protected void renderNameTag(Mount mount, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partial) {
            super.renderNameTag(mount, mount.price() > 0 ? Component.translatable("mount.medievalrpg.for_sale", name) : name, pose, buffers, light, partial);
        }

        @Override
        public ResourceLocation getTextureLocation(Mount mount) {
            return texture(mount, String.valueOf(mount.coat()));
        }
    }

    /** The saddle, the armour in the colour of its metal and what shines in the dark. */
    private static final class Worn extends RenderLayer<Mount, MountModel> {
        private final boolean glows;

        Worn(RenderLayerParent<Mount, MountModel> parent, MountKind kind) {
            super(parent);
            glows = kind == MountKind.SPIDER || kind == MountKind.SPECTRAL_STEED || kind == MountKind.HELLBEAST || kind == MountKind.STEAM_CAR || kind.dragon();
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Mount mount, float walk, float much, float partial, float age, float yaw, float pitch) {
            if (mount.isInvisible()) return;
            var model = getParentModel();
            var glow = texture(mount, "glow");
            if (glows) model.renderToBuffer(pose, buffers.getBuffer(mount.kind().dragon() ? RenderType.entityTranslucentEmissive(glow) : RenderType.eyes(glow)), 15728640, OverlayTexture.NO_OVERLAY, -1);
            if (mount.isSaddled()) draw(model, MountModel.Layer.SADDLE, pose, buffers, texture(mount, "saddle"), light, -1);
            var worn = mount.getBodyArmorItem();
            if (worn.getItem() instanceof AnimalArmorItem item) draw(model, MountModel.Layer.ARMOR, pose, buffers, texture(mount, "armor"), light, colour(worn, item));
            model.only(MountModel.Layer.BODY, mount.isSaddled());
        }

        private static void draw(MountModel model, MountModel.Layer layer, PoseStack pose, MultiBufferSource buffers, ResourceLocation texture, int light, int colour) {
            model.only(layer, true);
            var type = model.ghost ? RenderType.entityTranslucent(texture) : RenderType.entityCutoutNoCull(texture);
            model.renderToBuffer(pose, buffers.getBuffer(type), light, OverlayTexture.NO_OVERLAY, colour);
        }

        private static int colour(ItemStack worn, AnimalArmorItem item) {
            if (worn.has(DataComponents.DYED_COLOR) || item.getMaterial().is(ArmorMaterials.LEATHER)) return 0xFF000000 | DyedItemColor.getOrDefault(worn, 0xB07848);
            return item.getMaterial().is(ArmorMaterials.GOLD) ? 0xFFF6CE4E : item.getMaterial().is(ArmorMaterials.DIAMOND) ? 0xFF6CEAE4 : item.getMaterial().is(ArmorMaterials.NETHERITE) ? 0xFF5A5058 : 0xFFE0E0E4;
        }
    }
}
