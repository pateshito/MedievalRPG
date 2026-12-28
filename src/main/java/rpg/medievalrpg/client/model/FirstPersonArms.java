package rpg.medievalrpg.client.model;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import rpg.medievalrpg.arsenal.Kind;

import static rpg.medievalrpg.client.model.InsideMove.*;

/**
 * The player's own arms seen from inside: whole ones, from a shoulder out of sight to the fist, with the weapon in it. Works out
 * where each fist is from the {@link InsideMove} of the blow, or at rest, and {@link Reach} bends the arm to get there.
 */
public final class FirstPersonArms {
    /** What there is to draw of a hand. */
    public static final class Seen {
        /** The middle of the fist, in blocks from the eyes, and the way the blade is held. */
        public final Vector3f fist = new Vector3f();
        public final Quaternionf held = new Quaternionf();
        /** The other hand is seen too: the second fist, or the one that helps with a long weapon. */
        public boolean helped;
        final Vector3f helper = new Vector3f();
        float out, turn, fold, helperOut, helperTurn;
        /** The foot, in a kick, or null. */
        Vector3f foot;
        private final Vector3f kick = new Vector3f();
        boolean left;
    }

    /** What is remembered of each hand from one frame to the next. */
    private static final class Hand {
        final float[] pose = new float[SIZE], last = new float[SIZE], from = new float[SIZE];
        final Seen seen = new Seen();
        Move move;
        float age, fade, drawn, ticks;
        Object holding;
    }

    private static final float FADE = 2.4F, DRAW = 5;
    /** With the fist down, at the ready, and where the other fist waits out of sight. */
    private static final float[] REST = {.40F, -.32F, -.68F, .1F, 0, 0, -.40F, -.90F, -.50F, .1F, 0, 0},
            GUARD = {.29F, -.21F, -.60F, .1F, 0, 0, -.23F, -.17F, -.70F, .1F, 0, 0};
    private static final Vector3f SHOULDER = new Vector3f(.48F, -.70F, .02F);

    private static final Actor ACTOR = new Actor();
    private static final Hand MAIN = new Hand(), OFF = new Hand();
    private static final Reach REACH = new Reach();
    private static final float[] TO = new float[SIZE];
    private static AbstractClientPlayer who;
    private static float guard, guardTicks;

    private FirstPersonArms() {}

    /** Whether what is held is drawn in the hand of the race, and not floating as the game does. */
    public static boolean holds(ItemStack stack) {
        return switch (Actors.hold(stack)) {
            case NONE, BLADE, AXE, MACE, POLE, PICK, SHOVEL, HOE -> true;
            default -> false;
        };
    }

    /**
     * The next blow of {@code player} hurts in {@code ticks} and not on the click. With a {@code name} it is that attack of
     * Better Combat, {@code length} ticks long: its body makes it, and before the eyes the arms do what goes best with it.
     */
    public static void lands(AbstractClientPlayer player, @Nullable String name, float length, float ticks) {
        var state = Actors.state(player);
        state.landing = ticks;
        if (name != null) state.lend(like(name, Actors.hold(player.getMainHandItem()) == Actor.Hold.POLE), length);
    }

    /** From the side, from above or with the point, as the trail it leaves in the air. */
    private static @Nullable Move like(String name, boolean pole) {
        boolean both = name.contains("two_handed");
        if (name.contains("spin")) return pole ? Move.TWIRL : Move.SWEEP;
        if (name.contains("dual_handed_stab")) return Move.STAB_LOW;
        if (name.contains("stab")) return both || pole ? Move.LUNGE : Move.THRUST;
        if (name.contains("uppercut")) return Move.CUT_RISING;
        if (name.contains("slam")) return both ? Move.CLEAVE : Move.CHOP;
        if (name.contains("vertical_right")) return Move.CLEAVE;
        if (name.contains("vertical_left")) return Move.UPSWING;
        if (name.contains("left") || name.contains("uncross")) return Move.CUT_BACK;
        if (name.contains("right") || name.contains("cross")) return both ? Move.SWEEP : Move.CUT_FLAT;
        return null;
    }

    /** Where the hand and what it holds are now. {@code key} is the model of the race of the player. */
    public static Seen see(AbstractClientPlayer player, String key, InteractionHand which, ItemStack stack, float partialTick) {
        if (who != player) {
            who = player;
            MAIN.holding = OFF.holding = null;
            guard = 0;
        }
        boolean main = which == InteractionHand.MAIN_HAND;
        var state = Actors.state(player);
        Actors.read(ACTOR, player, player.walkAnimation.position(partialTick), Math.min(1, player.walkAnimation.speed(partialTick)),
                player.tickCount + partialTick, 0, 0, player.getSwimAmount(partialTick), player.isPassenger());
        state.update(ACTOR, MotionStyle.of(key));
        var hold = Actors.hold(stack);
        boolean leaving = !ItemStack.isSameItem(stack, player.getItemInHand(which));
        boolean guarding = player.isUsingItem() && player.getUsedItemHand() == which;
        boolean alone = (main ? player.getOffhandItem() : player.getMainHandItem()).isEmpty();
        boolean left = (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT) == main;
        return see(state, main ? MAIN : OFF, hold, rpg.medievalrpg.arsenal.Armed.kind(stack), stack.getItem(), ACTOR.ticks, !main, left, alone, leaving, guarding);
    }

    /** For the tests, which have no player. */
    static Seen see(MotionState state, Actor.Hold hold, Kind kind, float ticks, boolean fresh) {
        if (fresh) {
            MAIN.holding = null;
            guard = 0;
        }
        return see(state, MAIN, hold, kind, hold, ticks, false, false, true, false, false);
    }

    private static Seen see(MotionState state, Hand hand, Actor.Hold hold, Kind kind, Object holding, float ticks, boolean off, boolean left, boolean alone, boolean leaving, boolean guarding) {
        boolean fists = hold == Actor.Hold.NONE;
        float dt = Mth.clamp(ticks - hand.ticks, 0, 10);
        hand.ticks = ticks;
        if (ticks > guardTicks || ticks < guardTicks - 20) {
            // The fists stay up for a while after a blow.
            float since = Mth.clamp(ticks - guardTicks, 0, 10);
            guard += state.struck(ticks, 34) ? (1 - guard) * ease(.45F, since) : -guard * ease(.16F, since);
            guardTicks = ticks;
        }
        boolean fresh = hand.holding != holding;
        if (fresh) {
            hand.holding = holding;
            hand.drawn = 0;
            hand.fade = 0;
            hand.move = null;
        }
        hand.drawn = Mth.clamp(hand.drawn + (leaving ? -dt / 2 : dt / DRAW), 0, 1);

        float[] p = hand.pose;
        rest(p, state, hold, kind, ticks, guarding);
        boolean struck = state.strike != null && state.strikeOff == off;
        if (struck) {
            var curve = fists ? InsideMove.fists(state.strike) : InsideMove.blade(state.strike);
            curve.sample(state.progress(), TO);
            float w = state.weight();
            for (int i = 0; i < SIZE; i++) {
                float to = TO[i];
                // A weapon that went right round is where it began.
                if (!fists && (i == TILT || i == YAW || i == ROLL)) to = p[i] + Mth.wrapDegrees(to - p[i]);
                p[i] += (to - p[i]) * w;
                if (!fists && w == 1) p[i] = TO[i];
            }
        }
        if (hand.move != (struck ? state.strike : null) || struck && state.strikeAge < hand.age) {
            if (!fresh) {
                System.arraycopy(hand.last, 0, hand.from, 0, SIZE);
                hand.fade = 1;
            }
            hand.move = struck ? state.strike : null;
        }
        hand.age = struck ? state.strikeAge : 0;
        if (hand.fade > 0) {
            hand.fade = Math.max(0, hand.fade - dt / FADE);
            float w = hand.fade * hand.fade * (3 - 2 * hand.fade);
            for (int i = 0; i < SIZE; i++) {
                boolean angle = !fists && (i == TILT || i == YAW || i == ROLL);
                p[i] += (angle ? Mth.wrapDegrees(hand.from[i] - p[i]) : hand.from[i] - p[i]) * w;
            }
        }
        System.arraycopy(p, 0, hand.last, 0, SIZE);

        var seen = hand.seen;
        float side = left ? -1 : 1, down = 1 - hand.drawn;
        down = down * down * .62F;
        seen.left = left;
        seen.fist.set(side * p[X], p[Y] - down, p[Z]);
        seen.out = p[OUT];
        seen.turn = p[TURN];
        seen.fold = fists ? p[FOLD] : 0;
        seen.foot = null;
        if (fists) {
            var leg = !struck ? null : state.strike == Move.KICK ? InsideMove.KICK : state.strike == Move.KNEE ? InsideMove.KNEE : null;
            if (leg != null) {
                leg.sample(state.progress(), TO, 0, 3);
                seen.foot = seen.kick.set(side * TO[X], TO[Y], TO[Z]);
            }
            seen.helper.set(side * p[HAND + X], p[HAND + Y] - down, p[HAND + Z]);
            seen.helperOut = p[HAND + OUT];
            seen.helperTurn = p[HAND + TURN];
            seen.helped = alone && p[HAND + Y] > -.80F;
            return seen;
        }
        hold(seen.held, (p[TILT] + 60 * down) * Mth.DEG_TO_RAD, side * p[YAW] * Mth.DEG_TO_RAD, side * p[ROLL] * Mth.DEG_TO_RAD);
        seen.out = .25F;
        seen.turn = 0;
        float along = Grip.other(kind);
        seen.helped = alone && along != 0;
        if (seen.helped) {
            // Along the shaft, which the hand holds across.
            seen.helper.set(0, Grip.SLOPE, -1).normalize(along / 16 * Grip.CLOSE).rotate(seen.held).add(seen.fist);
            seen.helperOut = .35F;
            seen.helperTurn = 0;
        }
        return seen;
    }

    /** At ease, and what breathing, running and falling do to it. */
    private static void rest(float[] p, MotionState state, Actor.Hold hold, Kind kind, float ticks, boolean guarding) {
        float running = state.run * state.move, step = Mth.cos(state.phase);
        java.util.Arrays.fill(p, 0);
        if (hold == Actor.Hold.NONE) {
            for (int i = 0; i < SIZE; i++) p[i] = Mth.lerp(guard, REST[i], GUARD[i]);
            // Running, the fist goes back and forth.
            float free = running * (1 - guard);
            p[Z] -= .14F * step * free;
            p[Y] += (.05F * step + .02F) * free;
            p[X] -= .05F * Math.max(0, step) * free;
            // At the ready the fists never keep still.
            float sway = Mth.sin(ticks * .21F) * guard;
            p[HAND + Y] += .010F * sway;
            p[HAND + X] += .006F * Mth.cos(ticks * .17F) * guard;
            p[Y] -= .008F * sway;
        } else {
            float[] rest = Grip.rest(hold, kind);
            System.arraycopy(rest, 0, p, 0, HAND);
            if (guarding && kind == Kind.QUARTERSTAFF) {
                // Level before the face.
                set(p, .22F, -.16F, -.70F, 88, -78, 20);
            }
            // At the ready the point comes up and to the middle; running it goes aside.
            float ready = guard * (1 - running);
            p[X] -= .05F * ready;
            p[Y] += .04F * ready;
            p[Z] -= .03F * ready;
            p[YAW] -= 4 * ready;
            p[X] += (.03F + .025F * step) * running;
            p[Y] -= .05F * running;
            p[TILT] += (10 + 5 * step) * running;
            p[YAW] -= 16 * running;
        }
        float breath = Mth.sin(ticks * .085F) * (1 - .7F * state.move);
        p[Y] += .007F * breath;
        if (hold != Actor.Hold.NONE) p[TILT] += 1.2F * Mth.sin(ticks * .085F - .7F) * (1 - .7F * state.move);
        // Arms stay behind when the body rises or drops, and sink on landing.
        float drop = Mth.clamp(state.rise, -.6F, .45F) * .10F * state.air + .11F * state.land;
        p[Y] -= drop;
        p[HAND + Y] -= drop;
    }

    private static void set(float[] p, float... to) {
        System.arraycopy(to, 0, p, 0, to.length);
    }

    /** From the axes of the fist, which has the blade towards -z and its edge towards +y, to the eyes. */
    private static void hold(Quaternionf out, float tilt, float yaw, float roll) {
        out.rotationY(-yaw).rotateX(-tilt).rotateY(roll).mul(UPRIGHT).rotateX(-(float) Math.atan(Grip.SLOPE));
    }

    private static final Quaternionf UPRIGHT = new Quaternionf().setFromNormalized(new Matrix3f(-1, 0, 0, 0, 0, -1, 0, -1, 0));

    /** Bends an arm of {@code model} to where it is seen. The pose has to be that of {@link #enter}. {@code helper}: the other one. */
    public static void bend(RaceModel<? extends LivingEntity> model, Seen seen, boolean helper) {
        boolean right = seen.left == helper;
        float side = right ? 1 : -1, scale = 16 / size(model);
        var at = helper ? seen.helper : seen.fist;
        float out = helper ? seen.helperOut : seen.out, turn = helper ? seen.helperTurn : seen.turn;
        // The eyes have y upwards and look to -z; the bones, y downwards and their right to -x.
        var to = new Vector3f(-at.x, -at.y, at.z).mul(scale);
        var from = new Vector3f(-side * SHOULDER.x, -SHOULDER.y, SHOULDER.z).mul(scale);
        var pole = new Vector3f(-side * (.35F + 1.1F * out), 1 - .75F * Math.min(1, out), .25F);
        model.bendArm(right, REACH, from, to, pole, -side * turn * Mth.DEG_TO_RAD, helper ? 0 : seen.fold);
    }

    /** Raises a leg as {@link Seen#foot} says; false if there is none to see. */
    public static boolean kick(RaceModel<? extends LivingEntity> model, Seen seen) {
        if (seen.foot == null) return false;
        float side = seen.left ? -1 : 1, scale = 16 / size(model);
        model.bendLeg(!seen.left, REACH, new Vector3f(-side * .16F, 1.05F, -.05F).mul(scale), new Vector3f(-seen.foot.x, -seen.foot.y, seen.foot.z).mul(scale), new Vector3f(0, -1, -.5F));
        return true;
    }

    /** To the pose of the bones from that of the eyes. */
    public static void enter(com.mojang.blaze3d.vertex.PoseStack pose, RaceModel<? extends LivingEntity> model) {
        pose.mulPose(com.mojang.math.Axis.ZP.rotation(Mth.PI));
        float size = size(model);
        pose.scale(size, size, size);
    }

    /** All races have arms as long as a human's before their own eyes. */
    private static float size(RaceModel<? extends LivingEntity> model) {
        return 12 / model.sizes()[7];
    }

    private static float ease(float rate, float dt) {
        return 1 - (float) Math.exp(-rate * dt);
    }
}
