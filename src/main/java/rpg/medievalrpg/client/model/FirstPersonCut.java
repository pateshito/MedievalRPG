package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

/**
 * Without Better Combat the game has a single swing before the eyes, from right to left. These are the one that comes back and
 * the one with the point, for a weapon to take turns as the body does. They move what the game draws, which stays its own.
 */
public final class FirstPersonCut {
    /** Blocks aside, up and back; degrees the blade tips back, turns to the left and leans to the left. */
    private static final Curve BACK = curve(
            0, 0, 0, 0, 0, 0, 0,
            .20F, -.34F, .02F, -.08F, -58, 52, 26,
            .46F, .02F, .07F, -.14F, -74, -26, -14,
            .62F, .16F, .02F, -.04F, -56, -52, -22,
            1, 0, 0, 0, 0, 0, 0),
            POINT = curve(
            0, 0, 0, 0, 0, 0, 0,
            .17F, .03F, .01F, .14F, -48, 6, 0,
            .38F, -.24F, .15F, -.46F, -80, 9, 0,
            .52F, -.25F, .15F, -.48F, -80, 9, 0,
            1, 0, 0, 0, 0, 0, 0);
    private static final float LENGTH = 8;
    private static final float[] TO = new float[6];

    private FirstPersonCut() {}

    private static Curve curve(float... rows) {
        int n = rows.length / 7;
        var at = new float[n];
        var poses = new float[n][];
        for (int i = 0; i < n; i++) {
            at[i] = rows[7 * i];
            poses[i] = java.util.Arrays.copyOfRange(rows, 7 * i + 1, 7 * i + 7);
        }
        return new Curve(at, poses, false);
    }

    /** Moves the weapon as the blow being given does; false if that one is the game's own swing. */
    public static boolean apply(PoseStack pose, AbstractClientPlayer player, String key, float partialTick, boolean off, boolean left) {
        var state = FirstPersonFists.read(player, key, partialTick);
        if (state.strike == null || state.working || state.strikeOff != off) return false;
        // Better Combat has just shown it whole.
        if (state.lentBlow) return true;
        var curve = switch (state.strike) {
            case CUT_BACK, CUT_RISING, UPSWING -> BACK;
            case THRUST, LUNGE, STAB_LOW -> POINT;
            default -> null;
        };
        if (curve == null) return false;
        if (state.strikeAge >= LENGTH) return true;
        curve.sample(state.strikeAge / LENGTH, TO);
        turn(pose, left ? -1 : 1, TO);
        return true;
    }

    /** The staff goes across to ward off. {@code raised}: from 0 to 1. */
    public static void guard(PoseStack pose, float raised, boolean left) {
        float w = Mth.clamp(raised, 0, 1);
        w = w * w * (3 - 2 * w);
        turn(pose, left ? -1 : 1, new float[] {-.42F * w, .26F * w, -.10F * w, 0, 20 * w, 68 * w});
    }

    /** About the place where the game has the hand. */
    private static void turn(PoseStack pose, float side, float[] to) {
        pose.translate(side * (.56F + to[0]), -.52F + to[1], -.72F + to[2]);
        pose.mulPose(Axis.YP.rotationDegrees(side * to[4]));
        pose.mulPose(Axis.XP.rotationDegrees(to[3]));
        pose.mulPose(Axis.ZP.rotationDegrees(side * to[5]));
        pose.translate(-side * .56F, .52F, .72F);
    }
}
