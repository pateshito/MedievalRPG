package rpg.medievalrpg.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import java.util.Locale;

import rpg.medievalrpg.arsenal.Kind;

import static rpg.medievalrpg.client.model.Joints.*;

/**
 * Poses a race model for whatever its character is doing. Every movement is worked out as a row of {@link Joints}: the
 * gait of its {@link MotionStyle}, then what it does in the air or the water, with its hands, and the blow it is giving,
 * each laid over the last. At the end the body is set on its feet and the row is handed to the bones.
 */
final class RaceMotion {
    /** How each class stands: guard of the weapon and support arms, turn and lean, both arms inwards, and outwards. */
    private enum Stance {
        COMMONER (0,    0,     0,      0,     0,    0,    0),
        WARRIOR  (.49F, .23F, .095F, .026F,   0,    0,    0),
        KNIGHT   (.32F, .85F, .146F, .012F,   0,    .24F, 0),
        ARCHER   (.60F, .37F, .235F,-.008F,  .25F,  0,    0),
        RANGER   (.25F, .49F, .078F, .052F,   0,    0,   .05F),
        ASSASSIN (.56F, .59F,-.097F, .095F,   0,    0,    0),
        MAGE     (.97F, .14F,-.106F,-.021F,   0,    0,    0),
        SORCERER (.83F, .70F,-.070F, .013F,   0,    0,   .19F),
        PALADIN  (.64F, .61F, .103F,-.040F,   0,    .24F, 0),
        CLERIC   (.65F, .65F, 0,    -.003F,  .50F,  .50F, 0),
        DRUID    (.16F, .37F,-.115F, .008F,   0,    0,   .10F),
        ENGINEER (.52F, .36F, .040F, .046F,   0,    0,   .03F),
        // The special classes: hunched with a hand out, low and quick, about to pounce, wide and heavy, planted, sideways with
        // both hands up, arms open to the spirits, and low with the weapon ready.
        NECROMANCER     (.30F, .98F,-.080F, .115F,   0,    0,   .08F),
        PLAGUE_ALCHEMIST(.76F, .42F, .125F, .075F,  .18F, .10F,  0),
        BEAST_MASTER    (.44F, .40F, .020F, .140F,   0,    0,   .16F),
        COLOSSUS        (.18F, .21F, 0,     .030F,   0,    0,   .25F),
        RUNE_GUARDIAN   (.42F, .74F, .050F,-.032F,  .12F, .34F,  0),
        MOON_DANCER     (.90F, .94F, .310F,-.030F,   0,    0,   .13F),
        TOTEM_SHAMAN    (.60F, .57F,-.040F,-.016F,   0,    0,   .31F),
        MONSTER_HUNTER  (.71F, .53F, .165F, .088F,  .08F, .17F,  0);

        final float weapon, support, turn, lean, weaponIn, supportIn, open;

        Stance(float weapon, float support, float turn, float lean, float weaponIn, float supportIn, float open) {
            this.weapon = weapon;
            this.support = support;
            this.turn = turn;
            this.lean = lean;
            this.weaponIn = weaponIn;
            this.supportIn = supportIn;
            this.open = open;
        }

        // Resolve by name so a change in the order of the generated outfits cannot swap classes.
        static final Stance[] BY_OUTFIT = new Stance[RaceModelLayers.OUTFITS.length];
        static {
            for (int i = 0; i < BY_OUTFIT.length; i++) {
                BY_OUTFIT[i] = valueOf(RaceModelLayers.OUTFITS[i].toUpperCase(Locale.ROOT));
            }
        }
    }

    /** Ticks between one idle gesture and the next. */
    private static final int GESTURE_EVERY = 190;

    private final RaceModel<?> model;
    final MotionStyle style;
    private final boolean female;
    private final float torso, legLength, halfBoot, heel, toe;
    private final ModelPart tail, brush;
    private Stance stance = Stance.COMMONER;
    private float reach = 1, wide = 1, armSpace;
    /** Held items turn this much in the fist, right and left. */
    float rightGrip, leftGrip, rightEdge, leftEdge;
    private final float[] p = new float[SIZE], q = new float[SIZE];
    private float inhale;
    /** Set only to look at a gesture on its own. */
    Gesture shown;

    RaceMotion(RaceModel<?> model, float[] boxes) {
        this.model = model;
        String key = model.key();
        style = MotionStyle.of(key);
        female = key.endsWith("_female");
        torso = boxes[4];
        legLength = boxes[10];
        halfBoot = boxes[9] * .5F;
        heel = boxes[11] * .5F;
        // Match toe() in race_models.py. The long boots and paws project an extra pixel.
        toe = heel + (boxes[9] >= 5 || style.beastfolk() ? 2.6F : 1.6F);
        tail = model.body.hasChild("tail") ? model.body.getChild("tail") : null;
        brush = tail == null ? null : tail.getChild("brush");
    }

    void fit(int outfit, float build, float shoulders, float hips, float height) {
        stance = Stance.BY_OUTFIT[outfit];
        // Short and stout characters take shorter steps, with the feet and the arms further apart.
        reach = (2 - height) * (1 - (build - 1) * .42F);
        wide = build * hips;
        armSpace = Math.max(0, wide - shoulders) * .23F + Math.max(0, build - 1) * .25F;
    }

    /** Ears and tail back to rest, and the fists closed as usual. */
    void resetDetails() {
        rightGrip = leftGrip = rightEdge = leftEdge = 0;
        model.rightHand.xRot = model.leftHand.xRot = 0;
        model.rightElbow.yRot = model.leftElbow.yRot = 0;
        if (tail != null) {
            tail.resetPose();
            brush.resetPose();
        }
        if (style.goblin() || style.beastfolk()) {
            var ears = model.ears();
            for (int i = 0; i < ears.size(); i++) ears.get(i).resetPose();
        }
    }

    void animate(Actor a, MotionState s) {
        s.update(a, style);
        float clock = (a.ticks + a.seed * 13.7F) * style.breath;
        float idle = (1 - s.move) * (1 - s.move) * (1 - s.crouch);
        boolean lying = a.swim > 0 || a.gliding || a.sleeping || a.spinning;
        java.util.Arrays.fill(p, 0);
        locomotion(a, s, clock, idle);
        if (a.leftHanded) mirror(p);
        boolean calm = !lying && !a.riding && s.air < .05F && s.wet < .05F && s.climb < .05F;
        if (calm && a.use == Actor.Use.NONE && s.strike == null && idle > .2F) gesture(a, idle);
        elsewhere(a, s, clock);
        carry(a, s);
        if (a.use != Actor.Use.NONE || a.main == Actor.Hold.CROSSBOW) use(a, s);
        if (s.strike != null && !a.sleeping && !a.spinning) strike(a, s, lying);
        if (a.leftHanded) mirror(p);
        if (a.hurt > 0) {
            p[LEAN] -= .20F * a.hurt / style.weight;
            p[HEAD_X] -= .26F * a.hurt;
            p[RIGHT_ARM + 2] += .28F * a.hurt;
            p[LEFT_ARM + 2] -= .28F * a.hurt;
            p[RIGHT_LEG + KNEE] += .22F * a.hurt;
            p[LEFT_LEG + KNEE] += .22F * a.hurt;
        }
        if (s.fade > 0) blend(p, s.from, s.fade * s.fade * (3 - 2 * s.fade));
        System.arraycopy(p, 0, s.last, 0, SIZE);
        apply(a, 1 - .8F * Math.max(s.air, Math.max(s.climb, s.wet)), lying || a.riding);
        details(clock, s, idle);
    }

    // ---- On foot --------------------------------------------------------------------------------------------------

    private float run, move;

    private float mix(float stand, float walk, float running) {
        float going = walk + (running - walk) * run;
        return stand + (going - stand) * move;
    }

    private void locomotion(Actor a, MotionState s, float clock, float idle) {
        move = s.move;
        run = s.run;
        var st = style.stand;
        var w = style.walk;
        var r = style.run;
        float phase = s.phase, cos = Mth.cos(phase), sin = Mth.sin(phase);
        float crouch = mix(st.crouch(), w.crouch(), r.crouch()) + (1.62F - .45F * st.crouch()) * s.crouch + .95F * s.land;
        float stride = mix(0, w.stride(), r.stride()) * reach * (1 - .28F * s.crouch) * (a.child ? .9F : 1);
        float forward = mix(0, w.reach(), r.reach()) * s.pace;
        float lift = mix(0, w.lift(), r.lift());
        float spread = mix(st.spread(), w.spread(), r.spread()) * wide + .03F * s.crouch;
        float toes = mix(st.toes(), w.toes(), r.toes());
        // Bounding like an animal brings both legs nearly together.
        float gallop = style == MotionStyle.BEASTFOLK_MALE ? run * move : 0;
        leg(RIGHT_LEG, phase, 1, stride, forward, lift, crouch, spread, toes, s);
        leg(LEFT_LEG, phase + Mth.PI - 2.15F * gallop, -1, stride, forward, lift, crouch, spread, toes, s);

        float beat = phase - .2F - 1.05F * gallop;
        float leap = gallop > 0 ? Mth.lerp(gallop, Mth.square(Mth.cos(beat)), Math.max(0, Mth.cos(beat))) : Mth.square(Mth.cos(beat));
        p[Y] = -mix(0, w.bounce(), r.bounce()) * leap;
        // Weight comes down with every footfall.
        p[Y] += .22F * style.weight * move * Mth.square(Math.max(0, Mth.cos(phase * 2 - .9F))) * (1 - gallop);
        p[X] = mix(0, w.sway(), r.sway()) * sin * (1 - .5F * s.crouch);
        p[LEAN] = st.lean() + (mix(st.lean(), w.lean(), r.lean()) - st.lean()) * (.35F + .65F * s.pace)
                + mix(0, w.nod(), r.nod()) * (gallop > 0 ? Mth.lerp(gallop, Mth.cos(2 * phase - .6F), Mth.sin(beat)) : Mth.cos(2 * phase - .6F))
                + .30F * s.surge * Mth.sqrt(style.weight) * s.pace + .46F * s.crouch + .28F * s.land;
        float twist = mix(0, w.twist(), r.twist());
        p[TURN] = -twist * cos;
        p[HIPS] = .85F * twist * cos;
        p[ROLL] = mix(0, w.roll(), r.roll()) * sin - s.bank - .10F * s.aside * move;
        p[HEAD_X] = mix(st.head(), w.head(), r.head());
        p[HEAD_Z] = -.35F * p[ROLL];

        float swing = mix(0, w.swing(), r.swing()), lag = mix(0, w.lag(), r.lag());
        float elbow = mix(st.elbow(), w.elbow(), r.elbow()) + .22F * s.crouch, pump = mix(0, w.pump(), r.pump());
        float open = mix(st.open(), w.open(), r.open()) + armSpace + .35F * s.land;
        float carry = mix(st.carry(), w.carry(), r.carry()) + .18F * s.crouch, cross = mix(st.cross(), w.cross(), r.cross());
        float right = Mth.cos(phase - lag), left = -right;
        if (gallop > 0) {
            // The arms reach out with the leap and claw the ground together, one a little ahead.
            right = Mth.lerp(gallop, right, Mth.cos(beat - .15F));
            left = Mth.lerp(gallop, left, Mth.cos(beat + .35F));
        }
        arm(RIGHT_ARM, 1, right, swing, elbow, pump, open, carry, cross);
        arm(LEFT_ARM, -1, left, swing, elbow, pump, open, carry, cross);
        quirks(s, a);

        // Breathing, and the weight that goes from one leg to the other now and then.
        float breath = Mth.sin(clock) * style.depth;
        inhale = breath * .22F * (1 - .6F * move);
        p[LEAN] -= .014F * breath;
        p[RIGHT_ARM + 2] += .018F * breath;
        p[LEFT_ARM + 2] -= .018F * breath;
        p[RIGHT_ARM + ELBOW] -= .03F * breath * idle;
        p[LEFT_ARM + ELBOW] -= .03F * breath * idle;
        float hip = Mth.clamp(2.6F * Mth.sin((a.ticks + a.seed * 61) * .013F), -1, 1) * idle;
        float amount = female ? 1 : .45F;
        p[X] += .75F * amount * hip;
        p[ROLL] -= .045F * amount * hip * (female ? 1 : -.4F);
        float relaxed = .30F * amount;
        p[RIGHT_LEG + KNEE] += relaxed * Math.max(0, hip);
        p[RIGHT_LEG] -= .55F * relaxed * Math.max(0, hip);
        p[LEFT_LEG + KNEE] += relaxed * Math.max(0, -hip);
        p[LEFT_LEG] -= .55F * relaxed * Math.max(0, -hip);

        float guard = (1 - .72F * move) * (1 - run);
        float side = a.leftHanded ? -1 : 1;
        int weapon = a.leftHanded ? LEFT_ARM : RIGHT_ARM, support = a.leftHanded ? RIGHT_ARM : LEFT_ARM;
        p[TURN] += side * stance.turn * guard;
        p[LEAN] += stance.lean * guard;
        guard(weapon, stance.weapon * guard + .05F * stance.weapon * breath * idle, stance.weaponIn * guard);
        guard(support, stance.support * guard - .05F * stance.support * breath * idle, stance.supportIn * guard);
        p[RIGHT_ARM + 2] += stance.open * guard;
        p[LEFT_ARM + 2] -= stance.open * guard;
    }

    private void guard(int arm, float raise, float in) {
        p[arm] -= .34F * raise;
        p[arm + ELBOW] -= .83F * raise;
        p[arm + 1] -= (arm == RIGHT_ARM ? 1 : -1) * in;
    }

    /** One leg along its cycle: pushing back on the ground during the second half, folded and coming back in the first. */
    private void leg(int leg, float phase, int side, float stride, float forward, float lift, float crouch, float spread, float toes, MotionState s) {
        float cos = Mth.cos(phase);
        float fold = Math.max(0, Mth.cos(phase - .43F * Mth.PI));
        fold = Mth.lerp(run, fold * Mth.sqrt(fold), fold);
        float yielding = Math.max(0, Mth.cos(phase - 1.25F * Mth.PI));
        float knee = lift * fold + (.13F + .16F * run) * move * yielding * yielding;
        float along = .25F + .75F * Math.min(1, Math.abs(s.ahead) + .25F);
        p[leg] = (stride * cos - forward * (.5F - .5F * cos)) * along - .5F * crouch - (.36F - .06F * run) * knee;
        p[leg + KNEE] = Math.min(2.25F, crouch + knee);
        p[leg + 1] = side * toes;
        p[leg + 2] = side * spread - .30F * s.aside * move * cos * (1 - along * .6F);
    }

    /** One arm: {@code ahead} goes from -1, behind, to 1, in front. */
    private void arm(int arm, int side, float ahead, float swing, float elbow, float pump, float open, float carry, float cross) {
        p[arm] = -swing * ahead - carry + .24F * elbow;
        p[arm + ELBOW] = -Math.max(.04F, elbow + pump * ahead);
        p[arm + 1] = -side * cross * (.35F + .65F * Math.max(0, ahead));
        p[arm + 2] = side * open;
        p[arm + TWIST] = -side * .22F * Math.min(1, elbow);
        p[arm + GRIP] = 0;
    }

    /** What the numbers of a gait cannot say. */
    private void quirks(MotionState s, Actor a) {
        float running = run * move;
        switch (style) {
            case GOBLIN_MALE -> {
                if (running > 0) {
                    // Hands in the air, each flapping its own way.
                    p[RIGHT_ARM + 2] -= running * (.98F + .34F * Mth.sin(s.phase * 2));
                    p[LEFT_ARM + 2] += running * (.98F + .34F * Mth.sin(s.phase * 2 + 1.9F));
                    p[RIGHT_ARM + ELBOW] -= running * .35F * (1 + Mth.sin(s.phase * 2));
                    p[LEFT_ARM + ELBOW] -= running * .35F * (1 + Mth.sin(s.phase * 2 + 2.4F));
                    p[HEAD_Z] += running * .16F * Mth.sin(s.phase);
                }
            }
            case DARK_ELF_FEMALE -> {
                if (running > 0) {
                    p[LEFT_ARM] += (-.62F - p[LEFT_ARM]) * running;
                    p[LEFT_ARM + ELBOW] += (-1.55F - p[LEFT_ARM + ELBOW]) * running;
                    p[LEFT_ARM + TWIST] += (1.05F - p[LEFT_ARM + TWIST]) * running;
                    p[LEFT_ARM + 1] += (.25F - p[LEFT_ARM + 1]) * running;
                }
            }
            case ELF_FEMALE -> {
                // The wrists follow the arms like ribbons.
                p[RIGHT_ARM + GRIP] += move * .45F * Mth.sin(s.phase - 1.1F);
                p[LEFT_ARM + GRIP] -= move * .45F * Mth.sin(s.phase - 1.1F);
            }
            // Forever wondering how things are made: the head tilts to one side, then to the other.
            case GNOME_MALE, GNOME_FEMALE -> p[HEAD_Z] += .13F * (1 - move) * Mth.sin((a.ticks + a.seed * 13.7F) * .7F * style.breath);
            // The neck no longer holds: the head lolls after each step, and rolls by itself when it stands.
            case UNDEAD_MALE, UNDEAD_FEMALE -> {
                p[HEAD_Z] += .16F + .10F * move * Mth.sin(s.phase - 1.2F) + .05F * (1 - move) * Mth.sin((a.ticks + a.seed * 9.1F) * .021F);
                p[RIGHT_ARM] -= .22F * move;
            }
            // Smelling the air in short bursts.
            case RATMAN_MALE, RATMAN_FEMALE -> p[HEAD_X] += .05F * (1 - move) * Mth.sin(a.ticks * .9F)
                    * Math.max(0, Mth.sin((a.ticks + a.seed * 17.3F) * .045F));
            case ORC_MALE, GIANT_MALE, TROLL_MALE, DEMON_MALE -> p[HEAD_Y] += .30F * p[TURN] * move;
            default -> { }
        }
        if (a.child && move > 0) {
            p[Y] -= .7F * move * Mth.square(Mth.cos(s.phase));
            p[RIGHT_ARM + 2] += .18F * move;
            p[LEFT_ARM + 2] -= .18F * move;
        }
    }

    private void gesture(Actor a, float idle) {
        if (shown != null) {
            shown.apply(p, shown.ticks * .4F);
            return;
        }
        float time = a.ticks + a.seed * 37;
        int turn = Mth.floor(time / GESTURE_EVERY);
        int chance = (turn * 0x9E3779B1 ^ a.seed * 0x85EBCA6B);
        chance = (chance ^ chance >>> 15) * 0x2C1B3C6D;
        chance = (chance ^ chance >>> 12) & 0x7FFFFFFF;
        if (chance % 4 == 0) return;
        var gesture = style.gestures[(chance >> 3) % style.gestures.length];
        if (gesture.hands && (a.main != Actor.Hold.NONE || a.off != Actor.Hold.NONE)) return;
        float since = time - turn * (float) GESTURE_EVERY - (chance >> 7) % 30;
        if (since < 0 || since > gesture.ticks) return;
        System.arraycopy(p, 0, q, 0, SIZE);
        gesture.apply(q, since);
        blend(p, q, idle);
    }

    // ---- Off the ground ------------------------------------------------------------------------------------------

    /** Fills a limb of {@link #q}, for both sides alike. */
    private void arms(float x, float y, float z, float elbow, float twist) {
        for (int arm : new int[]{RIGHT_ARM, LEFT_ARM}) {
            int side = arm == RIGHT_ARM ? 1 : -1;
            q[arm] = x;
            q[arm + 1] = side * y;
            q[arm + 2] = side * z;
            q[arm + ELBOW] = elbow;
            q[arm + TWIST] = side * twist;
            q[arm + GRIP] = 0;
        }
    }

    private void legs(float rightX, float rightKnee, float leftX, float leftKnee, float spread) {
        q[RIGHT_LEG] = rightX;
        q[RIGHT_LEG + KNEE] = rightKnee;
        q[LEFT_LEG] = leftX;
        q[LEFT_LEG + KNEE] = leftKnee;
        q[RIGHT_LEG + 1] = q[LEFT_LEG + 1] = 0;
        q[RIGHT_LEG + 2] = spread;
        q[LEFT_LEG + 2] = -spread;
    }

    private void still() {
        java.util.Arrays.fill(q, 0);
    }

    private void elsewhere(Actor a, MotionState s, float clock) {
        if (s.air > .002F) {
            still();
            jump(a, s);
            blend(p, q, s.air);
        }
        if (s.climb > .002F) {
            still();
            float c = Mth.sin(s.climbPhase);
            arms(-2.25F, -.10F, .12F, -.95F, 0);
            legs(-.95F, 1.45F, -.95F, 1.45F, .14F);
            q[RIGHT_ARM] -= .55F * c;
            q[LEFT_ARM] += .55F * c;
            q[RIGHT_ARM + ELBOW] += .55F * c;
            q[LEFT_ARM + ELBOW] -= .55F * c;
            q[RIGHT_LEG] += .50F * c;
            q[RIGHT_LEG + KNEE] -= .60F * c;
            q[LEFT_LEG] -= .50F * c;
            q[LEFT_LEG + KNEE] += .60F * c;
            q[ROLL] = .07F * c;
            q[TURN] = .10F * c;
            blend(p, q, s.climb);
        }
        if (s.wet > .002F && a.swim < 1) {
            still();
            float scull = Mth.sin(s.waterPhase * 1.4F), kick = Mth.sin(s.waterPhase * 2);
            arms(-.62F, .20F + .22F * scull, .72F + .12F * scull, -.72F, -.4F);
            legs(-.42F + .40F * kick, .72F - .38F * kick, -.42F - .40F * kick, .72F + .38F * kick, .10F);
            q[LEAN] = .10F + .10F * move;
            q[Y] = .5F * scull;
            blend(p, q, s.wet);
        }
        if (a.swim > 0) {
            still();
            swim(s);
            blend(p, q, a.swim);
        }
        if (a.riding) {
            float jolt = Mth.sin(clock);
            still();
            arms(-.52F, -.12F, .10F, -.82F - .03F * jolt, -.3F);
            legs(-1.41F, 1.22F, -1.41F, 1.22F, .08F);
            q[RIGHT_LEG + 1] = .31F;
            q[LEFT_LEG + 1] = -.31F;
            q[LEAN] = Math.min(.18F, style.stand.lean());
            blend(p, q, 1);
        } else if (a.gliding) {
            float flutter = .04F * Mth.sin(a.ticks * .5F);
            still();
            arms(.18F, 0, female ? .62F : .42F, -.12F, 0);
            legs(.08F + flutter, .16F, .08F - flutter, .24F, .06F);
            blend(p, q, 1);
        } else if (a.sleeping) {
            still();
            arms(-.10F, 0, .07F, -.24F - .02F * Mth.sin(clock * .6F), -.4F);
            legs(0, .04F, 0, .10F, .03F);
            blend(p, q, 1);
        } else if (a.spinning) {
            still();
            arms(-3.05F, 0, -.12F, 0, 0);
            blend(p, q, 1);
        }
    }

    private void jump(Actor a, MotionState s) {
        float up = Mth.clamp(.5F + s.rise * 1.5F, 0, 1);
        switch (style) {
            case ELF_MALE, ELF_FEMALE -> {
                // A leap with the legs open, landing on the toes.
                arms(Mth.lerp(up, -.10F, .15F), 0, Mth.lerp(up, female ? 1.35F : 1.05F, female ? .85F : .55F), -.28F, 0);
                legs(Mth.lerp(up, -.45F, -1.05F), Mth.lerp(up, .25F, .75F), Mth.lerp(up, .22F, .85F), Mth.lerp(up, .20F, .45F), .02F);
                q[LEAN] = .04F;
            }
            case DARK_ELF_MALE, DARK_ELF_FEMALE -> {
                arms(Mth.lerp(up, .75F, .95F), 0, Mth.lerp(up, .80F, .35F), -.20F, 0);
                legs(Mth.lerp(up, -.75F, -1.45F), Mth.lerp(up, .95F, 2.0F), Mth.lerp(up, .05F, -.75F), Mth.lerp(up, .60F, 1.75F), .03F);
                q[LEAN] = Mth.lerp(up, .20F, .42F);
            }
            case DWARF_MALE, DWARF_FEMALE, GNOME_MALE, GNOME_FEMALE -> {
                // Not made for this: the arms go round and the feet look for the ground.
                float spin = a.ticks * .95F;
                arms(-.95F, 0, .85F, -.45F, 0);
                q[RIGHT_ARM] += .75F * Mth.sin(spin) * (1.15F - up);
                q[LEFT_ARM] += .75F * Mth.sin(spin + 2.6F) * (1.15F - up);
                legs(-.35F + .35F * Mth.sin(spin), .55F, -.35F - .35F * Mth.sin(spin), .55F, .16F);
                q[LEAN] = .06F;
            }
            case GOBLIN_MALE, GOBLIN_FEMALE -> {
                arms(Mth.lerp(up, -2.75F, -.45F), 0, Mth.lerp(up, -.62F, .75F), Mth.lerp(up, -.25F, -1.1F), 0);
                legs(Mth.lerp(up, -.70F, -1.30F), Mth.lerp(up, .75F, 2.05F), Mth.lerp(up, -.60F, -1.30F), Mth.lerp(up, .75F, 2.05F), .36F);
                q[LEAN] = Mth.lerp(up, .15F, .45F);
            }
            case ORC_MALE, ORC_FEMALE, DEMON_MALE, DEMON_FEMALE -> {
                arms(Mth.lerp(up, -.75F, -1.55F), .25F, Mth.lerp(up, .75F, .42F), Mth.lerp(up, -.75F, -1.35F), -.3F);
                legs(Mth.lerp(up, -.45F, -1.15F), Mth.lerp(up, .55F, 1.45F), Mth.lerp(up, .05F, .30F), Mth.lerp(up, .35F, 1.05F), .12F);
                q[LEAN] = Mth.lerp(up, .16F, .34F);
            }
            case GIANT_MALE, GIANT_FEMALE, TROLL_MALE, TROLL_FEMALE -> {
                arms(Mth.lerp(up, -.45F, -.25F), 0, Mth.lerp(up, .85F, .42F), -.45F, 0);
                legs(Mth.lerp(up, -.28F, -.62F), Mth.lerp(up, .35F, .85F), Mth.lerp(up, -.05F, .16F), Mth.lerp(up, .25F, .50F), .10F);
                q[LEAN] = .08F;
            }
            case BEASTFOLK_MALE, BEASTFOLK_FEMALE, RATMAN_MALE, RATMAN_FEMALE, LIZARDMAN_MALE, LIZARDMAN_FEMALE -> {
                arms(Mth.lerp(up, -1.15F, -1.95F), -.12F, .12F, Mth.lerp(up, -.55F, -.35F), 0);
                legs(Mth.lerp(up, -1.05F, .55F), Mth.lerp(up, 1.05F, .85F), Mth.lerp(up, -.90F, .75F), Mth.lerp(up, 1.05F, .75F), .06F);
                q[LEAN] = Mth.lerp(up, .32F, .62F);
            }
            case HUMAN_FEMALE -> {
                arms(Mth.lerp(up, -.25F, -.70F), 0, Mth.lerp(up, 1.05F, .50F), Mth.lerp(up, -.45F, -.95F), 0);
                legs(Mth.lerp(up, -.40F, -1.30F), Mth.lerp(up, .45F, 1.75F), Mth.lerp(up, .10F, .30F), Mth.lerp(up, .35F, .95F), .02F);
                q[LEAN] = .06F;
            }
            default -> {
                arms(Mth.lerp(up, -.45F, -.85F), 0, Mth.lerp(up, .85F, .38F), Mth.lerp(up, -.55F, -1.05F), 0);
                legs(Mth.lerp(up, -.32F, -1.08F), Mth.lerp(up, .40F, 1.45F), Mth.lerp(up, .06F, .34F), Mth.lerp(up, .28F, .70F), .05F);
                q[LEAN] = Mth.lerp(up, .06F, .16F);
            }
        }
    }

    /** The body lies face down, so an arm at -PI reaches ahead and one at 0 rests along the side. */
    private void swim(MotionState s) {
        float t = s.waterPhase * 1.5F, kick = Mth.sin(t * 2.6F);
        switch (style) {
            case DWARF_MALE, DWARF_FEMALE, GNOME_MALE, GNOME_FEMALE, GOBLIN_MALE, GOBLIN_FEMALE, BEASTFOLK_MALE, BEASTFOLK_FEMALE,
                 RATMAN_MALE, RATMAN_FEMALE -> {
                // Paddles with the hands under the chin.
                float c = Mth.cos(t * 1.7F), d = Mth.sin(t * 1.7F);
                arms(-2.05F, -.12F, .16F, -.95F, 0);
                q[RIGHT_ARM] += .62F * c;
                q[LEFT_ARM] -= .62F * c;
                q[RIGHT_ARM + ELBOW] += .55F * d;
                q[LEFT_ARM + ELBOW] -= .55F * d;
                legs(-.25F + .42F * d, .75F + .45F * c, -.25F - .42F * d, .75F - .45F * c, .16F);
            }
            case DARK_ELF_MALE, DARK_ELF_FEMALE, ELF_MALE, ELF_FEMALE, LIZARDMAN_MALE, LIZARDMAN_FEMALE -> {
                // One wave from the hands to the feet.
                float wave = Mth.sin(t * 1.3F), after = Mth.sin(t * 1.3F - 1.3F), last = Mth.sin(t * 1.3F - 2.3F);
                boolean dark = style != MotionStyle.ELF_MALE && style != MotionStyle.ELF_FEMALE;
                if (dark) arms(.16F + .10F * wave, 0, .12F, -.08F, 0);
                else arms(-2.95F + .18F * wave, -.12F, -.05F, -.12F, 0);
                legs(.26F * after, .34F + .34F * last, .26F * after, .34F + .34F * last, .01F);
                q[LEAN] = .13F * wave;
            }
            case ORC_MALE, ORC_FEMALE -> {
                // Both arms at once, out of the water and down.
                float turn = t % Mth.TWO_PI - Mth.PI;
                arms(-turn - Mth.PI, 0, .22F, turn > 0 ? -.55F * Mth.sin(turn) : -.35F * Mth.sin(-turn), 0);
                legs(.20F * kick, .28F - .24F * kick, .20F * kick, .28F - .24F * kick, .05F);
                q[LEAN] = -.14F * Mth.cos(turn);
            }
            default -> {
                // The crawl: one arm pulls while the other comes back over the water.
                stroke(RIGHT_ARM, 1, t);
                stroke(LEFT_ARM, -1, t + Mth.PI);
                legs(.24F * kick, .22F - .20F * kick, -.24F * kick, .22F + .20F * kick, .03F);
                q[ROLL] = 0;
                q[TURN] = .32F * Mth.sin(t);
            }
        }
        q[HEAD_X] = 0;
    }

    private void stroke(int arm, int side, float t) {
        float turn = Mth.positiveModulo(t, Mth.TWO_PI);
        // From -PI, ahead, down to 0 under the body; then back over the shoulder.
        q[arm] = turn < Mth.PI ? -Mth.PI + turn : turn - Mth.PI;
        if (turn >= Mth.PI) q[arm] = Mth.PI * ((turn - Mth.PI) / Mth.PI);
        q[arm + 2] = side * (.10F + .30F * Math.max(0, -Mth.sin(turn)));
        q[arm + ELBOW] = -.25F - .85F * Math.max(0, -Mth.sin(turn));
        q[arm + 1] = q[arm + TWIST] = q[arm + GRIP] = 0;
    }

    // ---- Hands ---------------------------------------------------------------------------------------------------

    /** Arms with something in the hand swing less. From here to {@link #strike} the right hand is the main one. */
    private void carry(Actor a, MotionState s) {
        float free = 1 - Math.max(a.swim, Math.max(s.climb, a.sleeping || a.spinning || a.gliding ? 1 : 0));
        if (free <= 0) return;
        if (a.mainKind != null && a.mainKind.twoHanded && a.mainKind.melee() && a.off == Actor.Hold.NONE && !a.riding) {
            both(a, free, s);
            return;
        }
        hold(RIGHT_ARM, a.main, a.mainKind, 1, free, s);
        hold(LEFT_ARM, a.off, a.offKind, -1, free, s);
    }

    /** A great weapon across the body, the other hand further along the shaft. Running, only the strong one keeps it. */
    private void both(Actor a, float free, MotionState s) {
        System.arraycopy(p, 0, q, 0, SIZE);
        float swing = p[RIGHT_ARM] * .18F, breath = .03F * Mth.sin((a.ticks + a.seed * 13.7F) * .06F);
        boolean pole = a.main == Actor.Hold.POLE;
        set(RIGHT_ARM, -.42F + swing + breath, -.16F, .06F, -.78F, -.10F, pole ? .10F : -.12F);
        set(LEFT_ARM, -.72F + swing + breath, pole ? .30F : .42F, 0, pole ? -.95F : -.72F, .35F, 0);
        float w = free * (1 - .6F * s.air), running = s.run * s.move;
        blend(p, q, RIGHT_ARM, 6, w * (1 - .45F * running));
        blend(p, q, LEFT_ARM, 6, w * (1 - .85F * running));
        p[RIGHT_ARM + GRIP] += .55F * running * w;
    }

    private void hold(int arm, Actor.Hold held, Kind kind, int side, float free, MotionState s) {
        if (held == Actor.Hold.NONE) return;
        float w = free * (1 - .6F * s.air);
        if (held == Actor.Hold.SHIELD) {
            p[arm] += (p[arm] * .35F - .12F - p[arm]) * w;
            p[arm + 1] += (-side * .22F - p[arm + 1]) * w;
            p[arm + ELBOW] += (-.92F - p[arm + ELBOW]) * w;
            p[arm + TWIST] += (-side * .25F - p[arm + TWIST]) * w;
            return;
        }
        boolean blade = held == Actor.Hold.BLADE || held == Actor.Hold.AXE || held == Actor.Hold.MACE;
        float running = s.run * s.move;
        float x = p[arm] * (.55F - .2F * running) + (blade ? .20F * running : 0);
        float elbow = p[arm + ELBOW] * .5F - .26F - (blade ? .10F * running : 0);
        p[arm] += (x - p[arm]) * w;
        p[arm + ELBOW] += (elbow - p[arm + ELBOW]) * w;
        // Running, the point goes down and back, out of the way of the knees.
        if (blade) p[arm + GRIP] += .85F * running * w;
        if (kind == Kind.SPEAR) {
            // Upright, like somebody on watch, and level at a run.
            p[arm + ELBOW] -= .30F * (1 - running) * w;
            p[arm + GRIP] -= .72F * (1 - running) * w;
        }
    }

    private void set(int arm, float x, float y, float z, float elbow, float twist, float grip) {
        q[arm] = x;
        q[arm + 1] = y;
        q[arm + 2] = z;
        q[arm + ELBOW] = elbow;
        q[arm + TWIST] = twist;
        q[arm + GRIP] = grip;
    }

    private void use(Actor a, MotionState s) {
        if (a.useOff) mirror(p);
        System.arraycopy(p, 0, q, 0, SIZE);
        float yaw = (a.useOff != a.leftHanded ? -1 : 1) * a.lookYaw, pitch = a.lookPitch, t = a.useTicks;
        float firm = 1 - .8F * s.move;
        switch (a.use) {
            case BOW -> {
                float draw = Math.min(1, t / 18);
                draw = draw * (2 - draw);
                float shake = (style.goblin() ? .05F : .012F) * draw * Mth.sin(t * 1.9F);
                q[TURN] = -.62F * draw + .4F * yaw;
                q[LEAN] = q[LEAN] * .5F - .05F * draw;
                q[ROLL] *= .3F;
                set(RIGHT_ARM, -1.57F + pitch + shake, yaw - .06F, 0, -.03F, 0, 0);
                set(LEFT_ARM, -1.46F + pitch + shake, yaw + Mth.lerp(draw, .62F, .10F), 0, Mth.lerp(draw, -.35F, -2.25F), 1.50F, 0);
                plant(-.20F, .16F, .28F, .10F, firm);
            }
            case CROSSBOW -> {
                float pull = Math.min(1, t / 25);
                set(RIGHT_ARM, -.72F, -.42F, 0, -.42F, 0, 0);
                set(LEFT_ARM, -.95F + .35F * pull, .62F - .20F * pull, 0, -.25F - 1.15F * pull, .5F, 0);
                q[LEAN] = .22F;
                q[HEAD_X] = .18F;
                plant(-.35F, .45F, .15F, .30F, firm);
            }
            case BLOCK -> {
                if ((a.useOff ? a.offKind : a.mainKind) == Kind.QUARTERSTAFF) {
                    // The staff level in front, one hand at each side.
                    set(RIGHT_ARM, -1.20F + .5F * Mth.clamp(pitch, -1F, .44F), .18F + .4F * yaw, 0, -.55F, 0, 1.0F);
                    set(LEFT_ARM, -1.25F + .5F * Mth.clamp(pitch, -1F, .44F), -.10F + .4F * yaw, 0, -.55F, 0, 0);
                    q[LEAN] = Math.max(q[LEAN], .10F);
                    plant(-.42F, .50F, .30F, .40F, firm);
                    break;
                }
                set(RIGHT_ARM, -.26F + .5F * Mth.clamp(pitch, -1.2F, .44F), -.52F + Mth.clamp(yaw, -.5F, .5F), 0, -.72F, 0, 0);
                q[TURN] = -.40F;
                q[LEAN] = Math.max(q[LEAN], .16F);
                q[LEFT_ARM + ELBOW] = Math.min(q[LEFT_ARM + ELBOW], -.75F);
                plant(-.62F, .72F, .22F, .55F, firm);
            }
            case SPEAR -> {
                float back = Math.min(1, t / 9);
                set(RIGHT_ARM, -2.75F + .4F * pitch, .12F * back, 0, -.38F, 0, 0);
                set(LEFT_ARM, -1.40F + pitch, yaw + .12F, 0, -.10F, 0, 0);
                q[TURN] = .58F * back;
                q[LEAN] = -.12F * back;
                plant(.38F, .32F, -.42F, .20F, firm);
            }
            case EAT, DRINK -> {
                boolean drink = a.use == Actor.Use.DRINK;
                float raise = Math.min(1, t / 5), bite = drink ? 0 : Mth.sin(t * 1.5F);
                set(RIGHT_ARM, -1.12F * raise, -.36F * raise, .06F, -.35F - (1.25F + .10F * bite) * raise, -.35F * raise, 0);
                q[HEAD_X] += drink ? -.34F * Math.min(1, t / 20) : (.10F + .07F * bite) * raise;
            }
            case SPYGLASS -> {
                set(RIGHT_ARM, -1.32F + pitch, yaw - .30F, 0, -.60F, 0, 0);
                q[LEAN] += .06F;
            }
            case HORN -> {
                set(RIGHT_ARM, -1.12F + Mth.clamp(pitch, -1.2F, 1.2F), yaw - .50F, 0, -.36F, 0, 0);
                q[LEAN] -= .12F;
                q[HEAD_X] -= .12F;
            }
            case BRUSH -> {
                set(RIGHT_ARM, -.62F, -.10F + .24F * Mth.sin(t * .63F), 0, -.42F, 0, 0);
                q[LEAN] += .22F;
                plant(-.30F, .45F, .12F, .40F, firm);
            }
            case NONE -> {
                // A loaded crossbow stays at the shoulder.
                set(RIGHT_ARM, -1.47F + pitch, yaw - .30F, 0, -.06F, 0, 0);
                set(LEFT_ARM, -1.45F + pitch, yaw + .56F, 0, -.16F, .3F, 0);
                q[LEAN] *= .7F;
            }
        }
        blend(p, q, a.use == Actor.Use.NONE && s.strike != null ? 0 : 1);
        if (a.useOff) mirror(p);
    }

    /** Puts the feet in position when standing: right thigh and knee, left thigh and knee. */
    private void plant(float right, float rightKnee, float left, float leftKnee, float amount) {
        q[RIGHT_LEG] += (right - q[RIGHT_LEG]) * amount;
        q[RIGHT_LEG + KNEE] += (rightKnee - q[RIGHT_LEG + KNEE]) * amount;
        q[LEFT_LEG] += (left - q[LEFT_LEG]) * amount;
        q[LEFT_LEG + KNEE] += (leftKnee - q[LEFT_LEG + KNEE]) * amount;
    }

    private void strike(Actor a, MotionState s, boolean lying) {
        float at = s.progress();
        boolean off = s.strikeOff != s.flipped;
        s.strike.pose(at, q);
        if (off) mirror(p);
        float w = s.weight();
        // Blows go where the eyes are.
        float yaw = (off != a.leftHanded ? -1 : 1) * a.lookYaw;
        for (int arm : new int[]{RIGHT_ARM, LEFT_ARM}) {
            float raised = Mth.clamp(-q[arm] / 1.2F, 0, 1);
            q[arm] += .75F * a.lookPitch * raised;
            q[arm + 1] += .55F * yaw * raised;
        }
        q[LEAN] += .22F * Math.max(0, a.lookPitch) + .5F * p[LEAN];
        boolean otherFree = (off ? a.main : a.off) == Actor.Hold.NONE;
        blend(p, q, RIGHT_ARM, 6, w);
        blend(p, q, RIGHT_EDGE, 1, w);
        if (otherFree || !s.strike.both) blend(p, q, LEFT_ARM, 6, otherFree ? w : .35F * w);
        if (!lying) {
            blend(p, q, LEAN, 3, w);
            p[HIPS] *= 1 - w;
            p[X] *= 1 - w;
            p[Y] += (q[Y] - p[Y] * s.move) * w * (1 - s.air);
            p[Z] += q[Z] * w * (1 - .55F * s.move);
            p[HEAD_X] += q[HEAD_X] * w;
            float legs = w * (1 - Math.max(s.air, Math.max(s.climb, s.wet))) * (a.riding ? 0 : 1);
            // On the move the feet keep walking, unless they are the ones that hit.
            boolean kick = s.strike == Move.KICK || s.strike == Move.KNEE;
            float planted = legs * (1 - (kick ? .35F : .88F) * s.move);
            for (int leg : new int[]{RIGHT_LEG, LEFT_LEG}) {
                p[leg] += (q[leg] - p[leg]) * planted;
                p[leg + KNEE] += (Math.max(q[leg + KNEE], .5F * style.stand.crouch()) - p[leg + KNEE]) * planted;
            }
        }
        if (off) mirror(p);
    }

    // ---- Bones ---------------------------------------------------------------------------------------------------

    private float dx, dy, dz;

    /** Hands the pose to the bones, which stand at the race's own pivots. {@code footing}: how far to stand on the feet. */
    private void apply(Actor a, float footing, boolean floating) {
        var body = model.body;
        float hipX = body.x, hipY = body.y + torso, hipZ = body.z;
        for (int side = 0; side < 2; side++) {
            var leg = side == 0 ? model.rightLeg : model.leftLeg;
            var knee = side == 0 ? model.rightKnee : model.leftKnee;
            int at = side == 0 ? RIGHT_LEG : LEFT_LEG;
            leg.setRotation(p[at], p[at + 1], p[at + 2]);
            knee.xRot = p[at + KNEE];
            float span = leg.x - hipX;
            leg.x = hipX + span * Mth.cos(p[HIPS]);
            leg.z -= span * Mth.sin(p[HIPS]);
        }
        float drop = floating ? 0 : (24 - lowestSole()) * footing;
        float x = p[X], y = p[Y] + drop, z = p[Z];
        for (var leg : new ModelPart[]{model.rightLeg, model.leftLeg}) {
            leg.x += x;
            leg.y += y;
            leg.z += z;
        }
        // The other bones are siblings of the body: carry the neck and the shoulders with it as it turns about the belt.
        turn(0, -torso, 0);
        float neckX = hipX + x + dx, neckY = hipY + y + dy, neckZ = hipZ + z + dz;
        for (var part : new ModelPart[]{model.head, model.rightArm, model.leftArm}) {
            turn(part.x - body.x, part.y - body.y - inhale, part.z - body.z);
            part.setPos(neckX + dx, neckY + dy, neckZ + dz);
        }
        body.setPos(neckX, neckY, neckZ);
        body.setRotation(p[LEAN], p[TURN], p[ROLL]);
        float pitch = a.gliding ? -.785F : a.swim > 0 ? Mth.lerp(a.swim, a.lookPitch, -.785F) : a.lookPitch;
        model.head.setRotation(pitch + p[HEAD_X], a.lookYaw + p[HEAD_Y], p[HEAD_Z] + .3F * p[ROLL]);
        rightGrip = limb(model.rightArm, model.rightElbow, model.rightHand, RIGHT_ARM);
        leftGrip = limb(model.leftArm, model.leftElbow, model.leftHand, LEFT_ARM);
        rightEdge = p[RIGHT_EDGE];
        leftEdge = p[LEFT_EDGE];
    }

    private float limb(ModelPart arm, ModelPart elbow, ModelPart hand, int at) {
        arm.setRotation(p[at], p[at + 1], p[at + 2] + .5F * p[ROLL]);
        elbow.xRot = p[at + ELBOW];
        elbow.yRot = p[at + TWIST];
        // What is held turns in the fist; the wrist follows only part of the way.
        hand.xRot = Mth.clamp(p[at + GRIP], -1.1F, .45F);
        return p[at + GRIP];
    }

    /** Turns a point with the trunk. */
    private void turn(float x, float y, float z) {
        float sin = Mth.sin(p[LEAN]), cos = Mth.cos(p[LEAN]);
        float y1 = y * cos - z * sin, z1 = y * sin + z * cos;
        sin = Mth.sin(p[TURN]);
        cos = Mth.cos(p[TURN]);
        float x2 = x * cos + z1 * sin;
        dz = z1 * cos - x * sin;
        sin = Mth.sin(p[ROLL]);
        cos = Mth.cos(p[ROLL]);
        dx = x2 * cos - y1 * sin;
        dy = x2 * sin + y1 * cos;
    }

    float lowestSole() {
        return Math.max(sole(model.rightLeg, model.rightKnee), sole(model.leftLeg, model.leftKnee));
    }

    /** Project the shin and the leading corner of the boot through both hinges. The spread
     * contributes the outer edge of the boot. Ignore the small yaw and fabric padding. */
    private float sole(ModelPart leg, ModelPart knee) {
        float cos = Mth.cos(leg.xRot), sin = Mth.sin(leg.xRot) * leg.zScale;
        float c = Mth.cos(knee.xRot), s = Mth.sin(knee.xRot);
        float pitch = cos * s + sin * c;
        float edge = pitch > 0 ? -toe : heel;
        float depth = knee.y * cos - knee.z * sin + (legLength - knee.y) * (cos * c - sin * s)
                - (edge - knee.z) * pitch;
        return leg.y + depth * Mth.cos(leg.zRot) + halfBoot * leg.xScale * Math.abs(leg.zRot);
    }

    private void details(float clock, MotionState s, float idle) {
        float cos = Mth.cos(s.phase), sin = Mth.sin(s.phase), speed = s.move, running = s.run * speed;
        if (tail != null) {
            // Two segments with a delayed tip, curling up out of the way of the heels and streaming behind at a run.
            tail.yRot = .32F * (1 - running) + .54F * Mth.sin(clock) * (1 - speed) + (.55F - .25F * running) * speed * sin;
            tail.xRot = tail.getInitialPose().xRot + .28F * speed + .30F * running * cos - .55F * s.air - .35F * p[LEAN] * running;
            brush.yRot = .11F + .43F * Mth.sin(clock - .8F) * (1 - speed) + speed * (.37F * sin - .32F * cos);
            brush.xRot = brush.getInitialPose().xRot - .21F * speed - .55F * running + .12F * Mth.cos(clock);
        }
        if (style.goblin() || style.beastfolk()) {
            float attention = Math.max(0, Mth.sin(.62F * clock - 1.2F));
            attention *= attention * attention * attention;
            float flick = idle * attention * Mth.sin(clock * 3) * .21F + .065F * speed * cos + .28F * running + .3F * s.air;
            var ears = model.ears();
            for (int i = 0; i < ears.size(); i++) {
                var ear = ears.get(i);
                ear.zRot = ear.getInitialPose().zRot + (ear.x < 0 ? flick : -flick);
            }
        }
    }
}
