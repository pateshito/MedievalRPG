package rpg.medievalrpg.client.model;

/**
 * Goes through a row of poses without ever stopping dead at one: every number speeds up and slows down smoothly, and turns
 * back only where the poses do (monotone cubics, so nothing overshoots).
 */
final class Curve {
    private final float[] at;
    private final float[][] poses, slopes;
    private final boolean loop;

    Curve(float[] at, float[][] poses, boolean loop) {
        this.loop = loop;
        int n = poses.length;
        if (loop) {
            // One pose more at each end, from the turns before and after.
            var times = new float[n + 3];
            var all = new float[n + 3][];
            for (int i = 0; i < n + 3; i++) {
                int turn = Math.floorDiv(i - 1, n), which = Math.floorMod(i - 1, n);
                times[i] = at[which] + turn;
                all[i] = poses[which];
            }
            at = times;
            poses = all;
            n += 3;
        }
        this.at = at;
        this.poses = poses;
        slopes = new float[n][poses[0].length];
        for (int j = 0; j < poses[0].length; j++) for (int i = 1; i < n - 1; i++) {
            float before = at[i] - at[i - 1], after = at[i + 1] - at[i];
            float in = (poses[i][j] - poses[i - 1][j]) / before, out = (poses[i + 1][j] - poses[i][j]) / after;
            if (in * out <= 0) continue;
            float w1 = 2 * after + before, w2 = after + 2 * before;
            slopes[i][j] = (w1 + w2) / (w1 / in + w2 / out);
        }
    }

    /** {@code count} numbers from {@code from}, at {@code when} from 0 to 1. */
    void sample(float when, float[] out, int from, int count) {
        if (loop) when -= (float) Math.floor(when);
        int n = at.length, i = 0;
        while (i < n - 2 && at[i + 1] <= when) i++;
        float span = at[i + 1] - at[i], t = Math.clamp((when - at[i]) / span, 0, 1), t2 = t * t, t3 = t2 * t;
        float h1 = t3 - 2 * t2 + t, h2 = 3 * t2 - 2 * t3, h3 = t3 - t2;
        for (int j = from; j < from + count; j++) {
            out[j] = poses[i][j] + (poses[i + 1][j] - poses[i][j]) * h2 + span * (h1 * slopes[i][j] + h3 * slopes[i + 1][j]);
        }
    }

    void sample(float when, float[] out) {
        sample(when, out, 0, poses[0].length);
    }
}
