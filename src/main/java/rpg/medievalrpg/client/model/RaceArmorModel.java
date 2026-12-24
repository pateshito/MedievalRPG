package rpg.medievalrpg.client.model;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Keep the game's head, chest and 64×32 armour layout. Split the four 12-texel limb strips
 * once when baking the renderer, using the actual elbows and knees of the race. */
public final class RaceArmorModel<T extends LivingEntity> extends HumanoidModel<T> {
    private final ModelPart rightElbow, leftElbow, rightKnee, leftKnee;

    public RaceArmorModel(ModelPart vanilla, RaceModel<T> model, boolean inner) {
        super(bake(vanilla, model, inner));
        rightElbow = rightArm.getChild("right_elbow");
        leftElbow = leftArm.getChild("left_elbow");
        rightKnee = rightLeg.getChild("right_knee");
        leftKnee = leftLeg.getChild("left_knee");
    }

    private static ModelPart bake(ModelPart vanilla, RaceModel<?> model, boolean inner) {
        float padding = inner ? .5F : 1F;
        float[] sizes = RaceModelLayers.BONE_SIZES.get(model.key());
        return new ModelPart(List.of(), Map.of(
                "head", vanilla.getChild("head"), "hat", vanilla.getChild("hat"), "body", vanilla.getChild("body"),
                "right_arm", limb(model.rightArm, sizes, true, false, padding, true),
                "left_arm", limb(model.leftArm, sizes, true, true, padding, true),
                "right_leg", limb(model.rightLeg, sizes, false, false, padding - .1F, inner),
                "left_leg", limb(model.leftLeg, sizes, false, true, padding - .1F, inner)));
    }

    /** {@code capped} closes the upper section at the joint. Boots leave it open: nothing of them reaches the thigh, and
     * the cap, which has the texture of the sole, would show around their rim. */
    private static ModelPart limb(ModelPart source, float[] sizes, boolean arm, boolean left, float padding, boolean capped) {
        String name = (left ? "left" : "right") + (arm ? "_elbow" : "_knee");
        var pivot = source.getChild(name).getInitialPose();
        int index = arm ? 6 : 9;
        float width = sizes[index], length = sizes[index + 1], depth = sizes[index + 2];
        float top = arm ? -2 : 0;
        float cx = arm ? (left ? 1 : -1) * (width / 2 - 1) : 0;
        int u = arm ? 40 : 0;
        // Deform the box around its centre to preserve UV dimensions. Slightly recess
        // the lower section at the overlap to prevent flickering on a straight limb.
        float dx = width / 2 - 2 + padding * width / 4;
        float dz = depth / 2 - 2 + padding * depth / 4;
        float first = pivot.y - top, last = length - first;
        var upper = new ModelPart.Cube(u, 16, cx - 2, top + first / 2 - 3, -2, 4, 6, 4,
                dx, (first - 6) / 2 + padding, dz, left, 64, 32,
                capped ? EnumSet.allOf(Direction.class) : EnumSet.complementOf(EnumSet.of(Direction.UP)));
        float y = last / 2 - 3;
        float dy = (last - 6) / 2 + padding;
        // UP is the distal face in model space (+Y). Boots and gauntlets keep their
        // original sole/palm UVs, even though the sides now start six rows further down.
        var lower = new ModelPart.Cube(u, 22, cx - 2, y, -2 - pivot.z, 4, 6, 4,
                dx - .08F, dy, dz - .08F, left, 64, 32, EnumSet.complementOf(EnumSet.of(Direction.UP)));
        var end = new ModelPart.Cube(u, 16, cx - 2, y, -2 - pivot.z, 4, 6, 4,
                dx - .08F, dy, dz - .08F, left, 64, 32, Set.of(Direction.UP));
        var joint = new ModelPart(List.of(lower, end), Map.of());
        joint.setInitialPose(pivot);
        joint.resetPose();
        var limb = new ModelPart(List.of(upper), Map.of(name, joint));
        limb.setInitialPose(source.getInitialPose());
        limb.resetPose();
        return limb;
    }

    void copyBends(ModelPart rightArmJoint, ModelPart leftArmJoint, ModelPart rightLegJoint, ModelPart leftLegJoint) {
        rightElbow.setRotation(rightArmJoint.xRot, rightArmJoint.yRot, 0);
        leftElbow.setRotation(leftArmJoint.xRot, leftArmJoint.yRot, 0);
        rightKnee.xRot = rightLegJoint.xRot;
        leftKnee.xRot = leftLegJoint.xRot;
    }
}
