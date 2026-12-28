package rpg.medievalrpg.client.model;

/**
 * A whole pose as a row of numbers, so poses can be blended: angles in radians, displacements in model pixels. Arms hang
 * down at zero; a negative x raises them forward and a negative elbow folds the forearm. For the right arm a positive y
 * or z opens outwards (with the arm above the head, a negative z does) and a negative twist folds the forearm towards the chest; the left arm is its mirror image.
 */
final class Joints {
    static final int LEAN = 0, TURN = 1, ROLL = 2;
    /** Displacement of the whole body. The feet are put on the ground first, so a negative Y is a leap. */
    static final int X = 3, Y = 4, Z = 5;
    /** Added to the direction the character is looking in. */
    static final int HEAD_X = 6, HEAD_Y = 7, HEAD_Z = 8;
    /** The hips turn against the shoulders; only the legs show it. */
    static final int HIPS = 9;
    /** An arm: x, y, z, elbow, twist of the forearm, and how far the hand and what it holds bend at the wrist. */
    static final int RIGHT_ARM = 10, LEFT_ARM = 16;
    static final int ELBOW = 3, TWIST = 4, GRIP = 5;
    /** A leg: x, y, z, knee. */
    static final int RIGHT_LEG = 22, LEFT_LEG = 26;
    static final int KNEE = 3;
    /** How far what each hand holds is turned about its own length, for the edge to go first: positive, towards the other hand. */
    static final int RIGHT_EDGE = 30, LEFT_EDGE = 31;
    static final int SIZE = 32;
    /** How a key pose is reached: gently, speeding up into the blow, or slowing down after it. */
    static final int SOFT = 0, HIT = 1, EASE = 2;

    private Joints() {}

    static void blend(float[] pose, float[] other, float amount) {
        for (int i = 0; i < SIZE; i++) pose[i] += (other[i] - pose[i]) * amount;
    }

    static void blend(float[] pose, float[] other, int from, int count, float amount) {
        for (int i = from; i < from + count; i++) pose[i] += (other[i] - pose[i]) * amount;
    }

    /** Swaps left and right. */
    static void mirror(float[] pose) {
        for (int i : new int[]{TURN, ROLL, X, HEAD_Y, HEAD_Z, HIPS}) pose[i] = -pose[i];
        for (int i = 0; i < 6; i++) {
            float sign = i == 1 || i == 2 || i == TWIST ? -1 : 1, right = pose[RIGHT_ARM + i];
            pose[RIGHT_ARM + i] = sign * pose[LEFT_ARM + i];
            pose[LEFT_ARM + i] = sign * right;
        }
        float edge = pose[RIGHT_EDGE];
        pose[RIGHT_EDGE] = -pose[LEFT_EDGE];
        pose[LEFT_EDGE] = -edge;
        for (int i = 0; i < 4; i++) {
            float sign = i == 1 || i == 2 ? -1 : 1, right = pose[RIGHT_LEG + i];
            pose[RIGHT_LEG + i] = sign * pose[LEFT_LEG + i];
            pose[LEFT_LEG + i] = sign * right;
        }
    }
}
