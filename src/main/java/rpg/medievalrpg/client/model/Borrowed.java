package rpg.medievalrpg.client.model;

import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

/**
 * The movements another mod has for the game's own figure, asked for bone by bone. The bones go by the names of
 * {@link #BONES}, {@link #WHOLE} and the {@link #HELD} things, with the angles and the places of that figure.
 */
public interface Borrowed {
    /** In the order of the parts of {@link RaceModel}. */
    String[] BONES = {"head", "torso", "rightArm", "leftArm", "rightLeg", "leftLeg"}, HELD = {"rightItem", "leftItem"};
    /** The figure altogether, turned about its belt. */
    String WHOLE = "body";

    /** Gets ready to be asked about {@code who}; false if nothing moves them now. */
    boolean ready(LivingEntity who, float partialTick);

    /** Moves {@code place} from where the bone would be to where it is, in model pixels. */
    void move(String bone, Vector3f place);

    /** The same with its angles, in radians. */
    void turn(String bone, Vector3f angles);
}
