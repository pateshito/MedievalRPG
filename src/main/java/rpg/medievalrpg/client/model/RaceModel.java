package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

/**
 * A race's low-poly model on the humanoid bones. The vanilla humanoid animation moves the bones to human positions;
 * this puts them back at the race's own pivots, keeping the animation's offsets (crouching, swinging the arms).
 */
public class RaceModel<T extends LivingEntity> extends HumanoidModel<T> {
    /** Where the vanilla animation puts each bone when standing: head, body, right arm, left arm, right leg, left leg. */
    private static final float[][] HUMAN = {{0, 0, 0}, {0, 0, 0}, {-5, 2, 0}, {5, 2, 0}, {-1.9F, 12, 0}, {1.9F, 12, 0}};
    private final float[][] pivots;
    private final ModelPart[] parts;
    /** How much longer than a human arm (12 pixels) this race's arm is, in blocks: held items go to the hand. */
    private final float extraReach;

    public RaceModel(ModelPart root, String key) {
        super(root);
        this.pivots = RaceModelLayers.PIVOTS.get(key);
        this.parts = new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg};
        this.extraReach = (RaceModelLayers.ARM_LENGTHS.get(key) - 12) / 16F;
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
        hat.copyFrom(head);
    }
}
