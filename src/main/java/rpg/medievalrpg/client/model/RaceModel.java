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
        }
    }

    public String key() {
        return key;
    }

    /** Shows the choices of {@code look} and the clothes of outfit {@code outfit}, and takes its build. */
    public void setLook(CharacterAppearance look, int outfit) {
        int[] chosen = Looks.groups(key, look);
        for (int category = 0; category < groups.size(); category++) {
            int index = category == Looks.OUTFIT ? outfit : chosen[category];
            var choices = groups.get(category);
            index = Math.floorMod(index, choices.size());
            for (int i = 0; i < choices.size(); i++) {
                for (var part : choices.get(i)) {
                    part.visible = i == index;
                }
            }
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
            // The animation never sets the legs' x, so start every bone from the human position.
            parts[i].x = HUMAN[i][0];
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
