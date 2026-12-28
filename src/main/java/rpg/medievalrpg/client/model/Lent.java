package rpg.medievalrpg.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Puts the movements of a {@link Borrowed} on the bones of a race. They are made for a figure of straight limbs and human
 * measures: here the shoulders and the hips stay where this body has them, the elbows and the knees give a little and the
 * feet stand on the ground. What those movements leave alone goes on as the race has it.
 */
final class Lent {
    private static final int HEAD = 0, BODY = 1, RIGHT_ARM = 2, RIGHT_LEG = 4;
    /** Where the bones of the game's own figure are at rest, and its belt. */
    private static final float[][] PERSON = RaceModel.PERSON;
    private static final float BELT = 12;
    /** How much an elbow and a knee give, in radians, and how much of a twist of the back the head follows. */
    private static final float ELBOW = .42F, KNEE = .16F, NECK = .35F;
    /** To see how much of an angle is theirs: what is not changes as much as what it is given. */
    private static final float PROBE = .25F;

    /** Where each bone rests on this body, with its build. */
    final Vector3f[] rest = vectors(6);
    /** What the held things move and turn from the hand, the right one first. */
    final Vector3f[] itemAt = vectors(2);
    final Quaternionf[] itemTurn = {new Quaternionf(), new Quaternionf()};
    boolean items;

    private final Vector3f[] at = vectors(6), was = vectors(6), theirs = vectors(6);
    private final Quaternionf[] turned = turns(), before = turns();
    private final float[] whose = new float[6], bends = new float[4];
    private final Vector3f angles = new Vector3f(), probe = new Vector3f(), way = new Vector3f(), belt = new Vector3f(), neck = new Vector3f(), sole = new Vector3f();
    private final Quaternionf carried = new Quaternionf(), whole = new Quaternionf();
    private final Reach reach = new Reach();

    private static Vector3f[] vectors(int count) {
        var all = new Vector3f[count];
        for (int i = 0; i < count; i++) all[i] = new Vector3f();
        return all;
    }

    private static Quaternionf[] turns() {
        var all = new Quaternionf[6];
        for (int i = 0; i < 6; i++) all[i] = new Quaternionf();
        return all;
    }

    /** Asks for an angle, and says how much of it is theirs, from 0 to 1. */
    private float ask(Borrowed from, String bone, Quaternionf mine, Quaternionf out) {
        Reach.angles(mine, angles);
        probe.set(angles).add(PROBE, PROBE, PROBE);
        from.turn(bone, angles);
        from.turn(bone, probe);
        probe.sub(angles).div(PROBE);
        out.rotationZYX(angles.z, angles.y, angles.x);
        return Mth.clamp(1 - Math.min(probe.x, Math.min(probe.y, probe.z)), 0, 1);
    }

    /**
     * @param much  how much of theirs to show, from 0 to 1
     * @param legs  and how much of what they do with the legs
     * @param torso the length of the back and {@code leg} that of a leg, in pixels
     */
    void apply(RaceModel<?> model, ModelPart[] parts, Borrowed from, float much, float legs, float torso, float leg, RaceMotion motion) {
        items = false;
        if (much <= .001F) return;
        float size = torso / BELT;
        for (int i = 0; i < 6; i++) {
            var part = parts[i];
            was[i].set(part.x, part.y, part.z);
            before[i].rotationZYX(part.zRot, part.yRot, part.xRot);
            theirs[i].set(PERSON[i][0], PERSON[i][1], PERSON[i][2]);
            from.move(Borrowed.BONES[i], theirs[i]);
        }
        // The back first: the rest hangs from it.
        float back = ask(from, Borrowed.BONES[BODY], before[BODY], turned[BODY]);
        whose[BODY] = back;
        neck.set(theirs[BODY]).mul(size).add(rest[BODY]);
        at[BODY].set(was[BODY]).lerp(neck, back);
        carried.set(before[BODY]).slerp(new Quaternionf(), back);
        whose[HEAD] = ask(from, Borrowed.BONES[HEAD], before[HEAD], turned[HEAD]);
        turned[HEAD].set(new Quaternionf(before[HEAD]).slerp(turned[HEAD], NECK));
        at[HEAD].set(was[HEAD]).sub(was[BODY]).lerp(way.set(rest[HEAD]).sub(rest[BODY]), back).add(at[BODY]);
        for (int i = RIGHT_ARM; i < RIGHT_LEG; i++) {
            var loose = new Quaternionf(carried).conjugate().mul(before[i]);
            whose[i] = ask(from, Borrowed.BONES[i], loose, turned[i]);
            turned[i].premul(carried);
            // From the neck to the shoulder, and what they move it.
            at[i].set(was[i]).sub(was[BODY]).lerp(way.set(rest[i]).sub(rest[BODY]), back).add(at[BODY]);
            way.set(theirs[i]).sub(PERSON[i][0], PERSON[i][1], PERSON[i][2]).mul(size).rotate(carried);
            at[i].add(way);
        }
        for (int i = RIGHT_LEG; i < 6; i++) whose[i] = ask(from, Borrowed.BONES[i], before[i], turned[i]);
        legs *= Math.min(whose[RIGHT_LEG], whose[RIGHT_LEG + 1]);

        // Their hips go wherever the back ends; those that keep walking hold the back over them.
        belt.set(0, torso, 0).rotate(turned[BODY]).add(at[BODY]);
        way.set(0, torso, 0).rotate(before[BODY]).add(was[BODY]).sub(belt).mul(1 - legs);
        belt.add(way);
        for (int i = HEAD; i < RIGHT_LEG; i++) at[i].add(way);
        for (int i = RIGHT_LEG; i < 6; i++) {
            way.set(0, BELT, 0).rotate(turned[BODY]).add(theirs[BODY]);
            theirs[i].sub(way).sub(PERSON[i][0], PERSON[i][1] - BELT, PERSON[i][2]).mul(size);
            way.set(rest[i]).sub(rest[BODY]).sub(0, torso, 0).add(theirs[i]).add(belt);
            at[i].set(was[i]).lerp(way, legs);
            turned[i].set(new Quaternionf(before[i]).slerp(turned[i], legs));
        }

        // The whole of them leans with the eyes, about the belt; their legs already lean back as much.
        angles.set(0);
        from.turn(Borrowed.WHOLE, angles);
        // That one is turned before the model is stood on its feet: up is up.
        whole.rotationZYX(angles.z, -angles.y, -angles.x);
        for (int i = HEAD; i < 6; i++) {
            if (i >= RIGHT_LEG) {
                if (legs > 0) turned[i].set(new Quaternionf(turned[i]).slerp(new Quaternionf(whole).mul(turned[i]), legs));
                continue;
            }
            at[i].sub(belt).rotate(whole).add(belt);
            if (i != HEAD) turned[i].premul(whole);
        }

        bends[0] = model.rightElbow.xRot;
        bends[1] = model.leftElbow.xRot;
        bends[2] = model.rightKnee.xRot;
        bends[3] = model.leftKnee.xRot;
        for (int side = 0; side < 2; side++) {
            float w = whose[RIGHT_ARM + side], give = .5F * ELBOW * w;
            // The elbow goes back what the hand comes forward, so what it holds still points where they want.
            turned[RIGHT_ARM + side].rotateX(give);
            var elbow = side == 0 ? model.rightElbow : model.leftElbow;
            elbow.xRot = Mth.lerp(much, bends[side], bends[side] * (1 - w) - 2 * give);
            elbow.yRot *= 1 - w * much;
            var hand = side == 0 ? model.rightHand : model.leftHand;
            float grip = side == 0 ? motion.rightGrip : motion.leftGrip;
            grip = Mth.lerp(much, grip, grip * (1 - w) + give);
            hand.xRot = Mth.clamp(grip, -1.1F, .45F);
            if (side == 0) motion.rightGrip = grip;
            else motion.leftGrip = grip;
            itemAt[side].set(0);
            from.move(Borrowed.HELD[side], itemAt[side]);
            itemAt[side].mul(much);
            angles.set(0);
            from.turn(Borrowed.HELD[side], angles);
            itemTurn[side].identity().slerp(new Quaternionf().rotationZYX(angles.z, angles.y, angles.x), much);
        }
        items = true;
        if (legs > 0) stand(model, parts, legs, leg, much);
        for (int i = 0; i < 6; i++) put(parts[i], was[i].lerp(at[i], much), before[i].slerp(turned[i], much));
        // The toes of a big boot would dig into the ground in a long step.
        float dug = legs > 0 ? (24 - model.lowestSole()) * legs * much : 0;
        if (dug < 0) for (var part : parts) part.y += dug;
    }

    private static void put(ModelPart part, Vector3f at, Quaternionf turn) {
        var angles = Reach.angles(turn, new Vector3f());
        part.setPos(at.x, at.y, at.z);
        part.setRotation(angles.x, angles.y, angles.z);
    }

    /** Their legs never bend: lets the hips down until both feet are on the ground, unless one is well up in a stride. */
    private void stand(RaceModel<?> model, ModelPart[] parts, float legs, float leg, float much) {
        float ground = 24, low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (int i = RIGHT_LEG; i < 6; i++) {
            float up = ground - sole.set(0, leg, 0).rotate(turned[i]).add(at[i]).y;
            low = Math.min(low, up);
            high = Math.max(high, up);
        }
        float sink = low + Math.min(high - low, leg * .22F) + leg * (1 - Mth.cos(KNEE));
        for (var place : at) place.y += sink * legs;
        for (int side = 0; side < 2; side++) {
            int i = RIGHT_LEG + side;
            var knee = side == 0 ? model.rightKnee : model.leftKnee;
            sole.set(0, leg, 0).rotate(turned[i]).add(at[i]);
            sole.y = Math.min(sole.y, ground);
            // The knee points where the toes do.
            way.set(0, 0, -1).rotate(turned[i]).add(0, 0, -.25F);
            reach.solve(at[i], sole, way, new Vector3f(knee.x, knee.y, knee.z), new Vector3f(0, leg, 0), false, 0);
            var bent = new Quaternionf(reach.turn).rotateY(Mth.PI);
            turned[i].slerp(bent, legs);
            knee.xRot = Mth.lerp(much, bends[2 + side], Mth.lerp(legs, bends[2 + side], -reach.bend));
        }
    }
}
