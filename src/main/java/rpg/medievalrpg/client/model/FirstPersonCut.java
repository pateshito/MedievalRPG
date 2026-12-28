package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The blows of a weapon before the player's own eyes. The game draws the weapon as always and this takes it by the grip: the blade goes
 * from one side of the picture to the other without ever leaving it, with its edge always towards where it moves. It starts from
 * wherever the blow before left it, so nothing jumps.
 */
public final class FirstPersonCut {
    /**
     * For a right hand, with x to the right, y upwards and -z ahead: where the grip is, in blocks from the eyes, and where the blade
     * points, wound up, as it lands and once through. Then where the grip goes by on the way home.
     */
    enum Cut {
        /** From the strong side to the other, a little downwards. */
        GOING(.46F, -.24F, -.64F, .52F, .82F, .20F, .16F, -.26F, -.70F, -.36F, .66F, -.66F, -.30F, -.36F, -.64F, -.94F, -.02F, -.34F, .12F, -.60F, -.70F),
        /** And back again. */
        BACK(-.16F, -.34F, -.64F, -.86F, .46F, -.22F, .04F, -.28F, -.70F, -.02F, .52F, -.85F, .44F, -.28F, -.64F, .88F, .42F, -.22F, .58F, -.48F, -.72F),
        /** From above. */
        DOWN(.36F, -.12F, -.62F, .20F, .86F, .46F, .18F, -.22F, -.72F, -.24F, .62F, -.75F, .06F, -.42F, -.72F, -.44F, -.14F, -.89F, .32F, -.62F, -.74F),
        /** With the point: the edge does not lead, it looks down. */
        POINT(.52F, -.36F, -.36F, -.30F, .30F, -.90F, .20F, -.22F, -1.02F, -.16F, .14F, -.98F, .19F, -.22F, -1.06F, -.16F, .14F, -.98F, .46F, -.44F, -.74F);

        private final float[] at;

        Cut(float... at) {
            this.at = at;
        }

        static Cut of(Move move) {
            return switch (move) {
                case CUT_BACK, CUT_RISING, UPSWING -> BACK;
                case CLEAVE, CHOP, CUT_DOWN, STAB_OVER -> DOWN;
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

    /** A blow from beginning to end: wound up, across, and home. */
    static final class Swing {
        private static final float THROUGH = 1.6F, HOME = 9;
        private final Cut cut;
        private final Curve grip, blade;
        private final float wound, through;
        final float length;
        private final Quaternionf from, ready, done, rest;
        private final float[] to = new float[3];
        private final Vector3f before = new Vector3f(), after = new Vector3f();

        /** Lands {@code hit} ticks after it leaves {@code from}, and ends at {@code rest}. */
        Swing(Cut cut, float hit, Held from, Held rest) {
            this.cut = cut;
            wound = .5F * hit;
            through = hit + THROUGH;
            length = through + HOME;
            float[] at = cut.at;
            grip = new Curve(new float[] {0, wound, hit, through, through + .4F * HOME, length}, new float[][] {row(from.grip), row(at, 0), row(at, 6), row(at, 12), row(at, 18), row(rest.grip)}, false);
            blade = new Curve(new float[] {wound, hit, through}, new float[][] {row(at, 3), row(at, 9), row(at, 15)}, false);
            this.from = from.turn();
            this.rest = rest.turn();
            var held = new Held();
            stroke(wound, held);
            ready = held.turn();
            stroke(through, held);
            done = held.turn();
        }

        private static float[] row(Vector3f v) {
            return new float[] {v.x, v.y, v.z};
        }

        private static float[] row(float[] at, int i) {
            return java.util.Arrays.copyOfRange(at, i, i + 3);
        }

        private Vector3f blade(float age, Vector3f out) {
            blade.sample(age, to);
            return out.set(to).normalize();
        }

        /** The edge looks where the blade goes; at both ends of the stroke, where it goes just inside it. */
        private void stroke(float age, Held out) {
            float inside = Mth.clamp(age, wound + .15F * (through - wound), through - .15F * (through - wound));
            blade(inside + .05F, after).sub(blade(inside - .05F, before));
            blade(age, out.blade);
            if (cut == Cut.POINT) out.edge.set(0, -.98F, -.18F);
            else out.edge.set(after);
            out.edge.fma(-out.edge.dot(out.blade), out.blade).normalize();
        }

        void at(float age, Held out) {
            if (age > through) {
                // It lingers where the cut ended, for the next one to leave from there.
                float t = Math.min(1, (age - through) / HOME);
                age = through + HOME * t * (float) Math.pow(t, .8);
            }
            if (age < wound) out.turned(new Quaternionf(from).slerp(ready, soft(age / wound)));
            else if (age < through) stroke(age, out);
            else out.turned(new Quaternionf(done).slerp(rest, soft((age - through) / HOME)));
            grip.sample(age, to);
            out.grip.set(to);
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
    }

    private static final Hand MAIN = new Hand(), OFF = new Hand();
    /** Where the game puts the hand. */
    private static final Vector3f PLACE = new Vector3f(.56F, -.52F, -.72F);

    private FirstPersonCut() {}

    /** From the side, from above or with the point, as an attack of Better Combat goes; null for one unknown. */
    public static @Nullable Move like(String name) {
        boolean both = name.contains("two_handed");
        if (name.contains("spin")) return Move.SWEEP;
        if (name.contains("stab")) return both ? Move.LUNGE : Move.THRUST;
        if (name.contains("uppercut")) return Move.CUT_RISING;
        if (name.contains("slam")) return both ? Move.CLEAVE : Move.CHOP;
        if (name.contains("vertical_right")) return Move.CLEAVE;
        if (name.contains("vertical_left")) return Move.UPSWING;
        if (name.contains("left") || name.contains("uncross")) return Move.CUT_BACK;
        if (name.contains("right") || name.contains("cross")) return both ? Move.SWEEP : Move.CUT_FLAT;
        return null;
    }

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
            hand.blows = state.blows;
        }
        hand.age += dt;
        if (hand.blows != state.blows) {
            hand.blows = state.blows;
            boolean block = !state.lentBlow && minecraft.hitResult != null && minecraft.hitResult.getType() == HitResult.Type.BLOCK;
            if (state.strike != null && !state.working && state.strikeOff == off && !block) {
                rest(minecraft.getItemRenderer().getModel(stack, player.level(), player, player.getId()).getTransforms().firstPersonRightHand, Actors.hold(stack) == Actor.Hold.POLE ? .36F : .22F, hand.rest);
                if (hand.swing == null) hand.now.set(hand.rest);
                hand.swing = new Swing(Cut.of(state.strike), Math.max(2.2F, state.lands()), hand.now, hand.rest);
                hand.age = 0;
            }
        }
        if (hand.swing == null) return false;
        if (hand.age >= hand.swing.length) {
            hand.swing = null;
            return false;
        }
        hand.swing.at(hand.age, hand.now);
        float side = left ? -1 : 1;
        var turn = hand.now.turn().mul(hand.rest.turn().conjugate());
        pose.translate(side * hand.now.grip.x, hand.now.grip.y, hand.now.grip.z);
        pose.mulPose(new Quaternionf(turn.x, side * turn.y, side * turn.z, turn.w));
        pose.translate(-side * hand.rest.grip.x, -hand.rest.grip.y, -hand.rest.grip.z);
        return true;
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
