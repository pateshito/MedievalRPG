package rpg.medievalrpg.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rpg.medievalrpg.robot.SteamRobot;

/** Puts the camera in the eyes of the robot when its rider looks through them. */
@Mixin(Camera.class)
abstract class RobotCameraMixin {
    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "setup", at = @At("TAIL"))
    private void medievalrpg$robotEyes(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partial, CallbackInfo callback) {
        if (!detached && entity.getVehicle() instanceof SteamRobot robot && robot.seenThroughBy(entity)) setPosition(entity.getEyePosition(partial));
    }
}
