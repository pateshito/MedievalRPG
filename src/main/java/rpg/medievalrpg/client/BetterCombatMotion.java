package rpg.medievalrpg.client;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;
import rpg.medievalrpg.client.model.Borrowed;
import rpg.medievalrpg.client.model.RaceModel;

/** The attacks and the guards Better Combat has for the game's own figure, read through the library that plays them, for the races to make them too. */
final class BetterCombatMotion implements Borrowed {
    private AnimationApplier playing;

    /** Only with Better Combat installed. */
    static void register() {
        RaceModel.borrow(new BetterCombatMotion());
        // Above all the others: see Inside.
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) -> stack.addAnimLayer(1_000_000, new Inside(player)));
    }

    @Override
    public boolean ready(LivingEntity who, float partialTick) {
        playing = who instanceof AbstractClientPlayer && who instanceof IAnimatedPlayer animated ? animated.playerAnimator_getAnimation() : null;
        if (playing == null || !playing.isActive()) return false;
        playing.setTickDelta(partialTick);
        return true;
    }

    @Override
    public void move(String bone, Vector3f place) {
        ask(bone, TransformType.POSITION, place);
    }

    @Override
    public void turn(String bone, Vector3f angles) {
        ask(bone, TransformType.ROTATION, angles);
    }

    private void ask(String bone, TransformType type, Vector3f value) {
        var now = playing.get3DTransform(bone, type, new Vec3f(value.x, value.y, value.z));
        value.set(now.getX(), now.getY(), now.getZ());
    }

    /**
     * Moves nothing. Better Combat shows from inside the movement made to be seen from outside, and the weapon is out of the picture half of
     * the time: who moves as their race has blows of their own there ({@link rpg.medievalrpg.client.model.FirstPersonCut}).
     */
    private record Inside(AbstractClientPlayer player) implements IAnimation {
        @Override
        public boolean isActive() {
            return player == Minecraft.getInstance().player && NpcClient.motionKey(player) != null;
        }

        @Override
        public Vec3f get3DTransform(String bone, TransformType type, float tickDelta, Vec3f value) {
            return value;
        }

        @Override
        public void setupAnim(float tickDelta) {}

        @Override
        public FirstPersonMode getFirstPersonMode(float tickDelta) {
            return FirstPersonMode.VANILLA;
        }
    }

    /** Whether {@code player} is being drawn for whoever looks through their eyes. */
    static boolean throughOwnEyes(AbstractClientPlayer player) {
        return FirstPersonMode.isFirstPersonPass() && player == Minecraft.getInstance().getCameraEntity();
    }
}
