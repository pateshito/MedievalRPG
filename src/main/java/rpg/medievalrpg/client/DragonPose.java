package rpg.medievalrpg.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import rpg.medievalrpg.dragon.Dragon;

import java.util.Map;

/** How the body of a dragon moves, both of those that are ridden and of the wild ones, that share it. */
final class DragonPose {
    /** The right wing against the body: the same numbers as in tools/dragon_art.py. The model has it open. */
    private static final float FOLD_X = -0.381F, FOLD_Y = 0.808F, FOLD_Z = 1.12F, TIP_Y = 1.431F, TIP_Z = 0.06F, FINGER_Y = 0.454F;
    /** The same for the wild ones, that hold them high. */
    private static final float OLD_X = -0.26F, OLD_Y = 0.393F, OLD_Z = 1.169F, MID_Y = 1.501F, MID_Z = 0.05F, END_Y = 0.663F, END_Z = 0.07F;
    /** In which part of a step each paw is: front right, front left, hind right, hind left. */
    private static final float[] PACES = {0.25F, 0.75F, 0, 0.5F};
    private static final String[] SIDES = {"right", "left"}, NECK = {"neck", "neck_1", "neck_2"}, TAIL = {"tail", "tail_1", "tail_2", "tail_3", "tail_4", "tail_5"};

    private final ModelPart root;
    private final Map<String, ModelPart> parts;
    /** Its steps, where it looks and how much of each posture it shows, from 0 to 1. */
    float step, much, age, yaw, pitch, open, asleep, dazed, lean, breath;
    /** Of the wild ones: how ready to kill they are, how much they stand over somebody, whether they fall on their prey and how long they have been dying. */
    float fury, loom, dive, dies;
    /** How far up on its hind legs it is. */
    private float reared;
    boolean flies;
    /** The body of the wild ones: twice as large, with a longer tail and its head lower. */
    boolean wild;
    Dragon.Move move = Dragon.Move.NONE;
    float since;

    DragonPose(ModelPart root, Map<String, ModelPart> parts) {
        this.root = root;
        this.parts = parts;
    }

    private void turn(String name, float x, float y, float z) {
        var part = parts.get(name);
        if (part == null) return;
        part.xRot += x;
        part.yRot += y;
        part.zRot += z;
    }

    /** The part of the warning that has gone by, from 0 to 1. */
    private float warned() {
        return Mth.clamp(since / Math.max(1, move.warns), 0, 1);
    }

    /** The part of the blow itself that has gone by, from 0 to 1; 0 while it only warns. */
    private float struck() {
        return Mth.clamp((since - move.warns) / Math.max(1, move.lasts), 0, 1);
    }

    /** After the parts are where the model has them. */
    void apply() {
        float up = 1 - asleep;
        float breathes = Mth.sin(age * (asleep > 0.5F ? 0.045F : 0.08F));
        if (!wild) walk(up);
        for (int i = 0; i < TAIL.length; i++) {
            float sway = Mth.sin(age * 0.06F - i * 0.6F) * 0.1F * up + Mth.cos(step - i * 0.6F) * 0.1F * much * up;
            turn(TAIL[i], (i == 0 ? wild ? 0.1F : 0.32F : -0.05F) * asleep + (flies ? wild ? 0.015F : 0.1F : 0) * up, sway - (wild ? 0.45F : 0.5F) * asleep, 0);
        }
        // The neck shares what the head looks at.
        for (var one : NECK) turn(one, pitch * 0.2F * up, yaw * 0.24F * up, 0);
        turn("head", pitch * 0.4F * up, yaw * 0.28F * up, 0);
        turn("neck", breathes * 0.03F * up + (wild ? 0.37F : 0.9F) * asleep + open * (wild ? 0.1F : 0.3F), 0.35F * asleep, 0);
        turn("neck_1", 0.18F * asleep + open * 0.08F, 0.55F * asleep, 0);
        turn("neck_2", -0.25F * asleep - open * 0.06F, 0.5F * asleep, 0);
        turn("head", (wild ? -0.2F : -0.6F) * asleep - open * (wild ? 0.1F : 0.3F), 0.3F * asleep, 0);
        root.y += (wild ? 16 : 10.6F) * asleep + (wild ? 9 : 5) * dazed - (much > 0 && !flies && !wild ? Math.abs(Mth.sin(step)) * 0.6F * much : 0);
        var body = parts.get("body");
        if (body != null && asleep > 0) body.y += breathes * (wild ? 0.6F : 0.25F) * asleep;
        if (dazed > 0) {
            turn("neck", (wild ? 0.45F : 0.55F) * dazed, 0, 0);
            turn("head", 0.1F * dazed, 0, Mth.sin(age * 0.22F) * 0.25F * dazed);
            turn("neck_1", 0, Mth.sin(age * 0.18F) * 0.22F * dazed, 0);
            turn("jaw", 0.3F * dazed, 0, 0);
        }
        float wide = Math.max(Math.max(open, 0.45F * dazed), (wild ? 0.1F : 0.2F) * fury * (1 - asleep) + 0.25F * loom), raised = 0.35F * loom + 0.25F * fury * (1 - open) + Mth.sin(age * 1.3F) * 0.02F * fury;
        if (wild) {
            stalk(up);
            loom();
        }
        switch (move) {
            case BITE -> {
                float back = since < move.warns ? ease(warned()) : Math.max(0, 1 - struck() * 5);
                float snap = since < move.warns ? 0 : struck() < 0.25F ? struck() * 4 : 1 - ease((struck() - 0.25F) / 0.75F);
                turn("neck", -0.5F * back + 0.42F * snap, 0, 0);
                turn("neck_1", -0.4F * back + 0.3F * snap, 0, 0);
                turn("neck_2", 0.35F * back - 0.1F * snap, 0, 0);
                turn("head", 0.4F * back - 0.35F * snap, 0, 0);
                // It shuts on its prey, and tears.
                turn("jaw", 0.75F * back + (struck() > 0 && struck() < 0.22F ? 0.75F : 0), 0, 0);
                float tears = struck() > 0.25F ? Mth.sin(struck() * 24) * 0.4F * (1 - struck()) : 0;
                turn("neck_2", 0, tears, 0);
                turn("head", 0, tears, tears * 0.8F);
                root.z += 7 * back - 20 * snap;
                bow(-0.08F * back + 0.12F * snap);
            }
            case TAIL -> {
                float swing = since < move.warns ? -ease(warned()) * 0.7F : -0.7F + 2.3F * Mth.sin(struck() * Mth.HALF_PI);
                float ends = since < move.warns ? 1 : 1 - struck() * struck();
                for (var one : TAIL) turn(one, -0.05F, swing * (wild ? 0.42F : 0.62F) * ends, 0);
                root.yRot += swing * 0.65F * ends;
                // It keeps its eyes on its prey while it turns.
                turn("neck", 0, -swing * 0.3F * ends, 0);
                turn("neck_1", 0, -swing * 0.3F * ends, 0);
                turn("jaw", 0.45F * ends, 0, 0);
            }
            case GUST -> {
                // Up on its hind legs, with all its wings, and down with all its weight.
                float up2 = since < move.warns ? ease(warned()) : Math.max(0, 1 - struck() * 6), down = since < move.warns ? 0 : Math.min(1, struck() * 6) * (1 - ease(Math.max(0, struck() - 0.3F) / 0.7F));
                wide = Math.max(up2, since < move.warns ? 0 : 1 - ease(Math.max(0, struck() - 0.5F) * 2));
                raised = 1.2F * up2 - 0.55F * down;
                rear(0.8F * up2);
                turn("neck", 0.2F * up2 + 0.35F * down, 0, 0);
                turn("head", 0.35F * up2 - 0.3F * down, 0, 0);
                turn("jaw", 0.7F * Math.max(up2, down), 0, 0);
                if (body != null) body.y += 9 * down;
                bow(0.1F * down);
            }
            case ROAR -> {
                // It gathers itself, and then everything it has comes out.
                float coil = since < move.warns ? ease(warned()) : Math.max(0, 1 - struck() * 8);
                float out = since < move.warns ? 0 : Math.min(1, struck() * 8) * Math.min(1, (1 - struck()) * 4);
                float shakes = Mth.sin(age * 3.1F) * out;
                wide = Math.max(wide, Math.max(0.25F * coil, out));
                raised = 0.7F * out + shakes * 0.05F;
                turn("neck", 0.35F * coil - 0.42F * out, 0, 0);
                turn("neck_1", 0.2F * coil - 0.2F * out, 0, 0);
                turn("neck_2", 0.1F * coil + 0.2F * out, shakes * 0.03F, 0);
                turn("head", -0.35F * coil + 0.25F * out + shakes * 0.03F, Mth.sin(age * 0.5F) * 0.3F * out, Mth.sin(age * 2.3F) * 0.07F * out);
                turn("jaw", 0.82F * out + shakes * 0.05F, 0, 0);
                bow(0.1F * coil - 0.12F * out);
                for (int i = 0; i < TAIL.length; i++) turn(TAIL[i], -0.1F * out, Mth.sin(age * 0.7F - i * 0.8F) * 0.12F * out, 0);
            }
            case CHARGE -> {
                float low = since < move.warns ? ease(warned()) : 1 - Math.max(0, struck() - 0.8F) * 5, runs = since < move.warns ? 0 : low;
                turn("neck", 0.32F * low, 0, 0);
                turn("neck_1", -0.02F * low, 0, 0);
                turn("head", -0.3F * low, 0, Mth.sin(age * 2.2F) * 0.05F * low);
                turn("jaw", 0.25F * low + 0.4F * runs, 0, 0);
                wide = Math.max(wide, 0.3F * low + 0.15F * runs);
                raised = 0.5F * low;
                bow(0.14F * low);
                root.z += 8 * low * (1 - runs);
                root.y -= Math.abs(Mth.sin(gallop() * Mth.PI)) * 5 * runs;
                root.xRot += Mth.sin(gallop() * Mth.TWO_PI + 0.8F) * 0.07F * runs;
            }
            case BREATH -> breath = since < move.warns ? -ease(warned()) : Math.min(1, struck() * 12) * Math.min(1, (1 - struck()) * 7);
            default -> {}
        }
        if (breath != 0) {
            // Back to fill its chest, and then forwards.
            float back = Math.max(0, -breath), out = Math.max(0, breath);
            turn("neck", -0.3F * back + (wild ? 0.02F : 0.25F) * out, 0, 0);
            turn("neck_1", -0.2F * back + (wild ? 0 : 0.12F) * out, 0, 0);
            turn("head", 0.35F * back - 0.2F * out + Mth.sin(age * 2.6F) * 0.03F * out, 0, 0);
            turn("jaw", 0.2F * back + (wild ? 0.7F : 0.42F) * out, 0, 0);
            if (wild) {
                // Its chest swells, and the torrent pushes it back.
                bow(-0.1F * back + 0.06F * out);
                root.z += 5 * back + Mth.sin(age * 3.3F) * 0.7F * out;
                turn("neck_2", -0.15F * back, Mth.sin(age * 2.9F) * 0.02F * out, 0);
                wide = Math.max(wide, 0.35F * back + 0.55F * out);
                raised += 0.35F * out;
            }
        }
        if (wild && dies > 0) die();
        wings(wild && dies > 0 ? Mth.lerp(fallen(), 1, 0.55F) : wide, wild && dies > 0 ? Mth.lerp(fallen(), 0.8F, -0.25F) : raised);
        if (lean != 0) tilt(-lean * 0.7F);
        if (wild) legs();
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** The front of its body goes down, and its paws stay where they are. */
    private void bow(float angle) {
        var body = parts.get("body");
        if (body == null) return;
        body.xRot += angle;
        body.y += 14 * Math.max(0, angle);
    }

    /** What it is like when it is after somebody: low, with its teeth out and never still. */
    private void stalk(float up) {
        float much = fury * (1 - Math.max(open, dazed)) * up;
        if (much <= 0) return;
        float sways = Mth.sin(age * 0.13F), rolls = this.much * much;
        var body = parts.get("body");
        if (body != null) {
            body.y += 3 * much + Mth.sin(age * 0.2F) * 0.5F * much;
            // Its shoulders go up and down with its steps, and it sinks a little under its own weight in each.
            body.y += (1 - Mth.cos(step * 2)) * 1.1F * rolls;
            body.zRot += Mth.cos(step) * 0.07F * rolls;
            body.yRot += Mth.sin(step) * 0.06F * rolls;
        }
        bow(0.07F * much);
        turn("neck", 0.16F * much, sways * 0.2F * much, 0);
        turn("neck_1", -0.12F * much, -sways * 0.1F * much, 0);
        turn("neck_2", -0.1F * much, -sways * 0.24F * much, 0);
        turn("head", -0.02F * much, -sways * 0.05F * much, Mth.sin(age * 0.07F) * 0.08F * much);
        turn("jaw", (0.14F + 0.05F * Mth.sin(age * 1.9F) * Math.max(0, Mth.sin(age * 0.09F))) * much, 0, 0);
        for (int i = 0; i < TAIL.length; i++) turn(TAIL[i], 0, Mth.sin(age * 0.17F - i * 0.75F) * 0.13F * much, 0);
    }

    /** Over whoever has woken it, with its head hanging above theirs. */
    private void loom() {
        if (loom <= 0) return;
        float sways = Mth.sin(age * 0.06F);
        turn("neck", -0.55F * loom, sways * 0.1F * loom, 0);
        turn("neck_1", -0.25F * loom, sways * 0.1F * loom, 0);
        turn("neck_2", 0.5F * loom, 0, 0);
        turn("head", 0.62F * loom, -sways * 0.12F * loom, sways * 0.1F * loom);
        turn("jaw", (0.1F + 0.06F * Mth.sin(age * 0.11F)) * loom, 0, 0);
        bow(-0.05F * loom);
    }

    /** From 0, when it still roars, to 1, when it does no more. */
    private float fallen() {
        return ease((dies - 22) / 26F);
    }

    private void die() {
        float last = ease(dies / 8) * (1 - fallen()), down = fallen();
        turn("neck", -0.5F * last + 0.42F * down, 0.15F * down, 0);
        turn("neck_1", -0.2F * last + 0.1F * down, 0.3F * down, 0);
        turn("head", 0.1F * last - 0.25F * down, Mth.sin(age * 1.2F) * 0.3F * last, 0.5F * down);
        turn("jaw", 0.8F * last + 0.35F * down, 0, 0);
        root.y += 16 * down;
        root.zRot += 0.09F * down;
        for (int i = 0; i < 4; i++) turn((i < 2 ? "leg_front_" : "leg_hind_") + SIDES[i % 2], 0, 0, (i % 2 == 0 ? 0.5F : -0.5F) * down);
        for (var one : TAIL) turn(one, (one.equals("tail") ? 0.12F : -0.04F) * down, 0.1F * down, 0);
    }

    private void walk(float up) {
        if (open > 0.05F && flies) {
            for (var side : SIDES) {
                turn("leg_front_" + side, 1.0F * open, 0, 0);
                turn("leg_front_" + side + "_low", 0.6F * open, 0, 0);
                turn("leg_hind_" + side, 1.15F * open, 0, 0);
                turn("leg_hind_" + side + "_low", 0.35F * open, 0, 0);
            }
            return;
        }
        for (int i = 0; i < 4; i++) {
            var name = (i < 2 ? "leg_front_" : "leg_hind_") + SIDES[i % 2];
            float phase = step + (i == 0 || i == 3 ? 0 : Mth.PI);
            turn(name, Mth.cos(phase) * 0.55F * much * up - (i < 2 ? 1.4F : 1.25F) * asleep - 0.5F * dazed, 0, (i % 2 == 0 ? 0.12F : -0.12F) * asleep);
            turn(name + "_low", Math.max(0, Mth.sin(phase)) * 0.7F * much * up + 0.9F * dazed, 0, 0);
        }
    }

    /** How many leaps it has given since it charged. */
    private float gallop() {
        return Math.max(0, since - move.warns) * 0.105F;
    }

    /**
     * The legs of the wild ones. Each paw has a place on the ground, and its joints bend so that it reaches it whatever the
     * rest of the body does: it bears its weight, lifts them one by one when it walks and digs its claws when it is still.
     */
    private void legs() {
        var body = parts.get("body");
        var from = root.getInitialPose();
        float bows = body == null ? 0 : Mth.sin(body.xRot - body.getInitialPose().xRot), sinks = body == null ? 0 : body.y - body.getInitialPose().y;
        float cos = Mth.cos(root.xRot), sin = Mth.sin(root.xRot), air = flies ? open : 0, awake = 1 - asleep;
        boolean gallops = move == Dragon.Move.CHARGE && since > move.warns, paws = move == Dragon.Move.CHARGE && !gallops;
        for (int i = 0; i < 4; i++) {
            boolean front = i < 2;
            var name = (front ? "leg_front_" : "leg_hind_") + SIDES[i % 2];
            ModelPart hip = parts.get(name), low = parts.get(name + "_low"), foot = parts.get(name + "_foot"), shank = parts.get(name + "_shank");
            if (hip == null || low == null || foot == null) continue;
            hip.y += sinks + (front ? 15 : -19) * bows;
            // Where it is in its step: on the ground, pushing the body forwards, or through the air to the next place.
            float amount = gallops ? 1 : much * awake, reach = gallops ? 17 : 12;
            float cycle = Mth.frac(gallops ? gallop() + (front ? 0 : 0.5F) + i % 2 * 0.1F : step / Mth.TWO_PI + PACES[i]), along, lift = 0, curls = 0, heel = 0;
            if (cycle < 0.6F) {
                along = Mth.lerp(cycle / 0.6F, -reach, reach);
                heel = Math.max(0, cycle / 0.6F - 0.7F) * 1.6F;
            } else {
                float t = (cycle - 0.6F) / 0.4F;
                along = Mth.lerp(ease(t), reach, -reach);
                lift = Mth.sin(t * Mth.PI) * (gallops ? 12 : 9);
                curls = Mth.sin(t * Mth.PI) * 0.8F;
                heel = (1 - t) * 0.9F - 0.25F * t;
            }
            along *= amount;
            lift *= amount;
            curls *= amount;
            heel *= amount;
            // Still, it changes its weight from one to another now and then, and its claws open and shut.
            float still = (1 - amount) * awake * (1 - dazed) * (dies > 0 ? 0 : 1), stirs = ease((Mth.sin(age * 0.031F + i * 1.57F) - 0.86F) * 8) * still;
            lift += 5 * stirs;
            curls += 0.5F * stirs + (0.12F + 0.4F * fury) * Math.max(0, Mth.sin(age * 0.1F + i * 1.9F) - 0.2F) * still;
            along -= 3 * stirs;
            if (paws && i == 0) {
                // One of them tears the ground.
                float low2 = ease(warned());
                along += Mth.cos(since * 1.05F) * 10 * low2;
                lift += Math.max(0, -Mth.sin(since * 1.05F)) * 9 * low2;
                curls += 0.6F * low2;
            }
            // Asleep and dead they lie before it.
            float lies = Math.max(asleep, dies > 0 ? fallen() : 0);
            along -= (front ? 13 : 7) * lies;
            float y = 19 - lift - (root.y - from.y), z = (front ? -12 : 21) + along - (root.z - from.z);
            float down = cos * y + sin * z - hip.y, back = cos * z - sin * y - hip.z;
            float third = -0.42F - 0.05F * lift, first, second, ends = heel - root.xRot;
            float a = front ? 15 : 14, b = front ? 13 : 12;
            if (!front) {
                down -= 8 * Mth.cos(third);
                back -= 8 * Mth.sin(third);
            }
            float far = Mth.clamp(Mth.sqrt(down * down + back * back), 4, a + b - 0.2F), slant = (float) Mth.atan2(back, down);
            first = slant + (front ? 1 : -1) * (float) Math.acos(Mth.clamp((a * a + far * far - b * b) / (2 * a * far), -1, 1));
            second = (float) Mth.atan2(far * Mth.sin(slant) - a * Mth.sin(first), far * Mth.cos(slant) - a * Mth.cos(first));
            if (front && reared > 0) {
                // Up in the air they strike at whoever is before them.
                float strikes = Mth.sin(age * 0.5F + i * 2.4F) * 0.25F;
                first = Mth.lerp(reared, first, -0.35F + strikes);
                second = Mth.lerp(reared, second, -1.25F + strikes * 1.6F);
                ends = Mth.lerp(reared, ends, 0.2F + strikes);
                curls = Mth.lerp(reared, curls, 0.7F + strikes);
            }
            if (air > 0) {
                // Tucked in while it flies, hanging loose, and with the claws forwards when it falls on somebody.
                float loose = Mth.sin(age * 0.3F - 1.2F - i * 0.5F) * 0.12F;
                first = Mth.lerp(air, first, Mth.lerp(dive, front ? 0.95F : 0.7F, front ? -1.0F : -0.75F) + loose);
                second = Mth.lerp(air, second, Mth.lerp(dive, front ? -0.35F : 1.45F, front ? -0.55F : 0.15F) + loose * 1.5F);
                third = Mth.lerp(air, third, Mth.lerp(dive, 0.9F, -0.7F) + loose);
                ends = Mth.lerp(air, ends, Mth.lerp(dive, front ? 0.9F : 1.7F, -0.75F) + loose * 2);
                curls = Mth.lerp(air, curls, Mth.lerp(dive, 0.65F + loose, -0.35F));
            }
            hip.xRot = first;
            low.xRot = second - first;
            if (shank != null) shank.xRot = third - second;
            foot.xRot = ends - (shank != null ? third : second);
            hip.zRot += (i % 2 == 0 ? 0.14F : -0.14F) * lies;
            for (int k = 0; k < 3; k++) {
                float own = curls + (still > 0 ? Math.max(0, Mth.sin(age * 0.17F - k * 0.9F + i)) * 0.12F * fury * still : 0);
                turn(name + "_toe_" + k, own - Math.max(0, heel) * 0.8F, 0, 0);
            }
        }
    }

    /** The wings of the wild ones: three lengths that follow one another, and a sail behind each that the air fills. */
    private void sails(float wide, float raised) {
        float calm = flies ? 1 - Mth.clamp(-lean * 1.6F, 0, 0.9F) : 0, beats = calm * open, swept = flies ? (1 - calm) * open : 0, awake = dies > 0 ? 0 : 1 - asleep;
        float t = age * 0.3F, rises = Math.max(0, Mth.cos(t)) * beats;
        // Its body goes down when they go up.
        root.y += Mth.sin(t - 0.5F) * 6 * beats;
        turn("neck", Mth.sin(t - 0.7F) * 0.06F * beats, 0, 0);
        turn("head", -Mth.sin(t - 0.9F) * 0.06F * beats, 0, 0);
        for (int i = 0; i < TAIL.length; i++) turn(TAIL[i], Mth.sin(t - 1 - i * 0.55F) * 0.07F * beats, 0, 0);
        for (int i = 0; i < 2; i++) {
            float sign = i == 0 ? 1 : -1;
            var wing = "wing_" + SIDES[i];
            // Now and then it shakes one of them out and settles it again.
            float shrug = (float) Math.pow(Math.max(0, Mth.sin(age * 0.037F + i * 1.1F)), 10) * awake * (1 - wide), trembles = Mth.sin(age * 2.1F + i) * (0.03F * shrug + 0.012F * fury * (1 - open));
            float opens = Mth.clamp(wide + 0.15F * shrug, 0, 1), folded = 1 - opens, walks = Mth.sin(step + i * Mth.PI) * much * folded;
            float airs = Mth.sin(age * (asleep > 0.5F ? 0.045F : 0.08F) + 0.5F);
            turn(wing, OLD_X * folded, (OLD_Y * folded + 0.45F * swept + 0.12F * rises) * sign,
                    (OLD_Z * folded + (0.1F * open + Mth.sin(t) * 0.75F * beats + raised) * opens + 0.035F * airs + 0.09F * walks + trembles) * sign);
            turn(wing + "_mid", 0, (MID_Y * folded + 0.5F * rises + 0.55F * swept + 0.06F * walks - 0.1F * shrug) * sign, (MID_Z * folded + Mth.sin(t - 0.8F) * 0.45F * beats + raised * 0.3F * opens + trembles) * sign);
            turn(wing + "_tip", 0, (END_Y * folded + 0.6F * rises + 0.45F * swept + 0.05F * airs * folded) * sign, (END_Z * folded + Mth.sin(t - 1.6F) * 0.55F * beats + raised * 0.25F * opens + trembles * 1.5F) * sign);
            turn(wing + "_ray", 0, 0.45F * folded * sign, 0);
            // Folded, each length lies outside the one before.
            for (var piece : new String[]{"_mid", "_tip"}) if (parts.get(wing + piece) != null) parts.get(wing + piece).y += 3 * folded;
            String[] pieces = {"_sail", "_mid_sail", "_tip_sail"};
            for (int k = 0; k < 3; k++) {
                // The air fills them against the stroke, and they ripple even when nothing moves.
                float ripples = Mth.sin(age * 0.19F - k * 1.1F + i * 0.7F) * (0.035F + 0.05F * opens + 0.08F * swept) * (asleep > 0.5F ? 0.4F : 1);
                turn(wing + pieces[k], (0.12F - 0.08F * k) * folded - Mth.cos(t - 0.5F - k * 0.55F) * 0.34F * beats + ripples - 0.16F * raised * opens - 0.12F * walks, 0, 0);
            }
        }
    }

    /** From folded to open, and beating while it flies. */
    private void wings(float wide, float raised) {
        if (wild) {
            sails(wide, raised);
            return;
        }
        float folded = 1 - wide, calm = flies ? 1 - Mth.clamp(-lean * 1.6F, 0, 0.9F) : 0;
        float beat = Mth.sin(age * 0.36F) * 0.6F * calm * open, after = Mth.sin(age * 0.36F - 1.1F) * 0.5F * calm * open;
        for (int i = 0; i < 2; i++) {
            float sign = i == 0 ? 1 : -1;
            var side = SIDES[i];
            turn("wing_" + side, FOLD_X * folded, FOLD_Y * folded * sign, (FOLD_Z * folded + (0.12F * open + beat + raised) * wide + Mth.sin(age * 0.05F) * 0.015F) * sign);
            turn("wing_" + side + "_tip", 0, TIP_Y * folded * sign, (TIP_Z * folded + after * wide + raised * 0.35F * wide) * sign);
            turn("wing_" + side + "_finger", 0, FINGER_Y * folded * sign, 0);
        }
    }

    /** Up on its hind legs. */
    private void rear(float angle) {
        tilt(-angle);
        reared = Math.min(1, angle * 1.6F);
        if (wild) return;
        for (var side : SIDES) {
            turn("leg_hind_" + side, angle, 0, 0);
            turn("leg_front_" + side, -0.3F * angle, 0, 0);
            turn("leg_front_" + side + "_low", 1.2F * angle, 0, 0);
        }
    }

    /** All of it turns around its hips. */
    private void tilt(float angle) {
        float y = wild ? flies ? -6 : 8 : flies ? 6 : 16, z = wild ? flies ? 3 : 19 : flies ? 2 : 9, cos = Mth.cos(angle), sin = Mth.sin(angle);
        root.xRot += angle;
        root.y += y - (y * cos - z * sin);
        root.z += z - (y * sin + z * cos);
    }
}
