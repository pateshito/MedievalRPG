package rpg.medievalrpg.dragon;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EntityAttachments;
import net.minecraft.world.entity.EntityDimensions;

/**
 * The stages of the life of a dragon. 0 is what comes out of the egg, that nobody rides; the wild ones are found from 1 to 4.
 * The same bodies serve the wild ones and those that somebody has raised.
 */
public final class DragonStage {
    public static final int CUB = 0, YOUNG = 1, LAST = 4;
    /** Blocks for every 16 pixels of its body, the same as in tools/dragon_art.py: the last one has twenty-five from its snout to its tail. */
    private static final float[] SIZE = {0.42F, 0.65F, 1, 1.4F, 1.9F};
    /** How strong the wild ones are. */
    private static final double[] HEALTH = {40, 90, 165, 250, 340}, DAMAGE = {4, 6, 8, 10, 12}, ARMOR = {0, 2, 4, 6, 8};
    private static final int[] XP = {0, 120, 260, 450, 700};
    /** Out of a hundred, how many of the wild ones are in each stage. */
    private static final int[] ODDS = {0, 40, 30, 20, 10};
    private static final float WIDE = 5.5F / 1.9F, HIGH = 5.6F / 1.9F;

    private DragonStage() {}

    static int check(int stage) {
        return Math.clamp(stage, YOUNG, LAST);
    }

    public static float size(int stage) {
        return SIZE[stage];
    }

    /** How large it is beside the greatest, from 0 to 1. */
    static float part(int stage) {
        return SIZE[stage] / SIZE[LAST];
    }

    static double health(int stage) {
        return HEALTH[stage];
    }

    static double damage(int stage) {
        return DAMAGE[stage];
    }

    static double armor(int stage) {
        return ARMOR[stage];
    }

    static int xp(int stage) {
        return XP[stage];
    }

    static int any(RandomSource random) {
        int pick = random.nextInt(100);
        for (int stage = LAST; stage > YOUNG; stage--) if ((pick -= ODDS[stage]) < 0) return stage;
        return YOUNG;
    }

    /** The room that a body of {@code size} takes, and where the two who ride it sit. The numbers are the pixels of the saddle. */
    public static EntityDimensions room(float size, int stage) {
        double thick = Math.max(1, Math.round(2 / SIZE[Math.max(YOUNG, stage)])), behind = new double[]{10, 10, 5, 3.5, 3.5}[stage];
        return EntityDimensions.scalable(WIDE * size, HIGH * size).withEyeHeight(HIGH * 0.9F * size).withAttachments(EntityAttachments.builder()
                .attach(EntityAttachment.PASSENGER, 0, (float) (51 + thick) / 16 * size, 6F / 16 * size).attach(EntityAttachment.PASSENGER, 0, 47F / 16 * size, (float) -behind / 16 * size));
    }
}
