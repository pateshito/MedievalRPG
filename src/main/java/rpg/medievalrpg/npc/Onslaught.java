package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import rpg.medievalrpg.dragon.Scorch;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.village.Settlement;

import java.util.List;

/** An attack on the village of a player, for {@link rpg.medievalrpg.hold}: a battle like those of the war, to the measure of the village. */
public final class Onslaught {
    public enum Outcome { GOES_ON, WON, LOST }

    private static final int TORCH = 300;
    private final Battle battle;
    private final BlockPos village;
    private int torches, turns;

    /** The soldiers of {@code side}, or pirates, come {@code waves} times; {@code strength} is 1 for an army. */
    public Onslaught(ServerLevel level, Settlement village, Side side, boolean pirates, int waves, double strength) {
        battle = new Battle(level, village, side, waves, strength, pirates);
        this.village = village.center;
        torches = 2 + waves * 2;
    }

    public static boolean anybody(ServerLevel level, Settlement village) {
        return Battle.anybody(level, village);
    }

    /** To be called every ten ticks. */
    public Outcome turn(ServerLevel level) {
        var outcome = battle.turn(level);
        if (outcome == Battle.Outcome.FIGHTING) {
            // What they burn is mended afterwards.
            if (torches > 0 && ++turns % (TORCH / 10) == 0) {
                var one = battle.soldier(level.random);
                if (one != null && Scorch.torch(level, village, one.blockPosition(), 9)) torches--;
            }
            return Outcome.GOES_ON;
        }
        return outcome == Battle.Outcome.SAVED ? Outcome.WON : Outcome.LOST;
    }

    public List<ServerPlayer> near(ServerLevel level) {
        return battle.near(level);
    }

    public boolean around(ServerPlayer player) {
        return battle.around(player);
    }

    /** What having kept the village is worth to {@code player}. */
    public static void reward(ServerLevel level, ServerPlayer player) {
        Siege.reward(level, player, "defend");
    }

    public void end() {
        battle.end();
    }

    @Override
    public String toString() {
        return battle.toString();
    }
}
