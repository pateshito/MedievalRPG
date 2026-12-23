package rpg.medievalrpg.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rpg.medievalrpg.robot.SteamRobot;

/**
 * Whoever looks through the eyes of their robot also aims, reaches and shoots from there, on both sides, so that the
 * crosshair tells the truth. See {@link SteamRobot#seenThroughBy}.
 */
@Mixin(Entity.class)
abstract class RobotEyesMixin {
    @Inject(method = "getEyePosition()Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$robotEyes(CallbackInfoReturnable<Vec3> callback) {
        var self = (Entity) (Object) this;
        if (self instanceof Player && self.getVehicle() instanceof SteamRobot robot && robot.seenThroughBy(self)) {
            callback.setReturnValue(SteamRobot.eyes(robot.position(), self.getYRot()));
        }
    }

    @Inject(method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void medievalrpg$robotEyes(float partial, CallbackInfoReturnable<Vec3> callback) {
        var self = (Entity) (Object) this;
        if (self instanceof Player && self.getVehicle() instanceof SteamRobot robot && robot.seenThroughBy(self)) {
            callback.setReturnValue(SteamRobot.eyes(robot.getPosition(partial), self.getViewYRot(partial)));
        }
    }

    /** The rider still suffocates, or not, where their own head is. */
    @WrapOperation(method = "isInWall", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getEyePosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 medievalrpg$ownHead(Entity self, Operation<Vec3> original) {
        return self.getVehicle() instanceof SteamRobot ? new Vec3(self.getX(), self.getEyeY(), self.getZ()) : original.call(self);
    }
}
