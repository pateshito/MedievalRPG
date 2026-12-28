package rpg.medievalrpg.client.model;

import net.minecraft.util.Mth;

import rpg.medievalrpg.arsenal.Kind;

import static rpg.medievalrpg.client.model.Joints.SIZE;

/**
 * What a character remembers from one frame to the next: where its steps are, how much it is running, the blow it is
 * giving. Everything moves with the time that passed, so drawing someone twice in the same frame changes nothing.
 */
final class MotionState {
    /** Not drawn for longer than this, in ticks: it starts afresh instead of catching up. */
    private static final float FORGET = 10;
    /** The game swings the arm again every four ticks while a block is being broken. */
    private static final float REPEATED = 5.3F, COMBO = 32;

    private boolean known;
    private float ticks, swing, yaw;
    /** The step cycle: the right foot leaves the ground at 0 and lands at half a turn. */
    float phase;
    /** From 0 to 1. {@code surge} is positive when setting off and negative when stopping. */
    float move, run, surge, crouch, air, land, climb, wet;
    /** 1 going forwards, -1 backwards. */
    float pace = 1;
    float ahead = 1, aside, bank, rise;
    float climbPhase, waterPhase;
    private float settled, airTicks, fall;

    /** Ticks a blow may take to land at most. */
    private static final float LANDING = 3.8F;

    /** When the next blow hurts, in ticks, or 0 if that is on the click; and when the one being given does. */
    float landing;
    private float hurts;
    Move strike;
    boolean strikeOff;
    /** A bare fist that is not the strong one, and whether for that the body has to give the blow the other way round. */
    boolean otherFist, flipped;
    /** How many blows were given, to tell one from the next. */
    int blows;
    float strikeAge, strikeTicks;
    boolean working;
    private int combo;
    private float lastSwing = -1000;
    private boolean swinging;
    private int swingTime;
    private Actor.Use use = Actor.Use.NONE;

    /** The last pose shown and the one being left behind, to go from any movement to any other without a jump. */
    final float[] last = new float[SIZE], from = new float[SIZE];
    float fade;
    private float fadeTicks = 1;

    /** Ticks left of a blow of another mod, and whether that is the one being given. */
    private float lentFor, lending;
    private Move lent;
    boolean lentBlow;

    /** From the next swing on, the arms are those of another mod for {@code ticks}; {@code like} is the blow of ours that goes the same way, or null. */
    void lend(Move like, float ticks) {
        lent = like;
        lentFor = ticks;
    }

    /** How much to show of what another mod does with the body: whole in its blows and standing, nothing on the way. */
    float lending() {
        return lending;
    }

    /** And how much of what it does with the legs, that keep walking, jumping and swimming as the race does. */
    float firm(Actor a) {
        return a.riding ? 0 : (1 - Math.min(1, 1.5F * move)) * (1 - crouch) * (1 - Math.max(air, Math.max(climb, wet)));
    }

    private void lendUp(Actor a, float dt) {
        lentFor = Math.max(0, lentFor - dt);
        boolean busy = a.sleeping || a.gliding || a.spinning || a.swim > 0 || a.use != Actor.Use.NONE;
        float wanted = busy ? 0 : lentFor > 0 ? 1 : (1 - Math.min(1, 1.5F * move)) * (1 - Math.max(air, Math.max(climb, wet)));
        lending += (wanted - lending) * ease(wanted < lending ? .30F : lentFor > 0 ? .9F : .35F, dt);
    }

    /** Whether the hand moved in the last {@code within} ticks. */
    boolean struck(float now, float within) {
        return now - lastSwing < within;
    }

    /** Where the blow is, from 0 to 1. The game deals the damage on the click, so the heaviest ones hurry to land too. */
    float progress() {
        float lands = strike.lands * strikeTicks, at = hurts > 0 ? hurts : LANDING;
        if (strike.loop || hurts <= 0 && lands <= LANDING) return strikeAge / strikeTicks;
        if (strikeAge < at) return strikeAge / at * strike.lands;
        return strike.lands + (strikeAge - at) / (strikeTicks - at) * (1 - strike.lands);
    }

    /** Ticks from the start of the blow until it lands. */
    float lands() {
        return hurts > 0 ? hurts : Math.min(LANDING, strike.lands * strikeTicks);
    }

    /** How much of the blow shows: whole while it is given, less and less as it ends. */
    float weight() {
        if (strike == null) return 0;
        float w = strike.loop ? 1 : Math.min(1, (1 - strikeAge / strikeTicks) / .30F);
        return w <= 0 ? 0 : w * w * (3 - 2 * w);
    }

    private void leave(float ticks) {
        System.arraycopy(last, 0, from, 0, SIZE);
        fade = 1;
        fadeTicks = ticks;
    }

    void update(Actor a, MotionStyle style) {
        // The inventory draws its figure at the end of the tick, a little ahead of the world: wait for the world to catch up.
        if (known && a.ticks <= ticks && a.ticks > ticks - 2) return;
        float dt = a.ticks - ticks, walked = a.swing - swing, turned = Mth.wrapDegrees(a.bodyYaw - yaw);
        ticks = a.ticks;
        swing = a.swing;
        yaw = a.bodyYaw;
        boolean fresh = !known || dt < 0 || dt > FORGET;
        known = true;
        float moveNow = Math.min(1, a.intensity / .8F);
        float runNow = moveNow < .5F ? 0 : a.sprinting ? 1 : a.worker ? Mth.clamp((a.speed - .2F) / .05F, 0, 1) : 0;
        boolean off = !a.grounded && !a.climbing && !a.wet && !a.riding && !a.hovering && !a.gliding && a.swim == 0;
        if (fresh) {
            move = settled = moveNow;
            run = runNow;
            crouch = a.crouching ? 1 : 0;
            climb = a.climbing ? 1 : 0;
            wet = a.wet ? 1 : 0;
            air = surge = land = bank = airTicks = fall = fade = 0;
            strike = null;
            working = false;
            swinging = a.swinging;
            swingTime = a.swingTime;
            use = a.use;
            phase = a.seed * 1.7F + a.swing * .6662F * style.walk.cadence();
            lentFor = 0;
            lentBlow = false;
            lending = firm(a);
            return;
        }
        float heavy = Mth.sqrt(style.weight);
        move = moveNow;
        settled += (move - settled) * ease(.24F / heavy, dt);
        surge = move - settled;
        run += (runNow - run) * ease(.32F / heavy, dt);
        if (a.speed > .02F) {
            ahead += (a.ahead - ahead) * ease(.4F, dt);
            aside += (a.aside - aside) * ease(.4F, dt);
            pace += ((a.ahead < -.3F ? -1 : 1) - pace) * ease(.6F, dt);
        } else {
            aside += -aside * ease(.3F, dt);
        }
        if (Math.abs(walked) > 6) walked = 0;
        float cadence = Mth.lerp(run, style.walk.cadence(), style.run.cadence());
        // The game makes the cycle of children three times faster.
        phase += walked * .6662F * cadence * pace * (a.child ? .45F : 1);
        bank += (Mth.clamp(turned / dt * .022F, -.34F, .34F) * move * (.35F + .65F * run) - bank) * ease(.25F, dt);
        crouch += ((a.crouching ? 1 : 0) - crouch) * ease(.5F, dt);
        climb += ((a.climbing && !a.grounded ? 1 : 0) - climb) * ease(.45F, dt);
        wet += ((a.wet && !a.grounded ? 1 : 0) - wet) * ease(.3F, dt);
        climbPhase += a.rise * dt * 3.1F;
        waterPhase += dt * (.13F + .10F * move);
        rise += (a.rise - rise) * ease(.6F, dt);

        airTicks = off ? airTicks + dt : 0;
        // Going down a step or a slope is not a fall.
        boolean flying = off && (airTicks > 3.2F || a.rise > .22F);
        if (off) fall = Math.max(fall, -a.rise);
        else if (a.grounded) {
            if (air > .35F) land = Mth.clamp(.22F + (fall - .25F) * 1.1F, .15F, 1);
            fall = 0;
        }
        air += ((flying ? 1 : 0) - air) * ease(flying ? .45F : .8F, dt);
        land *= (float) Math.exp(-dt * .27F / heavy);
        if (land < .004F) land = 0;

        if (a.use != use) leave(4);
        use = a.use;
        fight(a, style, dt);
        lendUp(a, dt);
        fade = Math.max(0, fade - dt / fadeTicks);
    }

    private void fight(Actor a, MotionStyle style, float dt) {
        boolean began = a.swinging && (!swinging || a.swingTime < swingTime);
        swinging = a.swinging;
        swingTime = a.swingTime;
        strikeAge += dt;
        if (began) {
            float since = a.ticks - lastSwing;
            hurts = 0;
            lastSwing = a.ticks;
            var held = a.swingOff ? a.off : a.main;
            boolean weapon = held == Actor.Hold.BLADE || held == Actor.Hold.MACE || held == Actor.Hold.POLE;
            if (lentFor > 0) {
                combo = since < COMBO ? combo + 1 : 0;
                working = false;
                var own = next(a, held, style);
                begin(lent != null ? lent : own, a, 2.2F);
                lentBlow = true;
                hurts = Math.min(landing, 14);
                strikeTicks = Math.max(strikeTicks * style.tempo, hurts + 5);
            } else if (since < REPEATED && !a.placing && !weapon) {
                if (!working) {
                    working = true;
                    flipped = otherFist = false;
                    begin(work(held), a, 3);
                    strikeAge = strikeTicks * .6F;
                }
            } else if (!working && (strike == null || strikeAge > strikeTicks * .42F)) {
                combo = since < COMBO ? combo + 1 : 0;
                begin(next(a, held, style), a, 2.2F);
                strikeTicks *= style.tempo;
                hurts = Math.min(landing, 14);
                strikeTicks = Math.max(strikeTicks, hurts + 5);
            }
        }
        landing = 0;
        if (working) {
            if (strike != null && strikeAge >= strikeTicks) strikeAge %= strikeTicks;
            if (a.ticks - lastSwing > 6.5F) {
                working = false;
                strike = null;
                leave(5);
            }
        } else if (strike != null && strikeAge >= strikeTicks) {
            strike = null;
        }
    }

    /** The next blow. A player goes from one side to the other and back; the rest of the world, through all it knows. */
    private Move next(Actor a, Actor.Hold held, MotionStyle style) {
        var moves = moves(a, held, style);
        flipped = otherFist = false;
        if (!a.player || moves == PLACE) return moves[combo % moves.length];
        boolean second = combo % 2 == 1;
        if (moves == style.blade || moves == style.heavy) return second ? Move.returning(moves) : Move.going(moves);
        if (moves != style.fists) return moves[second ? 1 % moves.length : 0];
        // Left and right. With something in the other hand, only the strong one.
        otherFist = !second && (a.swingOff ? a.main : a.off) == Actor.Hold.NONE;
        var fist = Move.fist(moves, otherFist);
        flipped = otherFist != fist.other();
        return fist;
    }

    private void begin(Move move, Actor a, float blend) {
        strike = move;
        strikeOff = a.swingOff;
        lentBlow = false;
        blows++;
        strikeAge = 0;
        strikeTicks = move.ticks;
        leave(blend);
    }

    private static final Move[] POLE = {Move.THRUST, Move.SWEEP}, TOOL = {Move.CHOP}, PLACE = {Move.PLACE}, CRAFT = {Move.TINKER};

    private static final Move[] DAGGER = {Move.STAB_OVER, Move.CUT_BACK, Move.STAB_LOW}, RAPIER = {Move.THRUST, Move.CUT_BACK, Move.FLURRY}, KATANA = {Move.CUT_DOWN, Move.CUT_RISING, Move.CUT_FLAT},
            GREATSWORD = {Move.SWEEP, Move.UPSWING, Move.CLEAVE}, HEAVY = {Move.CLEAVE, Move.UPSWING, Move.SWEEP}, HAMMER = {Move.CLEAVE, Move.UPSWING}, SPEAR = {Move.LUNGE, Move.THRUST},
            HALBERD = {Move.SWEEP, Move.LUNGE, Move.CLEAVE}, SCYTHE = {Move.REAP, Move.UPSWING}, STAFF = {Move.TWIRL, Move.SWEEP, Move.LUNGE}, THROW = {Move.CHOP};

    /** The blows of a weapon of the mod, or null for those of the race. */
    private static Move[] own(Kind kind) {
        return kind == null ? null : switch (kind) {
            case DAGGER -> DAGGER;
            case RAPIER -> RAPIER;
            case KATANA -> KATANA;
            case GREATSWORD -> GREATSWORD;
            case BATTLEAXE -> HEAVY;
            case WARHAMMER -> HAMMER;
            case SPEAR -> SPEAR;
            case HALBERD -> HALBERD;
            case SCYTHE -> SCYTHE;
            case QUARTERSTAFF -> STAFF;
            case THROWING_KNIFE, THROWING_AXE -> THROW;
            default -> null;
        };
    }

    private static Move[] moves(Actor a, Actor.Hold held, MotionStyle style) {
        var kind = a.swingOff ? a.offKind : a.mainKind;
        var own = own(kind);
        if (own != null && (!a.placing || kind.thrown())) return own;
        if (a.placing) return PLACE;
        return switch (held) {
            case BLADE -> style.blade;
            case AXE, MACE -> style.heavy;
            case POLE -> POLE;
            case BLOCK -> PLACE;
            case PICK, SHOVEL, HOE -> TOOL;
            case NONE -> a.worker ? CRAFT : style.fists;
            default -> a.worker ? CRAFT : TOOL;
        };
    }

    private static Move work(Actor.Hold held) {
        return switch (held) {
            case PICK -> Move.PICK;
            case AXE -> Move.FELL;
            case SHOVEL -> Move.DIG;
            case HOE -> Move.HOE;
            case NONE -> Move.POUND;
            default -> Move.TINKER;
        };
    }

    private static float ease(float rate, float dt) {
        return 1 - (float) Math.exp(-rate * dt);
    }
}
