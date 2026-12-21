package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.ArrayList;
import java.util.List;

/**
 * A race's low-poly model on the humanoid bones. The vanilla humanoid animation moves the bones to human positions;
 * this puts them back at the race's own pivots, keeping the animation's offsets (crouching, swinging the arms). Every
 * choice of the look (hair style, beard, nose, ears, accessory, outfit) is a group of bones; only the chosen ones are
 * drawn, and the build widens or narrows the body, arms and legs.
 */
public class RaceModel<T extends LivingEntity> extends HumanoidModel<T> {
    /** Where the vanilla animation puts each bone when standing: head, body, right arm, left arm, right leg, left leg. */
    private static final float[][] HUMAN = {{0, 0, 0}, {0, 0, 0}, {-5, 2, 0}, {5, 2, 0}, {-1.9F, 12, 0}, {1.9F, 12, 0}};
    /** Width of the body for each build, from slimmest to stoutest. */
    private static final float[] BUILDS = {0.86F, 0.93F, 1, 1.08F, 1.16F};
    private final String key;
    private final float[][] pivots;
    private final ModelPart[] parts;
    /** How much longer than a human arm (12 pixels) this race's arm is, in blocks: held items go to the hand. */
    private final float extraReach;
    /** Half the body's width, in pixels: how far the arms move out when the body widens. */
    private final float halfBody;
    /** For each category, for each choice, its bones. */
    private final List<List<List<ModelPart>>> groups = new ArrayList<>();
    /** Previous selections, so changing a look only touches the old and new groups. */
    private final int[] active = new int[RaceModelLayers.CATEGORIES.length];
    /** Pieces that would poke through a helmet (hats, hoods, horns, tall hair) or clash with a chestplate. */
    private final List<ModelPart> underHelmet = new ArrayList<>();
    private final List<ModelPart> underChest = new ArrayList<>();
    /** Size of the head, body, arm and leg boxes, for fitting armour (see {@link RaceModelLayers#BONE_SIZES}). */
    private final float[] boxes;
    private float width = 1;

    public RaceModel(ModelPart root, String key) {
        super(root);
        this.key = key;
        this.pivots = RaceModelLayers.PIVOTS.get(key);
        this.parts = new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg};
        this.extraReach = (RaceModelLayers.ARM_LENGTHS.get(key) - 12) / 16F;
        this.halfBody = Math.abs(pivots[3][0]) - 1;
        for (int count : RaceModelLayers.GROUPS.get(key)) {
            var choices = new ArrayList<List<ModelPart>>();
            for (int i = 0; i < count; i++) choices.add(new ArrayList<>());
            groups.add(choices);
        }
        for (String path : RaceModelLayers.OPTIONAL_PARTS.get(key)) {
            ModelPart part = root;
            for (String name : path.split("/")) {
                part = part.getChild(name);
            }
            String name = path.substring(path.lastIndexOf('/') + 1);
            int category = Looks.LETTERS.indexOf(name.charAt(0));
            int choice = Integer.parseInt(name.substring(1, name.indexOf('_')));
            groups.get(category).get(choice).add(part);
            part.visible = choice == 0;
            char letter = name.charAt(0);
            if (path.startsWith("head/") && (letter == 'o' || (letter == 'a' && name.matches(".*(headband|feather|circlet|horn).*"))
                    || (letter == 's' && name.matches(".*(mohawk|topknot|bun|bangs|curl|ponytail).*")))) {
                underHelmet.add(part);
            }
            if (letter == 'o' && name.matches(
                    ".*(pauldron|spike|collar|cowl|mantle|shoulder|guard|brooch).*")) {
                underChest.add(part);
            }
        }
        this.boxes = RaceModelLayers.BONE_SIZES.get(key);
    }

    /** Hides what would poke through the armour shown: call after {@link #setLook}. */
    public void wearing(boolean helmet, boolean chestplate) {
        if (helmet) underHelmet.forEach(part -> part.visible = false);
        if (chestplate) underChest.forEach(part -> part.visible = false);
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
        scale(other.body, boxes[3] / 8, boxes[4] / 12, boxes[5] / 4);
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

    public String key() {
        return key;
    }

    /** Shows the choices of {@code look} and the clothes of outfit {@code outfit}, and takes its build. */
    public void setLook(CharacterAppearance look, int outfit) {
        int[] chosen = Looks.groups(key, look);
        chosen[Looks.OUTFIT] = Math.floorMod(outfit, groups.get(Looks.OUTFIT).size());
        // Class boxes already include the hands and feet. Keep the pivots and all children active,
        // but omit the five underlying parts and the two everyday toe boxes.
        boolean dressed = chosen[Looks.OUTFIT] != 0;
        body.skipDraw = dressed;
        rightArm.skipDraw = leftArm.skipDraw = dressed;
        rightLeg.skipDraw = leftLeg.skipDraw = dressed;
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
        width = BUILDS[Math.max(0, Math.min(BUILDS.length - 1, look.build()))];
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
        for (int i = 0; i < parts.length; i++) {
            parts[i].resetPose();
            parts[i].setPos(pivots[i][0], pivots[i][1], pivots[i][2]);
            parts[i].setRotation(0, 0, 0);
        }
        rightArm.zRot = 0.06F;
        leftArm.zRot = -0.06F;
        applyBuild();
        hat.copyFrom(head);
    }

    /** Widens or narrows the body, arms and legs, moving the arms and legs out with the body's sides. */
    private void applyBuild() {
        float w = width;
        float limb = 1 + (w - 1) * 0.8F;
        body.xScale = w;
        body.zScale = 1 + (w - 1) * 0.7F;
        for (var arm : new ModelPart[]{rightArm, leftArm}) {
            arm.xScale = limb;
            arm.zScale = limb;
        }
        rightArm.x -= (w - 1) * halfBody;
        leftArm.x += (w - 1) * halfBody;
        float leg = 1 + (w - 1) * 0.7F;
        for (var part : new ModelPart[]{rightLeg, leftLeg}) {
            part.xScale = leg;
            part.zScale = leg;
            part.x *= w;
        }
    }

    @Override
    public void translateToHand(HumanoidArm side, PoseStack pose) {
        super.translateToHand(side, pose);
        pose.translate(0, extraReach, 0);
    }

    @Override
    public void prepareMobModel(T entity, float swing, float intensity, float partialTick) {
        crouching = entity.isCrouching();
        super.prepareMobModel(entity, swing, intensity, partialTick);
    }

    @Override
    public void setupAnim(T entity, float swing, float intensity, float age, float yaw, float pitch) {
        young = false; // The synchronized scale attribute already accounts for the life stage.
        for (int i = 0; i < parts.length; i++) {
            // The animation never sets the legs' x nor the head's z, so start every bone from the human position;
            // otherwise the race's offset is added again every frame and the bone drifts away.
            parts[i].x = HUMAN[i][0];
            parts[i].y = HUMAN[i][1];
            parts[i].z = HUMAN[i][2];
        }
        super.setupAnim(entity, swing, intensity, age, yaw, pitch);
        for (int i = 0; i < parts.length; i++) {
            var part = parts[i];
            part.x += pivots[i][0] - HUMAN[i][0];
            part.y += pivots[i][1] - HUMAN[i][1];
            part.z += pivots[i][2] - HUMAN[i][2];
        }
        applyBuild();
        hat.copyFrom(head);
    }
}
