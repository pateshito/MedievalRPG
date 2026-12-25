package rpg.medievalrpg.stronghold;

import net.minecraft.server.level.ServerPlayer;
import rpg.medievalrpg.king.King;
import rpg.medievalrpg.king.RoyalQuests;
import rpg.medievalrpg.manual.FirstStep;
import rpg.medievalrpg.manual.Manual;
import rpg.medievalrpg.npc.NpcLaw;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.story.Story;
import rpg.medievalrpg.village.Settlements;

/** What a player who fights for the Legion can say to its soldiers and its king. */
public final class Audience {
    private Audience() {}

    /** Whether the player has said something to {@code soldier}: spoken to their king, or given themselves up in the capital. */
    public static boolean talk(ServerPlayer player, Renegade soldier) {
        if (!Sides.evil(player) || !soldier.isAlive()) return false;
        if (King.serves(player, soldier)) {
            Manual.done(player, FirstStep.TALK);
            if (!Story.audience(player, soldier)) RoyalQuests.open(player, soldier);
            return true;
        }
        var level = player.serverLevel();
        return player.getMainHandItem().isEmpty() && Settlements.get(level).dark().filter(capital -> capital.contains(soldier.blockPosition()))
                .filter(capital -> NpcLaw.surrender(level, player, capital.center)).isPresent();
    }
}
