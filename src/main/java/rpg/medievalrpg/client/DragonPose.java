package rpg.medievalrpg.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import rpg.medievalrpg.dragon.Dragon;

import java.util.Map;

/** How the body of a dragon moves, both of those that are ridden and of the wild ones, that share it. */
final class DragonPose {
    /** The right wing against the body: the same numbers as in tools/dragon_art.py. The model has it open. */
    private static final float FOLD_X = -0.381F, FOLD_Y = 0.808F, FOLD_Z = 1.12F, TIP_Y = 1.431F, TIP_Z = 0.06F, FINGER_Y = 0.454F;
    private static final String[] SIDES = {"right", "left"}, NECK = {"neck", "neck_1", "neck_2"}, TAIL = {"tail", "tail_1", "tail_2", "tail_3"};

    private final ModelPart root;
    private final Map<String, ModelPart> parts;
    /** Its steps, where it looks and how much of each posture it shows, from 0 to 1. */
    float step, much, age, yaw, pitch, open, asleep, dazed, lean, breath;
    boolean flies;
    Dragon.Move move = Dragon.Move.NONE;
    float since;

    DragonPose(ModelPart root, Map<String, ModelPart> parts) {
        this.root = root;
        this.parts = parts;
    }

    private void turn(String name, float x, float y, float z) {
        var part = parts.get(name);
        if (part == null) return;
        part.xRot += x;
        part.yRot += y;
        part.zRot += z;
    }

    /** The part of the warning that has gone by, from 0 to 1. */
    private float warned() {
        return Mth.clamp(since / Math.max(1, move.warns), 0, 1);
    }

    /** The part of the blow itself that has gone by, from 0 to 1; 0 while it only warns. */
    private float struck() {
        return Mth.clamp((since - move.warns) / Math.max(1, move.lasts), 0, 1);
    }

    /** After the parts are where the model has them. */
    void apply() {
        float up = 1 - asleep;
        float breathes = Mth.sin(age * (asleep > 0.5F ? 0.045F : 0.08F));
        walk(up);
        for (int i = 0; i < TAIL.length; i++) {
            float sway = Mth.sin(age * 0.06F - i * 0.6F) * 0.1F * up + Mth.cos(step - i * 0.6F) * 0.1F * much * up;
            turn(TAIL[i], (i == 0 ? 0.32F : -0.05F) * asleep + (flies ? 0.1F : 0) * up, sway - 0.5F * asleep, 0);
        }
        // The neck shares what the head looks at.
        for (var one : NECK) turn(one, pitch * 0.2F * up, yaw * 0.24F * up, 0);
        turn("head", pitch * 0.4F * up, yaw * 0.28F * up, 0);
        turn("neck", breathes * 0.03F * up + 0.9F * asleep + open * 0.3F, 0.35F * asleep, 0);
        turn("neck_1", 0.18F * asleep + open * 0.08F, 0.55F * asleep, 0);
        turn("neck_2", -0.25F * asleep - open * 0.06F, 0.5F * asleep, 0);
        turn("head", -0.6F * asleep - open * 0.3F, 0.3F * asleep, 0);
        root.y += 10.6F * asleep + 5 * dazed - (much > 0 && !flies ? Math.abs(Mth.sin(step)) * 0.6F * much : 0);
        var body = parts.get("body");
        if (body != null && asleep > 0) body.y += breathes * 0.25F * asleep;
        if (dazed > 0) {
            turn("neck", 0.55F * dazed, 0, 0);
            turn("head", 0.1F * dazed, 0, Mth.sin(age * 0.22F) * 0.25F * dazed);
            turn("neck_1", 0, Mth.sin(age * 0.18F) * 0.22F * dazed, 0);
            turn("jaw", 0.3F * dazed, 0, 0);
        }
        float wide = Math.max(open, 0.45F * dazed), raised = 0;
        switch (move) {
            case BITE -> {
                float back = warned() * (since < move.warns ? 1 : 0), strike = since < move.warns ? 0 : Mth.sin(struck() * Mth.PI);
                turn("neck", -0.4F * back + 0.85F * strike, 0, 0);
                turn("neck_1", -0.25F * back + 0.3F * strike, 0, 0);
                turn("head", 0.35F * back - 0.5F * strike, 0, 0);
                turn("jaw", 0.75F * back + (struck() > 0 && struck() < 0.4F ? 0.6F : 0), 0, 0);
            }
            case TAIL -> {
                float swing = since < move.warns ? -warned() * 0.55F : -0.55F + 1.9F * Mth.sin(struck() * Mth.HALF_PI);
                float ends = since < move.warns ? 1 : 1 - struck() * struck();
                for (var one : TAIL) turn(one, 0.06F, swing * 0.62F * ends, 0);
                root.yRot += swing * 0.5F * ends;
            }
            case GUST -> {
                wide = 1;
                raised = since < move.warns ? warned() * 1.1F : 1.1F - 2.1F * Mth.sin(struck() * Mth.HALF_PI);
                rear(since < move.warns ? warned() * 0.4F : 0.4F * (1 - struck()));
            }
            case ROAR -> {
                float much = Math.min(warned(), 1 - Math.max(0, struck() - 0.8F) * 5);
                wide = Math.max(wide, much);
                raised = 0.55F * much;
                turn("neck", -0.3F * much, 0, 0);
                turn("head", -0.15F * much, Mth.sin(age * 1.7F) * 0.06F * much, Mth.sin(age * 2.3F) * 0.05F * much);
                turn("jaw", 0.85F * much, 0, 0);
            }
            case BREATH -> breath = since < move.warns ? -warned() : 1;
            default -> {}
        }
        if (breath != 0) {
            // Back to fill its chest, and then forwards.
            float back = Math.max(0, -breath), out = Math.max(0, breath);
            turn("neck", -0.3F * back + 0.25F * out, 0, 0);
            turn("neck_1", -0.2F * back + 0.12F * out, 0, 0);
            turn("head", 0.35F * back - 0.2F * out + Mth.sin(age * 2.6F) * 0.03F * out, 0, 0);
            turn("jaw", 0.2F * back + 0.65F * out, 0, 0);
        }
        wings(wide, raised);
        if (lean != 0) tilt(-lean * 0.7F);
    }

    private void walk(float up) {
        if (open > 0.05F && flies) {
            for (var side : SIDES) {
                turn("leg_front_" + side, 1.0F * open, 0, 0);
                turn("leg_front_" + side + "_low", 0.6F * open, 0, 0);
                turn("leg_hind_" + side, 1.15F * open, 0, 0);
                turn("leg_hind_" + side + "_low", 0.35F * open, 0, 0);
            }
            return;
        }
        for (int i = 0; i < 4; i++) {
            var name = (i < 2 ? "leg_front_" : "leg_hind_") + SIDES[i % 2];
            float phase = step + (i == 0 || i == 3 ? 0 : Mth.PI);
            turn(name, Mth.cos(phase) * 0.55F * much * up - (i < 2 ? 1.4F : 1.25F) * asleep - 0.5F * dazed, 0, (i % 2 == 0 ? 0.12F : -0.12F) * asleep);
            turn(name + "_low", Math.max(0, Mth.sin(phase)) * 0.7F * much * up + 0.9F * dazed, 0, 0);
        }
    }

    /** From folded to open, and beating while it flies. */
    private void wings(float wide, float raised) {
        float folded = 1 - wide, calm = flies ? 1 - Mth.clamp(-lean * 1.6F, 0, 0.9F) : 0;
        float beat = Mth.sin(age * 0.36F) * 0.6F * calm * open, after = Mth.sin(age * 0.36F - 1.1F) * 0.5F * calm * open;
        for (int i = 0; i < 2; i++) {
            float sign = i == 0 ? 1 : -1;
            var side = SIDES[i];
            turn("wing_" + side, FOLD_X * folded, FOLD_Y * folded * sign, (FOLD_Z * folded + (0.12F * open + beat + raised) * wide + Mth.sin(age * 0.05F) * 0.015F) * sign);
            turn("wing_" + side + "_tip", 0, TIP_Y * folded * sign, (TIP_Z * folded + after * wide + raised * 0.35F * wide) * sign);
            turn("wing_" + side + "_finger", 0, FINGER_Y * folded * sign, 0);
        }
    }

    /** Up on its hind legs. */
    private void rear(float angle) {
        tilt(-angle);
        for (var side : SIDES) {
            turn("leg_hind_" + side, angle, 0, 0);
            turn("leg_front_" + side, -0.3F * angle, 0, 0);
            turn("leg_front_" + side + "_low", 1.2F * angle, 0, 0);
        }
    }

    /** All of it turns around its hips. */
    private void tilt(float angle) {
        float y = flies ? 6 : 16, z = flies ? 2 : 9, cos = Mth.cos(angle), sin = Mth.sin(angle);
        root.xRot += angle;
        root.y += y - (y * cos - z * sin);
        root.z += z - (y * sin + z * cos);
    }
}
