package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Closes the other hand on the shaft of a weapon for both, wherever the strong one has taken it. */
final class Helper {
    /** Further than this from the shaft, in pixels, the hand is about something else. */
    private static final float NEAR = 6, FAR = 13;

    private final Reach reach = new Reach();
    private final Vector3f start = new Vector3f(), end = new Vector3f(), palm = new Vector3f(), pole = new Vector3f(), shoulder = new Vector3f();
    private final Quaternionf turn = new Quaternionf(), fold = new Quaternionf();

    void help(RaceModel<?> model, Actor a, MotionState s) {
        float other = Grip.other(a.mainKind);
        if (other == 0 || a.off != Actor.Hold.NONE || a.use != Actor.Use.NONE || a.sleeping || a.gliding || a.spinning || a.swim > 0) return;
        float w = Math.max(s.lending(), Math.max(1 - 1.4F * s.run * s.move, s.strike != null && s.strike.both ? s.weight() : 0));
        w *= 1 - Math.max(s.climb, a.riding ? 1 : 0);
        if (w <= 0) return;
        boolean right = a.leftHanded;
        shaft(model, !right);
        var arm = model.arm(right);
        var elbow = right ? model.rightElbow : model.leftElbow;
        turn.rotationZYX(arm.zRot, arm.yRot, arm.xRot);
        fold.rotationZYX(elbow.zRot, elbow.yRot, elbow.xRot);
        var joint = new Vector3f(elbow.x, elbow.y, elbow.z);
        var fist = model.palm(right);
        shoulder.set(arm.x, arm.y, arm.z);
        palm.set(fist).sub(joint).rotate(fold).add(joint).rotate(turn).add(shoulder);
        // The place of the shaft it is nearest to, among those where a hand goes.
        float along = Mth.clamp(new Vector3f(palm).sub(start).dot(end), other - (other < 0 ? 1.4F : 4.5F), other + (other < 0 ? 1 : 4));
        start.fma(along, end);
        float size = model.sizes()[4] / 12;
        w *= Mth.clamp((FAR * size - palm.distance(start)) / ((FAR - NEAR) * size), 0, 1);
        if (w <= 0) return;
        w = w * w * (3 - 2 * w);
        var body = model.body;
        pole.set(right ? -.75F : .75F, .45F, .55F).rotate(new Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot));
        reach.solve(shoulder, start, pole, joint, fist, true, .04F);
        shoulder.lerp(reach.shoulder, w);
        turn.slerp(reach.turn, w);
        fold.slerp(new Quaternionf().rotationX(reach.bend), w);
        var angles = Reach.angles(turn, new Vector3f());
        arm.setPos(shoulder.x, shoulder.y, shoulder.z);
        arm.setRotation(angles.x, angles.y, angles.z);
        Reach.angles(fold, angles);
        elbow.setRotation(angles.x, angles.y, angles.z);
        (right ? model.rightHand : model.leftHand).xRot *= 1 - w;
    }

    /** Leaves in {@link #start} where the strong hand holds the weapon and in {@link #end} the way to its head, in model pixels. */
    private void shaft(RaceModel<?> model, boolean right) {
        var side = right ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
        float in = right ? 1 / 16F : -1 / 16F;
        var pose = new PoseStack();
        model.translateToHand(side, pose);
        // As the game puts things in the hand, and back once they have been turned.
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate(in, .125F, -.625F);
        model.turnHeld(side, pose);
        pose.translate(-in, -.125F, .625F);
        pose.mulPose(Axis.YP.rotationDegrees(-180));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        var matrix = pose.last().pose();
        matrix.transformPosition(start.set(-in, .625F, 0));
        matrix.transformPosition(end.set(-in, .625F + Grip.SLOPE, -.985F));
        end.sub(start).normalize();
        start.mul(16);
    }
}
