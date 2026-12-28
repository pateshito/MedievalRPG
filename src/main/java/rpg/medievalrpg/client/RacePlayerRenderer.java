package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.client.model.ArmorLooks;
import rpg.medievalrpg.client.model.FirstPersonArms;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.Looks;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.wardrobe.Wardrobe;

/** Draws a player who has a character with the low-poly model of their race, their class clothes and the armour looks they chose. */
public final class RacePlayerRenderer extends LivingEntityRenderer<AbstractClientPlayer, RaceModel<AbstractClientPlayer>> {
    private final String key;

    public RacePlayerRenderer(EntityRendererProvider.Context context, String key) {
        super(context, new RaceModel<AbstractClientPlayer>(context.bakeLayer(RaceModels.layer(key)), key).forWorld(), 0.5F);
        this.key = key;
        addLayer(new ArmorLookLayer(this));
        addLayer(new GadgetLayer<>(this, context.bakeLayer(GadgetLayer.LAYER), RacePlayerRenderer::hides, RacePlayerRenderer::bare));
        addLayer(new Held(this, context.getItemInHandRenderer()));
        addLayer(new HatLayer<>(this, context.getItemInHandRenderer(), player -> hides(player, EquipmentSlot.HEAD) || TrinketLayer.hatted(player)));
        addLayer(new TrinketLayer<>(this, false, RacePlayerRenderer::bare));
    }

    /**
     * What the hands hold, as the game draws it. The library of Better Combat turns it there for its own figure; this one turns it
     * only as far as the arms are making its movement.
     */
    private static final class Held extends ItemInHandLayer<AbstractClientPlayer, RaceModel<AbstractClientPlayer>> {
        private final net.minecraft.client.renderer.ItemInHandRenderer items;

        Held(RacePlayerRenderer renderer, net.minecraft.client.renderer.ItemInHandRenderer items) {
            super(renderer, items);
            this.items = items;
        }

        @Override
        protected void renderArmWithItem(net.minecraft.world.entity.LivingEntity player, ItemStack stack, ItemDisplayContext shown, net.minecraft.world.entity.HumanoidArm arm, PoseStack pose,
                                         MultiBufferSource buffers, int light) {
            if (stack.isEmpty()) return;
            boolean left = arm == net.minecraft.world.entity.HumanoidArm.LEFT;
            pose.pushPose();
            getParentModel().translateToHand(arm, pose);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate((left ? -1 : 1) / 16F, .125F, -.625F);
            getParentModel().turnHeld(arm, pose);
            items.renderItem(player, stack, shown, left, pose, buffers, light);
            pose.popPose();
        }
    }

    /** The arm the game draws before the eyes: only for what asks for it by itself, as with a map. The pose is that of the shoulders. */
    public void renderHand(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, boolean right) {
        var model = getModel();
        model.setLook(look(player), outfit(player));
        model.standStill();
        var arm = model.arm(right);
        arm.xScale = arm.zScale = 1;
        arm.setPos(right ? -6 : 6, 2, 0);
        arm.setRotation(0, 0, 0);
        arm.getChild(right ? "right_elbow" : "left_elbow").setRotation(0, 0, 0);
        arm(pose, buffers, light, player, right);
    }

    /** The hand and what it holds, as {@link FirstPersonArms} has them. */
    void renderArms(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, FirstPersonArms.Seen seen, ItemStack stack, boolean left) {
        var model = getModel();
        if (!player.isInvisible()) {
            model.setLook(look(player), outfit(player));
            model.standStill();
            pose.pushPose();
            FirstPersonArms.enter(pose, model);
            FirstPersonArms.bend(model, seen, false);
            arm(pose, buffers, light, player, !left);
            if (seen.helped) {
                FirstPersonArms.bend(model, seen, true);
                arm(pose, buffers, light, player, left);
            }
            if (FirstPersonArms.kick(model, seen)) {
                model.leg(!left).render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(player))), light, OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
        }
        if (stack.isEmpty()) return;
        pose.pushPose();
        pose.translate(seen.fist.x, seen.fist.y, seen.fist.z);
        pose.mulPose(seen.held);
        // As big as the game shows it before the eyes, but in the hand.
        var minecraft = Minecraft.getInstance();
        var shown = minecraft.getItemRenderer().getModel(stack, player.level(), player, player.getId()).getTransforms();
        float close = shown.firstPersonRightHand.scale.x() / Math.max(.01F, shown.thirdPersonRightHand.scale.x());
        close = Mth.clamp(close, .45F, 1);
        pose.scale(close, close, close);
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        minecraft.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, stack,
                left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, pose, buffers, light);
        pose.popPose();
    }

    private void arm(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, boolean right) {
        getModel().arm(right).render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(player))), light, OverlayTexture.NO_OVERLAY);
        TrinketLayer.hand(pose, buffers, light, player, getModel(), false, right);
    }

    @Override
    public void render(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        getModel().setLook(look(player), outfit(player));
        getModel().moveLikeGame(RaceLooks.look(player.getId()).filter(RaceLooks.PlayerLook::gameMotion).isPresent());
        boolean hatted = TrinketLayer.hatted(player);
        if (hatted) getModel().wearingHat();
        for (var slot : Wardrobe.SLOTS) {
            var worn = hatted && slot == EquipmentSlot.HEAD ? null : ArmorLooks.shown(player.getId(), slot);
            if (worn != null) getModel().wearingLook(slot, worn.keeps(), worn.closed());
        }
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
    static boolean hides(AbstractClientPlayer player, EquipmentSlot slot) {
        return RaceLooks.look(player.getId()).map(look -> look.hides(slot)).orElse(false);
    }

    /** The slots where the player shows nothing over the clothes. */
    private static int bare(AbstractClientPlayer player) {
        int bare = 0;
        for (var slot : Wardrobe.SLOTS) if (ArmorLooks.shown(player.getId(), slot) == null) bare |= 1 << slot.getIndex();
        return bare;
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
