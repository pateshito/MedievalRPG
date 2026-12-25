package rpg.medievalrpg.hold;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import rpg.medievalrpg.npc.Festival;
import rpg.medievalrpg.player.Milestones;

/** The feasts of a player's village: the players say when, and pay for them. */
final class Festive {
    /** How long they last, and the days there have to be between one and the next. */
    private static final int LASTS = 9_000, APART = 4, EACH = 15;

    private Festive() {}

    static long price(Hold hold) {
        return 100 + (long) hold.people * EACH;
    }

    static double meals(Hold hold) {
        return hold.people;
    }

    /** Why there can be no feast now, as a key, or empty. */
    static String why(ServerLevel level, Hold hold) {
        if (!hold.has(Kind.SQUARE)) return "square";
        if (hold.people < 3) return "people";
        if (Perils.threatened(hold) || level.getGameTime() < hold.weary) return "peril";
        if (Festival.on(level, hold.center)) return "on";
        return level.getDayTime() / Steward.DAY - hold.feasted < APART ? "soon" : "";
    }

    static String celebrate(ServerPlayer player, Hold hold) {
        var level = player.server.overworld();
        String why = why(level, hold);
        if (!why.isEmpty()) return "feast." + why;
        Steward.cook(level, hold);
        if (hold.larder < meals(hold)) return "feast.food";
        if (!Desk.pay(player, hold, price(hold))) return "money";
        hold.larder -= meals(hold);
        hold.feasted = level.getDayTime() / Steward.DAY;
        hold.fame++;
        Festival.begin(level, Holds.village(level, hold), LASTS);
        fireworks(level, hold, 5);
        hold.tell(hold.feasted, Component.translatable("hold.medievalrpg.news.feast"));
        Titles.did(level, hold, "feast");
        for (var one : Holds.members(level, hold)) Milestones.grant(one, "hold_feast");
        return "";
    }

    static void fireworks(ServerLevel level, Hold hold, int count) {
        var village = Holds.village(level, hold);
        for (int k = 0; k < count; k++) {
            var at = village.square().offset(level.random.nextInt(17) - 8, 0, level.random.nextInt(17) - 8);
            if (level.isLoaded(at)) Festival.sky(level, village, level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at));
        }
    }
}
