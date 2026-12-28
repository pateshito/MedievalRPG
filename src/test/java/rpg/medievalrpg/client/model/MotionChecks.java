package rpg.medievalrpg.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import rpg.medievalrpg.player.character.BodyShape;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Sample real baked models, including the state changes between different actors using one renderer. */
final class MotionChecks {
    /** The walk of every model seen so far: no two may move alike. */
    private static final Map<String, float[]> WALKS = new HashMap<>(), RUNS = new HashMap<>();

    private MotionChecks() {}

    /** The bones as posed. */
    private static float[] bones(RaceModel<?> m) {
        var parts = List.of(m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg, m.rightElbow, m.leftElbow, m.rightKnee, m.leftKnee);
        float[] out = new float[parts.size() * 6];
        int i = 0;
        for (var part : parts) {
            for (float value : new float[]{part.xRot, part.yRot, part.zRot, part.x, part.y, part.z}) out[i++] = value;
        }
        return out;
    }

    private static final int BODY_LEAN = 6, RIGHT_ELBOW = 36, LEFT_ELBOW = 42, RIGHT_KNEE = 48, LEFT_KNEE = 54;

    static void check(RaceModel<LivingEntity> model, CharacterAppearance base, RaceArmorModel<LivingEntity> armour) {
        String key = model.key();
        Set<List<Float>> stances = new HashSet<>();
        int[] wardrobe = Looks.wardrobe(key);
        for (int job = 0; job < wardrobe.length; job++) {
            if (job > 0 && wardrobe[job] == 0) continue; // Not one of this race's outfits.
            model.setLook(base, job);
            float[] rest = at(model, new Actor(), 13);
            if (!stances.add(list(rest))) throw new AssertionError(key + " duplicate class guard " + job);
            if (Arrays.equals(rest, at(model, new Actor(), 41))) throw new AssertionError(key + " no idle motion");
            float[] walk = at(model, walking(false), 40);
            model.copyPropertiesTo(armour);
            if (model.rightKnee.xRot != armour.rightLeg.getChild("right_knee").xRot
                    || model.leftElbow.xRot != armour.leftArm.getChild("left_elbow").xRot
                    || model.leftElbow.yRot != armour.leftArm.getChild("left_elbow").yRot
                    || armour.body.zRot != model.body.zRot || armour.leftArm.z != model.leftArm.z) {
                throw new AssertionError(key + " armour lag");
            }
            for (int size : new int[]{0, 2, 4}) {
                model.setLook(base.withHeight(4 - size).withBuild(size).withShape(new BodyShape(4 - size, size, size, 2)), job);
                if (size != 2 && Arrays.equals(walk, at(model, walking(false), 40))) throw new AssertionError(key + " ignored build");
                steps(model, false);
                steps(model, true);
            }
            model.setLook(base, job);
            if (!Arrays.equals(walk, at(model, walking(false), 40))) throw new AssertionError(key + " pose drift");
        }
        model.setLook(base, 0);
        gaits(model);
        blows(model);
        hands(model, base);
        inside(key);
        elsewhere(model);
        at(model, walking(true), 30);
        model.standStill();
        detailsAtRest(model);
        if (model.body.zRot != 0 || model.head.zRot != 0 || model.rightKnee.xRot != 0 || model.rightElbow.yRot != 0 || model.rightHand.xRot != 0) {
            throw new AssertionError(key + " motion leaked into the character screen");
        }
    }

    /** Both feet take turns, the knees and elbows bend the right way and the body never sinks into the ground. */
    private static void steps(RaceModel<?> model, boolean run) {
        var actor = walking(run);
        var state = new MotionState();
        boolean right = false, left = false;
        for (int i = 0; i < 90; i++) {
            advance(model, actor, state, .5F);
            float[] pose = bones(model);
            bounded(model, pose);
            right |= pose[RIGHT_KNEE] > pose[LEFT_KNEE] + .1F;
            left |= pose[LEFT_KNEE] > pose[RIGHT_KNEE] + .1F;
            float sole = model.lowestSole();
            if (sole > 24.9F || sole < (run ? 17 : 21.5F)) throw new AssertionError(model.key() + " feet at " + sole + (run ? " running" : " walking"));
        }
        if (!right || !left) throw new AssertionError(model.key() + " no alternating step");
    }

    /** Running has to look like running: another posture, and not only a faster walk. */
    private static void gaits(RaceModel<?> model) {
        float[] walk = average(model, false), run = average(model, true);
        float change = distance(walk, run);
        if (change < .75F) throw new AssertionError(model.key() + " runs as it walks: " + change);
        for (var known : List.of(WALKS, RUNS)) {
            float[] mine = known == WALKS ? walk : run;
            known.forEach((other, pose) -> {
                if (!other.equals(model.key()) && distance(mine, pose) < .12F) throw new AssertionError(model.key() + " moves like " + other);
            });
            known.put(model.key(), mine);
        }
    }

    /** The mean and the reach of each angle over a whole cycle. */
    private static float[] average(RaceModel<?> model, boolean run) {
        var actor = walking(run);
        var state = new MotionState();
        advance(model, actor, state, 30);
        float start = state.phase;
        float[] low = null, high = null;
        while (state.phase < start + Math.PI * 2) {
            advance(model, actor, state, .25F);
            float[] pose = bones(model);
            if (low == null) {
                low = pose.clone();
                high = pose.clone();
            }
            for (int i = 0; i < pose.length; i++) {
                low[i] = Math.min(low[i], pose[i]);
                high[i] = Math.max(high[i], pose[i]);
            }
        }
        float[] out = new float[low.length * 2];
        for (int i = 0; i < low.length; i++) {
            if (i % 6 > 2) continue; // Only the angles: the proportions of each race already differ.
            out[i] = (low[i] + high[i]) / 2;
            out[low.length + i] = high[i] - low[i];
        }
        return out;
    }

    private static float distance(float[] a, float[] b) {
        float sum = 0;
        for (int i = 0; i < a.length; i++) sum += (a[i] - b[i]) * (a[i] - b[i]);
        return (float) Math.sqrt(sum);
    }

    private static void blows(RaceModel<?> model) {
        String key = model.key();
        for (var hold : new Actor.Hold[]{Actor.Hold.NONE, Actor.Hold.BLADE, Actor.Hold.AXE, Actor.Hold.PICK, Actor.Hold.POLE, Actor.Hold.BLOCK}) {
            for (boolean left : new boolean[]{false, true}) {
                var actor = new Actor();
                actor.main = hold;
                actor.leftHanded = left;
                var state = new MotionState();
                advance(model, actor, state, 20);
                Set<Move> given = new HashSet<>();
                for (int blow = 0; blow < 3; blow++) {
                    actor.swinging = true;
                    actor.swingTime = 0;
                    float reach = 0;
                    float[] before = bones(model);
                    for (int i = 0; i < 12; i++) {
                        advance(model, actor, state, .5F);
                        actor.swingTime = Math.min(5, i / 2);
                        bounded(model, bones(model));
                        reach = Math.max(reach, distance(before, bones(model)));
                        if (state.strike != null) given.add(state.strike);
                    }
                    actor.swinging = false;
                    actor.swingTime = 0;
                    if (reach < .5F) throw new AssertionError(key + " hits without moving with " + hold);
                    advance(model, actor, state, 16);
                    if (state.strike != null) throw new AssertionError(key + " never finishes " + state.strike);
                }
                if ((hold == Actor.Hold.NONE || hold == Actor.Hold.BLADE) && given.size() < 2) throw new AssertionError(key + " always hits alike");
            }
        }
        // Breaking a block swings the arm every four ticks: it has to become one continuous movement.
        var miner = new Actor();
        miner.main = Actor.Hold.PICK;
        var state = new MotionState();
        advance(model, miner, state, 10);
        for (int i = 0; i < 40; i++) {
            miner.swinging = true;
            miner.swingTime = i % 4;
            advance(model, miner, state, 1);
            if (i > 5 && state.strike != Move.PICK) throw new AssertionError(key + " mining with " + state.strike);
        }
        miner.swinging = false;
        advance(model, miner, state, 12);
        if (state.strike != null || state.working) throw new AssertionError(key + " keeps mining");
    }

    /** In first person every blow moves the hand, smoothly, and keeps it in the picture. */
    private static void inside(String key) {
        for (var held : new Actor.Hold[]{Actor.Hold.NONE, Actor.Hold.BLADE, Actor.Hold.AXE, Actor.Hold.POLE}) {
            var actor = new Actor();
            actor.main = held;
            var state = new MotionState();
            var style = MotionStyle.of(key);
            state.update(actor, style);
            FirstPersonArms.see(state, held, null, 0, true);
            float reached = 0;
            var rest = new org.joml.Vector3f();
            var before = new org.joml.Vector3f();
            for (int tick = 0; tick < 1000; tick++) {
                actor.ticks += .25F;
                boolean striking = tick >= 100 && tick < 640;
                actor.swinging = striking && tick % 80 < 24;
                actor.swingTime = tick % 80 / 4;
                state.update(actor, style);
                var seen = FirstPersonArms.see(state, held, null, actor.ticks, false);
                if (tick == 99) rest.set(seen.fist);
                if (tick >= 100) {
                    if (!seen.fist.isFinite() || seen.fist.z > -.3F || seen.fist.distance(before) > .34F) throw new AssertionError(key + " " + state.strike + " jumps from inside: " + before + " " + seen.fist);
                    float near = -seen.fist.z;
                    // Half the height and half the width of what is seen at that distance, and a little more.
                    if (Math.abs(seen.fist.y) > near * 1.25F || Math.abs(seen.fist.x) > near * 1.7F) throw new AssertionError(key + " blow out of sight from inside: " + state.strike + " " + seen.fist);
                    reached = Math.max(reached, Math.max(seen.fist.distance(rest), seen.helped ? seen.helper.distance(rest) : 0));
                }
                before.set(seen.fist);
            }
            if (reached < .35F) throw new AssertionError(key + " blow with " + held + " not seen from inside");
            if (before.distance(rest) > .06F) throw new AssertionError(key + " hand does not go back to rest: " + before);
        }
        // Each blow is drawn for the eyes, and none is left without.
        for (var move : Move.values()) for (var curve : new Curve[]{InsideMove.blade(move), InsideMove.fists(move)}) {
            if (curve == null) throw new AssertionError(move + " not seen from inside");
        }
    }

    private static void hands(RaceModel<LivingEntity> model, CharacterAppearance base) {
        String key = model.key();
        // Raise a mage's palm, or a gnome engineer's tool, on the actual dominant side.
        int mage = Looks.outfit(net.minecraft.resources.ResourceLocation.parse("medievalrpg:mage"));
        model.setLook(base, Looks.wardrobe(key)[mage] > 0 ? mage : Looks.outfit(net.minecraft.resources.ResourceLocation.parse("medievalrpg:engineer")));
        float[] right = at(model, new Actor(), 14);
        var lefty = new Actor();
        lefty.leftHanded = true;
        float[] left = at(model, lefty, 14);
        if (right[RIGHT_ELBOW] >= right[LEFT_ELBOW] || left[LEFT_ELBOW] >= left[RIGHT_ELBOW]) throw new AssertionError(key + " handedness");
        model.setLook(base, 0);
        // The bow follows the eyes, up and down and on either hand.
        for (boolean other : new boolean[]{false, true}) {
            var archer = new Actor();
            archer.main = Actor.Hold.ITEM;
            archer.use = Actor.Use.BOW;
            archer.useTicks = 20;
            archer.leftHanded = other;
            at(model, archer, 9);
            var bow = other ? model.leftArm : model.rightArm;
            float level = bow.xRot;
            archer.lookPitch = -.6F;
            at(model, archer, 9);
            if (Math.abs(level + 1.57F) > .1F || Math.abs(bow.xRot - level + .6F) > .1F) throw new AssertionError(key + " aim " + level + " " + bow.xRot);
        }
        for (var use : Actor.Use.values()) {
            var user = new Actor();
            user.use = use;
            user.main = Actor.Hold.ITEM;
            user.useTicks = 12;
            for (boolean off : new boolean[]{false, true}) {
                user.useOff = off;
                at(model, user, 5);
                bounded(model, bones(model));
            }
        }
    }

    private static void elsewhere(RaceModel<?> model) {
        String key = model.key();
        at(model, new Actor(), 20);
        float head = model.head.y;
        var sneak = new Actor();
        sneak.crouching = true;
        at(model, sneak, 20);
        if (model.head.y < head + 2 || model.leftKnee.xRot < .5F) throw new AssertionError(key + " crouching");
        var jumper = new Actor();
        var state = new MotionState();
        advance(model, jumper, state, 5);
        jumper.grounded = false;
        jumper.rise = .4F;
        advance(model, jumper, state, 5);
        if (state.air < .5F) throw new AssertionError(key + " does not jump");
        bounded(model, bones(model));
        jumper.rise = -.6F;
        advance(model, jumper, state, 9);
        bounded(model, bones(model));
        jumper.grounded = true;
        jumper.rise = 0;
        advance(model, jumper, state, 1);
        if (state.land < .1F) throw new AssertionError(key + " lands without noticing");
        advance(model, jumper, state, 40);
        if (state.air > .01F || state.land > .01F) throw new AssertionError(key + " never recovers from a jump");
        for (int i = 0; i < 6; i++) {
            var actor = walking(false);
            switch (i) {
                case 0 -> actor.swim = 1;
                case 1 -> actor.climbing = true;
                case 2 -> actor.gliding = true;
                case 3 -> actor.sleeping = true;
                case 4 -> actor.riding = true;
                default -> actor.spinning = true;
            }
            if (i == 1) actor.grounded = false;
            for (int t = 1; t < 30; t++) {
                at(model, actor, t);
                bounded(model, bones(model));
            }
        }
        // Drawing the same moment twice, as shader mods and the inventory do, must not advance anything.
        var actor = walking(true);
        state = new MotionState();
        advance(model, actor, state, 25);
        float[] once = bones(model);
        model.pose(actor, state);
        if (!Arrays.equals(once, bones(model))) throw new AssertionError(key + " moves twice in a frame");
        // Someone else drawn in between leaves nothing behind.
        at(model, new Actor(), 3);
        model.pose(actor, state);
        if (!Arrays.equals(once, bones(model))) throw new AssertionError(key + " mixes up characters");
    }

    private static void bounded(RaceModel<?> model, float[] pose) {
        for (float value : pose) if (!Float.isFinite(value) || Math.abs(value) > 48) throw new AssertionError(model.key() + " unbounded pose");
        for (int knee : new int[]{RIGHT_KNEE, LEFT_KNEE}) {
            if (pose[knee] < -.12F || pose[knee] > 2.4F) throw new AssertionError(model.key() + " knee at " + pose[knee]);
        }
        for (int elbow : new int[]{RIGHT_ELBOW, LEFT_ELBOW}) {
            if (pose[elbow] > .12F || pose[elbow] < -2.6F) throw new AssertionError(model.key() + " elbow at " + pose[elbow]);
        }
        if (Math.abs(pose[BODY_LEAN]) > 1.5F) throw new AssertionError(model.key() + " leans " + pose[BODY_LEAN]);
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

    static Actor walking(boolean run) {
        var actor = new Actor();
        actor.speed = run ? .28F : .216F;
        actor.intensity = Math.min(1, actor.speed * 4);
        actor.sprinting = run;
        return actor;
    }

    /** Someone caught at another moment of the step. */
    static MotionState midway(int i) {
        var state = new MotionState();
        var actor = walking(i % 4 == 1);
        actor.seed = i;
        state.update(actor, MotionStyle.HUMAN_MALE);
        return state;
    }

    private static void advance(RaceModel<?> model, Actor actor, MotionState state, float ticks) {
        for (float left = ticks; left > 0; left -= .5F) {
            float step = Math.min(left, .5F);
            actor.ticks += step;
            actor.swing += actor.intensity * step;
            model.pose(actor, state);
        }
    }

    /** The pose of someone who has been doing the same for {@code ticks}. */
    private static float[] at(RaceModel<?> model, Actor actor, float ticks) {
        actor.ticks = actor.swing = 0;
        var state = new MotionState();
        model.pose(actor, state);
        advance(model, actor, state, ticks);
        return bones(model);
    }

    private static List<Float> list(float[] pose) {
        var out = new java.util.ArrayList<Float>();
        for (float value : pose) out.add(value);
        return out;
    }
}
