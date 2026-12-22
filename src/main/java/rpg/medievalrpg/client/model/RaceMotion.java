package rpg.medievalrpg.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

import java.util.Locale;

/** Third-person locomotion. A renderer is shared by many characters, so every pose is a function
 * of the current walk distance, time and appearance. Angles are radians, offsets are model pixels. */
final class RaceMotion {
    private enum Gait {
        // Walk distance is measured in world blocks. Shorter races need faster cycles even
        // at the same movement speed. Keep cadence constant through transitions.
        //          cadence stride lift  lean  stance arm arc twist roll  breath
        HUMAN       (1.00F, .77F, .97F, .025F, .044F, .72F, .125F, .042F, .092F),
        ELF         ( .90F, .82F, .83F,-.025F, .018F, .56F, .080F, .018F, .069F),
        DARK_ELF    ( .97F, .78F, .94F, .094F, .055F, .51F, .149F, .036F, .078F),
        DWARF       (1.39F, .86F, .84F, .052F, .105F, .55F, .085F, .086F, .096F),
        GOBLIN      (1.58F, .76F, 1.22F,.169F, .072F, .75F, .172F, .084F, .148F),
        ORC         ( .93F, .78F, .89F, .130F, .123F, .87F, .202F, .079F, .085F),
        GIANT       ( .70F, .80F, .71F, .043F, .083F, .67F, .104F, .065F, .054F),
        BEASTFOLK   (1.07F, .74F, 1.18F,.123F, .066F, .76F, .160F, .060F, .116F),
        TROLL       ( .74F, .80F, .72F, .165F, .120F, .92F, .190F, .092F, .058F),
        GNOME       (1.72F, .80F, 1.08F,.040F, .070F, .82F, .110F, .104F, .132F);

        final float cadence, stride, lift, lean, stance, arc, twist, roll, breath;

        Gait(float cadence, float stride, float lift, float lean, float stance, float arc,
             float twist, float roll, float breath) {
            this.cadence = cadence;
            this.stride = stride;
            this.lift = lift;
            this.lean = lean;
            this.stance = stance;
            this.arc = arc;
            this.twist = twist;
            this.roll = roll;
            this.breath = breath;
        }
    }

    /** Guard angles for the weapon and support hands, turn towards the lead side, pitch and arm freedom. */
    private enum Stance {
        COMMONER (0,    0,     0,      0,     1),
        WARRIOR  (.49F, .23F, .095F, .026F,  .94F),
        KNIGHT   (.32F, .85F, .146F, .012F,  .63F),
        ARCHER   (.60F, .37F, .235F,-.008F,  .83F),
        RANGER   (.25F, .49F, .078F, .052F,  .97F),
        ASSASSIN (.56F, .59F,-.097F, .095F, 1.06F),
        MAGE     (.97F, .14F,-.106F,-.021F,  .65F),
        SORCERER (.83F, .70F,-.070F, .013F,  .74F),
        PALADIN  (.64F, .61F, .103F,-.040F,  .58F),
        CLERIC   (.65F, .65F, 0,    -.003F,  .52F),
        DRUID    (.16F, .37F,-.115F, .008F,  .89F),
        ENGINEER (.52F, .36F, .040F, .046F, 1.02F);

        final float weapon, support, turn, lean, freedom;

        Stance(float weapon, float support, float turn, float lean, float freedom) {
            this.weapon = weapon;
            this.support = support;
            this.turn = turn;
            this.lean = lean;
            this.freedom = freedom;
        }

        // Resolve by name so a change in the order of the generated outfits cannot swap classes.
        static final Stance[] BY_OUTFIT = new Stance[RaceModelLayers.OUTFITS.length];
        static {
            for (int i = 0; i < BY_OUTFIT.length; i++) {
                BY_OUTFIT[i] = valueOf(RaceModelLayers.OUTFITS[i].toUpperCase(Locale.ROOT));
            }
        }
    }

    private final RaceModel<?> model;
    private final Gait gait;
    private final boolean female;
    private final float torso, legLength, halfBoot, heel, toe;
    private final ModelPart tail, brush;
    private Stance stance = Stance.COMMONER;
    private float balance = 1, reach = 1, width = 1, armSpace = .06F;

    RaceMotion(RaceModel<?> model, float[] boxes) {
        this.model = model;
        String key = model.key();
        gait = Gait.valueOf(key.substring(0, key.lastIndexOf('_')).toUpperCase(Locale.ROOT));
        female = key.endsWith("_female");
        torso = boxes[4];
        legLength = boxes[10];
        halfBoot = boxes[9] * .5F;
        heel = boxes[11] * .5F;
        // Match toe() in race_models.py. The long boots and paws project an extra pixel.
        toe = heel + (boxes[9] >= 5 || gait == Gait.BEASTFOLK ? 2.6F : 1.6F);
        tail = model.body.hasChild("tail") ? model.body.getChild("tail") : null;
        brush = tail == null ? null : tail.getChild("brush");
    }

    void fit(int outfit, float build, float shoulders, float hips, float height) {
        stance = Stance.BY_OUTFIT[outfit];
        // Start from the two silhouettes, then let the player's actual proportions drive the balance.
        width = build * hips;
        balance = (female ? 1.13F : .95F) * hips / shoulders;
        reach = (female ? .97F : 1.02F) * (2 - height) * (1 - (build - 1) * .42F);
        armSpace = .042F + gait.stance * .65F + (female ? .002F : .023F)
                + Math.max(0, width - shoulders) * .23F;
    }

    /** The menu and special vanilla poses can follow any animated character on this same model. */
    void resetDetails() {
        if (tail != null) {
            tail.resetPose();
            brush.resetPose();
        }
        if (hasMobileEars()) {
            var ears = model.ears();
            for (int i = 0; i < ears.size(); i++) ears.get(i).resetPose();
        }
    }

    private boolean hasMobileEars() {
        return gait == Gait.GOBLIN || gait == Gait.BEASTFOLK;
    }

    /** The leg clock depends only on distance. Changing speed, stance or equipment mid-step
     * cannot swap the supporting foot. Only the breathing and idle gestures use elapsed ticks. */
    void animate(float swing, float intensity, float ticks, HumanoidArm mainArm, boolean busy) {
        float speed = Mth.clamp(intensity, 0, 1);
        float phase = swing * (.6662F * gait.cadence);
        float path = Mth.cos(phase);
        float lift = Mth.sin(phase);
        float run = model.crouching ? 0 : Mth.clamp((speed - .68F) / .32F, 0, 1);
        float stride = speed * gait.stride * reach * (model.crouching ? .72F : 1);
        float load = 1 - lift * lift;
        float spring = switch (gait) {
            case BEASTFOLK -> .25F + .34F * run;
            case GOBLIN, GNOME -> .35F;
            case DWARF, GIANT, TROLL -> 0;
            default -> .05F;
        };
        float bend = (model.crouching ? .41F : 0) + (stance == Stance.ASSASSIN ? .18F : 0)
                + switch (gait) {
                    case GOBLIN, BEASTFOLK -> .23F;
                    case DARK_ELF, TROLL -> .14F;
                    case ORC, DWARF, GNOME -> .10F;
                    default -> .025F;
                };
        float spread = gait.stance * width / balance + (model.crouching ? .038F : 0);
        float kneeLift = speed * gait.lift * (.72F + .33F * run);
        step(model.rightLeg, model.rightKnee, stride * path, bend, kneeLift * lift, spread);
        step(model.leftLeg, model.leftKnee, -stride * path, bend, -kneeLift * lift, -spread);

        // Anchor the lower of the two soles to the floor. Recoil is strongest on heavy frames.
        float impact = gait == Gait.DWARF || gait == Gait.ORC || gait == Gait.GIANT || gait == Gait.TROLL ? .27F : .09F;
        float ground = Math.max(sole(model.rightLeg, model.rightKnee), sole(model.leftLeg, model.leftKnee));
        float drop = 24 - ground + speed * (impact * path * lift - spring * (1 - load));
        float shift = speed * lift * (.16F + gait.roll * 4) * balance * width;
        model.rightLeg.y += drop;
        model.leftLeg.y += drop;
        model.rightLeg.x += shift;
        model.leftLeg.x += shift;
        moveUpper(shift, drop, 0);
        float clock = ticks * gait.breath;
        float breath = Mth.sin(clock);
        float idle = (1 - speed) * (1 - speed);
        float attention = Math.max(0, Mth.sin(.62F * clock - 1.2F));
        attention *= attention;
        attention *= attention;
        details(clock, attention, lift, path, speed, idle);
        // Keep both hands and the aim direction under vanilla control throughout an action.
        if (busy) return;

        float hand = mainArm == HumanoidArm.RIGHT ? 1 : -1;
        float sway = speed * lift;
        float drive = speed * path;
        float roll = gait.roll * sway / balance;
        float turn = hand * stance.turn * (1 - .71F * speed) - gait.twist * drive / balance;
        float lean = gait.lean + stance.lean + .037F * speed + .116F * run;
        float guard = 0;
        float wave = Mth.sin(.54F * clock);
        float accent = idle * attention;
        var head = model.head;
        switch (gait) {
            case HUMAN -> {
                roll += .025F * idle * wave;
                head.yRot += hand * .095F * accent;
                turn += hand * .067F * accent;
                guard = .11F * accent;
            }
            case ELF -> {
                head.xRot -= .067F + .024F * breath;
                head.yRot -= hand * .14F * accent;
                turn += .047F * idle * wave;
                roll *= .58F;
            }
            case DARK_ELF -> {
                turn += hand * .13F * (1 - speed);
                head.zRot += hand * .058F * idle;
                head.yRot -= hand * .12F * accent;
                guard = .19F;
            }
            case DWARF -> {
                lean += .031F * speed * (2 * load - 1);
                head.xRot -= .055F * (1 - speed) - .086F * accent;
                guard = .14F + .23F * accent;
            }
            case GOBLIN -> {
                head.yRot += .31F * accent * Mth.sin(clock * 1.7F);
                head.zRot += .14F * idle * wave + .052F * sway;
                lean += .048F * breath * idle + .04F * speed * (2 * load - 1);
                guard = .32F + .15F * idle * breath;
            }
            case ORC -> {
                roll += .05F * idle * wave;
                lean += .034F * breath;
                head.xRot += .043F - .087F * accent;
                turn -= hand * .093F * accent;
                guard = .18F + .19F * accent;
            }
            case GIANT -> {
                head.xRot += .091F + .03F * breath;
                head.yRot += .17F * idle * wave;
                roll -= .037F * drive;
                lean += .025F * wave;
            }
            case BEASTFOLK -> {
                head.yRot -= .18F * accent;
                head.zRot -= .10F * accent;
                lean += .066F * speed * (2 * load - 1);
                guard = .24F;
            }
            case GNOME -> {
                // Always looking at how something is made: the head tilts one way, then the other.
                head.zRot += .13F * idle * wave;
                head.xRot += .10F * accent - .05F * (1 - speed);
                head.yRot += hand * .22F * accent;
                lean += .035F * speed * (2 * load - 1);
                guard = .20F + .24F * accent;
            }
            case TROLL -> {
                head.xRot -= .12F - .03F * breath;
                head.zRot += .05F * idle * wave;
                roll += .04F * idle * wave;
                lean += .03F * breath;
                guard = .10F;
            }
        }
        if (stance == Stance.RANGER || stance == Stance.ARCHER) head.yRot += hand * .105F * idle * wave;
        if (stance == Stance.DRUID) roll += .048F * idle * wave;
        if (model.crouching) lean *= .38F;
        float inhale = breath * (.15F + gait.roll) * (1 - .72F * speed);
        torso(lean - .059F * inhale, turn, roll, inhale);
        float pendulum = drive + sway * (gait == Gait.GIANT || gait == Gait.TROLL ? .37F : .10F);
        float swingArm = pendulum * gait.arc * (stance.freedom + (1 - stance.freedom) * run) * reach;
        float flex = guard + .12F + .35F * speed + .27F * run;
        arm(model.rightArm, model.rightElbow, 1, hand > 0, swingArm, flex, speed, breath, idle);
        arm(model.leftArm, model.leftElbow, -1, hand < 0, -swingArm, flex, speed, breath, idle);
    }

    private static void step(ModelPart thigh, ModelPart knee, float stride, float bend, float lift, float spread) {
        float returning = Math.max(0, lift);
        thigh.y -= 1.12F * returning;
        knee.xRot = Math.min(1.45F, bend + returning);
        thigh.setRotation(stride - .46F * knee.xRot, .81F * spread, spread);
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

    private void arm(ModelPart arm, ModelPart elbow, float side, boolean main, float arc,
                     float flex, float speed, float breath, float idle) {
        float guard = (main ? stance.weapon : stance.support) * (1 - speed * .62F);
        float open = armSpace;
        float inward = 0;
        switch (stance) {
            case WARRIOR -> {
                if (main) guard += .087F * idle * breath;
            }
            case KNIGHT, PALADIN -> {
                if (!main) {
                    arc *= .50F;
                    inward = .24F;
                    guard += .075F * idle * breath;
                }
            }
            case ARCHER -> {
                if (main) inward = .25F + .10F * idle * breath;
                else guard += .11F * idle;
            }
            case RANGER -> {
                if (!main) open += .062F * idle * (1 + breath);
            }
            case ASSASSIN -> arc += speed * .13F;
            case MAGE -> {
                if (main) guard += .15F * breath * idle;
            }
            case SORCERER -> {
                open += .19F * (1 - speed);
                guard += (main ? 1 : -1) * .16F * breath * idle;
            }
            case CLERIC -> {
                inward = .57F * (1 - speed * .69F);
                guard += .067F * idle * breath;
            }
            case DRUID -> open += .095F * (1 - speed);
            default -> { }
        }
        elbow.xRot = -Mth.clamp(flex + guard * .83F + arc * .42F, .05F, 1.46F);
        arm.xRot = -.29F * elbow.xRot - arc - .57F * guard + (model.crouching ? .19F : 0);
        arm.yRot = -side * inward;
        arm.zRot = side * (open + .017F * breath + .043F * speed);
    }

    /** The six root bones are siblings. Rotate about the belt, then carry the neck and both
     * shoulder sockets with the chest instead of letting the sleeves separate on each turn. */
    private void torso(float lean, float turn, float roll, float inhale) {
        var body = model.body;
        float pitch = body.xRot + lean;
        float depth = torso * (Mth.sin(body.xRot) - Mth.sin(pitch));
        float drop = torso * (Mth.cos(body.xRot) - Mth.cos(pitch));
        body.setRotation(pitch, turn, roll);
        moveUpper(torso * Mth.sin(roll), drop - inhale, depth);
        float sin = Mth.sin(turn), cos = Mth.cos(turn);
        shoulder(model.rightArm, sin, cos, roll, lean);
        shoulder(model.leftArm, sin, cos, roll, lean);
        model.head.zRot += roll * .28F;
    }

    private void shoulder(ModelPart arm, float sin, float cos, float roll, float lean) {
        float span = arm.x - model.body.x;
        arm.y += span * roll;
        arm.z += 2 * lean - span * sin;
        arm.x = model.body.x + span * cos;
    }

    private void moveUpper(float x, float y, float z) {
        move(model.head, x, y, z);
        move(model.body, x, y, z);
        move(model.leftArm, x, y, z);
        move(model.rightArm, x, y, z);
    }

    private static void move(ModelPart part, float x, float y, float z) {
        part.setPos(part.x + x, part.y + y, part.z + z);
    }

    private void details(float clock, float attention, float lift, float path, float speed, float idle) {
        if (tail != null) {
            // Two segments with a delayed tip, curling up out of the way of the heels.
            tail.yRot = .32F + .54F * Mth.sin(clock) * (1 - speed) + .65F * speed * lift;
            tail.xRot = tail.getInitialPose().xRot + .28F * speed + .12F * attention;
            brush.yRot = .11F + .43F * Mth.sin(clock - .8F) * (1 - speed) + speed * (.37F * lift - .32F * path);
            brush.xRot = brush.getInitialPose().xRot - .21F * speed + .12F * Mth.cos(clock);
        }
        if (hasMobileEars()) {
            float flick = idle * attention * Mth.sin(clock * 3) * .21F + .065F * speed * path;
            var ears = model.ears();
            for (int i = 0; i < ears.size(); i++) {
                var ear = ears.get(i);
                ear.zRot = ear.getInitialPose().zRot + (ear.x < 0 ? flick : -flick);
            }
        }
    }
}
