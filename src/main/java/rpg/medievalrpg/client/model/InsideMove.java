package rpg.medievalrpg.client.model;

import java.util.EnumMap;
import java.util.Map;

/**
 * The blows of {@link Move} as they look from the eyes of who gives them: a row of moments each, drawn for that view and not
 * copied from the body. They land when those of the body do. In blocks from the eyes, x to the right, y up and z backwards,
 * for a right-handed character.
 */
final class InsideMove {
    /** A hand: where the fist is. With a weapon, how far the blade leans forward from upright, where it turns to from there
     * (positive to the right) and how much it rolls about itself (0 has the edge ahead, 90 to the left), in degrees.
     * Without one, how far the elbow opens (0 down, 1 out), how much the fist turns and how bent the arm stays however far it goes. */
    static final int X = 0, Y = 1, Z = 2, TILT = 3, YAW = 4, ROLL = 5, OUT = 3, TURN = 4, FOLD = 5, HAND = 6;
    /** The striking hand and the other one. */
    static final int SIZE = 2 * HAND;

    private record Key(float at, float[] pose) {}

    private static final Map<Move, Curve> BLADES = new EnumMap<>(Move.class), FISTS = new EnumMap<>(Move.class);

    /** The blow with something in the hand. */
    static Curve blade(Move move) {
        var curve = BLADES.get(move);
        return curve != null ? curve : BLADES.get(Move.CHOP);
    }

    static Curve fists(Move move) {
        var curve = FISTS.get(move);
        return curve != null ? curve : FISTS.get(Move.SHOVE);
    }

    private static Key b(float at, float x, float y, float z, float tilt, float yaw, float roll) {
        return new Key(at, new float[]{x, y, z, tilt, yaw, roll, 0, 0, 0, 0, 0, 0});
    }

    /** Both fists: place, elbow and turn of the right one and then of the left one, whose elbow opens and whose fist turns to its own side. */
    private static Key f(float at, float x, float y, float z, float out, float turn, float x2, float y2, float z2, float out2, float turn2) {
        return new Key(at, new float[]{x, y, z, out, turn, 0, x2, y2, z2, out2, turn2, 0});
    }

    /** The right fist, with the left one up before the chin. */
    private static Key r(float at, float x, float y, float z, float out, float turn) {
        return f(at, x, y, z, out, turn, -.25F,-.19F,-.62F, .1F, 0);
    }

    /** The same with the striking arm bent all along. */
    private static Key bent(float fold, Key key) {
        key.pose[FOLD] = fold;
        return key;
    }

    private static void blade(Move move, Key... keys) {
        BLADES.put(move, curve(move, keys));
    }

    private static void fists(Move move, Key... keys) {
        FISTS.put(move, curve(move, keys));
    }

    private static Curve curve(Move move, Key... keys) {
        float[] at = new float[keys.length];
        float[][] poses = new float[keys.length][];
        for (int i = 0; i < keys.length; i++) {
            at[i] = keys[i].at;
            poses[i] = keys[i].pose;
        }
        return new Curve(at, poses, move.loop);
    }

    static {
        //            when    x     y     z    tilt  yaw  roll
        blade(Move.CUT_DOWN,
                b(.15F,  .46F, .15F,-.52F,  -20,  25,  35),
                b(.34F,  .12F,-.11F,-.86F,   70, -12,  40),
                b(.50F, -.22F,-.35F,-.74F,  116, -52,  45),
                b(.70F, -.18F,-.39F,-.68F,  108, -56,  45));
        blade(Move.CUT_BACK,
                b(.14F, -.20F,-.25F,-.58F,   66, -74, -75),
                b(.34F,  .14F,-.11F,-.86F,   72,   5, -80),
                b(.50F,  .48F,-.03F,-.72F,   56,  66, -85),
                b(.70F,  .50F,-.11F,-.66F,   46,  56, -75));
        blade(Move.CUT_FLAT,
                b(.17F,  .50F,-.11F,-.52F,   72,  72,  85),
                b(.35F,  .12F,-.13F,-.88F,   84,   0,  90),
                b(.52F, -.26F,-.21F,-.68F,   86, -74,  92),
                b(.72F, -.22F,-.27F,-.62F,   76, -66,  85));
        blade(Move.CUT_RISING,
                b(.17F,  .42F,-.45F,-.56F,  122,  30, 140),
                b(.36F,  .12F,-.15F,-.88F,   72,  -5, 140),
                b(.53F, -.10F, .15F,-.72F,    8, -40, 130),
                b(.74F, -.02F, .07F,-.66F,    4, -34, 105));
        blade(Move.THRUST,
                b(.16F,  .42F,-.25F,-.40F,   82,  -6,  30),
                b(.34F,  .12F,-.12F,-1.02F,  87,  -3,  60),
                b(.52F,  .10F,-.11F,-1.10F,  88,  -2,  70),
                b(.74F,  .30F,-.25F,-.76F,   62,  -8,  45));
        blade(Move.STAB_LOW,
                b(.16F,  .42F,-.39F,-.40F,   92,  -5,  30),
                b(.36F,  .10F,-.21F,-.98F,   80,  -8,  40),
                b(.50F,  .08F,-.17F,-1.03F,  74,  -8,  40),
                b(.72F,  .32F,-.31F,-.72F,   48, -10,  35));
        blade(Move.STAB_OVER,
                b(.18F,  .34F, .19F,-.52F,  112,  -8,  30),
                b(.38F,  .10F,-.05F,-.92F,  126,  -8,  30),
                b(.54F,  .06F,-.23F,-.90F,  138,  -8,  30),
                b(.74F,  .26F,-.31F,-.74F,   70, -10,  30));
        blade(Move.FLURRY,
                b(.14F,  .20F,-.08F,-1.0F,   84,   4,  50),
                b(.27F,  .38F,-.25F,-.58F,   76,  -4,  40),
                b(.40F,  .05F,-.03F,-1.04F,  80,  -8,  50),
                b(.53F,  .36F,-.23F,-.58F,   80,   0,  40),
                b(.66F,  .12F,-.18F,-1.08F,  90,  -4,  50),
                b(.84F,  .34F,-.31F,-.72F,   52,  -8,  40));
        blade(Move.CLEAVE,
                b(.22F,  .16F, .25F,-.50F,  -45,  -4,   8),
                b(.38F,  .10F,-.11F,-.88F,   76,  -5,   8),
                b(.52F,  .08F,-.37F,-.80F,  116,  -6,   8),
                b(.76F,  .12F,-.39F,-.74F,  104,  -8,  12));
        blade(Move.SWEEP,
                b(.23F,  .44F,-.17F,-.52F,   76,  74,  88),
                b(.40F,  .12F,-.19F,-.86F,   84,   0,  90),
                b(.56F, -.24F,-.25F,-.66F,   84, -74,  90),
                b(.78F, -.18F,-.31F,-.62F,   74, -66,  82));
        blade(Move.UPSWING,
                b(.22F,  .34F,-.49F,-.54F,  126,  28, 160),
                b(.40F,  .12F,-.21F,-.86F,   74,   0, 165),
                b(.56F,  .02F, .13F,-.66F,    0, -22, 160),
                b(.78F,  .08F,.01F,-.62F,    4, -18, 125));
        blade(Move.CHOP,
                b(.18F,  .36F, .19F,-.50F,  -40,   6,  12),
                b(.36F,  .16F,-.09F,-.88F,   72,  -6,  15),
                b(.52F,  .10F,-.33F,-.80F,  112, -10,  18),
                b(.74F,  .16F,-.36F,-.74F,   96, -12,  22));
        blade(Move.POUNCE,
                b(.18F,  .32F,-.35F,-.42F,   60,  10,  25),
                b(.38F,  .10F,-.03F,-1.0F,   78,  -4,  25),
                b(.56F,  .08F,-.29F,-.90F,  116,  -6,  25),
                b(.78F,  .22F,-.33F,-.74F,   80, -10,  28));
        blade(Move.LUNGE,
                b(.18F,  .36F,-.27F,-.34F,   84,  -7,  25),
                b(.36F,  .14F,-.17F,-.90F,   87,  -4,  25),
                b(.54F,  .12F,-.16F,-.99F,   88,  -3,  25),
                b(.78F,  .28F,-.28F,-.64F,   74,  -8,  25));
        blade(Move.REAP,
                b(.24F,  .44F,-.25F,-.48F,   90,  78,  88),
                b(.42F,  .12F,-.27F,-.82F,   97,   0,  90),
                b(.60F, -.24F,-.29F,-.60F,   95, -78,  90),
                b(.82F, -.16F,-.33F,-.58F,   82, -66,  80));
        blade(Move.TWIRL,
                b(.14F,  .32F,-.14F,-.68F,   36,  12,  20),
                b(.30F,  .12F,-.15F,-.82F,   84, -10,  30),
                b(.45F,  .10F,-.17F,-.70F,  172, -10,  25),
                b(.60F,  .10F,-.13F,-.84F,  262,  -4,  20),
                b(.80F,  .28F,-.29F,-.62F,  400,  -8,  20));
        blade(Move.PLACE,
                b(.36F,  .30F,-.23F,-.86F,   58, -12,  20),
                b(.62F,  .31F,-.24F,-.84F,   52, -12,  20));
        blade(Move.PICK,
                b(.00F,  .24F, .11F,-.54F,  -22,  -4,  10),
                b(.46F,  .18F,-.17F,-.86F,   70,  -7,  12),
                b(.60F,  .19F,-.15F,-.84F,   62,  -7,  12));
        blade(Move.FELL,
                b(.00F,  .46F,-.07F,-.54F,   56,  54,  78),
                b(.46F,  .16F,-.15F,-.86F,   76,  -6,  80),
                b(.60F,  .20F,-.14F,-.84F,   72,   4,  80));
        blade(Move.DIG,
                b(.00F,  .34F,-.27F,-.62F,  100,  -8,  20),
                b(.32F,  .20F,-.31F,-.90F,  114,  -8,  20),
                b(.52F,  .22F,-.25F,-.86F,   92,  -6,  20),
                b(.76F,  .38F,-.17F,-.62F,   58,  24,  20));
        blade(Move.HOE,
                b(.00F,  .28F,.03F,-.58F,    8,  -4,  12),
                b(.42F,  .18F,-.21F,-.88F,   86,  -8,  15),
                b(.68F,  .25F,-.31F,-.66F,   88,  -8,  15));
        blade(Move.TINKER,
                b(.00F,  .36F,-.05F,-.60F,    0,  -4,  18),
                b(.44F,  .25F,-.19F,-.84F,   60,  -9,  20),
                b(.60F,  .27F,-.16F,-.82F,   50,  -9,  20));

        //           when   right: x   y    z   elbow turn     left: x    y    z  elbow turn
        fists(Move.JAB,
                f(.12F,  .27F,-.19F,-.56F, .1F,  0,   -.27F,-.22F,-.48F, .1F,  0),
                f(.30F,  .25F,-.15F,-.50F, .1F,  0,   -.03F,-.01F,-.98F,.35F,80),
                f(.44F,  .25F,-.15F,-.50F, .1F,  0,   -.02F,.00F,-1.02F,.35F,88),
                f(.70F,  .27F,-.20F,-.56F, .1F,  0,   -.18F,-.13F,-.76F, .1F, 20));
        fists(Move.CROSS,
                f(.14F,  .37F,-.25F,-.42F, .2F,  0,   -.21F,-.15F,-.70F, .1F,  0),
                f(.33F,  .03F,-.01F,-.99F,.4F, 82,   -.27F,-.17F,-.54F, .1F,  0),
                f(.48F,  .02F,.00F,-1.04F,.4F, 90,   -.28F,-.18F,-.52F, .1F,  0),
                f(.72F,  .23F,-.17F,-.72F, .1F, 20,   -.24F,-.17F,-.64F, .1F,  0));
        fists(Move.HOOK,
                bent(.8F, r(.17F,  .54F,-.12F,-.52F, 1.F, 50)),
                bent(.9F, r(.35F,  .12F,-.02F,-.90F, 1.2F,90)),
                bent(.9F, r(.50F, -.18F,-.05F,-.78F, 1.2F,92)),
                bent(.4F, r(.74F,  .18F,-.18F,-.64F, .3F, 30)));
        fists(Move.UPPERCUT,
                bent(.5F, r(.18F,  .30F,-.52F,-.52F, 0,  -40)),
                bent(.9F, r(.37F,  .08F,-.06F,-.84F, 0, -110)),
                bent(1, r(.52F,  .04F, .21F,-.78F, 0, -130)),
                bent(.5F, r(.74F,  .22F,-.10F,-.62F, 0,  -40)));
        fists(Move.PALM,
                f(.16F,  .34F,-.20F,-.42F, .2F,  0,   -.12F,-.12F,-.82F, .1F,  0),
                f(.34F,  .03F,-.02F,-1.08F,.2F, 10,   -.32F,-.28F,-.48F, .1F,  0),
                f(.54F,  .02F,-.01F,-1.13F,.2F, 12,   -.33F,-.30F,-.46F, .1F,  0),
                f(.76F,  .22F,-.16F,-.74F, .1F,  0,   -.26F,-.22F,-.58F, .1F,  0));
        fists(Move.KNIFE_HAND,
                r(.16F, -.16F,-.05F,-.54F, .9F, 60),
                r(.34F,  .14F,-.03F,-1.0F, .6F, 80),
                r(.50F,  .44F,-.05F,-.86F, .4F, 90),
                r(.74F,  .36F,-.18F,-.66F, .1F, 30));
        fists(Move.SHOVE,
                f(.20F,  .24F,-.19F,-.44F, .2F,  0,   -.24F,-.19F,-.44F, .2F,  0),
                f(.37F,  .16F,-.05F,-1.02F,.3F, 20,   -.16F,-.05F,-1.02F,.3F, 20),
                f(.54F,  .16F,-.04F,-1.08F,.3F, 20,   -.16F,-.04F,-1.08F,.3F, 20),
                f(.78F,  .25F,-.19F,-.68F, .1F,  0,   -.23F,-.18F,-.68F, .1F,  0));
        // Out of sight, the head or the knee; the hands take hold and pull.
        for (var move : new Move[]{Move.HEADBUTT, Move.KNEE}) fists(move,
                f(.14F,  .20F,-.05F,-.96F, .3F, 30,   -.20F,-.05F,-.96F, .3F, 30),
                f(.24F,  .17F,-.06F,-.98F, .3F, 40,   -.17F,-.06F,-.98F, .3F, 40),
                f(.38F,  .22F,-.24F,-.48F, .5F, 60,   -.22F,-.24F,-.48F, .5F, 60),
                f(.52F,  .23F,-.28F,-.46F, .5F, 60,   -.23F,-.28F,-.46F, .5F, 60),
                f(.78F,  .26F,-.22F,-.58F, .1F,  0,   -.23F,-.19F,-.66F, .1F,  0));
        fists(Move.KICK,
                f(.18F,  .24F,-.14F,-.54F, .2F,  0,   -.22F,-.12F,-.60F, .2F,  0),
                f(.35F,  .38F,-.19F,-.50F, .6F, 20,   -.36F,-.14F,-.56F, .6F, 20),
                f(.50F,  .39F,-.20F,-.50F, .6F, 20,   -.37F,-.15F,-.56F, .6F, 20),
                f(.72F,  .28F,-.21F,-.57F, .1F,  0,   -.23F,-.18F,-.68F, .1F,  0));
        fists(Move.SHOULDER,
                bent(.8F, r(.20F,  .20F,-.26F,-.46F, .8F, 40)),
                bent(1, r(.37F, -.12F,-.09F,-.76F, 1.4F,80)),
                bent(1, r(.54F, -.13F,-.08F,-.82F, 1.4F,80)),
                bent(.5F, r(.78F,  .18F,-.20F,-.60F, .4F, 20)));
        fists(Move.HAYMAKER,
                bent(.4F, r(.24F,  .62F,-.04F,-.42F, 1.F, 40)),
                bent(.4F, r(.40F,  .12F,-.01F,-.98F, .9F, 85)),
                bent(.6F, r(.56F, -.28F,-.16F,-.76F, 1.F, 95)),
                bent(.4F, r(.78F, -.10F,-.25F,-.62F, .6F, 50)));
        fists(Move.BACKFIST,
                r(.18F, -.20F,-.04F,-.54F, 1.F, 60),
                r(.36F,  .14F,.00F,-1.0F, .7F, 40),
                r(.52F,  .52F,-.04F,-.80F, .5F, 20),
                r(.74F,  .42F,-.18F,-.64F, .2F,  0));
        fists(Move.SLAM,
                f(.26F,  .14F, .30F,-.54F, .4F, 20,   -.14F, .30F,-.54F, .4F, 20),
                f(.41F,  .10F,-.06F,-.92F, .3F, 20,   -.10F,-.06F,-.92F, .3F, 20),
                f(.54F,  .10F,-.34F,-.86F, .3F, 20,   -.10F,-.34F,-.86F, .3F, 20),
                f(.82F,  .16F,-.32F,-.74F, .2F, 10,   -.16F,-.32F,-.74F, .2F, 10));
        fists(Move.CLAW,
                bent(.5F, r(.16F,  .42F, .18F,-.54F, .6F, 30)),
                bent(.2F, r(.35F,  .10F,-.02F,-.96F, .5F, 60)),
                bent(.4F, r(.50F, -.16F,-.26F,-.78F, .6F, 70)),
                bent(.3F, r(.74F,  .12F,-.25F,-.62F, .2F, 20)));
        fists(Move.CLAW_OFF,
                f(.16F,  .28F,-.19F,-.58F, .1F, 0,    -.42F, .18F,-.54F, .6F, 30),
                f(.35F,  .30F,-.20F,-.54F, .1F, 0,    -.10F,-.02F,-.96F, .5F, 60),
                f(.50F,  .30F,-.20F,-.54F, .1F, 0,     .16F,-.26F,-.78F, .6F, 70),
                f(.74F,  .28F,-.20F,-.57F, .1F, 0,    -.12F,-.25F,-.62F, .2F, 20));
        fists(Move.SCRATCH,
                f(.12F,  .12F,.06F,-.94F, .5F, 50,   -.28F,-.12F,-.52F, .3F, 10),
                f(.26F, -.04F,-.26F,-.66F, .5F, 60,   -.12F,.06F,-.94F, .5F, 50),
                f(.40F,  .12F,.06F,-.96F, .5F, 50,    .04F,-.26F,-.66F, .5F, 60),
                f(.54F, -.04F,-.26F,-.66F, .5F, 60,   -.12F,.06F,-.96F, .5F, 50),
                f(.68F,  .14F,.00F,-.92F, .5F, 50,    .02F,-.26F,-.66F, .5F, 60),
                f(.86F,  .25F,-.20F,-.62F, .1F,  0,   -.20F,-.19F,-.64F, .1F,  0));
        fists(Move.POUNCE,
                f(.18F,  .34F,-.28F,-.42F, .6F, 20,   -.34F,-.28F,-.42F, .6F, 20),
                f(.38F,  .16F,.05F,-1.0F, .5F, 40,   -.16F,.05F,-1.0F, .5F, 40),
                f(.56F,  .11F,-.22F,-.86F, .5F, 50,   -.11F,-.22F,-.86F, .5F, 50),
                f(.80F,  .24F,-.23F,-.62F, .2F, 10,   -.22F,-.22F,-.64F, .2F, 10));
        fists(Move.PLACE,
                f(.36F,  .22F,-.16F,-.92F, .1F, 40,   -.42F,-.95F,-.50F, 0,  0),
                f(.62F,  .24F,-.17F,-.88F, .1F, 40,   -.42F,-.95F,-.50F, 0,  0));
        fists(Move.POUND,
                f(.00F,  .06F,-.04F,-1.02F,.4F, 85,   -.25F,-.18F,-.56F, .1F,  0),
                f(.20F,  .24F,-.18F,-.66F, .1F, 20,   -.24F,-.18F,-.54F, .1F,  0),
                f(.50F,  .27F,-.19F,-.54F, .1F,  0,   -.05F,-.04F,-1.02F,.4F, 85),
                f(.70F,  .28F,-.19F,-.52F, .1F,  0,   -.22F,-.17F,-.68F, .1F, 20));
    }

    /** Where the foot goes in a kick, and where the knee comes up. */
    static final Curve KICK = new Curve(new float[]{0, .18F, .35F, .50F, .74F, 1}, new float[][]{{.22F, -1.3F, -.45F}, {.14F, -.70F, -.60F}, {.07F, -.24F, -1.06F}, {.06F, -.21F, -1.12F},
            {.16F, -.82F, -.70F}, {.22F, -1.3F, -.45F}}, false),
            KNEE = new Curve(new float[]{0, .18F, .36F, .50F, .74F, 1}, new float[][]{{.2F, -1.5F, -.30F}, {.18F, -1.3F, -.30F}, {.08F, -.80F, -.52F}, {.08F, -.76F, -.54F},
            {.16F, -1.2F, -.35F}, {.2F, -1.5F, -.30F}}, false);

    private InsideMove() {}
}
