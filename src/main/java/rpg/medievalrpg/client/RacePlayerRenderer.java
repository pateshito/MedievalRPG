package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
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
        super(context, new RaceModel<>(context.bakeLayer(RaceModels.layer(key)), key), 0.5F);
        this.key = key;
        addLayer(new RaceArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager(),
                RacePlayerRenderer::hides));
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    /** The first-person arm, where the vanilla arm would be, so held items line up. */
    public void renderHand(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, boolean right) {
        var model = getModel();
        model.setLook(look(player), outfit(player));
        model.attackTime = 0;
        model.crouching = false;
        model.swimAmount = 0;
        model.setupAnim(player, 0, 0, 0, 0, 0);
        var arm = right ? model.rightArm : model.leftArm;
        arm.xScale = arm.zScale = 1; // the build does not change the arm seen in first person
        arm.x = right ? -6 : 6;
        arm.y = 2;
        arm.z = 0;
        arm.xRot = 0;
        arm.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(player))), light, OverlayTexture.NO_OVERLAY);
    }

    @Override
    public void render(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        getModel().setLook(look(player), outfit(player));
        getModel().wearing(shows(player, EquipmentSlot.HEAD), shows(player, EquipmentSlot.CHEST));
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
        float size = 0.9375F * Looks.height(look(player)); // The vanilla player renderer's size, then the chosen height.
        pose.scale(size, size, size);
    }

    @Override
    protected boolean shouldShowName(AbstractClientPlayer player) {
        return super.shouldShowName(player) && player != entityRenderDispatcher.camera.getEntity();
    }
}
