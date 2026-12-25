package rpg.medievalrpg.hold;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import rpg.medievalrpg.npc.Escorts;
import rpg.medievalrpg.npc.Townsfolk;

import java.util.UUID;

/** Which guards of the village go with whom. */
final class Escort {
    private Escort() {}

    /** Whether {@code player} may ask {@code one} to come along, or to go back. */
    static boolean may(ServerPlayer player, Villager one) {
        var hold = home(player, one);
        return hold != null && hold.member(player.getUUID());
    }

    private static Hold home(ServerPlayer player, Villager one) {
        if (player.level() != player.server.overworld()) return null;
        var neighbour = Townsfolk.find(player.serverLevel(), one.getUUID());
        if (neighbour == null || !neighbour.role().equals(Kind.BARRACKS.role)) return null;
        for (var hold : Holds.get(player.server).all()) if (hold.folk.containsKey(one.getUUID())) return hold;
        return null;
    }

    static int count(ServerLevel level, Hold hold) {
        int count = 0;
        for (var id : hold.folk.keySet()) if (level.getEntity(id) instanceof Villager one && Escorts.leader(one) != null) count++;
        return count;
    }

    static void ask(ServerPlayer player, Villager one) {
        var hold = home(player, one);
        if (hold == null || !hold.member(player.getUUID())) return;
        var level = player.serverLevel();
        String key;
        if (Escorts.leader(one) != null) {
            Escorts.home(level, one);
            key = "back";
        } else if (Townsfolk.resting(level, one.getUUID())) key = "hurt";
        else if (count(level, hold) >= hold.rank.escort()) key = "enough";
        else {
            Escorts.follow(level, one, player);
            key = "comes";
        }
        player.displayClientMessage(Component.translatable("hold.medievalrpg.escort." + key, one.getDisplayName(), hold.rank.escort()).withStyle(key.equals("comes") || key.equals("back") ? ChatFormatting.GREEN : ChatFormatting.RED), false);
    }

    /** Whatever they were doing with somebody, they do no longer. */
    static void dismiss(UUID id) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.overworld().getEntity(id) instanceof Villager one && Escorts.leader(one) != null) Escorts.home(server.overworld(), one);
    }
}
