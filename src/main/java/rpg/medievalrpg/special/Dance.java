package rpg.medievalrpg.special;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.arsenal.BothHands;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The dance of the moon dancers: every blow in a row is a step, each step makes the next blow stronger, and the night all of them. They
 * strike with both hands: with Better Combat one after the other ({@link BothHands}), and without it the second follows each blow of the first.
 */
public final class Dance {
    private static final int STEPS = 5, KEEPS = 80, ECHO = 10;
    private static final double EACH = 0.04, SPENT = 0.2, NIGHT = 0.1, OFFHAND = 0.35;

    private record State(int steps, long last, long echo) {}

    private static final Map<ServerPlayer, State> DANCING = new WeakHashMap<>();
    /** While the other hand strikes: that must not make it strike again. */
    private static boolean echoing;

    private Dance() {}

    static void forget(ServerPlayer player) {
        DANCING.remove(player);
    }

    /** The weapon behind a blow of {@code player}: that of the other hand while it is the one that strikes. */
    public static ItemStack striking(Player player) {
        return echoing ? player.getOffhandItem() : player.getMainHandItem();
    }

    static int most(ServerPlayer player) {
        return STEPS + SkillService.extra(player, "steps");
    }

    static int steps(ServerPlayer player) {
        var state = DANCING.get(player);
        return state == null || player.level().getGameTime() - state.last() > KEEPS ? 0 : state.steps();
    }

    static boolean night(ServerPlayer player) {
        return player.level().dimensionType().hasSkyLight() && player.level().isNight();
    }

    /** How many times harder a blow of the dancer hits. */
    static double harder(ServerPlayer player) {
        return (1 + EACH * steps(player) * (1 + SkillService.bonus(player, "step_damage"))) * (night(player) ? 1 + NIGHT + SkillService.bonus(player, "night") : 1);
    }

    /** How many times harder the blow of the other hand hits, when both take turns. */
    static double other(ServerPlayer player) {
        return BothHands.other(player) ? 1 + OFFHAND + SkillService.bonus(player, "offhand") : 1;
    }

    /** Ends the dance; what a finishing blow is multiplied by, counting at least {@code atLeast} steps. */
    static double finish(ServerPlayer player, int atLeast) {
        int steps = Math.max(atLeast, steps(player));
        DANCING.remove(player);
        return 1 + SPENT * steps * (1 + SkillService.bonus(player, "step_damage"));
    }

    /** A blow of the dancer landed. One step for each moment, however many it hit. */
    static void step(ServerPlayer player, LivingEntity target, boolean bare) {
        long now = player.level().getGameTime();
        var state = DANCING.get(player);
        int steps = steps(player);
        long echo = state == null ? 0 : state.echo();
        if (state == null || state.last() != now || steps == 0) steps = Math.min(most(player), steps + 1);
        boolean other = bare && !echoing && !BothHands.takeTurns(player) && now - echo >= ECHO && weapon(player.getOffhandItem()) > 0;
        DANCING.put(player, new State(steps, now, other ? now : echo));
        if (other) Later.in(4, () -> echo(player, target));
    }

    /** The weapon of the other hand follows the blow of the first. */
    private static void echo(ServerPlayer player, LivingEntity target) {
        double weapon = weapon(player.getOffhandItem());
        if (weapon <= 0 || !player.isAlive() || !target.isAlive() || target.level() != player.level() || target.distanceToSqr(player) > 25) return;
        player.swing(InteractionHand.OFF_HAND, true);
        echoing = true;
        try {
            Blows.strike(player, player, target, (weapon + 1) * (OFFHAND + SkillService.bonus(player, "offhand")), false, 0, player.position());
        } finally {
            echoing = false;
        }
        player.getOffhandItem().hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
        player.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY(0.6), target.getZ(), 1, 0, 0, 0, 0);
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, player.getSoundSource(), 0.6F, 1.5F);
    }

    /** The damage a weapon adds in the main hand, 0 for what is no weapon. */
    static double weapon(ItemStack stack) {
        double[] total = {0};
        if (!stack.isEmpty()) {
            stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
                if (attribute.is(BuiltInRegistries.ATTRIBUTE.getKey(Attributes.ATTACK_DAMAGE.value())) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) total[0] += modifier.amount();
            });
        }
        return total[0];
    }
}
