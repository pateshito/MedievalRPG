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
        for (String key : RaceModelLayers.PIVOTS.keySet()) {
            var root = RaceModelLayers.create(key).bakeRoot();
            var model = new RaceModel<LivingEntity>(root, key);
            var inner = armour(model, true);
            var outer = armour(model, false);
            var look = CharacterAppearance.DEFAULT.withFemale(key.endsWith("_female"));
            MotionChecks.check(model, look, outer);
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
                model.bendLimbs(1.1F, 1, false, false, HumanoidArm.RIGHT);
                if (!(knee.xRot > other.xRot && other.xRot >= 0 && right.xRot < left.xRot && left.xRot < 0)) {
                    throw new AssertionError(key + " wrong bend direction");
                }
                grip(model, HumanoidArm.RIGHT, right);
                grip(model, HumanoidArm.LEFT, left);
                model.wearing(true, true);
                for (var target : java.util.List.of(inner, outer)) {
                    model.copyPropertiesTo(target);
                    aligned(right, target.rightArm.getChild("right_elbow"));
                    aligned(left, target.leftArm.getChild("left_elbow"));
                    aligned(knee, target.rightLeg.getChild("right_knee"));
                    aligned(other, target.leftLeg.getChild("left_knee"));
                }
                model.riding = true;
                model.bendLimbs(0, 0, false, false, HumanoidArm.LEFT);
                if (knee.xRot < 1 || knee.xRot != other.xRot) throw new AssertionError(key + " seated pose");
                model.standStill();
                if (right.xRot != rest || left.xRot != rest || knee.xRot != 0 || other.xRot != 0) {
                    throw new AssertionError(key + " stale joints");
                }
                model.crouching = true;
                model.bendLimbs(0, 0, false, true, HumanoidArm.LEFT);
                if (knee.xRot <= 0 || right.xRot != 0 || left.xRot != 0) throw new AssertionError(key + " item use");
                model.bendLimbs(2, 1, true, true, HumanoidArm.LEFT);
                if (knee.xRot != 0 || other.xRot != 0) throw new AssertionError(key + " swimming");
                model.standStill();
                model.firstPersonArm(true);
                if (right.xRot != 0 || left.xRot != rest) throw new AssertionError(key + " first-person arm");
            }
        }
    }

    private static RaceArmorModel<LivingEntity> armour(RaceModel<LivingEntity> model, boolean inner) {
        var mesh = HumanoidArmorModel.createBodyLayer(new CubeDeformation(inner ? .5F : 1));
        return new RaceArmorModel<>(LayerDefinition.create(mesh, 64, 32).bakeRoot(), model, inner);
    }

    private static void aligned(ModelPart limb, ModelPart plate) {
        if (limb.xRot != plate.xRot || limb.y != plate.y || limb.z != plate.z) {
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
