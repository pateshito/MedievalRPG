package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;
import rpg.medievalrpg.player.character.CharacterAppearance;

/** Exercises the same pose helpers as the renderer without booting a level. */
public final class LimbChecks {
    private LimbChecks() {}

    public static void check() {
        LentChecks.angles();
        for (String key : RaceModelLayers.PIVOTS.keySet()) {
            var root = RaceModelLayers.create(key).bakeRoot();
            var model = new RaceModel<LivingEntity>(root, key);
            var inner = armour(model, true);
            var outer = armour(model, false);
            var look = CharacterAppearance.DEFAULT.withFemale(key.endsWith("_female"));
            MotionChecks.check(model, look, outer);
            LentChecks.check(model);
            ArmorLookChecks.check(model);
            BakedPartsChecks.check(model);
            BakedPartsChecks.checkFarSides(model.withSolid((u0, v0, u1, v1) -> true));
            var right = model.rightArm.getChild("right_elbow");
            var left = model.leftArm.getChild("left_elbow");
            var knee = model.rightLeg.getChild("right_knee");
            var other = model.leftLeg.getChild("left_knee");
            int[] wardrobe = Looks.wardrobe(key);
            for (int job = 0; job < wardrobe.length; job++) {
                model.setLook(look.withBuild(job % 5), job);
                model.standStill();
                for (int i = 0; i < RaceModelLayers.NAMES.get(key)[Looks.OUTFIT].length; i++) {
                    String prefix = "o" + i + "_";
                    if (right.getChild(prefix + "forearm_right").visible != (wardrobe[job] == i)
                            || left.getChild(prefix + "forearm_left").visible != (wardrobe[job] == i)
                            || knee.getChild(prefix + "shin_right").visible != (wardrobe[job] == i)
                            || other.getChild(prefix + "shin_left").visible != (wardrobe[job] == i)) {
                        throw new AssertionError(key + " stale clothing " + job);
                    }
                }
                float rest = right.xRot;
                grip(model, HumanoidArm.RIGHT, right);
                grip(model, HumanoidArm.LEFT, left);
                model.wearing(true, true, true);
                for (var target : java.util.List.of(inner, outer)) {
                    model.copyPropertiesTo(target);
                    aligned(right, target.rightArm.getChild("right_elbow"));
                    aligned(left, target.leftArm.getChild("left_elbow"));
                    aligned(knee, target.rightLeg.getChild("right_knee"));
                    aligned(other, target.leftLeg.getChild("left_knee"));
                }
                covered(key + " right foot of outfit " + job, model.rightLeg, outer.rightLeg);
                covered(key + " left foot of outfit " + job, model.leftLeg, outer.leftLeg);
                var rider = new Actor();
                rider.riding = true;
                model.pose(rider, new MotionState());
                if (knee.xRot < 1 || knee.xRot != other.xRot) throw new AssertionError(key + " seated pose");
                model.standStill();
                if (right.xRot != rest || left.xRot != rest || knee.xRot != 0 || other.xRot != 0) {
                    throw new AssertionError(key + " stale joints");
                }
                model.standStill();
                // Seen from inside, the fist has to be at the origin, and the other arm is left alone.
                model.straightArm(true, new org.joml.Quaternionf().rotationX(-1.2F).rotateY(.4F));
                var end = model.palm(true).rotate(new org.joml.Quaternionf().rotationZYX(model.rightArm.zRot, model.rightArm.yRot, model.rightArm.xRot))
                        .add(model.rightArm.x, model.rightArm.y, model.rightArm.z);
                if (end.length() > .05F || right.xRot != 0 || left.xRot != rest) throw new AssertionError(key + " first-person arm " + end);
            }
        }
    }

    private static RaceArmorModel<LivingEntity> armour(RaceModel<LivingEntity> model, boolean inner) {
        var mesh = HumanoidArmorModel.createBodyLayer(new CubeDeformation(inner ? .5F : 1));
        return new RaceArmorModel<>(LayerDefinition.create(mesh, 64, 32).bakeRoot(), model, inner);
    }

    /** The tip of the foot, whatever the clothes, stays inside the boot. */
    private static void covered(String what, ModelPart leg, ModelPart boot) {
        var foot = reach(leg);
        var plate = reach(boot);
        if (plate[0] > foot[0] || plate[1] < foot[1]) {
            throw new AssertionError(what + " shows through the boot: " + java.util.Arrays.toString(foot) + " of " + java.util.Arrays.toString(plate));
        }
    }

    /** How far forward and how far down the visible boxes of a leg reach. */
    private static float[] reach(ModelPart part) {
        float[] found = {Float.MAX_VALUE, -Float.MAX_VALUE};
        part.render(new PoseStack(), new com.mojang.blaze3d.vertex.VertexConsumer() {
            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) {
                found[0] = Math.min(found[0], z * 16);
                found[1] = Math.max(found[1], y * 16);
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setColor(int red, int green, int blue, int alpha) {
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) {
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) {
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) {
                return this;
            }

            @Override
            public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) {
                return this;
            }
        }, 0, 0);
        return found;
    }

    private static void aligned(ModelPart limb, ModelPart plate) {
        if (limb.xRot != plate.xRot || limb.yRot != plate.yRot || limb.y != plate.y || limb.z != plate.z) {
            throw new AssertionError("Armour hinge differs from limb");
        }
    }

    private static void grip(RaceModel<LivingEntity> model, HumanoidArm side, ModelPart elbow) {
        boolean right = side == HumanoidArm.RIGHT;
        var held = new PoseStack();
        model.translateToHand(side, held);
        // The vanilla item layer's grip after its fixed quarter-turn, in model pixels.
        var item = held.last().pose().transformPosition(new Vector3f(right ? -1 : 1, 10, -2).div(16));
        var palm = new PoseStack();
        (right ? model.rightArm : model.leftArm).translateAndRotate(palm);
        elbow.translateAndRotate(palm);
        var hand = elbow.getChild(right ? "right_hand" : "left_hand");
        hand.translateAndRotate(palm);
        float length = RaceModelLayers.ARM_LENGTHS.get(model.key()) >= 14 ? 4 : 3;
        var anchor = palm.last().pose().transformPosition(new Vector3f(0, length + .12F, -2).div(16));
        if (!item.isFinite() || item.distance(anchor) > 1e-5F) throw new AssertionError(model.key() + " grip " + side);
    }
}
