package rpg.medievalrpg.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import rpg.medievalrpg.player.character.BodyShape;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Sample real baked models, including the state changes between different actors using one renderer. */
final class MotionChecks {
    private MotionChecks() {}

    private record Pose(float turn, float lean, float roll, float arm, float elbow, float support,
                        float stride, float front, float back, float spread, float height) {
        static Pose of(RaceModel<?> m) {
            return new Pose(m.body.yRot, m.body.xRot, m.body.zRot, m.rightArm.xRot, m.rightElbow.xRot,
                    m.leftElbow.xRot, m.rightLeg.xRot, m.rightKnee.xRot, m.leftKnee.xRot, m.rightLeg.zRot, m.body.y);
        }
    }

    static void check(RaceModel<LivingEntity> model, CharacterAppearance base, RaceArmorModel<LivingEntity> armour) {
        Set<Pose> stances = new HashSet<>();
        String key = model.key();
        int[] wardrobe = Looks.wardrobe(key);
        int raised = 0;
        for (int job = 0; job < wardrobe.length; job++) {
            if (job > 0 && wardrobe[job] == 0) continue; // Not one of this race's outfits.
            if (raised == 0 || RaceModelLayers.OUTFITS[job].equals("mage")) raised = job;
            model.setLook(base, job);
            Pose rest = sample(model, 0, 0, 13);
            if (!stances.add(rest)) throw new AssertionError(key + " duplicate class guard " + job);
            if (rest.equals(sample(model, 0, 0, 41))) throw new AssertionError(key + " no idle motion");
            Pose walk = sample(model, 1.5F, .62F, 14);
            if (walk.front <= walk.back) throw new AssertionError(key + " wrong returning knee");
            model.copyPropertiesTo(armour);
            if (model.rightKnee.xRot != armour.rightLeg.getChild("right_knee").xRot
                    || model.leftElbow.xRot != armour.leftArm.getChild("left_elbow").xRot
                    || armour.body.zRot != model.body.zRot || armour.leftArm.z != model.leftArm.z) {
                throw new AssertionError(key + " armour lag");
            }
            for (int size : new int[]{0, 2, 4}) {
                model.setLook(base.withHeight(4 - size).withBuild(size)
                        .withShape(new BodyShape(4 - size, size, size, 2)), job);
                if (size != 2 && walk.equals(sample(model, 1.5F, .62F, 14))) {
                    throw new AssertionError(key + " ignored build");
                }
                boolean returned = false;
                for (int i = 0; i < 32; i++) {
                    Pose pose = sample(model, i * .47F, 1, 22 + i);
                    returned |= pose.front < pose.back;
                    if (pose.front < 0 || pose.front > 1.46F || pose.elbow > 0 || pose.elbow < -1.47F
                            || !Float.isFinite(pose.height + pose.lean + pose.roll + pose.stride + pose.turn)) {
                        throw new AssertionError(key + " unbounded pose");
                    }
                }
                if (!returned) throw new AssertionError(key + " no alternating step");
            }
            model.setLook(base, job);
            if (!walk.equals(sample(model, 1.5F, .62F, 14))) throw new AssertionError(key + " pose drift");
        }
        // Raise a mage's palm, or an engineer's tool, on the actual dominant side. Both elbows release when aiming.
        model.setLook(base, raised);
        Pose right = sample(model, 0, 0, 14);
        reset(model);
        model.finishPose(0, 0, 14, false, false, HumanoidArm.LEFT);
        if (right.elbow >= right.support || model.leftElbow.xRot != right.elbow) {
            throw new AssertionError(key + " handedness");
        }
        reset(model);
        model.head.yRot = .59F;
        model.rightArm.xRot = -1.34F;
        model.finishPose(2, .87F, 13, false, true, HumanoidArm.RIGHT);
        if (model.head.yRot != .59F || model.rightArm.xRot != -1.34F
                || model.rightElbow.xRot != 0 || model.leftElbow.xRot != 0) {
            throw new AssertionError(key + " item use");
        }
        reset(model);
        model.crouching = true;
        model.body.xRot = .5F;
        model.finishPose(1, .35F, 19, false, false, HumanoidArm.RIGHT);
        if (model.body.xRot < .4F || model.leftKnee.xRot < .35F) throw new AssertionError(key + " crouching");
        reset(model);
        model.finishPose(2, 1, 13, true, false, HumanoidArm.RIGHT);
        if (model.rightKnee.xRot != 0 || model.rightElbow.xRot != 0 || model.body.xRot != 0) {
            throw new AssertionError(key + " swimming");
        }
        detailsAtRest(model);
        sample(model, 1, 1, 13);
        model.standStill();
        detailsAtRest(model);
        if (model.body.zRot != 0 || model.head.zRot != 0 || model.rightKnee.xRot != 0) {
            throw new AssertionError(key + " motion leaked into the character screen");
        }
    }

    private static void detailsAtRest(RaceModel<?> model) {
        for (ModelPart ear : model.ears()) {
            if (ear.zRot != ear.getInitialPose().zRot) throw new AssertionError("Stale ear angle");
        }
        if (model.body.hasChild("tail")) {
            var tail = model.body.getChild("tail");
            for (var joint : List.of(tail, tail.getChild("brush"))) {
                if (joint.xRot != joint.getInitialPose().xRot || joint.yRot != joint.getInitialPose().yRot) {
                    throw new AssertionError("Stale tail angle");
                }
            }
        }
    }

    private static Pose sample(RaceModel<?> m, float swing, float speed, float ticks) {
        reset(m);
        m.finishPose(swing, speed, ticks, false, false, HumanoidArm.RIGHT);
        return Pose.of(m);
    }

    private static void reset(RaceModel<?> m) {
        m.crouching = m.riding = false;
        m.attackTime = 0;
        for (var root : List.of(m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg)) root.resetPose();
    }
}
