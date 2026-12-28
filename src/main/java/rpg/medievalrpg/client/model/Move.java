package rpg.medievalrpg.client.model;

import rpg.medievalrpg.arsenal.Armed;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.arsenal.Style;

import static rpg.medievalrpg.client.model.Joints.*;

/**
 * Blows and strokes of work, as a few key poses of a right-handed character; {@link Joints#mirror} gives the left-handed
 * one. The blow lands early, near a third of the way, because the game deals the damage on the click: the rest is
 * follow-through. See {@link Joints} for the signs.
 */
enum Move {
    //  when  how |  striking arm: x     y     z  elbow twist grip |  other arm: x    y     z  elbow twist |  lean  turn  roll |  x    y    z | striking leg, knee, other leg, knee | head
    /** From above the shoulder down across the body. */
    CUT_DOWN(11, false,
            edge(-.10F, k(.15F, SOFT, -2.70F, .35F, .22F,-1.05F, 0,-.45F,  -.80F, .20F,-.25F, -.80F, .3F,  -.10F, .58F,-.06F,  0,   0, .8F,  .34F, .30F,-.30F, .25F,  0)),
            edge(.28F, k(.34F, HIT,  -1.32F,-.25F, .00F, -.12F, 0, .75F,  -.05F,-.20F,-.45F, -.95F, .3F,   .28F,-.34F, .10F,  0,   0,-1.6F, .52F, .25F,-.62F, .62F, -.05F)),
            edge(.43F, k(.50F, EASE,  -.42F,-.62F, .00F, -.28F, 0, .95F,   .28F,-.20F,-.50F, -.95F, .3F,   .38F,-.62F, .14F,  0,   0,-2.0F, .58F, .30F,-.68F, .74F, -.05F)),
            edge(.40F, k(.68F, SOFT,  -.36F,-.56F, .00F, -.40F, 0, .85F,   .22F,-.20F,-.45F, -.90F, .3F,   .30F,-.52F, .12F,  0,   0,-1.6F, .50F, .30F,-.60F, .66F,  0))),
    /** Back again, from the far hip up and out. */
    CUT_BACK(10, false,
            edge(-.75F, k(.14F, SOFT, -1.05F,-1.05F,.00F,-1.15F,-.5F,.60F, -.55F, .25F,-.20F,-1.05F, .5F,   .14F,-.66F, .06F,  0,   0, .3F, -.24F, .40F, .28F, .30F,  0)),
            edge(-1.50F, k(.34F, HIT,  -1.52F, .40F, .00F, -.08F, 0, 1.15F,  .22F,-.25F,-.45F, -.75F, .3F,   .10F, .30F,-.06F,  0,   0,-1.2F,-.52F, .55F, .42F, .25F,  0)),
            edge(-2.40F, k(.50F, EASE, -1.62F,1.08F, .22F, -.22F, 0, 1.05F,  .42F,-.25F,-.50F, -.70F, .3F,   .02F, .74F,-.10F,  0,   0,-1.4F,-.56F, .60F, .46F, .25F,  0)),
            edge(-2.20F, k(.68F, SOFT, -1.30F, .98F, .24F, -.45F, 0, .90F,   .34F,-.25F,-.45F, -.75F, .3F,   .04F, .60F,-.08F,  0,   0,-1.0F,-.46F, .52F, .38F, .25F,  0))),
    /** A lunge with the point. */
    THRUST(10, false,
            k(.16F, SOFT,   .62F, .22F, .12F,-1.90F, 0, 1.30F, -1.05F,.10F,-.12F, -.55F, .2F,   .02F, .62F,-.02F,  0,   0, 1.2F, .10F, .45F,-.12F, .40F,  0),
            k(.34F, HIT,  -1.50F,-.12F, .00F, -.04F, 0, 1.45F,   .75F,-.10F,-.45F,-.40F, .2F,   .26F,-.66F, .00F,  0,   0,-3.2F,-.98F, .92F, .68F, .10F, -.05F),
            k(.54F, EASE, -1.54F,-.14F, .00F, -.02F, 0, 1.48F,   .86F,-.10F,-.50F,-.35F, .2F,   .30F,-.72F, .00F,  0,   0,-3.6F,-1.02F,.96F, .72F, .10F, -.05F),
            k(.72F, SOFT, -1.05F,-.05F, .05F, -.75F, 0, 1.30F,   .35F,-.05F,-.35F,-.60F, .2F,   .16F,-.35F, .00F,  0,   0,-1.8F,-.60F, .70F, .40F, .15F,  0)),
    /** Level, from one side to the other with the whole back. */
    CUT_FLAT(11, false,
            edge(.85F, k(.17F, SOFT, -1.30F,1.20F, .20F, -.75F, 0, 1.12F,  -.95F, .35F,-.10F,-1.15F, .5F,   .02F, .90F,-.08F,  0,   0, .6F,  .22F, .45F,-.18F, .40F,  0)),
            edge(1.45F, k(.35F, HIT,  -1.50F, .05F, .00F, -.05F, 0, 1.22F,  -.10F,-.25F,-.35F,-.95F, .4F,   .12F,-.14F, .04F,  0,   0,-1.0F, .36F, .45F,-.44F, .55F,  0)),
            edge(1.60F, k(.52F, EASE, -1.34F,-1.05F,.00F, -.30F, 0, 1.15F,   .40F,-.35F,-.45F,-.60F, .3F,   .16F,-.98F, .10F,  0,   0,-1.4F, .46F, .45F,-.50F, .60F,  0)),
            edge(1.40F, k(.70F, SOFT, -1.05F,-.95F, .00F, -.60F, 0, .95F,    .30F,-.30F,-.40F,-.70F, .3F,   .12F,-.78F, .08F,  0,   0,-1.0F, .36F, .42F,-.40F, .50F,  0))),
    /** Out of a crouch, from the knee to above the head. */
    CUT_RISING(10, false,
            edge(2.70F, k(.17F, SOFT,   .52F, .42F, .34F, -.30F, 0, .55F,   -.70F, .10F,-.15F,-1.10F,.4F,   .36F, .52F,-.14F,  0,   0, .6F, -.15F,1.05F,-.40F,1.00F, -.15F)),
            edge(2.80F, k(.36F, HIT,  -1.48F,-.10F, .00F, -.10F, 0, .95F,    .10F,-.15F,-.45F,-.60F, .2F,   .04F,-.22F, .04F,  0, -.4F,-1.2F, .34F, .20F,-.42F, .40F,  0)),
            edge(3.10F, k(.53F, EASE, -2.62F,-.42F,-.05F, -.30F, 0, .55F,    .50F,-.25F,-.60F,-.35F, .1F,  -.17F,-.60F, .10F,  0,-1.2F,-1.2F, .42F, .10F,-.34F, .15F, -.14F)),
            edge(3.00F, k(.72F, SOFT, -2.20F,-.32F, .00F, -.70F, 0, .30F,    .30F,-.20F,-.45F,-.50F, .1F,  -.08F,-.42F, .06F,  0,   0,-.8F,  .30F, .15F,-.26F, .20F, -.05F))),
    /** Short and to the belly, from underneath. */
    STAB_LOW(8, false,
            k(.16F, SOFT,   .85F, .18F, .16F,-1.35F, 0, 1.25F, -1.15F,.35F,-.05F,-1.25F, .8F,   .30F, .52F,-.04F,  0,   0, .6F, -.10F, .80F,-.10F, .80F, -.10F),
            k(.36F, HIT,  -1.02F,-.26F, .00F, -.35F, 0, 1.35F,  -.10F,.10F,-.35F,-1.50F, .6F,   .42F,-.62F, .06F,  0,   0,-2.8F,-.85F,1.10F, .50F, .45F, -.15F),
            k(.50F, EASE, -1.20F,-.30F, .00F, -.28F, 0, 1.20F,  -.05F,.10F,-.35F,-1.50F, .6F,   .40F,-.70F, .08F,  0,   0,-3.0F,-.88F,1.10F, .54F, .45F, -.15F),
            k(.70F, SOFT,  -.55F,-.10F, .10F,-1.05F, 0, 1.15F,  -.60F,.20F,-.20F,-1.35F, .7F,   .32F,-.10F, .00F,  0,   0,-1.0F,-.40F, .90F, .20F, .60F, -.10F)),
    /** The fist high and the point down, falling on the neck. */
    STAB_OVER(9, false,
            k(.18F, SOFT, -2.85F, .15F, .20F,-1.05F, 0, 2.10F,  -1.10F,.25F,-.10F,-.90F, .5F,  -.14F, .38F,-.04F,  0,-1.0F, .4F, .30F, .35F,-.40F, .60F, -.05F),
            k(.38F, HIT,  -1.15F,-.28F, .00F, -.75F, 0, 2.20F,   .20F,-.10F,-.45F,-.90F, .4F,   .48F,-.42F, .08F,  0,   0,-2.2F, .50F, .45F,-.72F,1.00F, -.15F),
            k(.54F, EASE,  -.72F,-.36F, .00F, -.70F, 0, 2.05F,   .30F,-.10F,-.45F,-.90F, .4F,   .58F,-.52F, .10F,  0,   0,-2.4F, .54F, .55F,-.76F,1.12F, -.18F),
            k(.72F, SOFT,  -.60F,-.20F, .05F,-1.00F, 0, 1.60F,  -.10F,.00F,-.35F,-1.00F, .4F,   .38F,-.25F, .04F,  0,   0,-1.2F, .34F, .50F,-.46F, .80F, -.10F)),
    /** Three quick jabs of a blade, anywhere. */
    FLURRY(10, false,
            k(.14F, HIT,  -1.40F, .15F, .00F, -.20F, 0, 1.35F,  -.70F,.10F,-.20F,-1.40F, .4F,   .30F,-.40F, .05F,  0,-.6F,-1.4F,-.55F, .80F, .35F, .50F, -.05F),
            k(.27F, EASE,  -.30F, .30F, .15F,-1.75F, 0, 1.10F, -1.00F,.10F,-.20F,-1.20F, .4F,   .18F, .30F,-.06F,  0,   0,-.6F, -.25F, .75F, .10F, .55F,  0),
            k(.40F, HIT,  -1.75F,-.35F, .00F, -.15F, 0, 1.20F,  -.50F,.10F,-.25F,-1.40F, .4F,   .28F,-.50F, .08F,  0,-.8F,-2.0F, .30F, .55F,-.65F, .85F, -.05F),
            k(.53F, EASE,  -.30F, .35F, .15F,-1.75F, 0, 1.10F, -1.00F,.10F,-.20F,-1.20F, .4F,   .22F, .34F,-.06F,  0,   0,-1.0F, .15F, .70F,-.25F, .70F,  0),
            k(.66F, HIT,  -1.18F,-.10F, .00F, -.15F, 0, 1.40F,   .10F,-.10F,-.40F,-1.10F,.4F,   .44F,-.58F, .06F,  0,   0,-3.0F,-.90F,1.05F, .55F, .35F, -.15F),
            k(.80F, SOFT,  -.80F, .00F, .05F, -.90F, 0, 1.10F,  -.40F,.00F,-.30F,-1.20F, .4F,   .32F,-.20F, .02F,  0,   0,-1.4F,-.45F, .80F, .25F, .50F, -.10F)),
    /** Both hands above the head and down to the floor. */
    CLEAVE(13, true,
            k(.22F, SOFT, -3.00F,-.22F, .00F, -.95F, 0,-.55F,  -2.90F, .30F, .00F,-1.05F, 0,   -.32F, .12F, .00F,  0,-1.2F, 1.0F, .30F, .20F,-.28F, .20F,  .05F),
            k(.38F, HIT,  -1.18F,-.46F, .00F, -.12F, 0, .55F,  -1.22F, .48F, .00F, -.18F, 0,    .52F,-.06F, .00F,  0,   0,-1.8F, .48F, .60F,-.78F,1.02F, -.20F),
            k(.52F, EASE,  -.62F,-.42F, .00F, -.16F, 0, .72F,   -.68F, .44F, .00F, -.22F, 0,    .78F,-.04F, .00F,  0,   0,-2.0F, .52F, .80F,-.90F,1.28F, -.30F),
            k(.74F, SOFT,  -.66F,-.40F, .00F, -.24F, 0, .66F,   -.70F, .42F, .00F, -.30F, 0,    .66F,-.04F, .00F,  0,   0,-1.8F, .46F, .74F,-.80F,1.16F, -.24F)),
    /** Both hands, level, taking everything in front along. */
    SWEEP(13, true,
            edge(1.00F, k(.23F, SOFT, -1.05F, .95F, .10F, -.65F, 0, .80F,  -1.25F,1.15F, .00F, -.55F, 0,    .12F,1.02F,-.10F,  0,   0, .8F,  .20F, .65F,-.15F, .55F,  0)),
            edge(1.42F, k(.40F, HIT,  -1.38F,-.30F, .00F, -.10F, 0, 1.15F, -1.38F, .52F, .00F, -.35F, 0,    .24F,-.12F, .04F,  0,   0,-1.4F, .40F, .60F,-.52F, .72F, -.05F)),
            edge(1.42F, k(.56F, EASE, -1.20F,-1.12F,.00F, -.30F, 0, 1.15F, -1.15F,-.30F,.00F, -.90F, 0,    .28F,-1.08F,.14F,  0,   0,-1.8F, .50F, .60F,-.58F, .80F, -.05F)),
            edge(1.40F, k(.76F, SOFT, -1.00F,-1.00F,.00F, -.50F, 0, 1.00F, -1.00F,-.20F,.00F, -.95F, 0,    .24F,-.90F, .12F,  0,   0,-1.4F, .42F, .56F,-.50F, .70F, -.05F))),
    /** Both hands, from the boots up. */
    UPSWING(12, true,
            edge(2.70F, k(.22F, SOFT,   .20F, .10F, .15F, -.35F, 0, .60F,   -.35F, .75F, .00F, -.25F, 0,    .58F, .62F,-.12F,  0,   0, .6F, -.25F,1.15F,-.40F,1.05F, -.30F)),
            edge(2.85F, k(.40F, HIT,  -1.42F,-.38F, .00F, -.12F, 0, .90F,  -1.42F, .50F, .00F, -.25F, 0,    .10F,-.15F, .02F,  0, -.6F,-1.6F, .34F, .30F,-.46F, .50F,  0)),
            edge(3.10F, k(.56F, EASE, -2.55F,-.50F, .00F, -.30F, 0, .40F,  -2.45F, .30F, .00F, -.55F, 0,   -.24F,-.52F, .08F,  0,-1.8F,-1.4F, .44F, .10F,-.32F, .10F, -.10F)),
            edge(3.00F, k(.74F, SOFT, -2.20F,-.44F, .00F, -.60F, 0, .20F,  -2.10F, .32F, .00F, -.80F, 0,   -.12F,-.36F, .05F,  0,   0,-1.0F, .32F, .16F,-.26F, .20F, -.05F))),
    /** {@link #CUT_FLAT} on its way back. */
    CUT_HOME(11, false,
            edge(-1.15F, k(.16F, SOFT, -1.25F,-1.10F,.00F, -.95F, 0, 1.10F,  -.60F, .25F,-.20F,-1.05F, .5F,   .10F,-.90F, .08F,  0,   0, .5F,  .36F, .45F,-.30F, .45F,  0)),
            edge(-1.50F, k(.35F, HIT,  -1.50F, .10F, .00F, -.06F, 0, 1.20F,   .15F,-.25F,-.45F,-.80F, .3F,   .12F, .10F,-.02F,  0,   0,-1.1F, .44F, .45F,-.46F, .52F,  0)),
            edge(-1.80F, k(.52F, EASE, -1.42F,1.10F, .12F, -.24F, 0, 1.15F,   .40F,-.30F,-.50F,-.70F, .3F,   .12F, .82F,-.08F,  0,   0,-1.4F, .48F, .45F,-.50F, .55F,  0)),
            edge(-1.60F, k(.70F, SOFT, -1.15F,1.00F, .14F, -.50F, 0, .95F,    .30F,-.28F,-.45F,-.75F, .3F,   .08F, .64F,-.06F,  0,   0,-1.0F, .38F, .42F,-.40F, .48F,  0))),
    /** {@link #SWEEP} on its way back. */
    SWEEP_BACK(13, true,
            edge(-1.37F, k(.23F, SOFT, -1.15F,-1.15F,.00F, -.60F, 0, 1.05F, -1.15F,-.30F,.00F, -.95F, 0,    .16F,-1.02F,.10F,  0,   0, .6F,  .40F, .62F,-.30F, .60F,  0)),
            edge(-1.50F, k(.40F, HIT,  -1.38F,-.10F, .00F, -.10F, 0, 1.15F, -1.38F, .62F, .00F, -.35F, 0,    .24F, .10F,-.03F,  0,   0,-1.4F, .44F, .60F,-.50F, .70F, -.05F)),
            edge(-1.65F, k(.56F, EASE, -1.20F,1.00F, .08F, -.30F, 0, 1.10F, -1.22F,1.18F, .00F, -.50F, 0,    .26F,1.00F,-.12F,  0,   0,-1.6F, .48F, .60F,-.54F, .74F, -.05F)),
            edge(-1.60F, k(.76F, SOFT, -1.00F, .88F, .08F, -.50F, 0, .95F,  -1.05F,1.05F, .00F, -.60F, 0,    .22F, .82F,-.10F,  0,   0,-1.2F, .40F, .56F,-.46F, .66F, -.05F))),
    /** An axe in one hand: over the shoulder and straight down. */
    CHOP(11, false,
            k(.18F, SOFT, -2.95F, .10F, .15F,-1.20F, 0,-.55F,   -.95F, .15F,-.20F, -.75F, .3F, -.18F, .36F,-.04F,  0,-.4F, .8F,  .30F, .25F,-.28F, .25F,  0),
            k(.36F, HIT,  -1.20F,-.16F, .00F, -.15F, 0, .55F,    .25F,-.10F,-.40F,-.75F, .3F,   .44F,-.30F, .06F,  0,   0,-1.8F, .50F, .50F,-.72F, .90F, -.12F),
            k(.52F, EASE,  -.60F,-.24F, .00F, -.22F, 0, .75F,    .40F,-.10F,-.45F,-.70F, .3F,   .58F,-.40F, .08F,  0,   0,-2.0F, .54F, .62F,-.78F,1.04F, -.18F),
            k(.72F, SOFT,  -.58F,-.20F, .00F, -.40F, 0, .65F,    .25F,-.10F,-.40F,-.75F, .3F,   .44F,-.28F, .05F,  0,   0,-1.4F, .42F, .55F,-.62F, .85F, -.12F)),
    /** Thrown forward with the claws or the blade first. */
    POUNCE(12, true,
            k(.18F, SOFT,  -.55F, .55F, .30F,-1.60F, 0, .10F,   -.55F,-.55F,-.30F,-1.60F, 0,    .52F, .00F, .00F,  0,   0, 1.4F,-.45F,1.45F,-.60F,1.50F, -.35F),
            k(.38F, HIT,  -1.85F,-.02F, .10F, -.25F, 0, .60F,  -1.85F, .02F,-.10F, -.25F, 0,    .58F, .00F, .00F,  0,-3.4F,-3.6F, .85F, .55F, .62F, .80F, -.30F),
            k(.56F, EASE, -1.05F,-.50F, .00F, -.35F, 0, .80F,  -1.05F, .50F, .00F, -.35F, 0,    .76F, .00F, .00F,  0,   0,-3.2F,-.55F,1.30F, .20F, .90F, -.35F),
            k(.76F, SOFT,  -.75F,-.30F, .05F, -.80F, 0, .50F,   -.75F, .30F,-.05F, -.80F, 0,    .54F, .00F, .00F,  0,   0,-1.8F,-.50F,1.20F,-.10F,1.00F, -.25F)),
    /** The other fist, straight and quick. */
    JAB(8, true,
            k(.12F, SOFT,  -.72F,-.10F, .12F,-2.05F,-.2F, 0,   -.55F, .00F,-.10F,-1.95F, .2F,   .12F,-.18F, .00F,  0,   0, .2F,  .28F, .35F,-.20F, .45F, -.05F),
            k(.30F, HIT,   -.62F,-.10F, .16F,-2.15F,-.2F, 0,  -1.52F, .16F, .00F, -.05F, .0F,   .20F, .52F,-.03F,  0,   0,-1.6F, .52F, .20F,-.58F, .62F, -.05F),
            k(.44F, EASE,  -.62F,-.10F, .16F,-2.15F,-.2F, 0,  -1.54F, .18F, .00F, -.03F, .0F,   .21F, .56F,-.03F,  0,   0,-1.8F, .54F, .20F,-.60F, .64F, -.05F),
            k(.68F, SOFT,  -.70F,-.10F, .12F,-2.05F,-.2F, 0,   -.80F, .05F,-.08F,-1.75F, .2F,   .14F, .08F, .00F,  0,   0,-.8F,  .36F, .30F,-.36F, .52F, -.05F)),
    /** The strong fist, with the hip behind it. */
    CROSS(9, true,
            k(.14F, SOFT,  -.35F, .20F, .20F,-2.05F,-.2F, 0,   -.95F, .10F,-.08F,-1.80F, .2F,   .10F, .48F,-.03F,  0,   0, .6F,  .26F, .45F,-.24F, .45F, -.05F),
            k(.33F, HIT,  -1.54F,-.20F, .00F, -.04F, 0, 0,     -.62F, .10F,-.16F,-2.15F, .2F,   .24F,-.72F, .06F,  0,   0,-2.2F, .64F, .30F,-.66F, .74F, -.05F),
            k(.48F, EASE, -1.56F,-.24F, .00F, -.02F, 0, 0,     -.60F, .10F,-.16F,-2.15F, .2F,   .26F,-.80F, .07F,  0,   0,-2.4F, .68F, .30F,-.68F, .76F, -.05F),
            k(.70F, SOFT,  -.82F,-.10F, .12F,-1.75F,-.2F, 0,   -.75F, .10F,-.12F,-2.00F, .2F,   .16F,-.20F, .02F,  0,   0,-1.0F, .40F, .35F,-.42F, .56F, -.05F)),
    /** Round the side, the elbow bent and the forearm level. */
    HOOK(10, true,
            k(.17F, SOFT, -1.00F, .95F, .20F,-1.25F,-1.2F,0,   -.90F, .10F,-.10F,-1.90F, .2F,   .10F, .82F,-.10F,  0,   0, .6F,  .10F, .60F,-.14F, .50F, -.05F),
            k(.35F, HIT,  -1.48F,-.18F, .00F,-1.20F,-1.45F,0,  -.60F, .10F,-.18F,-2.10F, .2F,   .22F,-.46F, .10F,  0,   0,-1.8F, .46F, .50F,-.52F, .66F, -.05F),
            k(.50F, EASE, -1.40F,-.62F, .00F,-1.35F,-1.45F,0,  -.55F, .10F,-.20F,-2.10F, .2F,   .24F,-.86F, .14F,  0,   0,-2.0F, .54F, .50F,-.58F, .72F, -.05F),
            k(.72F, SOFT,  -.95F,-.25F, .10F,-1.75F,-.7F, 0,   -.70F, .10F,-.14F,-2.00F, .2F,   .16F,-.35F, .05F,  0,   0,-1.0F, .36F, .46F,-.40F, .56F, -.05F)),
    /** From below the belt to the chin, jumping out of the knees. */
    UPPERCUT(10, true,
            k(.18F, SOFT,   .55F, .12F, .12F,-1.25F, 0, 0,     -.95F, .10F,-.10F,-1.80F, .2F,   .44F, .50F,-.12F,  0,   0, .4F, -.35F,1.15F,-.50F,1.15F, -.25F),
            k(.37F, HIT,  -1.72F,-.20F, .00F,-1.45F, 0, 0,     -.45F, .05F,-.25F,-1.95F, .2F,   .00F,-.45F, .04F,  0,-1.4F,-1.6F, .40F, .20F,-.30F, .25F,  0),
            k(.52F, EASE, -2.50F,-.24F, .00F,-1.05F, 0, 0,     -.25F, .05F,-.35F,-1.80F, .2F,  -.20F,-.62F, .06F,  0,-2.4F,-1.4F, .45F, .10F,-.20F, .10F, -.18F),
            k(.72F, SOFT, -1.40F,-.12F, .08F,-1.65F,-.1F, 0,   -.65F, .10F,-.18F,-1.95F, .2F,   .02F,-.22F, .02F,  0,   0,-.8F,  .25F, .30F,-.25F, .35F, -.05F)),
    /** With the heel of the open hand, the back straight. */
    PALM(9, true,
            k(.16F, SOFT,  -.55F, .25F, .10F,-1.95F,-.2F,-.70F, -1.15F,.05F,-.05F,-.60F, .1F,  -.02F, .42F, .00F,  0,   0, .4F,  .08F, .40F,-.10F, .30F,  0),
            k(.34F, HIT,  -1.50F,-.14F, .00F, -.05F, 0,-1.05F,   .62F,-.10F,-.40F,-.75F, .3F,   .10F,-.60F, .00F,  0,   0,-2.4F,-.72F, .66F, .56F, .05F,  0),
            k(.54F, EASE, -1.52F,-.14F, .00F, -.02F, 0,-1.10F,   .72F,-.10F,-.45F,-.70F, .3F,   .12F,-.66F, .00F,  0,   0,-2.6F,-.76F, .70F, .60F, .05F,  0),
            k(.74F, SOFT,  -.95F, .00F, .06F, -.90F,-.1F,-.50F,   .20F,-.05F,-.30F,-.80F,.3F,   .04F,-.25F, .00F,  0,   0,-1.2F,-.40F, .50F, .30F, .10F,  0)),
    /** The edge of the hand, drawn from the far shoulder. */
    KNIFE_HAND(9, true,
            k(.16F, SOFT, -1.50F,-.95F, .00F,-1.70F,-1.0F,0,    -.80F, .35F,-.05F,-.90F, .5F,   .06F,-.60F, .04F,  0,   0, .2F, -.10F, .45F, .12F, .35F,  0),
            k(.34F, HIT,  -1.55F, .30F, .00F, -.05F, 0, 0,       .30F,-.10F,-.35F,-1.30F,.3F,   .06F, .28F,-.04F,  0,   0,-1.4F,-.55F, .52F, .46F, .10F,  0),
            k(.50F, EASE, -1.45F, .82F, .15F, -.05F, 0, 0,       .42F,-.10F,-.40F,-1.30F,.3F,   .02F, .64F,-.08F,  0,   0,-1.6F,-.60F, .56F, .52F, .10F,  0),
            k(.72F, SOFT, -1.00F, .55F, .14F, -.60F,-.1F, 0,     .15F,-.05F,-.28F,-1.20F,.3F,   .02F, .34F,-.04F,  0,   0,-.8F, -.35F, .42F, .28F, .15F,  0)),
    /** The skull is a weapon too. */
    HEADBUTT(12, true,
            k(.22F, SOFT,   .45F, .10F, .55F,-1.35F,-.3F, 0,     .45F,-.10F,-.55F,-1.35F,.3F,  -.38F, .00F, .00F,  0,   0, 1.2F, .20F, .30F,-.20F, .30F, -.55F),
            k(.38F, HIT,    .75F, .10F, .50F, -.80F,-.2F, 0,     .75F,-.10F,-.50F, -.80F,.2F,   .86F, .00F, .00F,  0,-.6F,-3.6F, .62F, .35F,-.80F, .95F,  .52F),
            k(.52F, EASE,   .80F, .10F, .50F, -.75F,-.2F, 0,     .80F,-.10F,-.50F, -.75F,.2F,   .92F, .00F, .00F,  0,   0,-3.8F, .66F, .40F,-.84F,1.05F,  .56F),
            k(.74F, SOFT,   .30F, .05F, .35F, -.95F,-.2F, 0,     .30F,-.05F,-.35F, -.95F,.2F,   .42F, .00F, .00F,  0,   0,-1.8F, .40F, .40F,-.52F, .75F,  .10F)),
    /** A wild swing from far behind that carries the whole body round. */
    HAYMAKER(13, false,
            k(.24F, SOFT, -1.10F,1.45F, .35F, -.85F, 0, 0,      -1.10F,.25F,-.10F, -.85F, .3F, -.08F,1.05F,-.14F,  0,   0, 1.2F, .30F, .45F,-.25F, .30F,  0),
            k(.40F, HIT,  -1.55F,-.05F, .00F, -.35F,-.6F, 0,     .10F,-.15F,-.45F, -.90F, .3F,  .30F,-.36F, .10F,  0,   0,-2.4F, .52F, .40F,-.66F, .80F, -.05F),
            k(.56F, EASE, -1.05F,-.95F, .00F, -.55F,-.6F, 0,     .45F,-.20F,-.60F, -.70F, .3F,  .50F,-1.08F,.20F,  0,   0,-3.0F, .64F, .40F,-.76F, .95F, -.10F),
            k(.76F, SOFT,  -.75F,-.70F, .05F, -.75F,-.4F, 0,     .30F,-.15F,-.45F, -.80F, .3F,  .38F,-.78F, .13F,  0,   0,-2.0F, .48F, .42F,-.58F, .78F, -.08F)),
    /** The back of the fist, dismissively. */
    BACKFIST(11, false,
            k(.18F, SOFT, -1.20F,-1.10F,.00F,-1.55F,-1.0F,0,    -.35F, .15F,-.25F, -.85F, .4F,  .16F,-.80F, .08F,  0,   0, .2F,  .10F, .45F,-.14F, .40F,  0),
            k(.36F, HIT,  -1.52F, .45F, .05F, -.20F, 0, 0,       .20F,-.15F,-.45F, -.70F, .3F,  .10F, .36F,-.08F,  0,   0,-1.6F,-.48F, .52F, .42F, .20F,  0),
            k(.52F, EASE, -1.40F,1.20F, .25F, -.25F, 0, 0,       .35F,-.15F,-.50F, -.65F, .3F, -.02F, .92F,-.14F,  0,   0,-1.8F,-.54F, .56F, .48F, .20F,  0),
            k(.72F, SOFT, -1.05F, .90F, .28F, -.60F, 0, 0,       .20F,-.15F,-.45F, -.75F, .3F,  .02F, .66F,-.10F,  0,   0,-1.2F,-.40F, .48F, .34F, .20F,  0)),
    /** Both fists together, from the sky to the ground. */
    SLAM(15, true,
            k(.26F, SOFT, -3.05F,-.30F, .00F, -.60F, 0, 0,     -3.05F, .30F, .00F, -.60F, 0,   -.42F, .00F, .00F,  0,-2.2F, 1.4F, .24F, .10F,-.24F, .10F, -.20F),
            k(.41F, HIT,  -1.12F,-.44F, .00F, -.10F, 0, 0,     -1.12F, .44F, .00F, -.10F, 0,    .68F, .00F, .00F,  0,   0,-2.0F,-.55F,1.05F,-.55F,1.05F, -.20F),
            k(.54F, EASE,  -.70F,-.42F, .00F, -.08F, 0, 0,      -.70F, .42F, .00F, -.08F, 0,   1.02F, .00F, .00F,  0,   0,-2.0F,-.75F,1.40F,-.75F,1.40F, -.40F),
            k(.80F, SOFT,  -.62F,-.38F, .02F, -.30F, 0, 0,      -.62F, .38F,-.02F, -.30F, 0,    .80F, .00F, .00F,  0,   0,-1.6F,-.62F,1.20F,-.62F,1.20F, -.30F)),
    /** Both palms against the chest of whoever is in the way. */
    SHOVE(11, true,
            k(.20F, SOFT,  -.60F, .20F, .20F,-2.05F,-.1F,-.50F,  -.60F,-.20F,-.20F,-2.05F,.1F, -.16F, .00F, .00F,  0,   0, 1.2F, .20F, .30F,-.20F, .30F,  0),
            k(.37F, HIT,  -1.50F,-.12F, .00F, -.10F, 0,-1.10F,  -1.50F, .12F, .00F, -.10F, 0,   .46F, .00F, .00F,  0,   0,-3.0F, .66F, .20F,-.74F, .78F, -.10F),
            k(.56F, EASE, -1.54F,-.12F, .00F, -.04F, 0,-1.15F,  -1.54F, .12F, .00F, -.04F, 0,   .52F, .00F, .00F,  0,   0,-3.4F, .70F, .20F,-.78F, .84F, -.12F),
            k(.76F, SOFT, -1.00F, .00F, .08F, -.90F, 0,-.50F,   -1.00F, .00F,-.08F, -.90F, 0,   .24F, .00F, .00F,  0,   0,-1.6F, .42F, .26F,-.46F, .54F, -.05F)),
    /** Fingers open, from above and across. */
    CLAW(9, false,
            k(.16F, SOFT, -2.45F, .70F,-.28F,-1.15F, 0,-.70F,   -.60F, .10F,-.20F,-1.45F, .4F,  .04F, .56F,-.12F,  0,-.6F, .4F,  .20F, .60F,-.25F, .60F, -.05F),
            k(.35F, HIT,  -1.45F,-.20F, .00F, -.40F, 0, .35F,   -.20F, .05F,-.35F,-1.50F, .4F,  .40F,-.40F, .10F,  0,   0,-2.0F, .44F, .60F,-.64F, .95F, -.15F),
            k(.50F, EASE,  -.40F,-.72F, .00F, -.50F, 0, .55F,   -.05F, .05F,-.40F,-1.50F, .4F,  .52F,-.74F, .16F,  0,   0,-2.4F, .50F, .65F,-.70F,1.05F, -.20F),
            k(.72F, SOFT,  -.50F,-.40F, .05F, -.85F, 0, .30F,   -.40F, .05F,-.28F,-1.40F, .4F,  .38F,-.36F, .06F,  0,   0,-1.2F, .30F, .65F,-.44F, .85F, -.12F)),
    /** The same with the other hand. */
    CLAW_OFF(9, true,
            k(.16F, SOFT,  -.60F,-.10F, .20F,-1.45F,-.4F, 0,   -2.45F,-.70F, .28F,-1.15F, 0,    .04F,-.56F, .12F,  0,-.6F, .4F, -.25F, .60F, .20F, .60F, -.05F),
            k(.35F, HIT,   -.20F,-.05F, .35F,-1.50F,-.4F, 0,   -1.45F, .20F, .00F, -.40F, 0,    .40F, .40F,-.10F,  0,   0,-2.0F,-.64F, .95F, .44F, .60F, -.15F),
            k(.50F, EASE,  -.05F,-.05F, .40F,-1.50F,-.4F, 0,    -.40F, .72F, .00F, -.50F, 0,    .52F, .74F,-.16F,  0,   0,-2.4F,-.70F,1.05F, .50F, .65F, -.20F),
            k(.72F, SOFT,  -.40F,-.05F, .28F,-1.40F,-.4F, 0,    -.50F, .40F,-.05F, -.85F, 0,    .38F, .36F,-.06F,  0,   0,-1.2F,-.44F, .85F, .30F, .65F, -.12F)),
    /** One nail after another, as fast as they go. */
    SCRATCH(10, true,
            k(.12F, HIT,  -2.05F, .25F, .15F, -.75F, 0,-.30F,   -1.00F,-.10F,-.15F,-1.60F,.2F,  .24F, .22F,-.06F,  0,-.8F,-.8F, -.45F, .85F, .10F, .60F, -.05F),
            k(.26F, HIT,   -.75F,-.35F, .00F, -.55F, 0, .30F,   -2.10F,-.20F,-.15F, -.80F, 0,   .36F,-.32F, .08F,  0,-.4F,-1.4F, .10F, .70F,-.50F, .90F, -.10F),
            k(.40F, HIT,  -2.00F, .20F, .15F, -.80F, 0,-.30F,    -.75F, .35F, .00F, -.55F, 0,   .36F, .32F,-.08F,  0,-.8F,-1.8F,-.50F, .90F, .15F, .60F, -.10F),
            k(.54F, HIT,   -.70F,-.40F, .00F, -.50F, 0, .30F,   -1.90F,-.20F,-.15F, -.85F, 0,   .44F,-.36F, .08F,  0,   0,-2.2F, .20F, .65F,-.60F,1.00F, -.12F),
            k(.68F, HIT,  -1.10F, .10F, .10F,-1.20F, 0, 0,       -.65F, .35F, .00F, -.55F, 0,   .44F, .30F,-.06F,  0,   0,-1.8F,-.30F, .80F, .00F, .65F, -.12F),
            k(.82F, SOFT,  -.80F,-.10F, .12F,-1.60F,-.2F, 0,     -.80F, .10F,-.12F,-1.60F,.2F,  .34F, .00F, .00F,  0,   0,-1.0F,-.35F, .80F,-.10F, .70F, -.10F)),
    /** The sole of the boot to the stomach. */
    KICK(11, true,
            k(.18F, SOFT,  -.70F, .15F, .30F,-1.60F,-.2F, 0,     -.85F,-.05F,-.25F,-1.70F,.2F, -.04F, .26F, .00F,  0,   0, .4F,-1.45F,2.00F, .02F, .15F,  0),
            k(.35F, HIT,   -.15F, .20F, .55F,-1.20F,-.2F, 0,     -.80F, .15F,-.30F,-1.80F,.2F, -.34F,-.34F, .00F,  0,   0,-1.8F,-1.62F,.08F, .10F, .22F,  .10F),
            k(.50F, EASE,  -.10F, .20F, .60F,-1.15F,-.2F, 0,     -.75F, .15F,-.32F,-1.80F,.2F, -.38F,-.38F, .00F,  0,   0,-2.0F,-1.64F,.05F, .12F, .22F,  .10F),
            k(.70F, SOFT,  -.45F, .15F, .30F,-1.45F,-.2F, 0,     -.70F, .05F,-.25F,-1.70F,.2F, -.06F,-.05F, .00F,  0,   0,-1.2F,-1.10F,1.30F, .04F, .20F,  0)),
    /** Grabs hold and brings the knee up. */
    KNEE(10, true,
            k(.18F, SOFT, -1.70F,-.18F, .00F, -.35F, 0, 0,      -1.70F, .18F, .00F, -.35F, 0,   .12F, .14F, .00F,  0,   0, .2F,  .55F, .60F,-.20F, .35F,  0),
            k(.36F, HIT,   -.62F,-.10F, .10F,-1.15F, 0, 0,       -.62F, .10F,-.10F,-1.15F, 0,   .16F,-.34F, .00F,  0,-1.0F,-2.4F,-1.62F,1.85F,.16F, .05F, -.05F),
            k(.50F, EASE,  -.50F,-.10F, .12F,-1.20F, 0, 0,       -.50F, .10F,-.12F,-1.20F, 0,   .10F,-.38F, .00F,  0,-1.2F,-2.6F,-1.72F,1.95F,.20F, .05F, -.05F),
            k(.72F, SOFT,  -.65F,-.05F, .12F,-1.45F, 0, 0,       -.65F, .05F,-.12F,-1.45F, 0,   .10F,-.10F, .00F,  0,   0,-1.0F,-.60F,1.00F, .10F, .20F,  0)),
    /** Shoulder first, like through a door. */
    SHOULDER(12, true,
            k(.20F, SOFT,   .15F, .10F, .25F,-1.55F,-.7F, 0,     -.70F, .10F,-.20F,-1.30F,.4F,  .14F, .66F,-.06F,  0,   0, 1.4F, .30F, .70F,-.30F, .60F, -.05F),
            k(.37F, HIT,   -.50F,-.35F, .05F,-1.70F,-1.1F,0,      .55F,-.10F,-.40F, -.70F,.3F,  .54F,-1.02F,.16F,  0,   0,-4.0F,-.80F, .85F, .70F, .20F, -.10F),
            k(.54F, EASE,  -.50F,-.38F, .05F,-1.70F,-1.1F,0,      .62F,-.10F,-.42F, -.65F,.3F,  .58F,-1.10F,.18F,  0,   0,-4.4F,-.84F, .90F, .76F, .20F, -.10F),
            k(.76F, SOFT,  -.35F,-.15F, .15F,-1.35F,-.6F, 0,      .15F,-.05F,-.28F, -.85F,.3F,  .28F,-.45F, .06F,  0,   0,-2.0F,-.42F, .60F, .36F, .25F, -.05F)),
    /** A long weapon with both hands, the point ahead and the back leg stretched. */
    LUNGE(11, true,
            k(.18F, SOFT,   .40F, .30F, .12F,-1.70F, 0, 1.25F,  -.62F, .62F, .00F,-1.00F, 0,    .06F, .74F,-.03F,  0,   0, 1.4F, .14F, .50F,-.14F, .45F,  0),
            k(.36F, HIT,  -1.28F,-.30F, .00F, -.30F, 0, 1.42F, -1.46F, .34F, .00F, -.06F, 0,    .32F,-.52F, .02F,  0,   0,-3.4F, .66F, .20F,-1.00F,.94F, -.06F),
            k(.56F, EASE, -1.34F,-.32F, .00F, -.20F, 0, 1.45F, -1.50F, .34F, .00F, -.03F, 0,    .36F,-.58F, .02F,  0,   0,-3.8F, .70F, .20F,-1.04F,.98F, -.06F),
            k(.76F, SOFT,  -.70F,-.05F, .05F, -.95F, 0, 1.30F, -1.05F, .45F, .00F, -.55F, 0,    .20F,-.10F, .00F,  0,   0,-1.6F, .40F, .30F,-.55F, .65F,  0)),
    /** Low and wide with a scythe, the whole body going round behind it. */
    REAP(14, true,
            edge(1.25F, k(.24F, SOFT,  -.85F,1.10F, .15F, -.55F, 0, 1.05F, -1.05F,1.25F, .00F, -.45F, 0,    .34F,1.20F,-.12F,  0,   0, .8F,  .24F, .85F,-.20F, .75F, -.10F)),
            edge(1.46F, k(.42F, HIT,  -1.02F,-.20F, .00F, -.10F, 0, 1.30F, -1.05F, .60F, .00F, -.30F, 0,    .48F,-.20F, .06F,  0,   0,-1.8F, .46F, .85F,-.60F, .95F, -.15F)),
            edge(1.60F, k(.60F, EASE,  -.92F,-1.20F,.00F, -.25F, 0, 1.30F,  -.90F,-.25F,.00F, -.85F, 0,    .44F,-1.35F,.16F,  0,   0,-2.0F, .56F, .80F,-.62F, .95F, -.15F)),
            edge(1.60F, k(.80F, SOFT,  -.80F,-.95F, .00F, -.50F, 0, 1.10F,  -.85F,-.15F,.00F, -.95F, 0,    .32F,-1.00F,.12F,  0,   0,-1.4F, .44F, .65F,-.50F, .78F, -.08F))),
    /** One end of the staff and then the other. */
    TWIRL(11, true,
            k(.14F, SOFT, -2.10F, .50F, .10F, -.90F, 0,-.20F,  -1.50F, .20F, .00F,-1.30F, 0,   -.02F, .50F,-.05F,  0,-.4F, .6F,  .20F, .35F,-.22F, .35F,  0),
            k(.30F, HIT,  -1.30F,-.35F, .00F, -.25F, 0, .85F,   -.70F, .40F, .00F,-1.25F, 0,    .22F,-.42F, .06F,  0,   0,-1.8F, .46F, .35F,-.58F, .62F, -.05F),
            k(.46F, SOFT,  -.70F,-.45F, .00F,-1.20F, 0, 1.70F, -1.60F,-.10F, .00F, -.90F, 0,    .14F,-.60F, .05F,  0,-.4F,-1.2F, .36F, .40F,-.46F, .60F,  0),
            k(.60F, HIT,   -.55F, .20F, .05F,-1.35F, 0, 2.60F, -1.35F, .30F, .00F, -.20F, 0,    .26F, .40F,-.05F,  0,   0,-2.2F,-.52F, .60F, .44F, .35F, -.05F),
            k(.78F, SOFT,  -.60F, .10F, .05F,-1.10F, 0, 1.30F, -1.00F, .40F, .00F, -.70F, 0,    .14F, .15F, .00F,  0,   0,-1.0F,-.25F, .45F, .20F, .40F,  0)),
    /** Handing something over, or putting it down. */
    PLACE(8, false,
            k(.36F, EASE, -1.12F,-.16F, .00F, -.35F, 0, .20F,     .05F,-.05F,-.10F, -.30F,.1F,  .14F,-.18F, .02F,  0,   0,-.6F,  .06F, .10F,-.10F, .14F,  .08F),
            k(.60F, SOFT, -1.02F,-.14F, .00F, -.42F, 0, .20F,     .05F,-.05F,-.10F, -.30F,.1F,  .12F,-.14F, .02F,  0,   0,-.5F,  .06F, .10F,-.10F, .14F,  .06F)),

    // Work goes round and round while it lasts: the last pose leads back to the first.
    /** A pickaxe with both hands. */
    PICK(11, true, true,
            k(.00F, SOFT, -2.80F,-.20F, .00F,-1.00F, 0,-.50F,  -2.55F, .32F, .00F,-1.10F, 0,  -.16F, .14F, .00F,  0,   0, .4F,  .26F, .25F,-.26F, .25F,  0),
            k(.46F, HIT,  -1.15F,-.42F, .00F, -.20F, 0, .20F,  -1.10F, .46F, .00F, -.35F, 0,   .40F,-.08F, .00F,  0,   0,-1.0F, .36F, .45F,-.56F, .72F, -.12F),
            k(.60F, EASE, -1.20F,-.42F, .00F, -.25F, 0, .15F,  -1.14F, .46F, .00F, -.40F, 0,   .36F,-.06F, .00F,  0,   0,-.9F,  .34F, .45F,-.54F, .70F, -.10F)),
    /** An axe from the side, both hands. */
    FELL(12, true, true,
            k(.00F, SOFT, -1.55F, .95F, .20F, -.85F, 0, .10F,  -1.45F,1.05F, .00F, -.70F, 0,   .02F, .86F,-.10F,  0,   0, .4F,  .16F, .40F,-.14F, .35F,  0),
            k(.46F, HIT,  -1.18F,-.32F, .00F, -.15F, 0, .95F,  -1.18F, .52F, .00F, -.40F, 0,   .30F,-.26F, .06F,  0,   0,-1.2F, .38F, .50F,-.48F, .66F, -.10F),
            k(.60F, EASE, -1.22F,-.28F, .00F, -.20F, 0, .90F,  -1.22F, .54F, .00F, -.45F, 0,   .28F,-.20F, .05F,  0,   0,-1.1F, .36F, .50F,-.46F, .64F, -.10F)),
    /** A shovel: down, under and away. */
    DIG(14, true, true,
            k(.00F, SOFT,  -.70F,-.10F, .10F,-1.10F, 0, 1.10F, -1.05F, .42F, .00F, -.55F, 0,   .26F, .20F, .00F,  0,   0, .2F,  .10F, .40F,-.20F, .45F, -.05F),
            k(.32F, HIT,   -.42F,-.22F, .00F, -.35F, 0, 1.00F,  -.72F, .46F, .00F, -.20F, 0,   .62F,-.12F, .00F,  0,   0,-1.4F, .32F, .55F,-.62F,1.00F, -.20F),
            k(.50F, SOFT,  -.36F,-.20F, .00F, -.55F, 0, .60F,   -.68F, .44F, .00F, -.35F, 0,   .60F, .00F, .00F,  0,   0,-1.2F, .30F, .60F,-.60F,1.02F, -.20F),
            k(.74F, EASE, -1.05F, .55F, .10F, -.60F, 0, .45F,  -1.15F, .85F, .00F, -.45F, 0,   .20F, .62F,-.06F,  0,   0,-.4F,  .20F, .40F,-.34F, .50F,  0)),
    /** A hoe, short strokes towards the feet. */
    HOE(12, true, true,
            k(.00F, SOFT, -1.90F,-.15F, .00F, -.90F, 0,-.10F,  -1.70F, .35F, .00F,-1.00F, 0,   .16F, .10F, .00F,  0,   0, .0F,  .16F, .30F,-.26F, .35F, -.05F),
            k(.42F, HIT,   -.92F,-.34F, .00F, -.20F, 0, .45F,   -.96F, .44F, .00F, -.35F, 0,   .56F,-.06F, .00F,  0,   0,-1.0F, .34F, .45F,-.54F, .80F, -.20F),
            k(.66F, SOFT,  -.40F,-.26F, .05F, -.65F, 0, .55F,   -.52F, .40F, .00F, -.80F, 0,   .46F, .06F, .00F,  0,   0,-.2F,  .30F, .45F,-.44F, .70F, -.15F)),
    /** Bare hands against something that does not hit back. */
    POUND(13, true, true,
            k(.00F, HIT,  -1.45F,-.16F, .00F, -.15F, 0, 0,      -.50F, .00F,-.20F,-2.00F, .2F, .24F,-.52F, .05F,  0,   0,-1.4F, .46F, .35F,-.48F, .60F, -.05F),
            k(.18F, SOFT, -1.20F,-.10F, .05F, -.80F,-.1F, 0,    -.55F,-.05F,-.22F,-1.95F, .2F, .18F,-.20F, .02F,  0,   0,-1.0F, .42F, .35F,-.44F, .58F, -.05F),
            k(.50F, HIT,   -.50F, .00F, .20F,-2.00F,-.2F, 0,   -1.45F, .16F, .00F, -.15F, 0,   .24F, .52F,-.05F,  0,   0,-1.4F, .46F, .35F,-.48F, .60F, -.05F),
            k(.68F, SOFT,  -.55F, .05F, .22F,-1.95F,-.2F, 0,   -1.20F, .10F,-.05F, -.80F, .1F, .18F, .20F,-.02F,  0,   0,-1.0F, .42F, .35F,-.44F, .58F, -.05F)),
    /** One tool in one hand: a hammer, a sickle, a pair of shears. */
    TINKER(11, true, false,
            k(.00F, SOFT, -2.05F, .05F, .10F,-1.25F, 0,-.30F,   -.72F, .32F, .00F, -.85F, .3F, .10F, .18F, .00F,  0,   0, .0F,  .06F, .15F,-.10F, .18F,  .04F),
            k(.44F, HIT,   -.98F,-.18F, .00F, -.42F, 0, .30F,   -.76F, .34F, .00F, -.75F, .3F, .30F,-.14F, .00F,  0,   0,-.4F,  .12F, .22F,-.20F, .30F,  .02F),
            k(.60F, EASE, -1.08F,-.14F, .00F, -.55F, 0, .20F,   -.75F, .34F, .00F, -.78F, .3F, .27F,-.08F, .00F,  0,   0,-.3F,  .12F, .22F,-.20F, .30F,  .02F));

    /** A pose at a moment of the move, and how it is reached. */
    record Key(float at, int ease, float[] pose) {}

    final int ticks;
    final boolean loop;
    /** Needs the other hand too: with something in it, only the striking one moves. */
    final boolean both;
    /** When it lands for the first time, from 0 to 1. */
    final float lands;
    private final Key[] keys;
    /** The blows of a weapon go through their poses in one stroke; the others stop a little at each. */
    private final Curve stroke;

    Move(int ticks, boolean both, Key... keys) {
        this(ticks, false, both, keys);
    }

    Move(int ticks, boolean loop, boolean both, Key... keys) {
        this.ticks = ticks;
        this.loop = loop;
        this.both = both;
        this.keys = keys;
        float first = 0;
        for (int i = keys.length - 1; i >= 0; i--) if (keys[i].ease == HIT) first = keys[i].at;
        this.lands = first;
        // Up to the axe: from there on, claws, fists and work.
        stroke = ordinal() > 13 ? null : new Curve(times(keys), java.util.Arrays.stream(keys).map(Key::pose).toArray(float[][]::new), false);
    }

    /** The one that goes that way with {@code stack} in the hand. */
    static Move of(Style.Way way, net.minecraft.world.item.ItemStack stack) {
        var kind = Armed.kind(stack);
        boolean two = kind != null && kind.twoHanded;
        return switch (way) {
            case ACROSS -> kind == Kind.SCYTHE ? REAP : two ? SWEEP : CUT_FLAT;
            case BACK -> two ? SWEEP_BACK : CUT_HOME;
            case DOWN -> two ? CLEAVE : CHOP;
            case POINT -> two || Actors.hold(stack) == Actor.Hold.POLE ? LUNGE : THRUST;
        };
    }

    /** Of those of a fist, the one that is not the strong hand's as it is written. */
    boolean other() {
        return this == JAB || this == CLAW_OFF;
    }

    private boolean fist() {
        return switch (this) {
            case JAB, CROSS, HOOK, UPPERCUT, PALM, KNIFE_HAND, HAYMAKER, BACKFIST, CLAW, CLAW_OFF -> true;
            default -> false;
        };
    }

    private boolean back() {
        return this == CUT_BACK || this == CUT_RISING || this == UPSWING;
    }

    private boolean point() {
        return this == THRUST || this == STAB_LOW || this == FLURRY || this == POUNCE;
    }

    /** The first cut of {@code moves} that crosses from the strong side to the other. */
    static Move going(Move[] moves) {
        for (var move : moves) if (!move.back() && !move.point()) return move;
        return CUT_FLAT;
    }

    /** And the first that comes back. */
    static Move returning(Move[] moves) {
        for (var move : moves) if (move.back()) return move;
        return going(moves).both ? UPSWING : CUT_BACK;
    }

    /** Of the ways a race hits, one that is of a single fist, and better if it is of the one asked for; given with the other it has to be turned round. */
    static Move fist(Move[] moves, boolean other) {
        Move own = null, last = null;
        for (var move : moves) if (move.fist()) {
            if (own == null && move.other() == other) own = move;
            last = move;
        }
        if (last == null) return other ? CLAW_OFF : CLAW;
        return own != null ? own : last;
    }

    private static float[] times(Key[] keys) {
        var times = new float[keys.length];
        for (int i = 0; i < times.length; i++) times[i] = keys[i].at;
        return times;
    }

    private static final int COLUMNS = 22;

    private static Key k(float at, int ease, float... n) {
        if (n.length != COLUMNS) throw new IllegalArgumentException("A key pose with " + n.length + " numbers");
        float[] p = new float[SIZE];
        System.arraycopy(n, 0, p, RIGHT_ARM, 6);
        System.arraycopy(n, 6, p, LEFT_ARM, 5);
        System.arraycopy(n, 11, p, LEAN, 6);
        p[RIGHT_LEG] = n[17];
        p[RIGHT_LEG + Joints.KNEE] = n[18];
        p[LEFT_LEG] = n[19];
        p[LEFT_LEG + Joints.KNEE] = n[20];
        p[HEAD_X] = n[21];
        return new Key(at, ease, p);
    }

    /** With the wrist turned so far for the edge to go first: the game holds a weapon with its flat to the sides, right only for a blow from above. */
    private static Key edge(float turned, Key key) {
        key.pose[Joints.RIGHT_EDGE] = turned;
        return key;
    }

    /** The pose at {@code at}, from 0 to 1. The one-off moves hold their first and last poses outside their keys. */
    void pose(float at, float[] out) {
        if (stroke != null) {
            stroke.sample(at, out);
            return;
        }
        int next = 0;
        while (next < keys.length && keys[next].at <= at) next++;
        Key from, to;
        float start, end;
        if (next == 0) {
            System.arraycopy(keys[0].pose, 0, out, 0, SIZE);
            return;
        }
        from = keys[next - 1];
        start = from.at;
        if (next == keys.length) {
            if (!loop) {
                System.arraycopy(from.pose, 0, out, 0, SIZE);
                return;
            }
            to = keys[0];
            end = 1;
        } else {
            to = keys[next];
            end = to.at;
        }
        float t = (at - start) / (end - start);
        t = switch (to.ease) {
            case HIT -> t * t * (1.6F - .6F * t);
            case EASE -> 1 - (1 - t) * (1 - t);
            default -> t * t * (3 - 2 * t);
        };
        for (int i = 0; i < SIZE; i++) out[i] = from.pose[i] + (to.pose[i] - from.pose[i]) * t;
    }
}
