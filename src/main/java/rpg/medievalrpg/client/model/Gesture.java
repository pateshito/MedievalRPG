package rpg.medievalrpg.client.model;

import net.minecraft.util.Mth;

import static rpg.medievalrpg.client.model.Joints.*;

/** What someone does now and then while standing about. Those that need the hands are only made with both of them free. */
enum Gesture {
    LOOK_AROUND(false, 70), GAZE(false, 110), PEEK(false, 60), CRACK_NECK(false, 46), SNIFF(false, 56),
    STRETCH(true, 70), SCRATCH_HEAD(true, 56), HANDS_ON_HIPS(true, 130), HAIR(true, 60), HAND_ON_HEART(true, 80),
    HANDS_BEHIND(true, 150), CROSS_ARMS(true, 150), KNUCKLES(true, 60), BEARD(true, 80), BELT(true, 60), RUB_HANDS(true, 70),
    POUND_CHEST(true, 52), SCRATCH_EAR(true, 54);

    final boolean hands;
    final int ticks;

    Gesture(boolean hands, int ticks) {
        this.hands = hands;
        this.ticks = ticks;
    }

    private static void arm(float[] p, int arm, float x, float y, float z, float elbow, float twist, float w) {
        float side = arm == RIGHT_ARM ? 1 : -1;
        p[arm] += (x - p[arm]) * w;
        p[arm + 1] += (side * y - p[arm + 1]) * w;
        p[arm + 2] += (side * z - p[arm + 2]) * w;
        p[arm + ELBOW] += (elbow - p[arm + ELBOW]) * w;
        p[arm + TWIST] += (side * twist - p[arm + TWIST]) * w;
    }

    /** Adds the gesture to a standing pose. {@code time} is in ticks since it began. */
    void apply(float[] p, float time) {
        float in = Mth.clamp(time / 11, 0, 1), out = Mth.clamp((ticks - time) / 13, 0, 1);
        float w = Math.min(in, out);
        w = w * w * (3 - 2 * w);
        float t = time / ticks;
        switch (this) {
            case LOOK_AROUND -> {
                float look = Mth.sin(t * Mth.TWO_PI);
                p[HEAD_Y] += .62F * look * w;
                p[TURN] += .16F * look * w;
            }
            case GAZE -> {
                p[HEAD_X] -= .24F * w;
                p[HEAD_Y] += .22F * Mth.sin(t * Mth.PI) * w;
                p[LEAN] -= .04F * w;
            }
            case PEEK -> {
                p[HEAD_Y] -= .95F * w;
                p[TURN] -= .28F * w;
                p[LEAN] += .07F * w;
                p[HEAD_X] += .08F * w;
            }
            case CRACK_NECK -> {
                float tip = Mth.sin(t * Mth.TWO_PI);
                p[HEAD_Z] += .46F * tip * w;
                p[ROLL] += .05F * tip * w;
                p[RIGHT_ARM + 2] += .10F * w;
                p[LEFT_ARM + 2] -= .10F * w;
            }
            case SNIFF -> {
                p[HEAD_X] -= (.30F + .05F * Mth.sin(time * 1.5F)) * w;
                p[HEAD_Y] += .30F * Mth.sin(t * 9) * w;
            }
            case STRETCH -> {
                arm(p, RIGHT_ARM, -2.85F, 0, -.34F, -.55F, 0, w);
                arm(p, LEFT_ARM, -2.75F, 0, -.38F, -.75F, 0, w);
                p[LEAN] -= .17F * w;
                p[HEAD_X] -= .22F * w;
            }
            case SCRATCH_HEAD -> {
                arm(p, RIGHT_ARM, -2.35F, -.18F, .38F + .05F * Mth.sin(time * 1.3F), -1.72F, -.35F, w);
                p[HEAD_Z] += .13F * w;
                p[HEAD_X] += .12F * w;
            }
            case HANDS_ON_HIPS -> {
                arm(p, RIGHT_ARM, .34F, 0, .74F, -1.42F, -1.16F, w);
                arm(p, LEFT_ARM, .34F, 0, .74F, -1.42F, -1.16F, w);
                p[LEAN] -= .05F * w;
            }
            case HAIR -> {
                arm(p, LEFT_ARM, -2.05F, .10F, .42F, -1.78F + .16F * Mth.sin(t * 14), -.20F, w);
                p[HEAD_Z] -= .15F * w;
                p[HEAD_Y] -= .16F * w;
            }
            case HAND_ON_HEART -> {
                arm(p, RIGHT_ARM, -.72F, -.24F, .06F, -1.62F, -.92F, w);
                p[LEAN] += .13F * Mth.sin(t * Mth.PI) * w;
                p[HEAD_X] += .22F * Mth.sin(t * Mth.PI) * w;
            }
            case HANDS_BEHIND -> {
                arm(p, RIGHT_ARM, .62F, 0, .16F, -.62F, -1.55F, w);
                arm(p, LEFT_ARM, .62F, 0, .16F, -.62F, -1.55F, w);
                p[LEAN] -= .04F * w;
            }
            case CROSS_ARMS -> {
                arm(p, RIGHT_ARM, -.74F, -.18F, .10F, -1.62F, -1.22F, w);
                arm(p, LEFT_ARM, -.52F, -.18F, .10F, -1.66F, -1.24F, w);
                p[LEAN] -= .05F * w;
            }
            case KNUCKLES -> {
                float press = Mth.sin(t * 13) * .08F;
                arm(p, RIGHT_ARM, -.86F, -.30F, .16F, -1.10F + press, -.60F, w);
                arm(p, LEFT_ARM, -.86F, -.30F, .16F, -1.10F - press, -.60F, w);
                p[HEAD_X] += .16F * w;
            }
            case BEARD -> {
                arm(p, RIGHT_ARM, -.95F + .16F * Mth.sin(t * 16), -.30F, .10F, -1.62F, -.42F, w);
                p[HEAD_X] += .05F * w;
                p[HEAD_Z] += .07F * w;
            }
            case BELT -> {
                float tug = .10F * Mth.sin(t * 12);
                arm(p, RIGHT_ARM, .10F - tug, -.10F, .34F, -1.02F, -.72F, w);
                arm(p, LEFT_ARM, .10F - tug, -.10F, .34F, -1.02F, -.72F, w);
                p[LEAN] -= .08F * w;
            }
            case RUB_HANDS -> {
                float rub = .13F * Mth.sin(time * .95F);
                arm(p, RIGHT_ARM, -.70F + rub, -.34F, .10F, -1.28F, -.50F, w);
                arm(p, LEFT_ARM, -.70F - rub, -.34F, .10F, -1.28F, -.50F, w);
                p[LEAN] += .08F * w;
                p[HEAD_Z] += .10F * Mth.sin(time * .22F) * w;
            }
            case POUND_CHEST -> {
                float beat = Mth.sin(time * .62F);
                arm(p, RIGHT_ARM, -.80F, -.02F + .30F * Math.max(0, beat), .34F, -1.86F, -.95F, w);
                arm(p, LEFT_ARM, -.80F, -.02F + .30F * Math.max(0, -beat), .34F, -1.86F, -.95F, w);
                p[LEAN] -= .13F * w;
                p[HEAD_X] -= .14F * w;
            }
            case SCRATCH_EAR -> {
                arm(p, RIGHT_ARM, -2.45F, .10F, .52F, -1.85F + .22F * Mth.sin(time * 1.7F), -.20F, w);
                p[HEAD_Z] -= .34F * w;
                p[HEAD_X] += .08F * w;
            }
        }
    }
}
