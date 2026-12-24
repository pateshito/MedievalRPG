package rpg.medievalrpg.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.item.Unusable;
import rpg.medievalrpg.registry.ModComponents;
import rpg.medievalrpg.rune.RuneSmith;

import java.util.function.Consumer;

/** What wears out does not break: it stays, unusable, until it is repaired. See {@link Unusable}. */
@Mixin(ItemStack.class)
abstract class ItemStackWearMixin {
    private static final String WEAR = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V";

    private ItemStack medievalrpg$self() {
        return (ItemStack) (Object) this;
    }

    @Inject(method = WEAR, at = @At("HEAD"), cancellable = true)
    private void medievalrpg$worn(int amount, ServerLevel level, LivingEntity holder, Consumer<Item> onBreak, CallbackInfo callback) {
        if (Unusable.is(medievalrpg$self())) callback.cancel();
    }

    @ModifyVariable(method = WEAR, at = @At("HEAD"), argsOnly = true)
    private int medievalrpg$tempered(int amount, @Local(argsOnly = true) ServerLevel level) {
        return RuneSmith.wear(medievalrpg$self(), amount, level.getRandom());
    }

    @WrapOperation(method = WEAR, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
    private void medievalrpg$keep(ItemStack stack, int amount, Operation<Void> original, @Local(argsOnly = true) LivingEntity holder) {
        if (stack.getCount() == 1) Unusable.mark(stack, holder);
        else original.call(stack, amount);
    }

    @Inject(method = WEAR, at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V", shift = At.Shift.AFTER))
    private void medievalrpg$drop(int amount, ServerLevel level, LivingEntity holder, Consumer<Item> onBreak, CallbackInfo callback) {
        if (holder != null && holder.isUsingItem() && holder.getUseItem() == medievalrpg$self()) holder.stopUsingItem();
    }

    @Inject(method = "setDamageValue", at = @At("HEAD"))
    private void medievalrpg$repaired(int damage, CallbackInfo callback) {
        var self = medievalrpg$self();
        if (self.has(ModComponents.UNUSABLE.get()) && damage < self.getMaxDamage()) self.remove(ModComponents.UNUSABLE.get());
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$use(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResultHolder<ItemStack>> callback) {
        if (!Unusable.is(medievalrpg$self())) return;
        if (level.isClientSide) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("item.medievalrpg.unusable.hint").withStyle(net.minecraft.ChatFormatting.RED), true);
        }
        callback.setReturnValue(InteractionResultHolder.pass(medievalrpg$self()));
    }

    @Inject(method = {"useOn", "onItemUseFirst"}, at = @At("HEAD"), cancellable = true)
    private void medievalrpg$useOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> callback) {
        if (Unusable.is(medievalrpg$self())) callback.setReturnValue(InteractionResult.PASS);
    }

    @Inject(method = "interactLivingEntity", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$interact(Player player, LivingEntity target, InteractionHand hand, CallbackInfoReturnable<InteractionResult> callback) {
        if (Unusable.is(medievalrpg$self())) callback.setReturnValue(InteractionResult.PASS);
    }

    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$speed(BlockState state, CallbackInfoReturnable<Float> callback) {
        if (Unusable.is(medievalrpg$self())) callback.setReturnValue(1F);
    }

    @Inject(method = "isCorrectToolForDrops", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$harvest(BlockState state, CallbackInfoReturnable<Boolean> callback) {
        if (Unusable.is(medievalrpg$self())) callback.setReturnValue(false);
    }

    @Inject(method = "hurtEnemy", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$hit(LivingEntity target, Player player, CallbackInfoReturnable<Boolean> callback) {
        if (Unusable.is(medievalrpg$self())) callback.setReturnValue(false);
    }

    @Inject(method = "mineBlock", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$mine(Level level, BlockState state, BlockPos pos, Player player, CallbackInfo callback) {
        if (Unusable.is(medievalrpg$self())) callback.cancel();
    }

    /** Blocking, sweeping, shearing, stripping, casting: the interface of NeoForge asks the item; here, first the state. */
    public boolean canPerformAction(ItemAbility ability) {
        var self = medievalrpg$self();
        return !Unusable.is(self) && self.getItem().canPerformAction(self, ability);
    }
}
