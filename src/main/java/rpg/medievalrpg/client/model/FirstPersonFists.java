package rpg.medievalrpg.client.model;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The bare hands of the player before their own eyes. Each arm is a straight one that comes from below the picture and slides
 * out and back, and each goes at its own time: while one comes home the other is already on its way.
 */
public final class FirstPersonFists {
    /** An arm, in blocks from the eyes: x to the right, y upwards and -z ahead. */
    public static final class Fist {
        public final Vector3f at = new Vector3f();
        final Vector3f way = new Vector3f();
        final Quaternionf turn = new Quaternionf();
        float roll;
        public boolean seen;

        /** Ticks since the blow began; when it lands and how long it takes to come back. */
        private float age, hit, back;
        /** How far out it is, from 0 to 1, and was when the blow began. */
        private float out, from;
        private Move move;
    }

    /** The strong fist at ease and at the ready; the other is the same on its side, but out of sight at ease. */
    private static final Vector3f EASE = new Vector3f(.56F, -.43F, -.90F), GUARD = new Vector3f(.44F, -.37F, -.94F), AWAY = new Vector3f(.46F, -1.05F, -.80F),
            TARGET = new Vector3f(.07F, -.17F, -1.30F), SHOULDER = new Vector3f(.44F, -1.00F, -.12F);
    /** Ticks out there before coming back, and to raise a hand that held something. */
    private static final float STAY = .8F, DRAW = 5;

    public static final Fist STRONG = new Fist(), OTHER = new Fist();
    private static final Actor ACTOR = new Actor();
    private static AbstractClientPlayer who;
    private static float now, guard, drawn;
    private static int blows;

    private FirstPersonFists() {}

    /** Leaves in {@link #STRONG} and {@link #OTHER} where the hands are. {@code alone}: there is nothing in the other. */
    public static void see(AbstractClientPlayer player, String key, float partialTick) {
        var state = read(player, key, partialTick);
        boolean fresh = who != player;
        who = player;
        see(state, ACTOR.ticks, player.getOffhandItem().isEmpty(), !player.getMainHandItem().isEmpty(), fresh);
    }

    /** What the player is doing, up to date. */
    static MotionState read(AbstractClientPlayer player, String key, float partialTick) {
        var state = Actors.state(player);
        Actors.read(ACTOR, player, player.walkAnimation.position(partialTick), Math.min(1, player.walkAnimation.speed(partialTick)),
                player.tickCount + partialTick, 0, 0, player.getSwimAmount(partialTick), player.isPassenger());
        state.update(ACTOR, MotionStyle.of(key));
        return state;
    }

    static void see(MotionState state, float ticks, boolean alone, boolean leaving, boolean fresh) {
        float dt = ticks - now;
        now = ticks;
        if (fresh || dt < 0 || dt > 8) {
            // Out of sight until now: the hand comes up from below.
            dt = guard = drawn = 0;
            blows = state.blows;
            STRONG.age = OTHER.age = 1000;
            STRONG.out = OTHER.out = 0;
        }
        drawn = Mth.clamp(drawn + (leaving ? -dt / 2 : dt / DRAW), 0, 1);
        guard += state.struck(ticks, 34) && !state.working ? (1 - guard) * ease(.40F, dt) : -guard * ease(.14F, dt);
        STRONG.age += dt;
        OTHER.age += dt;
        if (blows != state.blows) {
            blows = state.blows;
            if (state.strike != null && !state.strikeOff) begin(state.otherFist ? OTHER : STRONG, state);
        } else if (state.working && STRONG.age > STRONG.hit + STAY + STRONG.back - .5F) {
            begin(STRONG, state);
        }
        slide(STRONG);
        slide(OTHER);
        place(STRONG, EASE, OTHER.out, state);
        place(OTHER, AWAY, STRONG.out, state);
        STRONG.seen = true;
        OTHER.seen = alone && OTHER.at.y > -1;
        OTHER.at.x *= -1;
        OTHER.way.x *= -1;
        OTHER.roll *= -1;
    }

    private static void begin(Fist fist, MotionState state) {
        fist.from = fist.out;
        fist.age = 0;
        fist.move = state.strike;
        fist.hit = state.working ? 2.4F : state.lands();
        fist.back = state.working ? 3 : Math.max(5, state.strikeTicks - fist.hit);
    }

    /** Out at once, slowing down as the arm stretches, and home without hurry. */
    private static void slide(Fist fist) {
        if (fist.age < fist.hit) {
            float t = fist.age / fist.hit, left = 1 - t * (float) Math.sqrt(t);
            fist.out = Mth.lerp(1 - left * left * left, fist.from, 1);
        } else {
            float t = Mth.clamp((fist.age - fist.hit - STAY) / fist.back, 0, 1);
            fist.out = 1 - t * t * (3 - 2 * t);
        }
    }

    /** {@code other}: how far out the other fist is, for this one to draw back a little. */
    private static void place(Fist fist, Vector3f ease, float other, MotionState state) {
        float breath = Mth.sin(now * .085F) * (1 - .7F * state.move), sway = Mth.sin(now * .19F + (fist == OTHER ? 2 : 0)) * guard;
        ease.lerp(GUARD, guard, fist.at);
        fist.at.add(0, .006F * breath + .006F * sway - .03F * other, .10F * other);
        // Running, the fist at ease goes back and forth.
        float free = state.run * state.move * (1 - guard), step = Mth.cos(state.phase) * (fist == OTHER ? -1 : 1);
        fist.at.add(0, .04F * step * free, -.09F * step * free);
        float drop = Mth.clamp(state.rise, -.6F, .45F) * .08F * state.air + .08F * state.land;
        float down = 1 - drawn;
        fist.at.y -= drop + .6F * down * down;
        // What the hand is doing: a whole blow, or half of one to work or to touch something.
        boolean blow = fist.move != null && !fist.move.loop && fist.move != Move.PLACE;
        float out = fist.out * (blow ? 1 : .55F), bow = Mth.sin(fist.out * Mth.PI);
        fist.at.lerp(TARGET, out);
        if (blow) switch (fist.move) {
            case HOOK, HAYMAKER, BACKFIST, KNIFE_HAND -> fist.at.x += .13F * bow;
            case CLAW, CLAW_OFF -> fist.at.add(.08F * bow, .11F * bow, 0);
            case UPPERCUT -> fist.at.y -= .14F * bow;
            default -> {}
        }
        // The further out the steeper it comes, for the shoulder never to show.
        fist.way.set(fist.at).sub(SHOULDER.x, SHOULDER.y - .3F * down - .38F * out, SHOULDER.z).normalize();
        fist.roll = (38 - 26 * out) * Mth.DEG_TO_RAD;
    }

    private static final Vector3f DOWN = new Vector3f(0, 1, 0);
    /** How big the arms are drawn, for them not to fill the picture. */
    private static final float SIZE = .88F;

    /** Draws nothing: puts an arm of {@code model} where {@code fist} says and readies {@code pose}. {@code right}: it is the right one; {@code left}: the player is left-handed. */
    public static void pose(com.mojang.blaze3d.vertex.PoseStack pose, RaceModel<?> model, Fist fist, boolean right, boolean left) {
        float side = left ? -1 : 1;
        // All the races have arms as long as a human's before their own eyes, and no thicker than they fit.
        float size = SIZE * Math.min(12 / model.sizes()[7], 4.6F / model.sizes()[6]);
        pose.translate(side * fist.at.x, fist.at.y, fist.at.z);
        // The eyes have y upwards; the bones, downwards.
        pose.mulPose(com.mojang.math.Axis.ZP.rotation(Mth.PI));
        pose.scale(size, size, size);
        fist.turn.rotationTo(DOWN, new Vector3f(-side * fist.way.x, -fist.way.y, fist.way.z)).rotateY(side * fist.roll);
        model.straightArm(right, fist.turn);
    }

    private static float ease(float rate, float dt) {
        return 1 - (float) Math.exp(-rate * dt);
    }
}
