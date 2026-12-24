package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.robot.RobotModule;
import rpg.medievalrpg.robot.RobotPart;
import rpg.medievalrpg.robot.RobotSlot;
import rpg.medievalrpg.robot.SteamRobot;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The steam robot: shows the modules it has fitted, walks heavily and moves the tools of its arms. */
public final class SteamRobotModel extends EntityModel<SteamRobot> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "steam_robot"), "main");
    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart boiler;
    private final Arm[] arms;
    private final Leg[] legs;
    private final ModelPart repairArm;
    private final ModelPart repairHand;
    /** What winds up the pilot, that turns while it works. */
    private final ModelPart key;
    /** The bones of each module that is not a tool of an arm. */
    private final Map<RobotModule, List<ModelPart>> fitted = new EnumMap<>(RobotModule.class);

    private record Leg(ModelPart thigh, ModelPart shin, ModelPart foot) {}

    private static final class Arm {
        final ModelPart upper;
        final ModelPart fore;
        final ModelPart claw;
        final Map<RobotModule, ModelPart> tools = new EnumMap<>(RobotModule.class);

        Arm(ModelPart root, String side) {
            upper = root.getChild(side + "_arm");
            fore = upper.getChild(side + "_forearm");
            claw = fore.getChild(side + "_claw");
            for (var module : RobotModule.values()) {
                if (RobotSlot.RIGHT_ARM.accepts(module)) tools.put(module, fore.getChild(side + "_" + module.id()));
            }
        }
    }

    public SteamRobotModel(ModelPart root) {
        this.root = root;
        body = root.getChild("body");
        arms = new Arm[] {new Arm(root, "right"), new Arm(root, "left")};
        legs = new Leg[2];
        for (int i = 0; i < 2; i++) {
            String side = i == 0 ? "right" : "left";
            var thigh = root.getChild(side + "_leg");
            var shin = thigh.getChild(side + "_shin");
            legs[i] = new Leg(thigh, shin, shin.getChild(side + "_foot"));
        }
        boiler = body.getChild("boiler");
        repairArm = body.getChild("repair_arm");
        repairHand = repairArm.getChild("repair_hand");
        fitted.put(RobotModule.LARGE_BOILER, List.of(boiler.getChild("large_boiler")));
        fitted.put(RobotModule.ECONOMIZER, List.of(boiler.getChild("economizer")));
        fitted.put(RobotModule.CARGO_CHEST, List.of(boiler.getChild("cargo_chest")));
        fitted.put(RobotModule.HEADLAMP, List.of(body.getChild("headlamp")));
        fitted.put(RobotModule.REPAIR_ARM, List.of(repairArm));
        fitted.put(RobotModule.SHOULDER_GUN, List.of(body.getChild("shoulder_gun")));
        fitted.put(RobotModule.PROSPECTOR, List.of(body.getChild("prospector")));
        fitted.put(RobotModule.CLOCKWORK_PILOT, List.of(boiler.getChild("clockwork_pilot")));
        key = boiler.getChild("clockwork_pilot").getChild("clockwork_key");
        for (var plates : new RobotModule[] {RobotModule.IRON_PLATING, RobotModule.SPIKED_PLATING, RobotModule.REACTIVE_PLATING}) {
            fitted.put(plates, List.of(body.getChild(plates.id()), arms[0].upper.getChild("right_" + plates.id()), arms[1].upper.getChild("left_" + plates.id()),
                    legs[0].shin.getChild("right_" + plates.id() + "_shin"), legs[1].shin.getChild("left_" + plates.id() + "_shin")));
        }
        fitted.put(RobotModule.SPRING_LEGS, List.of(legs[0].shin.getChild("right_spring_legs"), legs[1].shin.getChild("left_spring_legs")));
        fitted.put(RobotModule.STRIDE_LEGS, List.of(legs[0].thigh.getChild("right_stride_legs"), legs[1].thigh.getChild("left_stride_legs")));
        fitted.put(RobotModule.FLOATS, List.of(legs[0].foot.getChild("right_floats"), legs[1].foot.getChild("left_floats")));
    }

    /** Shows or leaves out the barrel with all that hangs from it, but not the arms or the legs. */
    public void showBody(boolean shown) {
        body.visible = shown;
    }

    public static LayerDefinition layer() {
        return SteamRobotLayer.create();
    }

    @Override
    public void setupAnim(SteamRobot robot, float walk, float speed, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        fitted.forEach((module, parts) -> parts.forEach(part -> part.visible = robot.has(module)));
        float partial = age - robot.tickCount;
        for (int side = 0; side < 2; side++) {
            var arm = arms[side];
            var module = robot.module(side == 0 ? RobotSlot.RIGHT_ARM : RobotSlot.LEFT_ARM);
            arm.claw.visible = module == null;
            arm.tools.forEach((tool, part) -> part.visible = tool == module);
        }
        boiler.visible = robot.has(RobotPart.BOILER);
        for (int side = 0; side < 2; side++) {
            arms[side].upper.visible = robot.has(side == 0 ? RobotPart.RIGHT_ARM : RobotPart.LEFT_ARM);
            legs[side].thigh.visible = robot.has(side == 0 ? RobotPart.RIGHT_LEG : RobotPart.LEFT_LEG);
        }
        if (!legs[0].thigh.visible || !legs[1].thigh.visible) {
            sit();
            return;
        }
        if (robot.wrecked()) {
            slump();
            return;
        }
        speed = Math.min(1, speed);
        boolean lit = robot.fire() > 0;
        // Heavy steps: the machine sinks on each foot and sways from one to the other.
        float step = walk * 0.75F;
        float swing = Mth.cos(step) * 0.75F * speed;
        for (int side = 0; side < 2; side++) {
            float way = side == 0 ? 1 : -1;
            legs[side].thigh.xRot += swing * way;
            legs[side].shin.xRot += Math.max(0, -Mth.sin(step) * way) * 0.8F * speed;
            legs[side].foot.xRot -= swing * way * 0.4F;
        }
        float bob = Math.abs(Mth.sin(step)) * 1.1F * speed;
        float shake = lit ? Mth.sin(age * 1.9F) * 0.12F : 0;
        body.y += bob * 0.6F + shake;
        body.zRot += Mth.cos(step) * 0.05F * speed;
        body.xRot += 0.05F * speed;
        for (int side = 0; side < 2; side++) {
            float way = side == 0 ? 1 : -1;
            var arm = arms[side];
            arm.upper.y += bob * 0.6F + shake;
            arm.upper.xRot += -swing * way * 0.35F + Mth.sin(age * 0.06F + side) * 0.02F;
            work(robot, arm, side, partial, headPitch * Mth.DEG_TO_RAD);
        }
        if (robot.alone()) key.zRot += age * 0.15F;
        repairArm.zRot += Mth.sin(age * 0.05F) * 0.06F;
        repairHand.xRot += robot.has(RobotModule.REPAIR_ARM) && robot.getHealth() < robot.getMaxHealth() ? Mth.sin(age * 0.5F) * 0.5F : 0;
    }

    private static boolean shoots(RobotModule module) {
        return module == RobotModule.STEAM_CANNON || module == RobotModule.MORTAR;
    }

    private void work(SteamRobot robot, Arm arm, int side, float partial, float pitch) {
        var slot = side == 0 ? RobotSlot.RIGHT_ARM : RobotSlot.LEFT_ARM;
        var module = robot.module(slot);
        float turned = Mth.lerp(partial, robot.oldSpin[side], robot.spin[side]);
        float blow = robot.swing[side] <= 0 ? 0 : Mth.clamp((robot.swing[side] - partial) / 8F, 0, 1);
        boolean aims = shoots(module) || module == RobotModule.DRILL || module == RobotModule.BORER || module == RobotModule.SAW || module == RobotModule.STEAM_JET;
        if (robot.shielding(slot)) {
            // Up and in front, across the body.
            arm.upper.xRot = -0.75F;
            arm.upper.yRot = side == 0 ? -0.35F : 0.35F;
            arm.fore.xRot = -0.8F;
        } else if (robot.working(slot) && aims || shoots(module) && blow > 0) {
            // Straight ahead, where the rider looks.
            arm.upper.xRot = -0.75F + pitch * 0.6F;
            arm.fore.xRot = -0.75F + pitch * 0.4F + (shoots(module) ? blow * 0.35F : 0);
        } else if (blow > 0) {
            float push = Mth.sin(blow * Mth.PI);
            arm.upper.xRot -= push * 1.35F;
            arm.fore.xRot += push * 0.7F;
        }
        if (module == RobotModule.TOWER_SHIELD) {
            // Always upright: beside the machine while it rests, and in front of it when it covers.
            if (!robot.shielding(slot)) arm.fore.xRot -= 0.7F;
            arm.tools.get(module).xRot = -Mth.HALF_PI - arm.upper.xRot - arm.fore.xRot;
        }
        if (module == RobotModule.SAW) arm.tools.get(module).getChild((side == 0 ? "right" : "left") + "_saw_wheel").xRot += turned * 1.6F;
        if (module == RobotModule.DRILL) arm.tools.get(module).getChild((side == 0 ? "right" : "left") + "_drill_bit").yRot += turned * 1.4F;
        if (module == RobotModule.BORER) arm.tools.get(module).getChild((side == 0 ? "right" : "left") + "_borer_bit").yRot += turned;
        if (module == RobotModule.HARVESTER) arm.tools.get(module).getChild((side == 0 ? "right" : "left") + "_harvester_reel").xRot += turned;
    }

    /** Still without its legs: the barrel on the ground, the arms resting and a single leg stretched out. */
    private void sit() {
        body.y += 12;
        for (int side = 0; side < 2; side++) {
            arms[side].upper.y += 11;
            arms[side].upper.xRot = 0.15F;
            arms[side].fore.xRot = -1.6F;
            legs[side].thigh.y += 10;
            legs[side].thigh.xRot = -1.5F;
            legs[side].shin.xRot = 0.1F;
            legs[side].foot.xRot = 0;
        }
    }

    /** A wreck: fallen on its knees, leaning to a side with the arms hanging. */
    private void slump() {
        body.y += 5;
        body.xRot += 0.24F;
        body.zRot += 0.16F;
        for (int side = 0; side < 2; side++) {
            arms[side].upper.y += side == 0 ? 4 : 7;
            arms[side].upper.z -= 3;
            arms[side].upper.xRot = -0.15F;
            arms[side].fore.xRot = -0.25F;
            legs[side].thigh.y += 5;
            legs[side].thigh.xRot = -1.15F;
            legs[side].shin.xRot = 1.6F;
            legs[side].foot.xRot = -0.45F;
        }
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer consumer, int light, int overlay, int colour) {
        root.render(pose, consumer, light, overlay, colour);
    }
}
