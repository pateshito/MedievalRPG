package rpg.medievalrpg.special;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** The rats that come when a ratman calls: small, many and quick, and gone in a moment. */
public final class Rats {
    static final int LIFE = 200;

    private Rats() {}

    /** {@code strength}: how much harder than those of a beginner they are. */
    public static boolean swarm(ServerPlayer ratman, int count, double strength) {
        var form = new CompoundTag();
        // The size of its body; it is drawn as a rat.
        form.putString("id", "minecraft:silverfish");
        var ahead = Vec3.directionFromRotation(0, ratman.getYRot());
        for (int i = 0; i < count; i++) {
            var rat = new Minion(Specials.MINION.get(), ratman.level());
            rat.become(ratman, Minion.Kind.RAT, form.copy(), 7 * strength, 2.5 * strength, 0.42, 1.05F, LIFE + ratman.getRandom().nextInt(30));
            rat.setPos(ratman.position());
            rat.come(ratman);
            rat.setYRot(ratman.getYRot());
            rat.setDeltaMovement(ahead.scale(0.4).add(0, 0.25, 0));
            ratman.level().addFreshEntity(rat);
            ratman.serverLevel().sendParticles(ParticleTypes.POOF, rat.getX(), rat.getY(0.5), rat.getZ(), 4, 0.2, 0.1, 0.2, 0.02);
        }
        ratman.level().playSound(null, ratman.blockPosition(), SoundEvents.SILVERFISH_AMBIENT, ratman.getSoundSource(), 2, 0.6F);
        ratman.level().playSound(null, ratman.blockPosition(), SoundEvents.BAT_AMBIENT, ratman.getSoundSource(), 1, 0.8F);
        return true;
    }
}
