package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import rpg.medievalrpg.player.character.BodyShape;
import rpg.medievalrpg.player.character.CharacterAppearance;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * A race's low-poly model on the humanoid bones. It does not use the vanilla humanoid animation, made for people without
 * elbows or knees: {@link RaceMotion} poses the bones from the race's own pivots. Every
 * choice of the look (hair style, beard, nose, ears, accessory, outfit) is a group of bones; only the chosen ones are
 * drawn, and the build widens or narrows the body, arms and legs.
 */
public class RaceModel<T extends LivingEntity> extends HumanoidModel<T> {
    /** Width of the body for each build, from slimmest to stoutest. */
    private static final float[] BUILDS = {0.86F, 0.93F, 1, 1.08F, 1.16F};
    private final String key;
    private final float[][] pivots;
    private final ModelPart[] parts;
    final ModelPart rightElbow, leftElbow, rightHand, leftHand, rightKnee, leftKnee;
    private final RaceMotion motion;
    private final Actor actor = new Actor();
    /** How much longer than a human arm (12 pixels) this race's arm is, in blocks: held items go to the hand. */
    private final float extraReach;
    /** Half the body's width, in pixels: how far the arms move out when the body widens. */
    private final float halfBody;
    /** The races the body is made of: one, but for the children of two ({@link MixedModels}). The first has the torso. */
    private final Source[] sources;
    /** The one the head is of. */
    private final Source face;
    /** Pieces that would poke through a helmet (hats, hoods, horns, tall hair) or clash with a chestplate. */
    private final List<ModelPart> underHelmet = new ArrayList<>();
    private final List<ModelPart> underChest = new ArrayList<>();
    /** What hangs over the legs and would show through the leggings. */
    private final List<ModelPart> underLeggings = new ArrayList<>();
    private final List<ModelPart> bodices = new ArrayList<>();
    private final List<ModelPart> underVisor = new ArrayList<>();
    /** How much further out than a human face the jaw is (only orcs have such a jaw), and where the tips of the feet are: see {@link RaceArmorModel#toe}. */
    private final float jaw;
    private final float[] toe;
    private final List<ModelPart> underHat = new ArrayList<>();
    private final List<ModelPart> underHood = new ArrayList<>();
    private int hoodOutfit = -1;
    private int hatOutfit = -1;
    /** Size of the head, body, arm and leg boxes, for fitting armour (see {@link RaceModelLayers#BONE_SIZES}). */
    private final float[] boxes;
    private float width = 1;
    private float shoulders = 1;
    private float hips = 1;
    private float armourWidth = 1;
    private boolean gameMotion;
    /** Where the game leaves the bones of a person at rest, in the order of {@link #parts}. */
    static final float[][] PERSON = {{0, 0, 0}, {0, 0, 0}, {-5, 2, 0}, {5, 2, 0}, {-1.9F, 12, 0}, {1.9F, 12, 0}};
    /** What another mod moves the game's own figure with, or null; and whether it moves the one being posed. */
    private static Borrowed borrowed;
    private boolean lending;
    private final Lent lent = new Lent();
    private final Helper helper = new Helper();
    /** The place of every outfit among this model's own. */
    private final int[] wardrobe;
    private final Cut[] cuts;
    private BakedParts baked;

    /** Resolve the tailoring pivots once when baking a model. Everyday NPC clothes have no cut. */
    private record Cut(ModelPart jacket, ModelPart waist, ModelPart hips, ModelPart bodice, ModelPart robe) {
        private static final float[] BUST = {0, .55F, 1, 1.21F, 1.4F};

        static Cut of(ModelPart body, int outfit) {
            String prefix = "o" + outfit + "_";
            return new Cut(body.getChild(prefix + "jacket"), body.getChild(prefix + "waist"),
                    body.getChild(prefix + "hips"), body.hasChild(prefix + "bodice") ? body.getChild(prefix + "bodice") : null,
                    body.hasChild(prefix + "robe") ? body.getChild(prefix + "robe") : null);
        }

        void apply(float shoulderWidth, float waistWidth, float hipWidth, int bust) {
            jacket.xScale = shoulderWidth;
            waist.xScale = waistWidth;
            waist.zScale = 1 + (waistWidth - 1) * .5F;
            hips.xScale = hipWidth;
            if (robe != null) robe.xScale = hipWidth;
            if (bodice != null) {
                bodice.visible = bust > 0;
                bodice.xScale = shoulderWidth;
                bodice.xRot = bodice.getInitialPose().xRot * BUST[bust];
            }
        }
    }

    /** What a model takes from one race: some of its parts, and the pieces each choice of a look shows on them. */
    private static final class Source {
        final String key;
        /** For each category, for each choice, its bones. */
        final List<List<List<ModelPart>>> groups = new ArrayList<>();
        /** Previous selections, so changing a look only touches the old and new groups. */
        final int[] active = new int[RaceModelLayers.CATEGORIES.length];

        Source(String key) {
            this.key = key;
            for (int count : RaceModelLayers.GROUPS.get(key)) {
                var choices = new ArrayList<List<ModelPart>>();
                for (int i = 0; i < count; i++) choices.add(new ArrayList<>());
                groups.add(choices);
            }
        }

        void show(int[] chosen) {
            for (int category = 0; category < groups.size(); category++) {
                var choices = groups.get(category);
                int index = chosen[category];
                if (active[category] != index) {
                    for (var part : choices.get(active[category])) part.visible = false;
                    active[category] = index;
                }
                // wearing() can hide pieces even when the next entity uses the same look.
                for (var part : choices.get(index)) part.visible = true;
            }
        }
    }

    /**
     * What a body is made of. {@code keys} are its sources, the torso's first, and {@code owners} says which one the head,
     * the body, the arms and the legs are of.
     */
    record Cast(List<String> keys, int[] owners, float[][] pivots, float[] boxes, int armLength) {
        static Cast of(String key) {
            return new Cast(List.of(key), new int[4], RaceModelLayers.PIVOTS.get(key), RaceModelLayers.BONE_SIZES.get(key), RaceModelLayers.ARM_LENGTHS.get(key));
        }

        /** Of the four parts, the one a bone belongs to. */
        static int part(String path) {
            return path.startsWith("head") ? 0 : path.startsWith("body") ? 1 : path.contains("_arm") ? 2 : 3;
        }
    }

    public RaceModel(ModelPart root, String key) {
        this(root, Cast.of(key));
    }

    RaceModel(ModelPart root, Cast cast) {
        super(root);
        this.key = cast.keys().getFirst();
        this.pivots = cast.pivots();
        this.parts = new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg};
        this.rightElbow = rightArm.getChild("right_elbow");
        this.leftElbow = leftArm.getChild("left_elbow");
        this.rightHand = rightElbow.getChild("right_hand");
        this.leftHand = leftElbow.getChild("left_hand");
        this.rightKnee = rightLeg.getChild("right_knee");
        this.leftKnee = leftLeg.getChild("left_knee");
        this.extraReach = (cast.armLength() - 12) / 16F;
        this.halfBody = Math.abs(pivots[3][0]) - 1;
        this.sources = cast.keys().stream().map(Source::new).toArray(Source[]::new);
        this.face = sources[cast.owners()[0]];
        for (int source = 0; source < sources.length; source++) for (String path : RaceModelLayers.OPTIONAL_PARTS.get(sources[source].key)) {
            if (cast.owners()[Cast.part(path)] != source) continue;
            ModelPart part = root;
            for (String name : path.split("/")) {
                part = part.getChild(name);
            }
            String name = path.substring(path.lastIndexOf('/') + 1);
            int category = Looks.LETTERS.indexOf(name.charAt(0));
            int choice = Integer.parseInt(name.substring(1, name.indexOf('_')));
            sources[source].groups.get(category).get(choice).add(part);
            part.visible = choice == 0;
            char letter = name.charAt(0);
            if (path.startsWith("head/")) {
                if (letter == 'o' && name.endsWith("_hood")) hoodOutfit = choice;
                if (letter == 'o' && name.endsWith("_hat")) hatOutfit = choice;
                if ((letter == 's' && name.matches(".*(mohawk|topknot|bun|ponytail|crest|horn).*"))
                        || (letter == 'a' && name.matches(".*(headband|feather|circlet|horn).*"))) {
                    underHat.add(part);
                }
            }
            if (letter == 'k' && path.startsWith("head/")) {
                // A crest or the top of a mane goes under anything on the head; the rest of the mane, under a hood.
                if (name.matches(".*(crest|mane_top|mane_crown)")) {
                    underHat.add(part);
                    underHelmet.add(part);
                }
                if (name.contains("mane") && !name.endsWith("chin")) underHood.add(part);
                underVisor.add(part);
            }
            if (path.startsWith("head/") && (letter == 'o' || (letter == 'a' && name.matches(".*(headband|feather|circlet|horn).*"))
                    || (letter == 's' && name.matches(".*(mohawk|topknot|bun|bangs|curl|ponytail|crest|horn|wart).*")))) {
                underHelmet.add(part);
            }
            if (letter == 'o' && name.matches(
                    ".*(pauldron|spike|collar|cowl|mantle|shoulder|guard|brooch|pouch|bodice).*")) {
                underChest.add(part);
            }
            if (letter == 'n' || letter == 'b' && name.matches(".*(whisker|chop).*")) underVisor.add(part);
            if (letter == 'o' && name.endsWith("bodice")) bodices.add(part);
            if (letter == 'o' && name.matches(".*(tabard|tasset|skirt|apron).*")) underLeggings.add(part);
        }
        this.boxes = cast.boxes();
        this.jaw = face.key.startsWith("orc") ? .75F : 0;
        this.toe = RaceArmorModel.toe(rightKnee, boxes[10], boxes[11]).orElse(null);
        this.motion = new RaceMotion(this, boxes);
        // The children of two races wear everyday clothes, which have no cut.
        this.cuts = new Cut[sources.length > 1 ? 1 : sources[0].groups.get(Looks.OUTFIT).size()];
        this.wardrobe = Looks.wardrobe(key);
        for (int i = 1; i < cuts.length; i++) cuts[i] = Cut.of(body, i);
        this.baked = new BakedParts(java.util.List.of(head, body, rightArm, leftArm, rightLeg, leftLeg, hat), (BakedParts.Solid) null);
    }

    /** From now on the characters of players also move as {@code other} says. */
    public static void borrow(Borrowed other) {
        borrowed = other;
    }

    /** From now on, drawn in the world without the sides nobody can see. For models that wear their race's skins. */
    public RaceModel<T> forWorld() {
        return withSolid(RaceTextures.solid(key));
    }

    float[] boxes() {
        return boxes;
    }

    /** With the skin of each part somewhere in a common one: {@code sheets} has where, for the head, the body, the arms and the legs. */
    RaceModel<T> withSheets(BakedParts.Sheet[] sheets) {
        baked = new BakedParts(List.of(head, body, rightArm, leftArm, rightLeg, leftLeg, hat),
                List.of(sheets[0], sheets[1], sheets[2], sheets[2], sheets[3], sheets[3], sheets[0]));
        return this;
    }

    RaceModel<T> withSolid(BakedParts.Solid solid) {
        baked = new BakedParts(java.util.List.of(head, body, rightArm, leftArm, rightLeg, leftLeg, hat), solid);
        return this;
    }

    /** Whether the models drawn next are seen from the origin of their poses: see {@link BakedParts}. */
    public static void fromCamera(boolean value) {
        BakedParts.fromCamera(value);
    }

    /** The same picture as the vanilla method, in the same order, with less work: see {@link BakedParts}. */
    @Override
    public void renderToBuffer(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, int light, int overlay, int colour) {
        if (young) super.renderToBuffer(pose, buffer, light, overlay, colour);
        else baked.render(pose, buffer, light, overlay, colour);
    }

    /** Hides what would poke through the armour shown: call after {@link #setLook}. */
    public void wearing(boolean helmet, boolean chestplate, boolean leggings) {
        if (helmet) underHelmet.forEach(part -> part.visible = false);
        if (chestplate) underChest.forEach(part -> part.visible = false);
        if (leggings) underLeggings.forEach(part -> part.visible = false);
    }

    /** As {@link #wearing}, for an armour look over the clothes of the class: with {@code keeps}, the hood, cape or tools stay, and
     * under one {@code closed} the nose does not show. */
    public void wearingLook(net.minecraft.world.entity.EquipmentSlot slot, boolean keeps, boolean closed) {
        if (closed) underVisor.forEach(part -> part.visible = false);
        var hidden = switch (slot) {
            case HEAD -> keeps ? List.<ModelPart>of() : underHelmet;
            case CHEST -> keeps ? bodices : underChest;
            case LEGS -> underLeggings;
            default -> List.<ModelPart>of();
        };
        hidden.forEach(part -> part.visible = false);
    }

    /** Whether to move with the animations of the game instead of those of the race. */
    public void moveLikeGame(boolean value) {
        gameMotion = value;
    }

    Lent lent() {
        return lent;
    }

    RaceMotion motion() {
        return motion;
    }

    float jaw() {
        return jaw;
    }

    float[] toe() {
        return toe;
    }

    /** How much wider than its race the body is, for what is worn over it. */
    float armourWidth() {
        return armourWidth;
    }

    /** Copies the pose to an armour model and stretches its pieces to this race's head, body, arms and legs. */
    @Override
    public void copyPropertiesTo(HumanoidModel<T> other) {
        super.copyPropertiesTo(other);
        fit(other);
    }

    /**
     * Fits a human-sized model (vanilla armour, or a mod's armour drawn the same way) to this race: each piece is
     * scaled from the human box (head 8, body 8×12×4, arms and legs 4×12×4) to the race's, and the arms are moved so
     * their boxes line up with the race's arms, which hang a pixel out from the shoulder like the vanilla ones.
     */
    public void fit(HumanoidModel<?> other) {
        scale(other.head, boxes[0] / 8, boxes[1] / 8, boxes[2] / 8);
        other.hat.copyFrom(other.head);
        scale(other.body, boxes[3] / 8 * armourWidth, boxes[4] / 12, boxes[5] / 4);
        if (other instanceof RaceArmorModel<?> articulated) {
            // Its limb lengths and offsets are already baked for this race.
            articulated.copyBends(rightElbow, leftElbow, rightKnee, leftKnee);
            return;
        }
        float aw = boxes[6], ah = boxes[7], ad = boxes[8];
        for (var arm : new ModelPart[]{other.rightArm, other.leftArm}) {
            scale(arm, aw / 4, ah / 12, ad / 4);
            arm.y += -2 + ah / 6;
        }
        other.rightArm.x += 1 - aw / 4;
        other.leftArm.x -= 1 - aw / 4;
        for (var leg : new ModelPart[]{other.rightLeg, other.leftLeg}) {
            scale(leg, boxes[9] / 4, boxes[10] / 12, boxes[11] / 4);
        }
    }

    private static void scale(ModelPart part, float x, float y, float z) {
        part.xScale *= x;
        part.yScale *= y;
        part.zScale *= z;
    }

    /** How much larger than that of a person its head is. */
    public float headSize() {
        return Math.max(boxes[0], boxes[2]) / 8;
    }

    /** How high its head reaches over the neck, in blocks. */
    public float headTop() {
        return boxes[1] / 16;
    }

    public String key() {
        return key;
    }

    /**
     * Shows the choices of {@code look} and the clothes of outfit {@code outfit} of {@link RaceModelLayers#OUTFITS} (the
     * everyday ones if this race has none for it), and takes its build.
     */
    public void setLook(CharacterAppearance look, int outfit) {
        if (sources.length > 1) throw new IllegalStateException("A body of several races has a look for each");
        int[] chosen = Looks.groups(key, look);
        chosen[Looks.OUTFIT] = wardrobe[outfit];
        // Keep the pivots, joints and hands active. Outfit groups own the lower sleeves, shins and feet.
        boolean dressed = chosen[Looks.OUTFIT] != 0;
        body.skipDraw = dressed;
        rightArm.skipDraw = leftArm.skipDraw = dressed;
        rightLeg.skipDraw = leftLeg.skipDraw = dressed;
        sources[0].show(chosen);
        // Hide only the obstructed parts. Switching outfits restores the same hairstyle.
        if (chosen[Looks.OUTFIT] == hoodOutfit || chosen[Looks.OUTFIT] == hatOutfit) {
            underHat.forEach(part -> part.visible = false);
            if (chosen[Looks.OUTFIT] == hoodOutfit) {
                underHood.forEach(part -> part.visible = false);
                for (var part : sources[0].groups.get(CharacterAppearance.STYLE).get(chosen[CharacterAppearance.STYLE])) {
                    part.visible = false;
                }
            }
        }
        width = BUILDS[Math.max(0, Math.min(BUILDS.length - 1, look.build()))];
        BodyShape shape = dressed ? look.shape().clamped() : BodyShape.DEFAULT;
        shoulders = 1 + (shape.shoulders() - BodyShape.CENTRE) * .055F;
        hips = 1 + (shape.hips() - BodyShape.CENTRE) * .06F;
        float waist = 1 + (shape.waist() - BodyShape.CENTRE) * .08F;
        armourWidth = Math.max(shoulders, Math.max(waist, hips));
        motion.fit(dressed ? outfit : 0, width, shoulders, hips, Looks.height(look));
        if (dressed) cuts[chosen[Looks.OUTFIT]].apply(shoulders, waist, hips, shape.bust());
    }

    /** As {@link #setLook}, for a body of several races: a look for each of its sources, all in everyday clothes. */
    void setLooks(List<CharacterAppearance> looks) {
        for (int i = 0; i < sources.length; i++) sources[i].show(Looks.groups(sources[i].key, looks.get(i)));
        var look = looks.getFirst();
        width = BUILDS[Math.max(0, Math.min(BUILDS.length - 1, look.build()))];
        shoulders = hips = armourWidth = 1;
        motion.fit(0, width, 1, 1, Looks.height(look));
    }

    /** The ears that move by themselves. */
    List<ModelPart> ears() {
        var groups = face.groups;
        var active = face.active;
        if (rpg.medievalrpg.player.character.Breed.of(active[Looks.BREED]).bare()) return List.of(); // Those are its eyes.
        return groups.get(CharacterAppearance.EARS).get(active[CharacterAppearance.EARS]);
    }

    /** Shows only the head and what hangs from it, for the small heads of the character screen. */
    public void headOnly(boolean value) {
        body.visible = !value;
        rightArm.visible = !value;
        leftArm.visible = !value;
        rightLeg.visible = !value;
        leftLeg.visible = !value;
    }

    /** Stands the model still at its own pivots, for drawing it outside the world (the character screen). */
    public void standStill() {
        young = false;
        crouching = false;
        riding = false;
        attackTime = 0;
        motion.resetDetails();
        lent.items = false;
        for (int i = 0; i < parts.length; i++) {
            parts[i].resetPose();
            parts[i].setPos(pivots[i][0], pivots[i][1], pivots[i][2]);
            parts[i].setRotation(0, 0, 0);
        }
        rightArm.zRot = 0.06F;
        leftArm.zRot = -0.06F;
        for (boolean right : new boolean[]{true, false}) {
            (right ? rightElbow : leftElbow).setRotation(-.1F, 0, 0);
            (right ? rightArm : leftArm).xRot = .042F;
            (right ? rightKnee : leftKnee).xRot = 0;
        }
        applyBuild();
        hat.copyFrom(head);
    }

    /** Widens or narrows the body, arms and legs, moving the arms and legs out with the body's sides. */
    private void applyBuild() {
        float w = width;
        float limb = (1 + (w - 1) * 0.8F) * (1 + (shoulders - 1) * .65F);
        body.xScale = w;
        body.zScale = 1 + (w - 1) * 0.7F;
        for (var arm : new ModelPart[]{rightArm, leftArm}) {
            arm.xScale = limb;
            arm.zScale = limb;
        }
        rightArm.x -= (w * shoulders - 1) * halfBody;
        leftArm.x += (w * shoulders - 1) * halfBody;
        float leg = (1 + (w - 1) * 0.7F) * hips;
        for (var part : new ModelPart[]{rightLeg, leftLeg}) {
            part.xScale = leg;
            part.zScale = leg;
            part.x *= w * hips;
        }
    }

    /** The widths, heights and depths of its head, its body and its arms, in that order. */
    public float[] sizes() {
        return boxes;
    }

    /** How much wider than its race the clothes are. */
    public float width() {
        return armourWidth;
    }

    /** Leaves uncovered the hair the hood of the class hides and takes away what does not fit under a hat, that hood included: call after {@link #setLook}. */
    public void wearingHat() {
        if (sources[0].active[Looks.OUTFIT] == hoodOutfit) {
            underHood.forEach(part -> part.visible = visibleNow(part));
            for (var part : sources[0].groups.get(CharacterAppearance.STYLE).get(sources[0].active[CharacterAppearance.STYLE])) part.visible = true;
        }
        underHelmet.forEach(part -> part.visible = false);
        underHat.forEach(part -> part.visible = false);
    }

    private boolean visibleNow(ModelPart part) {
        for (int category = 0; category < sources[0].groups.size(); category++) {
            if (sources[0].groups.get(category).get(sources[0].active[category]).contains(part)) return true;
        }
        return false;
    }

    @Override
    public void translateToHand(HumanoidArm side, PoseStack pose) {
        translateToForearm(side, pose);
        float grip = side == HumanoidArm.RIGHT ? motion.rightGrip : motion.leftGrip;
        if (grip != 0) {
            pose.rotateAround(com.mojang.math.Axis.XP.rotation(grip), 0, .56F, 0);
        }
    }

    /** What a borrowed movement does with what is held, once the game has put it in the hand. */
    public void turnHeld(HumanoidArm side, PoseStack pose) {
        if (!lent.items) return;
        int which = side == HumanoidArm.RIGHT ? 0 : 1;
        var at = lent.itemAt[which];
        pose.translate(at.x / 16, at.y / 16, at.z / 16);
        pose.mulPose(lent.itemTurn[which]);
    }

    /** To where the hand of a person would be if their forearm were that of this race. */
    public void translateToForearm(HumanoidArm side, PoseStack pose) {
        super.translateToHand(side, pose);
        var elbow = side == HumanoidArm.RIGHT ? rightElbow : leftElbow;
        elbow.translateAndRotate(pose);
        // ItemInHandLayer already supplies a standard 12-pixel arm. Rotate that grip
        // about the elbow, then account for the race's arm length and palm centre.
        float offset = (boxes[6] - 4) * (side == HumanoidArm.RIGHT ? -.5F : .5F);
        pose.translate(offset / 16, extraReach - elbow.y / 16, -elbow.z / 16);
    }

    /** Bends an arm so that its fist is at {@code to}, out of the body's pose and at its natural thickness: see {@link FirstPersonArms}. */
    void bendArm(boolean right, Reach reach, Vector3f from, Vector3f to, Vector3f pole, float turn, float fold) {
        var arm = arm(right);
        var elbow = right ? rightElbow : leftElbow;
        reach.solve(from, to, pole, new Vector3f(elbow.x, elbow.y, elbow.z), palm(right), true, fold);
        arm.xScale = arm.yScale = arm.zScale = 1;
        lay(right, reach);
        // The forearm turns about itself.
        var angles = Reach.angles(new Quaternionf().rotationX(reach.bend).rotateY(turn), new Vector3f());
        elbow.setRotation(angles.x, angles.y, angles.z);
        (right ? rightHand : leftHand).setRotation(0, 0, 0);
    }

    /** Puts the bones of an arm as {@code reach} found. */
    void lay(boolean right, Reach reach) {
        var arm = arm(right);
        var angles = Reach.angles(reach.turn, new Vector3f());
        arm.setPos(reach.shoulder.x, reach.shoulder.y, reach.shoulder.z);
        arm.setRotation(angles.x, angles.y, angles.z);
        (right ? rightElbow : leftElbow).setRotation(reach.bend, 0, 0);
    }

    /** The same with a leg and its foot, whose knee folds the other way. */
    void bendLeg(boolean right, Reach reach, Vector3f from, Vector3f to, Vector3f pole) {
        var leg = right ? rightLeg : leftLeg;
        var knee = right ? rightKnee : leftKnee;
        reach.solve(from, to, pole, new Vector3f(knee.x, knee.y, knee.z), new Vector3f(0, boxes[10] - 1, 0), true, .1F);
        var angles = Reach.angles(new Quaternionf(reach.turn).rotateY(net.minecraft.util.Mth.PI), new Vector3f());
        leg.xScale = leg.yScale = leg.zScale = 1;
        leg.setPos(reach.shoulder.x, reach.shoulder.y, reach.shoulder.z);
        leg.setRotation(angles.x, angles.y, angles.z);
        knee.setRotation(-reach.bend, 0, 0);
    }

    public ModelPart leg(boolean right) {
        return right ? rightLeg : leftLeg;
    }

    public ModelPart arm(boolean right) {
        return right ? rightArm : leftArm;
    }

    /** The middle of the closed hand, from the shoulder of an arm at rest. */
    Vector3f palm(boolean right) {
        return new Vector3f((boxes[6] - 2) * (right ? -.5F : .5F), boxes[7] - 2, 0);
    }

    @Override
    public void prepareMobModel(T entity, float swing, float intensity, float partialTick) {
        crouching = entity.isCrouching();
        super.prepareMobModel(entity, swing, intensity, partialTick);
    }

    @Override
    public void setupAnim(T entity, float swing, float intensity, float age, float yaw, float pitch) {
        young = false; // The synchronized scale attribute already accounts for the life stage.
        if (gameMotion) {
            moveAsPerson(entity, swing, intensity, age, yaw, pitch);
            return;
        }
        attackTime = 0;
        Actors.read(actor, entity, swing, intensity, age, yaw, pitch, swimAmount, riding);
        lending = borrowed != null && borrowed.ready(entity, age - entity.tickCount);
        pose(actor, Actors.state(entity));
        lending = false;
        // Items of other mods may bring a pose of their own for the arm that holds them.
        for (var hand : InteractionHand.values()) {
            var stack = entity.getItemInHand(hand);
            if (stack.isEmpty()) continue;
            var custom = IClientItemExtensions.of(stack).getArmPose(entity, hand, stack);
            if (custom == null) continue;
            var arm = hand == InteractionHand.MAIN_HAND ? entity.getMainArm() : entity.getMainArm().getOpposite();
            custom.applyTransform(this, entity, arm);
        }
    }

    /** The animation of the game, on the bones of this race: what it moves them from their rest, for the size of this body. */
    private void moveAsPerson(T entity, float swing, float intensity, float age, float yaw, float pitch) {
        motion.resetDetails();
        for (int i = 0; i < parts.length; i++) parts[i].setPos(PERSON[i][0], PERSON[i][1], PERSON[i][2]);
        body.zRot = head.zRot = 0;
        super.setupAnim(entity, swing, intensity, age, yaw, pitch);
        float size = boxes[4] / 12;
        for (int i = 0; i < parts.length; i++) {
            var part = parts[i];
            part.setPos(pivots[i][0] + (part.x - PERSON[i][0]) * size, pivots[i][1] + (part.y - PERSON[i][1]) * size, pivots[i][2] + (part.z - PERSON[i][2]) * size);
        }
        for (var joint : new ModelPart[]{rightElbow, leftElbow, rightKnee, leftKnee}) joint.setRotation(0, 0, 0);
        applyBuild();
        lent.items = false;
        if (borrowed != null && borrowed.ready(entity, age - entity.tickCount)) {
            for (int i = 0; i < parts.length; i++) lent.rest[i].set(pivots[i][0], pivots[i][1], pivots[i][2]);
            lent.apply(this, parts, borrowed, 1, riding ? 0 : 1, boxes[4], boxes[10], motion);
        }
        hat.copyFrom(head);
    }

    /** Poses the bones for what {@code who} is doing. */
    void pose(Actor who, MotionState state) {
        for (int i = 0; i < parts.length; i++) parts[i].setPos(pivots[i][0], pivots[i][1], pivots[i][2]);
        applyBuild();
        for (int i = 0; i < parts.length; i++) lent.rest[i].set(parts[i].x, parts[i].y, parts[i].z);
        motion.animate(who, state);
        lent.items = false;
        if (lending) lent.apply(this, parts, borrowed, state.lending(), state.firm(who), boxes[4], boxes[10], motion);
        helper.help(this, who, state);
        hat.copyFrom(head);
    }

    /** Height of the lowest foot, in model pixels: the ground is at 24. */
    float lowestSole() {
        return motion.lowestSole();
    }

    /** A gesture at its height, for {@code MotionPreview}. */
    void previewGesture(Gesture gesture, Actor who, MotionState state) {
        motion.shown = gesture;
        pose(who, state);
        motion.shown = null;
    }
}
