package rpg.medievalrpg.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import rpg.medievalrpg.arsenal.Kind;

import java.util.Map;
import java.util.Random;

/** The movements of another mod on the bones of every race, with one made up for the occasion. */
final class LentChecks {
    private LentChecks() {}

    /** Poses that say something of some bones only: angles, and then places. */
    private record Made(Map<String, float[]> angles, Map<String, float[]> places) implements Borrowed {
        @Override
        public boolean ready(LivingEntity who, float partialTick) {
            return true;
        }

        @Override
        public void move(String bone, Vector3f place) {
            if (places.containsKey(bone)) place.set(places.get(bone));
        }

        @Override
        public void turn(String bone, Vector3f turn) {
            if (angles.containsKey(bone)) turn.set(angles.get(bone));
        }
    }

    static void angles() {
        var random = new Random(5);
        for (int i = 0; i < 500; i++) {
            float x = random.nextFloat(-3, 3), y = random.nextFloat(-1.5F, 1.5F), z = random.nextFloat(-3, 3);
            var found = Reach.angles(new Quaternionf().rotationZYX(z, y, x), new Vector3f());
            if (found.distance(x, y, z) > .02F) throw new AssertionError("Angles " + x + " " + y + " " + z + " read as " + found);
        }
    }

    static void check(RaceModel<LivingEntity> model) {
        String key = model.key();
        var who = new Actor();
        who.main = Actor.Hold.BLADE;
        who.mainKind = Kind.GREATSWORD;
        float[] boxes = model.boxes();
        ModelPart[] parts = {model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};

        // Nothing of theirs: the race stays as it was.
        var before = pose(model, who, parts);
        lend(model, parts, new Made(Map.of(), Map.of()), boxes);
        var after = read(model, parts);
        for (int i = 0; i < before.length; i++) {
            if (Math.abs(before[i] - after[i]) > .01F) throw new AssertionError(key + " moves with a borrowed movement that says nothing: " + i + " " + before[i] + " " + after[i]);
        }

        // A lunge: the arm keeps where it points and the feet stay on the ground, though their legs are straight.
        float[] arm = {-1.4F, -.3F, .1F};
        pose(model, who, parts);
        lend(model, parts, new Made(Map.of("torso", new float[] {.3F, .4F, 0}, "rightArm", arm, "leftArm", new float[] {-1.2F, .7F, 0}, "rightLeg", new float[] {.6F, 0, .1F}, "leftLeg",
                new float[] {-.7F, 0, -.1F}), Map.of("torso", new float[3], "rightArm", new float[] {-5, 2, 0}, "leftArm", new float[] {5, 2, 0}, "rightLeg", new float[] {-1.9F, 11.2F, 3},
                "leftLeg", new float[] {1.9F, 11.2F, 3})), boxes);
        var hand = new Quaternionf().rotationZYX(model.rightArm.zRot, model.rightArm.yRot, model.rightArm.xRot).rotateX(model.rightElbow.xRot).rotateX(model.motion().rightGrip);
        var wanted = new Quaternionf().rotationZYX(arm[2], arm[1], arm[0]);
        if (Math.abs(hand.dot(wanted)) < .999F) throw new AssertionError(key + " points its weapon elsewhere");
        if (model.rightElbow.xRot > -.2F) throw new AssertionError(key + " with a stiff elbow");
        if (model.rightKnee.xRot < 0 || model.leftKnee.xRot < 0) throw new AssertionError(key + " with a knee the wrong way");
        float sole = model.lowestSole();
        if (Math.abs(sole - 24) > 2.6F) throw new AssertionError(key + " off the ground in a borrowed blow: " + sole);
        for (float value : read(model, parts)) if (!Float.isFinite(value)) throw new AssertionError(key + " with a bone nowhere");
    }

    private static float[] pose(RaceModel<LivingEntity> model, Actor who, ModelPart[] parts) {
        model.pose(who, new MotionState());
        return read(model, parts);
    }

    private static void lend(RaceModel<LivingEntity> model, ModelPart[] parts, Borrowed from, float[] boxes) {
        model.lent().apply(model, parts, from, 1, 1, boxes[4], boxes[10], model.motion());
    }

    private static float[] read(RaceModel<LivingEntity> model, ModelPart[] parts) {
        var all = new float[parts.length * 6 + 4];
        int i = 0;
        for (var part : parts) for (float value : new float[] {part.x, part.y, part.z, part.xRot, part.yRot, part.zRot}) all[i++] = value;
        for (var joint : new ModelPart[] {model.rightElbow, model.leftElbow, model.rightKnee, model.leftKnee}) all[i++] = joint.xRot;
        return all;
    }
}
