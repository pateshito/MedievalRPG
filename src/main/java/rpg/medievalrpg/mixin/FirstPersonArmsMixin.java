package rpg.medievalrpg.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rpg.medievalrpg.arsenal.Armed;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.client.NpcClient;
import rpg.medievalrpg.client.model.FirstPersonCut;

/** In first person the bare hands of a character are those of their race, and strike in turns. Weapons are held as the game has them, and strike in ways of their own. */
@Mixin(ItemInHandRenderer.class)
abstract class FirstPersonArmsMixin {
    @WrapMethod(method = "renderArmWithItem")
    private void medievalrpg$arms(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                  float equip, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        String key = player.isScoping() || player.isAutoSpinAttack() ? null : NpcClient.motionKey(player);
        boolean used = player.isUsingItem() && player.getUsedItemHand() == hand, main = hand == InteractionHand.MAIN_HAND;
        if (key != null && main && stack.isEmpty()) {
            NpcClient.renderFists(player, key, partialTick, pose, buffers, light);
            return;
        }
        boolean left = main == (player.getMainArm() == HumanoidArm.LEFT);
        pose.pushPose();
        var whole = new PoseStack();
        whole.last().pose().set(pose.last().pose());
        whole.last().normal().set(pose.last().normal());
        if (used && Armed.kind(stack) == Kind.QUARTERSTAFF && stack.getUseAnimation() == UseAnim.BLOCK) {
            FirstPersonCut.guard(pose, (player.getTicksUsingItem() + partialTick) / 4, left);
        } else if (key != null && !used && FirstPersonCut.cuts(stack) && FirstPersonCut.apply(pose, player, key, partialTick, stack, !main, left)) {
            swing = 0;
            NpcClient.renderGrip(player, key, !main, whole, buffers, light);
        }
        original.call(player, partialTick, pitch, hand, swing, stack, equip, pose, buffers, light);
        pose.popPose();
    }

    /** The game sinks the weapon after each blow until it is ready again, which would cut the blow short. */
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getAttackStrengthScale(F)F"))
    private float medievalrpg$keepUp(LocalPlayer player, float ahead, Operation<Float> original) {
        return NpcClient.motionKey(player) != null && FirstPersonCut.cuts(player.getMainHandItem()) ? 1 : original.call(player, ahead);
    }
}
