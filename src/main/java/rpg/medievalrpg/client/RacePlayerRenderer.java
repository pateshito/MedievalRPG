package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import rpg.medievalrpg.client.model.RaceArmorModel;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.Looks;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.player.character.CharacterAppearance;

/** Draws a player who has a character with the low-poly model of their race. */
public final class RacePlayerRenderer extends LivingEntityRenderer<AbstractClientPlayer, RaceModel<AbstractClientPlayer>> {
    private final String key;

    public RacePlayerRenderer(EntityRendererProvider.Context context, String key) {
        super(context, new RaceModel<AbstractClientPlayer>(context.bakeLayer(RaceModels.layer(key)), key).forWorld(), 0.5F);
        this.key = key;
        addLayer(new RaceArmorLayer<>(this, new RaceArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR), getModel(), true),
                new RaceArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR), getModel(), false), context.getModelManager(),
                RacePlayerRenderer::hides));
        addLayer(new ArmorDetailLayer<>(this, context.bakeLayer(ArmorDetailLayer.LAYER), RacePlayerRenderer::hides));
        addLayer(new GadgetLayer<>(this, context.bakeLayer(GadgetLayer.LAYER), RacePlayerRenderer::hides));
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    /** The first-person arm, where the vanilla arm would be, so held items line up. */
    public void renderHand(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, boolean right) {
        var model = getModel();
        model.setLook(look(player), outfit(player));
        model.standStill();
        var arm = model.firstPersonArm(right);
        arm.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(player))), light, OverlayTexture.NO_OVERLAY);
    }

    @Override
    public void render(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        getModel().setLook(look(player), outfit(player));
        getModel().wearing(shows(player, EquipmentSlot.HEAD), shows(player, EquipmentSlot.CHEST), shows(player, EquipmentSlot.LEGS));
        super.render(player, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(AbstractClientPlayer player) {
        return RaceTextures.texture(key, look(player));
    }

    /** The look the player chose when creating the character. */
    private static CharacterAppearance look(AbstractClientPlayer player) {
        return RaceLooks.look(player.getId()).map(RaceLooks.PlayerLook::appearance).orElse(CharacterAppearance.DEFAULT);
    }

    /** Whether the player chose not to show the armour of {@code slot}. */
    private static boolean hides(AbstractClientPlayer player, EquipmentSlot slot) {
        return RaceLooks.look(player.getId()).map(look -> look.hides(slot)).orElse(false);
    }

    private static boolean shows(AbstractClientPlayer player, EquipmentSlot slot) {
        return !player.getItemBySlot(slot).isEmpty() && !hides(player, slot);
    }

    /** The clothes of the player's class. */
    private static int outfit(AbstractClientPlayer player) {
        return Looks.outfit(RaceLooks.look(player.getId()).map(RaceLooks.PlayerLook::archetype).orElse(null));
    }

    @Override
    protected void scale(AbstractClientPlayer player, PoseStack pose, float partialTick) {
        float size = 0.9375F * Looks.height(key, look(player)); // The vanilla player renderer's size, then the chosen height.
        pose.scale(size, size, size);
    }

    /** Lays the player down to swim and to glide, as the vanilla player renderer does. */
    @Override
    protected void setupRotations(AbstractClientPlayer player, PoseStack pose, float age, float yaw, float partialTick, float scale) {
        super.setupRotations(player, pose, age, yaw, partialTick, scale);
        float swim = player.getSwimAmount(partialTick), look = player.getViewXRot(partialTick);
        if (player.isFallFlying()) {
            float flown = player.getFallFlyingTicks() + partialTick;
            if (!player.isAutoSpinAttack()) {
                pose.mulPose(Axis.XP.rotationDegrees(Mth.clamp(flown * flown / 100, 0, 1) * (-90 - look)));
            }
            var view = player.getViewVector(partialTick);
            var going = player.getDeltaMovementLerped(partialTick);
            double fast = going.horizontalDistanceSqr(), wide = view.horizontalDistanceSqr();
            if (fast > 0 && wide > 0) {
                double cos = (going.x * view.x + going.z * view.z) / Math.sqrt(fast * wide);
                double side = going.x * view.z - going.z * view.x;
                pose.mulPose(Axis.YP.rotation((float) (Math.signum(side) * Math.acos(Mth.clamp(cos, -1, 1)))));
            }
        } else if (swim > 0) {
            boolean water = player.isInWater() || player.isInFluidType((fluid, height) -> player.canSwimInFluidType(fluid));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(swim, 0, water ? -90 - player.getXRot() : -90)));
            if (player.isVisuallySwimming()) pose.translate(0, -1, .3F);
        }
    }

    @Override
    protected boolean shouldShowName(AbstractClientPlayer player) {
        return super.shouldShowName(player) && player != entityRenderDispatcher.camera.getEntity();
    }
}
