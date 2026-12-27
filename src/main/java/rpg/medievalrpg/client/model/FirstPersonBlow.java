package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static rpg.medievalrpg.client.model.Joints.*;

/**
 * The blows of each race seen from inside: works out where the arm of the {@link Move} would take the hand, compared with
 * holding it still before the chest, and moves what the game draws of the hand by as much.
 */
public final class FirstPersonBlow {
    /** Where the game draws a held item, from the camera, and how much of the real movement fits in the view. */
    private static final float X = .56F, Y = -.52F, Z = -.72F, REACH = .72F, TURN_SHARE = .55F;
    /** Farthest it goes outwards, inwards, up, down, away and back, and most it turns: out of sight there is no blow. */
    private static final float OUT = .10F, IN = .60F, UP = .30F, DOWN = .20F, AWAY = .50F, BACK = .10F, MOST = 1.05F, FIST_DOWN = .30F;
    private static final Actor ACTOR = new Actor();
    private static final float[] POSE = new float[SIZE], READY = new float[SIZE];

    static {
        READY[RIGHT_ARM] = -.62F;
        READY[RIGHT_ARM + ELBOW] = -.95F;
        READY[LEFT_ARM] = -.62F;
        READY[LEFT_ARM + ELBOW] = -.95F;
    }

    /** How much of the blow is showing, from 0 to 1. */
    public final float weight;
    /** The blow is given with the off hand, or the other fist takes part in it. */
    public final boolean offHand, otherFist;
    private final float[] pose;

    private FirstPersonBlow(float weight, boolean offHand, boolean otherFist, float[] pose) {
        this.weight = weight;
        this.offHand = offHand;
        this.otherFist = otherFist;
        this.pose = pose;
    }

    /** The blow the player is giving, or null. {@code key} is the model of their race. */
    public static FirstPersonBlow of(AbstractClientPlayer player, String key, float partialTick) {
        var state = Actors.state(player);
        Actors.read(ACTOR, player, player.walkAnimation.position(partialTick), Math.min(1, player.walkAnimation.speed(partialTick)),
                player.tickCount + partialTick, 0, 0, player.getSwimAmount(partialTick), player.isPassenger());
        state.update(ACTOR, MotionStyle.of(key));
        return of(state);
    }

    /** The next blow of {@code player} hurts in {@code ticks} and not on the click. */
    public static void lands(AbstractClientPlayer player, float ticks) {
        Actors.state(player).landing = ticks;
    }

    /** How much of the game's lowering of the hand to leave: after a blow it would take the hand out of sight. */
    public static float lowering(AbstractClientPlayer player, float partialTick) {
        return Actors.state(player).struck(player.tickCount + partialTick, 16) ? .25F : 1;
    }

    static FirstPersonBlow of(MotionState state) {
        if (state.strike == null) return null;
        float weight = state.weight() * (1 - state.fade * state.fade * (3 - 2 * state.fade));
        // Feet and foreheads are out of sight: the hands tell of those blows.
        var move = switch (state.strike) {
            case KICK, SHOULDER, HEADBUTT -> Move.SHOVE;
            case KNEE -> Move.UPPERCUT;
            default -> state.strike;
        };
        move.pose(state.progress(), POSE);
        for (int i = RIGHT_ARM; i < RIGHT_LEG; i++) POSE[i] = Mth.lerp(weight, READY[i], POSE[i]);
        POSE[TURN] *= weight;
        POSE[Joints.Z] *= weight;
        return new FirstPersonBlow(weight, state.strikeOff, move.both, POSE);
    }

    /**
     * Moves the hand drawn next. {@code left}: it is drawn on the left; {@code other}: it is not the one that strikes;
     * {@code fist}: it holds nothing, and a fist that points down is out of the picture.
     */
    public void apply(PoseStack stack, boolean left, boolean other, boolean fist) {
        // The other arm is authored as a left one: seen in a mirror, it is one more right arm.
        int arm = other ? LEFT_ARM : RIGHT_ARM;
        float mirror = other ? -1 : 1;
        var at = new Vector3f();
        var ready = new Vector3f();
        var turned = hand(pose, arm, mirror, at);
        var still = hand(READY, arm, mirror, ready);
        at.sub(ready);
        // The shoulders turn under the camera.
        at.rotateY(mirror * pose[TURN] * TURN_SHARE);
        at.z += pose[Joints.Z] * .5F;
        turned.mul(still.conjugate());
        // The model looks to -z with y downwards and its right to -x; the camera has y upwards and the right to +x.
        float side = left ? -1 : 1;
        var turn = new Quaternionf(-turned.x, -turned.y * side, turned.z * side, turned.w);
        float angle = 2 * (float) Math.acos(Mth.clamp(Math.abs(turn.w), 0, 1));
        if (angle > .001F) {
            float down = Mth.clamp(-turn.x * Math.signum(turn.w) / Mth.sin(angle / 2), 0, 1);
            float most = fist ? Mth.lerp(down, MOST, FIST_DOWN) : MOST;
            turn = new Quaternionf().slerp(turn, within(angle, most, most) / angle);
        }
        stack.translate(side * (X + within(-at.x * REACH / 16, IN, OUT)), Y + within(-at.y * REACH / 16, fist ? DOWN / 2 : DOWN, UP),
                Z + within(at.z * REACH / 16, AWAY, BACK));
        stack.mulPose(turn);
        stack.translate(-side * X, -Y, -Z);
    }

    /** As it comes near the centre, and slowing down towards {@code -below} or {@code above}. */
    private static float within(float value, float below, float above) {
        float most = value < 0 ? below : above;
        return most * (float) Math.tanh(value / most);
    }

    /** Where the hand is, from the shoulder and in pixels, and how what it holds is turned. */
    private static Quaternionf hand(float[] p, int arm, float mirror, Vector3f at) {
        var turn = new Quaternionf().rotationZYX(mirror * p[arm + 2], mirror * p[arm + 1], p[arm]);
        at.set(0, 4.5F, 0).rotate(turn);
        turn.mul(new Quaternionf().rotationZYX(0, mirror * p[arm + TWIST], p[arm + ELBOW]));
        at.add(new Vector3f(0, 5.5F, 0).rotate(turn));
        return turn.rotateX(p[arm + GRIP]);
    }
}
