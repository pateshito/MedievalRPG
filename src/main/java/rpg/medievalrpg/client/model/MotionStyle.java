package rpg.medievalrpg.client.model;

import java.util.Locale;

import static rpg.medievalrpg.client.model.Gesture.*;
import static rpg.medievalrpg.client.model.Move.*;

/**
 * How each race and sex carries itself: standing, walking and running are three separate rows, so running is a movement
 * of its own and not a faster walk, and each one fights with its own blows. To retouch a character, change its numbers
 * here and look at the result with {@code ./gradlew motionPreview}.
 */
enum MotionStyle {
    /** At ease, with an even step. Runs like an athlete, driving the elbows. */
    HUMAN_MALE(1, .045F, .8F,
            //   cadence stride reach  lift crouch bounce sway spread toes   lean   nod  twist  roll  head    swing   lag elbow  pump  open carry cross
            new Gait(  0,    0,    0,    0,  .04F,    0,   0, .055F, .12F,  .00F,    0,    0,    0,   0,      0,    0, .16F,    0, .08F, .03F,   0),
            new Gait(.86F, .58F, .05F, .72F,  .05F, .20F,.50F, .030F, .08F,  .05F, .015F, .13F, .030F,  0,   .50F, .15F, .24F, .24F, .08F, .00F, .08F),
            new Gait(.95F, .96F, .28F,1.45F,  .16F,2.20F,.35F, .020F, .02F,  .31F, .030F, .28F, .040F,-.05F, .92F, .05F,1.38F, .34F, .14F,-.12F, .30F),
            1, blows(CUT_DOWN, CUT_BACK, THRUST), blows(CHOP, SWEEP), blows(JAB, CROSS, HOOK),
            LOOK_AROUND, STRETCH, SCRATCH_HEAD, HANDS_ON_HIPS),
    /** Light on the feet, weight on one hip. Runs with high knees and the arms close. */
    HUMAN_FEMALE(1, .050F, .7F,
            new Gait(  0,    0,    0,    0,  .03F,    0,   0, .015F, .07F, -.01F,    0,    0,    0,   0,      0,    0, .24F,    0, .11F, .04F,   0),
            new Gait(.92F, .56F, .02F, .66F,  .03F, .25F,.95F,-.005F, .03F,  .02F, .010F, .11F,-.055F,-.02F, .40F, .20F, .32F, .18F, .15F, .02F, .10F),
            new Gait(1.0F, .92F, .36F,1.58F,  .10F,2.70F,.50F,-.005F, .00F,  .21F, .020F, .32F,-.050F,-.03F, .72F, .05F,1.68F, .26F, .22F,-.05F, .34F),
            .94F, blows(CUT_FLAT, CUT_RISING, THRUST), blows(SWEEP, CHOP), blows(JAB, CROSS, KICK),
            HANDS_ON_HIPS, HAIR, LOOK_AROUND, STRETCH),
    /** Upright and unhurried. Covers the ground in long, weightless strides. */
    ELF_MALE(1, .034F, .5F,
            new Gait(  0,    0,    0,    0,  .00F,    0,   0, .010F, .10F, -.04F,    0,    0,    0,-.05F,     0,    0, .12F,    0, .06F,-.05F,   0),
            new Gait(.78F, .62F, .02F, .50F,  .00F, .10F,.15F, .005F, .05F, -.04F, .000F, .07F, .010F,-.05F, .30F, .25F, .18F, .12F, .07F,-.05F, .04F),
            new Gait(.82F,1.12F, .20F,1.28F,  .04F,3.80F,.10F, .000F, .00F,  .15F, .010F, .17F, .020F,-.03F, .66F, .10F, .72F, .34F, .13F,-.15F, .12F),
            .92F, blows(THRUST, CUT_RISING, CUT_FLAT), blows(SWEEP, CUT_RISING), blows(PALM, KNIFE_HAND, KICK),
            GAZE, HAND_ON_HEART, LOOK_AROUND, HANDS_BEHIND),
    /** Glides with the wrists loose. Runs like a deer, the arms trailing open behind. */
    ELF_FEMALE(1, .036F, .55F,
            new Gait(  0,    0,    0,    0,  .00F,    0,   0,-.015F, .06F, -.04F,    0,    0,    0,-.06F,     0,    0, .34F,    0, .13F, .05F, .05F),
            new Gait(.80F, .60F, .00F, .52F,  .00F, .35F,.55F,-.035F, .02F, -.05F, .000F, .06F,-.035F,-.07F, .24F, .35F, .46F, .10F, .20F, .08F, .02F),
            new Gait(.80F,1.18F, .24F,1.36F,  .02F,4.60F,.15F,-.015F, .00F,  .12F, .020F, .20F,-.020F,-.05F, .34F, .30F, .42F, .12F, .50F,-.62F, .00F),
            .86F, blows(CUT_RISING, CUT_BACK, THRUST), blows(CUT_RISING, SWEEP), blows(KNIFE_HAND, KICK, PALM),
            GAZE, HAIR, HAND_ON_HEART, HANDS_BEHIND),
    /** Stalks with the knees bent. Runs bent double, the arms swept back. */
    DARK_ELF_MALE(1, .040F, .5F,
            new Gait(  0,    0,    0,    0,  .20F,    0,   0, .045F, .10F,  .10F,    0,    0,    0, .05F,     0,    0, .42F,    0, .12F, .04F, .10F),
            new Gait(.84F, .58F, .08F, .60F,  .24F, .00F,.30F,-.020F, .00F,  .19F, .010F, .13F, .020F, .05F, .32F, .20F, .56F, .12F, .15F, .00F, .14F),
            new Gait(1.0F,1.08F, .40F,1.42F,  .34F,1.20F,.15F, .000F, .00F,  .78F, .020F, .08F, .020F, .00F, .07F, .00F, .16F, .04F, .26F,-1.12F,.00F),
            .80F, blows(STAB_LOW, CUT_BACK, STAB_OVER), blows(CUT_BACK, CHOP), blows(KNIFE_HAND, KNEE, HOOK),
            PEEK, CROSS_ARMS, LOOK_AROUND, KNUCKLES),
    /** One foot in front of the other, hips swinging. Runs low, one arm guarding the chest and the other ready behind. */
    DARK_ELF_FEMALE(1, .042F, .55F,
            new Gait(  0,    0,    0,    0,  .08F,    0,   0,-.010F, .04F,  .02F,    0,    0,    0, .02F,     0,    0, .40F,    0, .13F, .02F, .08F),
            new Gait(.86F, .60F, .04F, .56F,  .08F, .15F,1.1F,-.080F, .00F,  .06F, .010F, .15F,-.080F, .00F, .36F, .30F, .34F, .16F, .15F, .00F, .10F),
            new Gait(1.02F,1.04F,.40F,1.42F,  .28F,1.60F,.40F,-.045F, .00F,  .60F, .020F, .14F,-.040F, .00F, .10F, .00F, .30F, .05F, .22F,-.80F, .00F),
            .78F, blows(CUT_BACK, STAB_OVER, CUT_FLAT), blows(CUT_BACK, SWEEP), blows(KNEE, KNIFE_HAND, CROSS),
            HANDS_ON_HIPS, PEEK, HAIR, CROSS_ARMS),
    /** Waddles with the elbows out. Charges head down like a boulder. */
    DWARF_MALE(1.4F, .044F, 1,
            new Gait(  0,    0,    0,    0,  .08F,    0,   0, .125F, .24F, -.02F,    0,    0,    0,   0,      0,    0, .48F,    0, .24F, .02F, .10F),
            new Gait(1.20F,.54F, .06F, .58F,  .08F, .30F,1.3F, .105F, .24F,  .03F, .030F, .18F, .130F, .00F, .46F, .10F, .58F, .16F, .28F, .02F, .08F),
            new Gait(1.40F,.84F, .30F,1.20F,  .20F,1.50F,1.1F, .095F, .16F,  .42F, .060F, .32F, .140F, .06F, .78F, .05F,1.20F, .30F, .40F,-.05F, .20F),
            1.12F, blows(CLEAVE, UPSWING, CUT_FLAT), blows(CLEAVE, UPSWING, SWEEP), blows(HOOK, UPPERCUT, HEADBUTT),
            BEARD, BELT, CROSS_ARMS, STRETCH),
    /** Brisk and businesslike, marching with the fists. */
    DWARF_FEMALE(1.25F, .048F, .9F,
            new Gait(  0,    0,    0,    0,  .05F,    0,   0, .070F, .15F, -.02F,    0,    0,    0,   0,      0,    0, .46F,    0, .19F, .02F, .08F),
            new Gait(1.26F,.54F, .06F, .66F,  .05F, .50F,1.0F, .050F, .12F,  .03F, .020F, .19F,-.060F, .00F, .60F, .10F, .80F, .32F, .19F,-.02F, .12F),
            new Gait(1.44F,.86F, .35F,1.34F,  .14F,2.20F,.70F, .040F, .06F,  .26F, .040F, .36F,-.060F, .00F,1.00F, .00F,1.50F, .36F, .22F,-.10F, .26F),
            1.05F, blows(SWEEP, CUT_DOWN, UPSWING), blows(SWEEP, CLEAVE, UPSWING), blows(CROSS, UPPERCUT, SHOULDER),
            HANDS_ON_HIPS, HAIR, BELT, LOOK_AROUND),
    /** Never still: scampers half crouched, and flees with the arms in the air. */
    GOBLIN_MALE(.6F, .085F, 1.1F,
            new Gait(  0,    0,    0,    0,  .52F,    0,   0, .090F, .24F,  .32F,    0,    0,    0,-.04F,     0,    0, .50F,    0, .18F, .22F, .12F),
            new Gait(1.36F,.60F, .10F, .95F,  .50F, .90F,.60F, .070F, .20F,  .36F, .050F, .22F, .090F,-.05F, .66F, .40F, .50F, .36F, .22F, .22F, .16F),
            new Gait(1.56F,.98F, .32F,1.52F,  .46F,2.60F,.60F, .070F, .10F,  .46F, .080F, .26F, .110F,-.05F, .30F, .00F, .40F, .20F, .30F,2.45F, .00F),
            .72F, blows(STAB_OVER, FLURRY, STAB_LOW), blows(CHOP, CUT_BACK), blows(SCRATCH, HEADBUTT, KICK),
            RUB_HANDS, SCRATCH_HEAD, LOOK_AROUND, PEEK),
    /** Tiptoes with the hands together before the chest, as if plotting. */
    GOBLIN_FEMALE(.6F, .080F, 1,
            new Gait(  0,    0,    0,    0,  .40F,    0,   0, .015F, .06F,  .26F,    0,    0,    0,-.04F,     0,    0,1.55F,    0, .06F, .38F, .38F),
            new Gait(1.40F,.48F, .16F,1.12F,  .40F, .90F,.35F,-.005F, .04F,  .29F, .030F, .13F, .050F,-.04F, .12F, .30F,1.62F, .10F, .08F, .42F, .34F),
            new Gait(1.60F,.92F, .38F,1.56F,  .42F,3.00F,.30F, .000F, .00F,  .48F, .060F, .20F, .060F,-.03F, .36F, .10F,1.72F, .30F, .12F, .36F, .32F),
            .70F, blows(STAB_LOW, CUT_BACK, FLURRY), blows(CUT_BACK, CHOP), blows(SCRATCH, KICK, SCRATCH),
            RUB_HANDS, PEEK, HAIR, LOOK_AROUND),
    /** Swaggers, shoulders first and arms away from the body. Charges like a bull. */
    ORC_MALE(1.7F, .040F, 1.2F,
            new Gait(  0,    0,    0,    0,  .16F,    0,   0, .135F, .20F,  .16F,    0,    0,    0,-.03F,     0,    0, .50F,    0, .32F, .10F, .16F),
            new Gait(.80F, .58F, .05F, .58F,  .16F, .20F,1.1F, .110F, .20F,  .21F, .030F, .30F, .115F,-.03F, .46F, .25F, .54F, .22F, .38F, .10F, .18F),
            new Gait(.96F,1.00F, .30F,1.25F,  .30F,1.80F,.90F, .090F, .12F,  .74F, .070F, .32F, .120F,-.05F, .76F, .15F,1.05F, .36F, .54F, .05F, .30F),
            1.16F, blows(SWEEP, CLEAVE, CUT_DOWN), blows(CLEAVE, SWEEP, UPSWING), blows(HAYMAKER, BACKFIST, SHOULDER),
            CRACK_NECK, CROSS_ARMS, KNUCKLES, POUND_CHEST),
    /** Head high and a hunter's stride. Runs with long, driving strides. */
    ORC_FEMALE(1.5F, .042F, 1,
            new Gait(  0,    0,    0,    0,  .06F,    0,   0, .065F, .12F,  .02F,    0,    0,    0,-.02F,     0,    0, .32F,    0, .22F, .02F, .06F),
            new Gait(.84F, .64F, .04F, .60F,  .06F, .20F,.95F, .035F, .07F,  .06F, .020F, .24F,-.055F,-.02F, .54F, .20F, .34F, .24F, .23F, .00F, .12F),
            new Gait(.98F,1.10F, .30F,1.40F,  .18F,2.50F,.50F, .030F, .03F,  .45F, .040F, .36F, .050F,-.03F,1.02F, .05F,1.22F, .42F, .25F,-.08F, .26F),
            1.05F, blows(CUT_DOWN, CUT_FLAT, CLEAVE), blows(SWEEP, CLEAVE, UPSWING), blows(CROSS, HAYMAKER, KICK),
            HANDS_ON_HIPS, CRACK_NECK, KNUCKLES, CROSS_ARMS),
    /** Every step lands and settles before the next one; the arms arrive late. */
    GIANT_MALE(2.4F, .027F, 1.5F,
            new Gait(  0,    0,    0,    0,  .10F,    0,   0, .105F, .20F,  .09F,    0,    0,    0, .10F,     0,    0, .24F,    0, .24F, .06F, .05F),
            new Gait(.60F, .50F, .03F, .50F,  .10F, .00F,1.4F, .090F, .18F,  .10F, .060F, .13F, .085F, .11F, .40F, .60F, .22F, .20F, .26F, .06F, .08F),
            new Gait(.76F, .84F, .18F,1.05F,  .20F,1.60F,1.3F, .085F, .12F,  .34F, .110F, .22F, .115F, .08F, .60F, .45F, .70F, .30F, .40F, .05F, .16F),
            1.42F, blows(CLEAVE, SWEEP), blows(CLEAVE, SWEEP, UPSWING), blows(SLAM, HAYMAKER, BACKFIST),
            SCRATCH_HEAD, STRETCH, GAZE, POUND_CHEST),
    /** Slow and stately, rolling from one hip to the other. */
    GIANT_FEMALE(2.2F, .029F, 1.3F,
            new Gait(  0,    0,    0,    0,  .04F,    0,   0, .045F, .10F,  .01F,    0,    0,    0, .06F,     0,    0, .32F,    0, .20F, .04F, .06F),
            new Gait(.62F, .54F, .02F, .50F,  .04F, .10F,1.2F, .025F, .08F,  .02F, .035F, .11F,-.055F, .06F, .38F, .50F, .32F, .16F, .21F, .04F, .10F),
            new Gait(.78F, .92F, .20F,1.16F,  .12F,2.40F,.80F, .025F, .04F,  .22F, .060F, .24F,-.050F, .05F, .60F, .40F,1.00F, .32F, .38F, .02F, .22F),
            1.34F, blows(SWEEP, CLEAVE, CUT_RISING), blows(SWEEP, CLEAVE), blows(SHOVE, BACKFIST, SLAM),
            GAZE, HANDS_ON_HIPS, HAIR, STRETCH),
    /** Prowls with the shoulders rolling. Runs in bounds, reaching and gathering like an animal on all fours. */
    BEASTFOLK_MALE(.9F, .062F, 1,
            new Gait(  0,    0,    0,    0,  .40F,    0,   0, .070F, .08F,  .24F,    0,    0,    0,-.04F,     0,    0, .62F,    0, .17F, .16F, .14F),
            new Gait(.94F, .58F, .14F, .80F,  .42F, .50F,.50F, .045F, .06F,  .31F, .040F, .25F, .075F,-.05F, .48F, .10F, .62F, .26F, .19F, .16F, .16F),
            new Gait(.88F, .98F, .30F,1.50F,  .36F,4.40F,.00F, .050F, .00F,  .98F, .200F, .04F, .000F, .00F,1.25F, .00F, .45F, .30F, .12F, .75F, .10F),
            .88F, blows(CUT_DOWN, CUT_RISING, POUNCE), blows(CHOP, SWEEP), blows(CLAW, CLAW_OFF, POUNCE),
            SNIFF, SCRATCH_EAR, LOOK_AROUND, CRACK_NECK),
    /** Trots on springy feet with the paws held up. */
    BEASTFOLK_FEMALE(.8F, .066F, .9F,
            new Gait(  0,    0,    0,    0,  .28F,    0,   0, .010F, .03F,  .12F,    0,    0,    0,-.03F,     0,    0, .95F,    0, .12F, .22F, .16F),
            new Gait(1.02F,.54F, .10F, .84F,  .28F, .90F,.65F,-.025F, .02F,  .15F, .020F, .15F,-.060F,-.03F, .28F, .10F, .98F, .18F, .13F, .22F, .14F),
            new Gait(1.02F,1.08F,.38F,1.54F,  .30F,3.60F,.30F,-.015F, .00F,  .60F, .070F, .22F,-.030F,-.02F, .78F, .00F,1.30F, .46F, .15F, .14F, .22F),
            .82F, blows(CUT_RISING, CUT_BACK, STAB_LOW), blows(CUT_BACK, CHOP), blows(CLAW, CLAW_OFF, KICK),
            SNIFF, SCRATCH_EAR, STRETCH, PEEK),
    /** Shambles with the back bent and the long arms hanging ahead, tipping onto each foot. Charges like a landslide. */
    TROLL_MALE(2.2F, .030F, 1.6F,
            new Gait(  0,    0,    0,    0,  .24F,    0,   0, .120F, .22F,  .24F,    0,    0,    0,-.10F,     0,    0, .18F,    0, .20F, .24F, .10F),
            new Gait(.68F, .52F, .04F, .48F,  .26F, .00F,1.5F, .100F, .20F,  .29F, .055F, .24F, .130F,-.10F, .60F, .55F, .16F, .12F, .24F, .20F, .10F),
            new Gait(.84F, .92F, .24F,1.12F,  .32F,1.70F,1.3F, .090F, .12F,  .64F, .130F, .30F, .150F,-.06F, .82F, .35F, .55F, .28F, .42F, .20F, .20F),
            1.30F, blows(CLEAVE, SWEEP), blows(CLEAVE, UPSWING, SWEEP), blows(SLAM, BACKFIST, HAYMAKER),
            SNIFF, SCRATCH_HEAD, POUND_CHEST, CRACK_NECK),
    /** As stooped, but wary: a shorter step, with the hands held ready. */
    TROLL_FEMALE(1.9F, .034F, 1.4F,
            new Gait(  0,    0,    0,    0,  .20F,    0,   0, .070F, .14F,  .19F,    0,    0,    0,-.07F,     0,    0, .55F,    0, .16F, .26F, .16F),
            new Gait(.76F, .50F, .05F, .54F,  .22F, .10F,1.2F, .050F, .12F,  .22F, .035F, .20F,-.070F,-.07F, .42F, .40F, .54F, .18F, .19F, .22F, .16F),
            new Gait(.90F, .96F, .26F,1.24F,  .28F,2.20F,.80F, .045F, .06F,  .54F, .080F, .28F,-.060F,-.05F, .74F, .20F, .95F, .34F, .30F, .12F, .24F),
            1.18F, blows(SWEEP, CLEAVE, CUT_RISING), blows(SWEEP, CLEAVE), blows(CLAW, BACKFIST, SHOVE),
            SNIFF, SCRATCH_HEAD, LOOK_AROUND, STRETCH),
    /** Toddles in a hurry, rocking from foot to foot with the belly ahead. Runs with the knees up to the beard. */
    GNOME_MALE(.8F, .066F, .9F,
            new Gait(  0,    0,    0,    0,  .10F,    0,   0, .075F, .24F, -.03F,    0,    0,    0, .05F,     0,    0, .62F,    0, .17F, .10F, .18F),
            new Gait(1.36F,.50F, .12F, .84F,  .10F, .90F,1.0F, .060F, .22F,  .02F, .030F, .16F, .115F, .05F, .40F, .15F, .70F, .22F, .20F, .10F, .16F),
            new Gait(1.52F,.88F, .40F,1.56F,  .14F,3.20F,.70F, .055F, .10F,  .22F, .060F, .26F, .090F, .02F, .60F, .05F,1.42F, .36F, .38F,-.05F, .18F),
            .84F, blows(STAB_LOW, CUT_DOWN, UPSWING), blows(UPSWING, CHOP), blows(JAB, KICK, HEADBUTT),
            BEARD, SCRATCH_HEAD, LOOK_AROUND, RUB_HANDS),
    /** Quick, tidy steps on the toes, the hands before the belt as if holding a tool. */
    GNOME_FEMALE(.7F, .070F, .85F,
            new Gait(  0,    0,    0,    0,  .06F,    0,   0, .020F, .12F,  .02F,    0,    0,    0, .04F,     0,    0, .98F,    0, .13F, .20F, .26F),
            new Gait(1.42F,.48F, .08F, .92F,  .07F,1.10F,.75F, .010F, .10F,  .05F, .020F, .14F,-.065F, .04F, .24F, .15F,1.06F, .16F, .14F, .20F, .24F),
            new Gait(1.56F,.90F, .34F,1.60F,  .10F,3.40F,.50F, .012F, .03F,  .27F, .040F, .24F,-.050F, .02F, .70F, .05F,1.58F, .32F, .24F, .02F, .28F),
            .80F, blows(CUT_FLAT, STAB_LOW, CUT_BACK), blows(CHOP, CUT_BACK), blows(CROSS, KICK, SHOVE),
            BELT, SCRATCH_HEAD, HANDS_ON_HIPS, PEEK),
    /** Drags one stiff step after another with the arms hanging ahead. When it runs, it falls forward and never quite lands. */
    UNDEAD_MALE(1.3F, 0.016F, 0.3F,
            new Gait(0, 0, 0, 0, 0.08F, 0, 0, 0.05F, 0.14F, 0.16F, 0, 0, 0.05F, 0.12F, 0, 0, 0.34F, 0, 0.1F, 0.34F, 0.06F),
            new Gait(0.72F, 0.42F, 0.02F, 0.26F, 0.1F, 0, 1.2F, 0.04F, 0.16F, 0.24F, 0.045F, 0.1F, 0.15F, 0.1F, 0.16F, 0.6F, 0.36F, 0.08F, 0.11F, 0.46F, 0.06F),
            new Gait(0.94F, 0.82F, 0.1F, 0.62F, 0.16F, 1.1F, 1.1F, 0.03F, 0.1F, 0.66F, 0.11F, 0.16F, 0.17F, 0.04F, 0.14F, 0.3F, 0.3F, 0.06F, 0.14F, 1.05F, 0.04F),
            1.18F, blows(CHOP, CUT_DOWN, SWEEP), blows(CLEAVE, SWEEP), blows(CLAW, CLAW_OFF, HEADBUTT),
            CRACK_NECK, GAZE, LOOK_AROUND, SNIFF),
    /** Glides more than walks, the head to one side and the hands forgotten before her. Runs reaching for whoever is ahead. */
    UNDEAD_FEMALE(1, 0.014F, 0.25F,
            new Gait(0, 0, 0, 0, 0.04F, 0, 0, 0.01F, 0.06F, 0.08F, 0, 0, 0, 0.14F, 0, 0, 0.74F, 0, 0.09F, 0.3F, 0.12F),
            new Gait(0.76F, 0.44F, 0.02F, 0.3F, 0.05F, 0.05F, 0.6F, 0, 0.05F, 0.11F, 0.02F, 0.06F, 0.06F, 0.12F, 0.1F, 0.55F, 0.78F, 0.05F, 0.1F, 0.36F, 0.12F),
            new Gait(0.96F, 0.92F, 0.16F, 0.86F, 0.12F, 1.6F, 0.5F, 0, 0.02F, 0.52F, 0.06F, 0.12F, 0.08F, 0.05F, 0.12F, 0.25F, 0.28F, 0.06F, 0.12F, 1.3F, 0.02F),
            1.04F, blows(CUT_FLAT, STAB_OVER, CUT_BACK), blows(SWEEP, CHOP), blows(CLAW, CLAW_OFF, PALM),
            GAZE, HAND_ON_HEART, HAIR, CRACK_NECK),
    /** Never stands still: hunched, with the paws together, always about to bolt. Runs almost on all fours. */
    RATMAN_MALE(0.65F, 0.09F, 1.1F,
            new Gait(0, 0, 0, 0, 0.56F, 0, 0, 0.05F, 0.1F, 0.34F, 0, 0, 0, -0.08F, 0, 0, 1.32F, 0, 0.08F, 0.34F, 0.34F),
            new Gait(1.38F, 0.54F, 0.14F, 0.92F, 0.54F, 0.7F, 0.45F, 0.03F, 0.08F, 0.4F, 0.04F, 0.15F, 0.06F, -0.09F, 0.2F, 0.3F, 1.3F, 0.16F, 0.1F, 0.36F, 0.3F),
            new Gait(1.36F, 1.02F, 0.36F, 1.56F, 0.48F, 3.2F, 0.25F, 0.03F, 0.02F, 0.92F, 0.15F, 0.14F, 0.05F, -0.1F, 0.96F, 0.05F, 0.62F, 0.34F, 0.14F, 0.52F, 0.14F),
            0.7F, blows(STAB_LOW, FLURRY, STAB_OVER), blows(CHOP, CUT_BACK), blows(SCRATCH, CLAW, KICK),
            SNIFF, RUB_HANDS, SCRATCH_EAR, PEEK),
    /** Light and wary, stopping to smell the air. Runs low, the paws tucked under the chin. */
    RATMAN_FEMALE(0.6F, 0.086F, 1,
            new Gait(0, 0, 0, 0, 0.42F, 0, 0, 0.012F, 0.05F, 0.26F, 0, 0, 0, -0.06F, 0, 0, 1.46F, 0, 0.06F, 0.36F, 0.36F),
            new Gait(1.42F, 0.5F, 0.12F, 1.02F, 0.42F, 0.85F, 0.4F, 0, 0.04F, 0.3F, 0.03F, 0.13F, -0.04F, -0.06F, 0.14F, 0.3F, 1.5F, 0.12F, 0.07F, 0.38F, 0.32F),
            new Gait(1.44F, 1, 0.38F, 1.58F, 0.42F, 3.1F, 0.25F, 0, 0, 0.72F, 0.09F, 0.18F, 0.04F, -0.06F, 0.4F, 0.1F, 1.52F, 0.3F, 0.11F, 0.4F, 0.28F),
            0.68F, blows(STAB_LOW, CUT_BACK, FLURRY), blows(CUT_BACK, CHOP), blows(SCRATCH, KICK, CLAW_OFF),
            SNIFF, PEEK, SCRATCH_EAR, RUB_HANDS),
    /** Heavy on the haunches, swinging the tail to balance. Runs leaning far ahead, like a beast that hunts. */
    LIZARDMAN_MALE(1.35F, 0.036F, 1.2F,
            new Gait(0, 0, 0, 0, 0.34F, 0, 0, 0.095F, 0.12F, 0.18F, 0, 0, 0, -0.06F, 0, 0, 0.66F, 0, 0.22F, 0.14F, 0.14F),
            new Gait(0.82F, 0.6F, 0.08F, 0.7F, 0.36F, 0.1F, 1, 0.075F, 0.1F, 0.24F, 0.03F, 0.28F, 0.07F, -0.07F, 0.34F, 0.3F, 0.7F, 0.18F, 0.24F, 0.14F, 0.14F),
            new Gait(0.94F, 1.06F, 0.3F, 1.46F, 0.38F, 2.3F, 0.45F, 0.055F, 0.04F, 0.86F, 0.08F, 0.26F, 0.05F, -0.14F, 0.44F, 0.15F, 0.86F, 0.2F, 0.3F, 0.2F, 0.12F),
            1.02F, blows(THRUST, SWEEP, CUT_DOWN), blows(CLEAVE, SWEEP), blows(CLAW, BACKFIST, POUNCE),
            GAZE, SNIFF, CRACK_NECK, KNUCKLES),
    /** Coils and uncoils with every step. Runs without a sound, close to the ground. */
    LIZARDMAN_FEMALE(1.05F, 0.04F, 1,
            new Gait(0, 0, 0, 0, 0.26F, 0, 0, 0.035F, 0.06F, 0.12F, 0, 0, 0, -0.04F, 0, 0, 0.78F, 0, 0.16F, 0.16F, 0.16F),
            new Gait(0.88F, 0.6F, 0.06F, 0.72F, 0.28F, 0.15F, 1.15F, 0, 0.04F, 0.16F, 0.02F, 0.22F, -0.07F, -0.05F, 0.32F, 0.3F, 0.76F, 0.18F, 0.17F, 0.14F, 0.14F),
            new Gait(1, 1.1F, 0.32F, 1.48F, 0.34F, 2.4F, 0.4F, 0, 0, 0.74F, 0.06F, 0.24F, -0.04F, -0.1F, 0.34F, 0.15F, 1, 0.18F, 0.22F, 0.1F, 0.14F),
            0.92F, blows(THRUST, CUT_RISING, CUT_BACK), blows(SWEEP, CHOP), blows(CLAW, CLAW_OFF, KICK),
            GAZE, SNIFF, HANDS_ON_HIPS, STRETCH),
    /** Walks as if everything were already his, chest out and fists closed. Runs like a charge. */
    DEMON_MALE(1.5F, 0.034F, 1.3F,
            new Gait(0, 0, 0, 0, 0.1F, 0, 0, 0.105F, 0.18F, -0.02F, 0, 0, 0, 0.06F, 0, 0, 0.42F, 0, 0.3F, 0.02F, 0.1F),
            new Gait(0.8F, 0.64F, 0.04F, 0.56F, 0.08F, 0.15F, 0.7F, 0.08F, 0.14F, 0.02F, 0.02F, 0.26F, 0.05F, 0.06F, 0.5F, 0.2F, 0.44F, 0.2F, 0.32F, 0.02F, 0.12F),
            new Gait(0.94F, 1.08F, 0.3F, 1.38F, 0.22F, 2.3F, 0.55F, 0.07F, 0.08F, 0.6F, 0.06F, 0.34F, 0.08F, 0.02F, 0.86F, 0.1F, 1.16F, 0.34F, 0.42F, -0.05F, 0.22F),
            1.06F, blows(CUT_DOWN, SWEEP, CLEAVE), blows(CLEAVE, UPSWING, SWEEP), blows(HAYMAKER, UPPERCUT, HEADBUTT),
            CROSS_ARMS, CRACK_NECK, KNUCKLES, POUND_CHEST),
    /** Unhurried and sure, with one hand always half raised. Runs with long, light bounds. */
    DEMON_FEMALE(1.1F, 0.038F, 0.9F,
            new Gait(0, 0, 0, 0, 0.05F, 0, 0, 0.01F, 0.06F, -0.03F, 0, 0, 0, 0.05F, 0, 0, 0.52F, 0, 0.17F, 0.02F, 0.1F),
            new Gait(0.86F, 0.62F, 0.04F, 0.56F, 0.05F, 0.2F, 1.1F, -0.05F, 0.02F, 0.01F, 0.01F, 0.16F, -0.07F, 0.05F, 0.36F, 0.3F, 0.5F, 0.18F, 0.18F, 0.02F, 0.12F),
            new Gait(0.96F, 1.14F, 0.36F, 1.46F, 0.16F, 3.1F, 0.35F, -0.015F, 0, 0.42F, 0.04F, 0.24F, -0.03F, 0.02F, 0.52F, 0.15F, 0.84F, 0.22F, 0.3F, -0.42F, 0.1F),
            0.88F, blows(CUT_BACK, CUT_FLAT, THRUST), blows(SWEEP, CUT_RISING), blows(CLAW, KICK, BACKFIST),
            HANDS_ON_HIPS, HAIR, CROSS_ARMS, GAZE);

    /**
     * One way of moving. {@code cadence}: steps for the distance covered. {@code stride}: how far the thighs swing, and
     * {@code reach} how much of it goes ahead of the body. {@code lift}: bend of the returning knee. {@code crouch}: bend
     * of both knees. {@code bounce}: height of the leap between steps. {@code sway}: the hips move over the supporting
     * foot. {@code spread} and {@code toes}: how far apart the feet are and how much they point outwards. {@code nod}: the
     * trunk pitches with each step. {@code twist}: shoulders against hips. {@code roll}: the trunk tips over the supporting
     * foot, or away from it when negative, which shows the hips. {@code swing}: reach of the arms, {@code lag} how late they
     * are, {@code elbow} their bend, {@code pump} how much it changes, {@code open} the distance to the body,
     * {@code carry} how far ahead they hang and {@code cross} how much they cross before the chest.
     */
    record Gait(float cadence, float stride, float reach, float lift, float crouch, float bounce, float sway, float spread,
                float toes, float lean, float nod, float twist, float roll, float head, float swing, float lag, float elbow,
                float pump, float open, float carry, float cross) {}

    /** How slowly it starts, stops and lands. */
    final float weight;
    final float breath, depth;
    final Gait stand, walk, run;
    /** Length of its blows: below 1 they are quicker. */
    final float tempo;
    final Move[] blade, heavy, fists;
    final Gesture[] gestures;

    MotionStyle(float weight, float breath, float depth, Gait stand, Gait walk, Gait run, float tempo, Move[] blade, Move[] heavy,
                Move[] fists, Gesture... gestures) {
        this.weight = weight;
        this.breath = breath;
        this.depth = depth;
        this.stand = stand;
        this.walk = walk;
        this.run = run;
        this.tempo = tempo;
        this.blade = blade;
        this.heavy = heavy;
        this.fists = fists;
        this.gestures = gestures;
    }

    private static Move[] blows(Move... moves) {
        return moves;
    }

    /** The style of a model key such as {@code dark_elf_female}. */
    static MotionStyle of(String key) {
        return valueOf(key.toUpperCase(Locale.ROOT));
    }

    boolean goblin() {
        return this == GOBLIN_MALE || this == GOBLIN_FEMALE;
    }

    boolean beastfolk() {
        return this == BEASTFOLK_MALE || this == BEASTFOLK_FEMALE;
    }
}
