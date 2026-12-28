package rpg.medievalrpg.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import org.spongepowered.asm.mixin.Mixin;
import rpg.medievalrpg.arsenal.Armed;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.client.NpcClient;
import rpg.medievalrpg.client.model.FirstPersonArms;

/** In first person the fists, weapons and tools of a character are seen in the arms of their race, with blows of their own. */
@Mixin(ItemInHandRenderer.class)
abstract class FirstPersonArmsMixin {
    @WrapMethod(method = "renderArmWithItem")
    private void medievalrpg$arms(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                  float equip, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        boolean used = player.isUsingItem() && player.getUsedItemHand() == hand;
        // The staff wards off in the hands of the race; the rest of the uses are the game's.
        if (used && Armed.kind(stack) == Kind.QUARTERSTAFF && stack.getUseAnimation() == UseAnim.BLOCK) used = false;
        boolean ours = !player.isScoping() && !player.isAutoSpinAttack() && !used && FirstPersonArms.holds(stack)
                && (hand == InteractionHand.MAIN_HAND || !stack.isEmpty());
        if (ours && NpcClient.renderArms(player, partialTick, hand, stack, pose, buffers, light)) return;
        original.call(player, partialTick, pitch, hand, swing, stack, equip, pose, buffers, light);
    }
}
