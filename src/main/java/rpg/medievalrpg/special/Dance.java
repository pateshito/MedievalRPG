package rpg.medievalrpg.special;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.arsenal.Strikes;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The dance of the moon dancers: every blow in a row is a step, each step makes the next blow stronger, and the night all of them. They
 * strike with one hand and then with the other ({@link Strikes}), and the second hits harder.
 */
public final class Dance {
    private static final int STEPS = 5, KEEPS = 80;
    private static final double EACH = 0.04, SPENT = 0.2, NIGHT = 0.1, OFFHAND = 0.35;

    private record State(int steps, long last) {}

    private static final Map<ServerPlayer, State> DANCING = new WeakHashMap<>();

    private Dance() {}

    static void forget(ServerPlayer player) {
        DANCING.remove(player);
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
        return Strikes.other(player) ? 1 + OFFHAND + SkillService.bonus(player, "offhand") : 1;
    }

    /** Ends the dance; what a finishing blow is multiplied by, counting at least {@code atLeast} steps. */
    static double finish(ServerPlayer player, int atLeast) {
        int steps = Math.max(atLeast, steps(player));
        DANCING.remove(player);
        return 1 + SPENT * steps * (1 + SkillService.bonus(player, "step_damage"));
    }

    /** A blow of the dancer landed. One step for each moment, however many it hit. */
    static void step(ServerPlayer player) {
        long now = player.level().getGameTime();
        var state = DANCING.get(player);
        int steps = steps(player);
        if (state == null || state.last() != now || steps == 0) steps = Math.min(most(player), steps + 1);
        DANCING.put(player, new State(steps, now));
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
