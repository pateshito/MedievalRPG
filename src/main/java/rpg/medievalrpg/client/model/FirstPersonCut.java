package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import rpg.medievalrpg.arsenal.Armed;
import rpg.medievalrpg.arsenal.Kind;

/**
 * The blows of a weapon before the player's own eyes. The game draws the weapon as always and this
 * takes it by the grip, with the arm that holds it: it is drawn back, whips round in an arc with its edge always towards where it moves, and
 * goes out of the picture, dragged by its weight, to be raised again from below. It starts from wherever the blow before left it, so
 * nothing jumps.
 */
public final class FirstPersonCut {
    /** An arc for a right hand, with x to the right, y upwards and -z ahead, in blocks from the eyes. */
    enum Cut {
        /** From the strong side to the other, level but for its weight. */
        GOING(new Vector3f(-.97F, -.24F, 0), new Vector3f(-.24F, .97F, 0), 22, -72, 84, .48F, -.34F, -.72F, .10F, -.34F, -.82F, -.40F, -.48F, -.66F),
        /** And back again. */
        BACK(new Vector3f(.99F, .12F, 0), new Vector3f(-.12F, .99F, 0), 20, -66, 82, -.24F, -.38F, -.72F, .12F, -.36F, -.82F, .70F, -.36F, -.64F),
        /** From above. */
        DOWN(new Vector3f(-.17F, -.98F, 0), new Vector3f(-.98F, .17F, 0), 13, -92, 48, .36F, -.22F, -.62F, .30F, -.32F, -.82F, .22F, -.62F, -.76F),
        /** With the point: the hand goes out, and the edge looks down. */
        POINT(new Vector3f(0, -1, 0), new Vector3f(-1, 0, 0), 14, -14, -8, .46F, -.42F, -.32F, .32F, -.33F, -.72F, .22F, -.29F, -1.06F);

        private static final Vector3f AHEAD = new Vector3f(0, 0, -1);
        /** Where the edge goes, and to what side of its way the blade leans. */
        private final Vector3f way, side;
        /** How much it leans, and the turn from ahead at both ends. */
        private final float lean, from, to;
        /** The hand, at the start, halfway and at the end. */
        private final float[] hand;

        Cut(Vector3f way, Vector3f side, float lean, float from, float to, float... hand) {
            this.way = way.normalize();
            this.side = side.normalize();
            this.lean = lean * Mth.DEG_TO_RAD;
            this.from = from * Mth.DEG_TO_RAD;
            this.to = to * Mth.DEG_TO_RAD;
            this.hand = hand;
        }

        /** Both from -1, drawn back, to 1. */
        void hold(float hand, float blade, Held out) {
            float turn = Mth.lerp((blade + 1) / 2, from, to), ahead = Mth.cos(turn), along = Mth.sin(turn);
            out.blade.set(AHEAD).mul(ahead * Mth.cos(lean)).fma(along * Mth.cos(lean), way).fma(Mth.sin(lean), side).normalize();
            out.edge.set(AHEAD).mul(-along).fma(ahead, way).normalize();
            grip(hand, out.grip);
        }

        void grip(float s, Vector3f out) {
            float a = s * (s - 1) / 2, b = 1 - s * s, c = s * (s + 1) / 2;
            out.set(a * hand[0] + b * hand[3] + c * hand[6], a * hand[1] + b * hand[4] + c * hand[7], a * hand[2] + b * hand[5] + c * hand[8]);
        }

        static Cut of(Move move) {
            return switch (move) {
                case CUT_BACK, CUT_HOME, CUT_RISING, UPSWING, SWEEP_BACK -> BACK;
                case CLEAVE, CHOP -> DOWN;
                case THRUST, LUNGE, STAB_LOW, FLURRY -> POINT;
                default -> GOING;
            };
        }
    }

    /** A weapon by its grip: where it is, where the blade points and where its edge looks. */
    static final class Held {
        final Vector3f grip = new Vector3f(), blade = new Vector3f(), edge = new Vector3f();

        void set(Held other) {
            grip.set(other.grip);
            blade.set(other.blade);
            edge.set(other.edge);
        }

        /** From a weapon that points to +x with its edge to +y. */
        private Quaternionf turn() {
            return new Quaternionf().setFromNormalized(new Matrix3f(blade, edge, new Vector3f(blade).cross(edge)));
        }

        private void turned(Quaternionf turn) {
            blade.set(1, 0, 0).rotate(turn);
            edge.set(0, 1, 0).rotate(turn);
        }
    }

    /** A blow from beginning to end: drawn back, across, and home. */
    static final class Swing {
        /** Ticks to stop once it has landed, and to come home. */
        private static final float STOP = 2.4F, HOME = 7;
        /** The blade comes this many ticks behind the hand, like a whip. */
        private static final float WHIP = .45F;
        private final Cut cut;
        private final Curve going;
        private final float drawn, leaves, stops, raise, sink;
        final float length;
        private final Vector3f start = new Vector3f(), home = new Vector3f(), end = new Vector3f();
        private final Quaternionf from, back, done, rest;
        private final float[] to = new float[1];

        /** Lands {@code hit} ticks after it leaves {@code from}, and ends at {@code rest}. {@code weight}: from 0 to 1. */
        Swing(Cut cut, float hit, float weight, Held from, Held rest) {
            this.cut = cut;
            // However slow the weapon is to draw back, it cuts fast.
            leaves = hit - Mth.clamp(.4F * hit, 1.2F, 2.6F);
            drawn = .9F * leaves;
            stops = hit + STOP;
            raise = HOME + 6 * weight;
            sink = cut == Cut.POINT ? .10F + .10F * weight : .22F + .22F * weight;
            length = stops + raise;
            going = new Curve(new float[] {leaves - WHIP, hit, hit + .9F, stops}, new float[][] {{-1}, {.1F}, {.74F}, {1}}, false);
            this.from = from.turn();
            this.rest = rest.turn();
            start.set(from.grip);
            home.set(rest.grip);
            var held = new Held();
            cut.hold(-1, -1, held);
            back = held.turn();
            cut.hold(1, 1, held);
            done = held.turn();
            end.set(held.grip);
        }

        private float gone(float age) {
            if (age <= leaves - WHIP) return -1;
            if (age >= stops) return 1;
            going.sample(age, to);
            return to[0];
        }

        void at(float age, Held out) {
            if (age < stops) {
                cut.hold(gone(age + WHIP), gone(age), out);
                float t = soft(age / drawn);
                if (t < 1) {
                    // To where the cut begins, which may be half a turn away, and along with it once it does.
                    out.turned(out.turn().mul(new Quaternionf(back).conjugate()).mul(new Quaternionf(from).slerp(back, t)));
                    start.lerp(out.grip, t, out.grip);
                }
            } else {
                // It lingers where the cut ended, for the next one to leave from there, and is raised in an arc from below.
                float t = soft((float) Math.pow(Math.min(1, (age - stops) / raise), 1.4));
                out.turned(new Quaternionf(done).slerp(rest, t));
                end.lerp(home, t, out.grip).y -= sink * 4 * t * (1 - t);
            }
        }

        private static float soft(float t) {
            t = Mth.clamp(t, 0, 1);
            return t * t * (3 - 2 * t);
        }
    }

    /** What is remembered of each hand. */
    private static final class Hand {
        private final Held now = new Held(), rest = new Held();
        private Swing swing;
        private float age, ticks;
        private int blows;
        private Object weapon;
        /** The arm that holds the weapon and the one that helps it, and how much they are in the picture. */
        private final FirstPersonFists.Fist fist = new FirstPersonFists.Fist(), help = new FirstPersonFists.Fist();
        private float shown, reach;
        private boolean both;
    }

    /** Where the arms come from. */
    private static final Vector3f SHOULDER = new Vector3f(.52F, -1.05F, -.02F), OTHER_SHOULDER = new Vector3f(-.34F, -1.05F, -.02F);
    private static final Hand MAIN = new Hand(), OFF = new Hand();
    /** Where the game puts the hand. */
    private static final Vector3f PLACE = new Vector3f(.56F, -.52F, -.72F);

    private FirstPersonCut() {}

    /** Whether the blows of what is held are seen this way; the tools and the rest swing as the game has them. */
    public static boolean cuts(ItemStack stack) {
        return switch (Actors.hold(stack)) {
            case BLADE, AXE, MACE, POLE -> true;
            default -> false;
        };
    }

    /** Moves the weapon as the blow being given does. False if there is none, or it is the work of breaking a block, which is the game's. */
    public static boolean apply(PoseStack pose, AbstractClientPlayer player, String key, float partialTick, ItemStack stack, boolean off, boolean left) {
        var state = FirstPersonFists.read(player, key, partialTick);
        var hand = off ? OFF : MAIN;
        float ticks = player.tickCount + partialTick, dt = ticks - hand.ticks;
        hand.ticks = ticks;
        var minecraft = Minecraft.getInstance();
        if (hand.weapon != stack.getItem() || dt < 0 || dt > 20) {
            hand.weapon = stack.getItem();
            hand.swing = null;
            hand.shown = 0;
            hand.blows = state.blows;
        }
        hand.age += dt;
        if (hand.blows != state.blows) {
            hand.blows = state.blows;
            if (state.strike != null && state.aimed && state.strikeOff == off) {
                var shown = minecraft.getItemRenderer().getModel(stack, player.level(), player, player.getId()).getTransforms().firstPersonRightHand;
                rest(shown, along(stack), hand.rest);
                var kind = Armed.kind(stack);
                hand.both = !off && kind != null && (kind.twoHanded || kind == Kind.SPEAR) && player.getOffhandItem().isEmpty();
                // The other hand goes lower on the handle.
                hand.reach = (Actors.hold(stack) == Actor.Hold.BLADE ? -.10F : -.24F) * shown.scale.x() * Mth.SQRT_OF_TWO;
                if (hand.swing == null) hand.now.set(hand.rest);
                hand.swing = new Swing(Cut.of(state.strike), Math.max(2.2F, state.lands()), state.heft, hand.now, hand.rest);
                hand.age = 0;
            }
        }
        if (hand.swing == null) return false;
        if (hand.age >= hand.swing.length) {
            hand.swing = null;
            return false;
        }
        hand.swing.at(hand.age, hand.now);
        hand.shown = Mth.clamp(hand.shown + (hand.age < hand.swing.length - 4 ? dt / 1.6F : -dt / 3), 0, 1);
        arms(hand);
        float side = left ? -1 : 1;
        var turn = hand.now.turn().mul(hand.rest.turn().conjugate());
        pose.translate(side * hand.now.grip.x, hand.now.grip.y, hand.now.grip.z);
        pose.mulPose(new Quaternionf(turn.x, side * turn.y, side * turn.z, turn.w));
        pose.translate(-side * hand.rest.grip.x, -hand.rest.grip.y, -hand.rest.grip.z);
        return true;
    }

    /** Where on the picture of a weapon the hand is, from the grip to the point. */
    private static float along(ItemStack stack) {
        return switch (Actors.hold(stack)) {
            case POLE -> .38F;
            case MACE -> .30F;
            case AXE -> .26F;
            default -> .17F;
        };
    }

    private static void arms(Hand hand) {
        float down = 1 - Swing.soft(hand.shown);
        arm(hand.fist, hand.now.grip, SHOULDER, down);
        hand.help.seen = hand.both;
        if (hand.both) arm(hand.help, new Vector3f(hand.now.grip).fma(hand.reach, hand.now.blade), OTHER_SHOULDER, down);
    }

    private static void arm(FirstPersonFists.Fist fist, Vector3f grip, Vector3f shoulder, float down) {
        fist.seen = true;
        fist.at.set(grip).sub(0, .4F * down, 0);
        fist.way.set(grip).sub(shoulder).normalize();
        fist.roll = .35F;
    }

    /** The arms that hold the weapon in the blow being given: the one of that hand and, if it takes both, the other. Null if there is none. */
    public static FirstPersonFists.@Nullable Fist[] arms(boolean off) {
        var hand = off ? OFF : MAIN;
        return hand.swing == null || hand.shown <= 0 ? null : new FirstPersonFists.Fist[] {hand.fist, hand.help};
    }

    /** How the game holds something at ease. The pictures of all weapons go from the grip, below on the left, to the point; {@code along}: where the hand is. */
    static void rest(ItemTransform shown, float along, Held out) {
        var turn = new Quaternionf().rotationXYZ(shown.rotation.x() * Mth.DEG_TO_RAD, shown.rotation.y() * Mth.DEG_TO_RAD, shown.rotation.z() * Mth.DEG_TO_RAD);
        out.grip.set(along - .5F, along - .5F, 0).mul(shown.scale).rotate(turn).add(shown.translation).add(PLACE);
        out.blade.set(1, 1, 0).mul(shown.scale).rotate(turn).normalize();
        out.edge.set(-1, 1, 0).rotate(turn);
        out.edge.fma(-out.edge.dot(out.blade), out.blade).normalize();
    }

    /** The staff goes across to ward off. {@code raised}: from 0 to 1. */
    public static void guard(PoseStack pose, float raised, boolean left) {
        float w = Mth.clamp(raised, 0, 1), side = left ? -1 : 1;
        w = w * w * (3 - 2 * w);
        pose.translate(side * (PLACE.x - .42F * w), PLACE.y + .26F * w, PLACE.z - .10F * w);
        pose.mulPose(Axis.YP.rotationDegrees(side * 20 * w));
        pose.mulPose(Axis.ZP.rotationDegrees(side * 68 * w));
        pose.translate(-side * PLACE.x, -PLACE.y, -PLACE.z);
    }
}
