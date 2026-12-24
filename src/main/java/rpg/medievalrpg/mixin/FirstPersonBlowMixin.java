package rpg.medievalrpg.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import rpg.medievalrpg.client.NpcClient;
import rpg.medievalrpg.client.model.FirstPersonBlow;

/** In first person the hand gives the same blows as the race's model, instead of the game's only swing. */
@Mixin(ItemInHandRenderer.class)
abstract class FirstPersonBlowMixin {
    @Shadow
    private void renderPlayerArm(PoseStack pose, MultiBufferSource buffers, int light, float equip, float swing, HumanoidArm arm) {}

    @WrapMethod(method = "renderArmWithItem")
    private void medievalrpg$blow(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                  float equip, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        String key = NpcClient.motionKey(player);
        var blow = key == null || player.isScoping() || player.isUsingItem() || player.isAutoSpinAttack() || stack.getItem() instanceof MapItem
                ? null : FirstPersonBlow.of(player, key, partialTick);
        if (key != null) equip *= FirstPersonBlow.lowering(player, partialTick);
        if (blow == null) {
            original.call(player, partialTick, pitch, hand, key == null || stack.getItem() instanceof MapItem ? swing : 0F, stack, equip, pose, buffers, light);
            return;
        }
        boolean striking = blow.offHand == (hand == InteractionHand.OFF_HAND);
        var arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        pose.pushPose();
        if (striking) blow.apply(pose, arm == HumanoidArm.LEFT, false, stack.isEmpty());
        original.call(player, partialTick, pitch, hand, 0F, stack, striking ? equip * (1 - blow.weight) : equip, pose, buffers, light);
        pose.popPose();
        if (striking && blow.otherFist && hand == InteractionHand.MAIN_HAND && player.getOffhandItem().isEmpty() && !player.isInvisible()) {
            pose.pushPose();
            blow.apply(pose, arm != HumanoidArm.LEFT, true, true);
            renderPlayerArm(pose, buffers, light, 1 - Math.min(1, blow.weight * 1.6F), 0, arm.getOpposite());
            pose.popPose();
        }
    }
}
