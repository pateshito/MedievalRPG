package rpg.medievalrpg.client.model;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Bends an arm so that its fist ends where it is wanted. In model pixels, with y downwards as the bones have it: an arm at rest
 * hangs along +y and its forearm folds towards -z.
 */
final class Reach {
    final Quaternionf turn = new Quaternionf();
    final Vector3f shoulder = new Vector3f();
    /** Of the elbow, as the bone wants it: never positive. */
    float bend;
    /** How far from its goal the fist stayed. */
    float missed;

    private final Vector3f goal = new Vector3f(), way = new Vector3f(), side = new Vector3f(), upper = new Vector3f(), fore = new Vector3f(), palm = new Vector3f();
    private final Matrix3f axes = new Matrix3f();

    /**
     * @param from  the shoulder; with {@code follow} it goes after a fist that is too far, as a shoulder does in a blow, and the more {@code fold} the sooner
     * @param pole  where the elbow points to
     * @param elbow the joint and {@code fist} the middle of the closed hand, both from the shoulder of an arm at rest
     */
    void solve(Vector3f from, Vector3f to, Vector3f pole, Vector3f elbow, Vector3f fist, boolean follow, float fold) {
        float first = elbow.length(), second = fist.distance(elbow);
        goal.set(to);
        // The fist is a little off the line of the bones: aim, see where it falls and correct.
        for (int i = 0; i < 3; i++) {
            shoulder.set(from);
            way.set(goal).sub(shoulder);
            float far = Math.max(way.length(), .001F), most = (first + second) * (.998F - .36F * fold);
            way.div(far);
            if (far > most) {
                if (follow) shoulder.fma(far - most, way);
                far = most;
            }
            far = Math.max(far, Math.abs(first - second) + .05F);
            float along = (first * first - second * second + far * far) / (2 * far), out = (float) Math.sqrt(Math.max(0, first * first - along * along));
            side.set(pole).fma(-pole.dot(way), way);
            if (side.lengthSquared() < 1e-6F) side.set(0, 0, 1).fma(-way.z, way);
            side.normalize();
            upper.set(way).mul(along).fma(out, side).normalize();
            fore.set(way).mul(far).fma(-first, upper).normalize();
            float folded = Math.clamp(upper.dot(fore), -1, 1);
            bend = -(float) Math.acos(folded);
            var front = axes.getColumn(2, new Vector3f()).set(fore).fma(-folded, upper);
            if (front.lengthSquared() < 1e-6F) front.set(side).negate().fma(side.dot(upper), upper);
            front.normalize().negate();
            var right = new Vector3f(upper).cross(front);
            axes.set(right, upper, front);
            turn.setFromNormalized(axes);
            palm.set(fist).sub(elbow).rotateX(bend).add(elbow).rotate(turn).add(shoulder);
            missed = palm.distance(to);
            goal.add(to).sub(palm);
        }
    }

    /** The angles of a bone that turns as {@code turn} does. The function of JOML 1.10.5 for this is wrong as soon as two of them count. */
    static Vector3f angles(Quaternionf turn, Vector3f out) {
        float x = turn.x, y = turn.y, z = turn.z, w = turn.w;
        float side = Math.clamp(2 * (w * y - x * z), -1, 1);
        return out.set(Math.atan2(y * z + w * x, .5F - x * x - y * y), Math.asin(side), Math.atan2(x * y + w * z, .5F - y * y - z * z));
    }

    /** The middle of the fist, where it ended. */
    Vector3f palm() {
        return palm;
    }
}
